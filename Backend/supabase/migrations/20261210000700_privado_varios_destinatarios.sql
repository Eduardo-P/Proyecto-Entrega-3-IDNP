-- =====================================================================
-- AlertaUNI · Anuncio privado para VARIOS estudiantes
--
-- Antes: post.receiver_private (un solo estudiante por anuncio privado).
-- Ahora: tabla post_receiver (N estudiantes). Un anuncio privado es UNO solo,
-- compartido por el grupo elegido: todos sus destinatarios lo ven, ven a
-- quiénes va y comparten el hilo de comentarios con el docente. Ningún otro
-- estudiante del curso lo ve (RLS, también en Realtime).
--
-- Pasos: 1) tabla + copia de los destinatarios actuales, 2) funciones
-- auxiliares, 3) RLS, 4) vista posts_view y get_posts_fun sin receiver_private,
-- 5) se elimina post.receiver_private (sus datos ya están en post_receiver),
-- 6) RPC publicar_post: anuncio + destinatarios en UNA transacción (atómico e
-- idempotente por client_uuid; Realtime nunca ve el anuncio sin destinatarios).
-- =====================================================================

-- 1) Tabla y migración de datos ------------------------------------------
create table public.post_receiver (
    post_id    bigint not null references public.post (post_id) on delete cascade,
    student_id uuid   not null references public.student (student_id)
                          on update cascade on delete cascade,
    primary key (post_id, student_id)
);
create index post_receiver_student_idx on public.post_receiver (student_id);

insert into public.post_receiver (post_id, student_id)
select post_id, receiver_private from public.post where receiver_private is not null
on conflict do nothing;

-- 2) Funciones auxiliares (SECURITY DEFINER: sin recursión entre políticas)
create or replace function private.is_post_receiver(p_post_id bigint)
returns boolean
language sql stable security definer set search_path = ''
as $$
    select exists (select 1 from public.post_receiver
                   where post_id = p_post_id and student_id = (select auth.uid()));
$$;

create or replace function private.is_post_author(p_post_id bigint)
returns boolean
language sql stable security definer set search_path = ''
as $$
    select exists (select 1 from public.post
                   where post_id = p_post_id and author_id = (select auth.uid()));
$$;

-- Destinatarios de un anuncio [{student_id, name}], ordenados por apellido.
-- Un estudiante no puede leer los nombres de otros estudiantes (RLS de
-- student), así que la lista se arma aquí; solo la reciben el autor y los
-- propios destinatarios (cualquier otro obtiene []).
create or replace function private.post_receivers(p_post_id bigint)
returns jsonb
language sql stable security definer set search_path = ''
as $$
    select coalesce(jsonb_agg(jsonb_build_object(
               'student_id', s.student_id,
               'name', concat_ws(' ', s.firstname, s.surname1))
             order by s.surname1, s.surname2, s.firstname), '[]'::jsonb)
    from public.post_receiver r
    join public.student s on s.student_id = r.student_id
    where r.post_id = p_post_id
      and (private.is_post_author(p_post_id) or private.is_post_receiver(p_post_id));
$$;

grant execute on function private.is_post_receiver(bigint) to authenticated;
grant execute on function private.is_post_author(bigint) to authenticated;
grant execute on function private.post_receivers(bigint) to authenticated;

-- 3) RLS ---------------------------------------------------------------
alter table public.post_receiver enable row level security;

create policy "post_receiver: los míos o de mis anuncios" on public.post_receiver
    for select to authenticated
    using (student_id = (select auth.uid()) or private.is_post_author(post_id));

-- El autor agrega destinatarios a SU anuncio, y solo estudiantes matriculados
-- en el curso del anuncio.
create policy "post_receiver: el autor agrega matriculados" on public.post_receiver
    for insert to authenticated
    with check (
        private.is_post_author(post_id)
        and exists (
            select 1
            from public.post p
            join public.student_enrollment se on se.course_catalog_id = p.course_catalog_id
            where p.post_id = post_receiver.post_id
              and se.student_id = post_receiver.student_id)
    );

grant select, insert on public.post_receiver to authenticated;
grant select, insert, update, delete on public.post_receiver to service_role;

drop policy "post: autor, públicos de mis cursos o privados para mí" on public.post;
create policy "post: autor, públicos de mis cursos o privados para mí" on public.post
    for select to authenticated
    using (
        author_id = (select auth.uid())
        or private.is_post_receiver(post_id)
        or (not is_private and course_catalog_id in (select private.my_course_catalog_ids()))
    );

