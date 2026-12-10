-- =====================================================================
-- AlertaUNI · Vínculo entre la cuenta de Supabase Auth y la fila precargada
--
-- Docentes y estudiantes están precargados (enunciado §5), pero su uuid de
-- auth.users solo existe cuando inician sesión con Google por primera vez.
-- El dato común es el correo. Al crearse el usuario en auth.users:
--   1. se busca professor/student con ese correo;
--   2. su PK pasa a ser el uuid de Auth (las FK tienen ON UPDATE CASCADE, así
--      que course_catalog, student_enrollment, post... se actualizan solos);
--   3. se crea su user_profile completo (1 = docente, 2 = estudiante).
-- Si el correo no está precargado no se crea perfil: la app muestra
-- "cuenta no registrada" (service-check-profile responde PROFILE_NOT_FOUND).
--
-- Así user.id (Auth) = professor_id / student_id y todas las Edge Functions
-- y políticas RLS pueden usar auth.uid() directamente.
-- =====================================================================

create schema if not exists private;

-- Separa "Nombre Apellido1 Apellido2" de Google en (nombre, apellidos).
-- Solo se usa para filas precargadas con apellido '(pendiente)'.
create or replace function private.separar_nombre(p_completo text, out nombre text, out apellidos text)
language sql immutable
as $$
    select split_part(btrim(p_completo), ' ', 1),
           nullif(btrim(substr(btrim(p_completo), length(split_part(btrim(p_completo), ' ', 1)) + 1)), '');
$$;

-- Vincula UNA cuenta de auth.users con su fila precargada. Idempotente.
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

    select n.nombre, n.apellidos into v_nombre, v_apellidos
    from private.separar_nombre(coalesce(p_nombre_google, '')) n;

    -- ¿Es docente precargado?
    select professor_id into v_old_id
    from public.professor where lower(email) = lower(p_email);

    if found then
        if v_old_id <> p_user_id then
            update public.professor set professor_id = p_user_id where professor_id = v_old_id;
            update public.comment set author_id = p_user_id where author_id = v_old_id;
        end if;
        update public.professor
           set firstname = coalesce(nullif(v_nombre, ''), firstname),
               surname1  = coalesce(v_apellidos, surname1),
               surname2  = null
         where professor_id = p_user_id and surname1 = '(pendiente)';
        -- Anuncios precargados con el nombre provisional.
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
        update public.student
           set firstname = coalesce(nullif(v_nombre, ''), firstname),
               surname1  = coalesce(v_apellidos, surname1),
               surname2  = null
         where student_id = p_user_id and surname1 = '(pendiente)';

        insert into public.user_profile (user_profile_id, firstname, surname, email, user_type, is_full_profile, status)
        select s.student_id, s.firstname, concat_ws(' ', s.surname1, s.surname2), p_email, 2, true, 1
        from public.student s where s.student_id = p_user_id
        on conflict (user_profile_id) do update
            set user_type = 2, is_full_profile = true,
                firstname = excluded.firstname, surname = excluded.surname, email = excluded.email;
    end if;
end;
$$;

-- Trigger: primera vez que alguien inicia sesión.
create or replace function private.on_auth_user_created()
returns trigger
language plpgsql
security definer
set search_path = ''
as $$
begin
    perform private.vincular_usuario(
        new.id,
        new.email,
        coalesce(new.raw_user_meta_data ->> 'full_name', new.raw_user_meta_data ->> 'name')
    );
    return new;
end;
$$;

create trigger on_auth_user_created
    after insert on auth.users
    for each row execute function private.on_auth_user_created();

-- Vincula todas las cuentas ya existentes (lo llama seed.sql al final, por si
-- alguien inició sesión antes de cargar los datos).
create or replace function private.vincular_todos()
returns integer
language plpgsql
security definer
set search_path = ''
as $$
declare
    r record;
    n integer := 0;
begin
    for r in select id, email, raw_user_meta_data from auth.users loop
        perform private.vincular_usuario(
            r.id, r.email,
            coalesce(r.raw_user_meta_data ->> 'full_name', r.raw_user_meta_data ->> 'name'));
        n := n + 1;
    end loop;
    return n;
end;
$$;

-- Nadie fuera de Postgres ejecuta estas funciones directamente.
revoke all on function private.vincular_usuario(uuid, text, text) from public, anon, authenticated;
revoke all on function private.vincular_todos() from public, anon, authenticated;
revoke all on function private.on_auth_user_created() from public, anon, authenticated;
