-- =====================================================================
-- AlertaUNI · Row Level Security
--
-- La privacidad se garantiza en el SERVIDOR: estas políticas se aplican a
-- las Edge Functions (que usan el JWT del usuario), a PostgREST directo y a
-- Realtime (Postgres Changes evalúa la política SELECT de cada suscriptor).
--   · Docente: ve sus cursos dictados y los anuncios que publicó.
--   · Estudiante: ve los públicos de sus cursos y los privados dirigidos a él.
--   · Nadie ve privados ajenos.
-- Las escrituras de catálogo (cursos, matrículas) solo las hace service_role
-- dentro de Edge Functions.
-- =====================================================================

-- ---------------------------------------------------------------------
-- Funciones auxiliares (SECURITY DEFINER: evitan recursión entre políticas)
-- ---------------------------------------------------------------------
create or replace function private.is_professor()
returns boolean
language sql stable security definer set search_path = ''
as $$
    select exists (select 1 from public.professor where professor_id = (select auth.uid()));
$$;

-- Cursos dictados (docente) o matriculados (estudiante) por el usuario actual.
create or replace function private.my_course_catalog_ids()
returns setof text
language sql stable security definer set search_path = ''
as $$
    select course_catalog_id from public.course_catalog where professor_id = (select auth.uid())
    union
    select course_catalog_id from public.student_enrollment where student_id = (select auth.uid());
$$;

-- Cursos que dicta el usuario actual.
create or replace function private.my_taught_course_ids()
returns setof text
language sql stable security definer set search_path = ''
as $$
    select course_catalog_id from public.course_catalog where professor_id = (select auth.uid());
$$;

grant usage on schema private to authenticated;
grant execute on function private.is_professor() to authenticated;
grant execute on function private.my_course_catalog_ids() to authenticated;
grant execute on function private.my_taught_course_ids() to authenticated;

-- ---------------------------------------------------------------------
-- Activar RLS en todas las tablas
-- ---------------------------------------------------------------------
alter table public.professor          enable row level security;
alter table public.student            enable row level security;
alter table public.course             enable row level security;
alter table public.course_catalog     enable row level security;
alter table public.student_enrollment enable row level security;
alter table public.user_profile       enable row level security;
alter table public.post               enable row level security;
alter table public.comment            enable row level security;
alter table public.device_token       enable row level security;

-- Los anónimos no necesitan nada: todo requiere sesión.
revoke all on all tables in schema public from anon;

-- ---------------------------------------------------------------------
-- Catálogo
-- ---------------------------------------------------------------------
create policy "course: lectura autenticados" on public.course
    for select to authenticated using (true);

create policy "course_catalog: mis cursos" on public.course_catalog
    for select to authenticated
    using (course_catalog_id in (select private.my_course_catalog_ids()));

create policy "student_enrollment: propias o de mis cursos" on public.student_enrollment
    for select to authenticated
    using (
        student_id = (select auth.uid())
        or course_catalog_id in (select private.my_taught_course_ids())
    );

create policy "professor: yo o el docente de mis cursos" on public.professor
    for select to authenticated
    using (
        professor_id = (select auth.uid())
        or professor_id in (
            select cc.professor_id from public.course_catalog cc
            where cc.course_catalog_id in (select private.my_course_catalog_ids()))
    );

create policy "student: yo o estudiantes de mis cursos" on public.student
    for select to authenticated
    using (
        student_id = (select auth.uid())
        or student_id in (
            select se.student_id from public.student_enrollment se
            where se.course_catalog_id in (select private.my_taught_course_ids()))
    );

create policy "user_profile: solo el propio" on public.user_profile
    for select to authenticated
    using (user_profile_id = (select auth.uid()));

-- ---------------------------------------------------------------------
-- Anuncios
-- ---------------------------------------------------------------------
create policy "post: autor, públicos de mis cursos o privados para mí" on public.post
    for select to authenticated
    using (
        author_id = (select auth.uid())
        or receiver_private = (select auth.uid())
        or (not is_private and course_catalog_id in (select private.my_course_catalog_ids()))
    );

create policy "post: el docente publica en sus cursos" on public.post
    for insert to authenticated
    with check (
        author_id = (select auth.uid())
        and course_catalog_id in (select private.my_taught_course_ids())
        and (
            not is_private
            or exists (
                select 1 from public.student_enrollment se
                where se.student_id = receiver_private
                  and se.course_catalog_id = post.course_catalog_id)
        )
    );

create policy "post: el autor gestiona sus anuncios" on public.post
    for update to authenticated
    using (author_id = (select auth.uid()))
    with check (author_id = (select auth.uid()));

-- El autor solo puede cambiar archivado y comentarios; el resto es inmutable.
revoke update on public.post from authenticated;
grant update (archived_at, allow_comments) on public.post to authenticated;

-- ---------------------------------------------------------------------
-- Comentarios
-- ---------------------------------------------------------------------
-- Visible si el anuncio es visible (la subconsulta aplica la RLS de post).
create policy "comment: de anuncios visibles" on public.comment
    for select to authenticated
    using (exists (select 1 from public.post p where p.post_id = comment.post_id));

-- Decisión: con comentarios deshabilitados nadie comenta, tampoco el autor.
create policy "comment: en anuncios visibles con comentarios habilitados" on public.comment
    for insert to authenticated
    with check (
        author_id = (select auth.uid())
        and exists (
            select 1 from public.post p
            where p.post_id = comment.post_id and p.allow_comments)
    );

-- ---------------------------------------------------------------------
-- Tokens FCM: cada uno ve y borra solo los suyos; el alta va por la función
-- register_device_token (reasigna el token si el teléfono cambió de cuenta).
-- ---------------------------------------------------------------------
create policy "device_token: solo los propios" on public.device_token
    for select to authenticated using (user_id = (select auth.uid()));

create policy "device_token: borrar los propios" on public.device_token
    for delete to authenticated using (user_id = (select auth.uid()));

create or replace function public.register_device_token(p_token text, p_platform text default 'android')
returns void
language plpgsql security definer set search_path = ''
as $$
begin
    if (select auth.uid()) is null or coalesce(btrim(p_token), '') = '' then
        raise exception 'Sesión o token inválido' using errcode = '28000';
    end if;
    insert into public.device_token (token, user_id, platform, updated_at)
    values (p_token, (select auth.uid()), coalesce(p_platform, 'android'), now())
    on conflict (token) do update
        set user_id = excluded.user_id, platform = excluded.platform, updated_at = now();
end;
$$;

revoke all on function public.register_device_token(text, text) from public, anon;
grant execute on function public.register_device_token(text, text) to authenticated;