-- Los destinatarios se validan al insertarlos en post_receiver (política de arriba).
drop policy "post: el docente publica en sus cursos" on public.post;
create policy "post: el docente publica en sus cursos" on public.post
    for insert to authenticated
    with check (
        author_id = (select auth.uid())
        and course_catalog_id in (select private.my_taught_course_ids())
    );

-- 4) Vista y RPC del muro (dependen de receiver_private: se recrean) ------
drop function public.get_posts_fun(text[], uuid);
drop view public.posts_view;

-- 5) La columna antigua ya no se usa (datos copiados en el paso 1).
alter table public.post drop constraint post_private_receiver;
drop index if exists public.post_receiver_idx;
alter table public.post drop column receiver_private;

create view public.posts_view with (security_invoker = true) as
select p.post_id,
       p.author_id,
       p.author_name,
       p.author_type,
       p.course_catalog_id,
       coalesce(c.code, c.course_id)                                     as course_code,
       c.name                                                            as course_name,
       p.title,
       p.content,
       p.allow_comments,
       (select count(*) from public.comment cm where cm.post_id = p.post_id)::int as count_comments,
       p.is_private,
       to_char(p.created_at at time zone 'UTC', 'YYYY-MM-DD HH24:MI:SS') as published,
       p.created_at,
       coalesce(r.receivers, '[]'::jsonb)                                as receivers,
       -- Compatibilidad con la app v1.x: nombres en un solo texto.
       (select string_agg(e ->> 'name', ', ') from jsonb_array_elements(r.receivers) e) as receiver_name,
       p.priority,
       p.archived_at,
       p.client_uuid
from public.post p
join public.course_catalog cc on cc.course_catalog_id = p.course_catalog_id
join public.course c          on c.course_id = cc.course_id
left join lateral (select private.post_receivers(p.post_id) as receivers) r on p.is_private;

create or replace function public.get_posts_fun(course_ids text[], receiver_sender uuid)
returns setof public.posts_view
language sql
stable
security invoker
set search_path = ''
as $$
    select v.*
    from public.posts_view v
    where v.course_catalog_id = any (course_ids)
      and (not v.is_private
           or v.author_id = receiver_sender
           or exists (select 1 from public.post_receiver r
                      where r.post_id = v.post_id and r.student_id = receiver_sender))
    order by v.created_at desc, v.post_id desc;
$$;

revoke all on function public.get_posts_fun(text[], uuid) from public, anon;
grant execute on function public.get_posts_fun(text[], uuid) to authenticated;
grant select on public.posts_view to authenticated;
revoke all on public.posts_view from anon;

-- 6) Publicación atómica e idempotente ------------------------------------
-- SECURITY INVOKER: las inserciones pasan por la RLS del docente. Si algún
-- destinatario no está matriculado, la política de post_receiver lo rechaza y
-- se deshace TODO (no queda un anuncio privado sin destinatarios).
create or replace function public.publicar_post(
    p_client_uuid       uuid,
    p_course_catalog_id text,
    p_title             text,
    p_content           text,
    p_priority          integer,
    p_allow_comments    boolean,
    p_receivers         uuid[],
    p_author_name       text,
    p_email             text
)
returns table (nuevo_post_id bigint, es_duplicado boolean)
language plpgsql
security invoker
set search_path = ''
as $$
declare
    v_id bigint;
    v_destinatarios uuid[] := array(select distinct u from unnest(coalesce(p_receivers, '{}')) u where u is not null);
begin
    insert into public.post as p
        (client_uuid, author_id, author_type, author_name, email, course_catalog_id,
         title, content, priority, allow_comments, is_private)
    values
        (p_client_uuid, (select auth.uid()), 1, p_author_name, p_email, p_course_catalog_id,
         p_title, p_content, p_priority, p_allow_comments, cardinality(v_destinatarios) > 0)
    on conflict (client_uuid) do nothing
    returning p.post_id into v_id;

    if v_id is null then
        -- Reintento: el anuncio ya existía. No se tocan sus destinatarios.
        return query select p.post_id, true from public.post p where p.client_uuid = p_client_uuid;
        return;
    end if;

    if cardinality(v_destinatarios) > 0 then
        insert into public.post_receiver (post_id, student_id)
        select v_id, d from unnest(v_destinatarios) d;
    end if;

    return query select v_id, false;
end;
$$;

revoke all on function public.publicar_post(uuid, text, text, text, integer, boolean, uuid[], text, text) from public, anon;
grant execute on function public.publicar_post(uuid, text, text, text, integer, boolean, uuid[], text, text) to authenticated;
