-- =====================================================================
-- Nombres de estudiantes: desde su cuenta de Google, nunca inventados.
--
-- Antes: cada estudiante precargado necesitaba un nombre en el seed (real,
-- deducido o el marcador '(pendiente)'), y ese texto era lo que veían todos.
-- Ahora: un estudiante precargado puede no tener nombre. La primera vez que
-- inicia sesión, vincular_usuario copia el nombre de su cuenta de Google.
-- Mientras tanto, donde se muestra un estudiante se muestra su correo.
-- Los docentes (@unsa.edu.pe) conservan el nombre de los registros de la
-- universidad: Google no lo sobrescribe.
-- =====================================================================

alter table public.student
    alter column firstname drop not null,
    alter column surname1  drop not null;

-- Lista de estudiantes de un curso: texto vacío en vez de null (la app espera
-- texto y, si el nombre está vacío, muestra el correo).
create or replace view public.student_course_view with (security_invoker = true) as
select se.course_catalog_id,
       s.student_id,
       coalesce(s.codigo, '')                   as codigo,
       coalesce(s.firstname, '')                as firstname,
       concat_ws(' ', s.surname1, s.surname2)   as surname,
       s.email
from public.student_enrollment se
join public.student s on s.student_id = se.student_id;

-- Destinatarios de un anuncio privado: sin nombre → su correo.
create or replace function private.post_receivers(p_post_id bigint)
returns jsonb
language sql stable security definer set search_path = ''
as $$
    select coalesce(jsonb_agg(jsonb_build_object(
               'student_id', s.student_id,
               'name', coalesce(nullif(concat_ws(' ', s.firstname, s.surname1), ''), s.email))
             order by s.surname1 nulls last, s.surname2, s.firstname, s.email), '[]'::jsonb)
    from public.post_receiver r
    join public.student s on s.student_id = r.student_id
    where r.post_id = p_post_id
      and (private.is_post_author(p_post_id) or private.is_post_receiver(p_post_id));
$$;

-- Vínculo de una cuenta con su fila precargada. Cambios respecto a la versión
-- anterior: el estudiante sin nombre toma el de Google, y los comentarios que
-- se guardaron con su correo como autor pasan a mostrar ese nombre.
create or replace function private.vincular_usuario(p_user_id uuid, p_email text, p_nombre_google text)
returns void
language plpgsql
security definer
set search_path = ''
as $$
declare
    v_old_id uuid;
    v_nombre text;
    v_apellidos text;
begin
    if p_email is null then
        return;
    end if;

    select nullif(n.nombre, ''), n.apellidos into v_nombre, v_apellidos
    from private.separar_nombre(coalesce(p_nombre_google, '')) n;

    -- ¿Es docente precargado?
    select professor_id into v_old_id
    from public.professor where lower(email) = lower(p_email);

    if found then
        if v_old_id <> p_user_id then
            update public.professor set professor_id = p_user_id where professor_id = v_old_id;
            update public.comment set author_id = p_user_id where author_id = v_old_id;
        end if;
        -- Solo filas antiguas con el marcador: el nombre del docente es el institucional.
        update public.professor
           set firstname = coalesce(v_nombre, firstname),
               surname1  = coalesce(v_apellidos, surname1),
               surname2  = null
         where professor_id = p_user_id and surname1 = '(pendiente)';
        update public.post po
           set author_name = concat_ws(' ', p.firstname, p.surname1, p.surname2)
          from public.professor p
         where p.professor_id = p_user_id and po.author_id = p_user_id
           and po.author_name like '%(pendiente)%';

        insert into public.user_profile (user_profile_id, firstname, surname, email, user_type, is_full_profile, status)
        select p.professor_id, p.firstname, concat_ws(' ', p.surname1, p.surname2), p_email, 1, true, 1
        from public.professor p where p.professor_id = p_user_id
        on conflict (user_profile_id) do update
            set user_type = 1, is_full_profile = true,
                firstname = excluded.firstname, surname = excluded.surname, email = excluded.email;
        return;
    end if;

    -- ¿Es estudiante precargado?
    select student_id into v_old_id
    from public.student where lower(email) = lower(p_email);

    if found then
        if v_old_id <> p_user_id then
            update public.student set student_id = p_user_id where student_id = v_old_id;
            update public.comment set author_id = p_user_id where author_id = v_old_id;
        end if;
        -- Sin nombre (o con el marcador antiguo): se toma el de su cuenta de Google.
        update public.student
           set firstname = v_nombre,
               surname1  = v_apellidos,
               surname2  = null
         where student_id = p_user_id
           and v_nombre is not null
           and (firstname is null or surname1 = '(pendiente)');
        -- Comentarios guardados con el correo como nombre de autor.
        update public.comment c
           set author_name = concat_ws(' ', s.firstname, s.surname1)
          from public.student s
         where s.student_id = p_user_id and c.author_id = p_user_id
           and s.firstname is not null and lower(c.author_name) = lower(p_email);

        insert into public.user_profile (user_profile_id, firstname, surname, email, user_type, is_full_profile, status)
        select s.student_id, s.firstname, concat_ws(' ', s.surname1, s.surname2), p_email, 2, true, 1
        from public.student s where s.student_id = p_user_id
        on conflict (user_profile_id) do update
            set user_type = 2, is_full_profile = true,
                firstname = excluded.firstname, surname = excluded.surname, email = excluded.email;
    end if;
end;
$$;

revoke all on function private.vincular_usuario(uuid, text, text) from public, anon, authenticated;
