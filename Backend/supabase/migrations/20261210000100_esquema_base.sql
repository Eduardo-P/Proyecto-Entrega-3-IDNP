-- =====================================================================
-- AlertaUNI · Esquema base
-- Tablas de Docs/base_de_datos.mmd con PK, FK declaradas e índices,
-- más los campos nuevos de la Parte 3 (prioridad, archivado,
-- idempotencia) y la tabla device_token para FCM.
--
-- Las FK hacia professor/student usan ON UPDATE CASCADE porque la cuenta
-- de Supabase Auth se vincula a la fila precargada cambiando su PK al
-- uuid de auth.users (ver 20261210000200_vinculo_cuentas.sql).
-- =====================================================================

-- Tipos personalizados (el diagrama los marca como "tipo personalizado").
create type public.group_type as enum ('A', 'B', 'C', 'D');
create type public.course_type as enum ('TEORIA', 'PRACTICA', 'LABORATORIO');

-- ---------------------------------------------------------------------
-- Docentes y estudiantes precargados
-- ---------------------------------------------------------------------
create table public.professor (
    professor_id uuid primary key default gen_random_uuid(),
    created_at   timestamptz not null default now(),
    firstname    text not null,
    surname1     text not null,
    surname2     text,
    email        text not null
);
create unique index professor_email_key on public.professor (lower(email));

create table public.student (
    student_id uuid primary key default gen_random_uuid(),
    created_at timestamptz not null default now(),
    firstname  text not null,
    surname1   text not null,
    surname2   text,
    email      text not null,
    codigo     text,
    -- Columna heredada del diagrama original. No se usa: los tokens FCM de
    -- docentes y estudiantes viven en public.device_token (varios por usuario).
    token_msg  text
);
create unique index student_email_key on public.student (lower(email));

-- ---------------------------------------------------------------------
-- Cursos y cursos dictados (catálogo por semestre/grupo)
-- ---------------------------------------------------------------------
create table public.course (
    course_id  text primary key,
    created_at timestamptz not null default now(),
    name       text not null,
    code       text                -- acrónimo que se muestra en la tarjeta (p. ej. IDNP)
);

create table public.course_catalog (
    course_catalog_id text primary key,
    professor_id      uuid not null references public.professor (professor_id)
                          on update cascade on delete restrict,
    course_id         text not null references public.course (course_id)
                          on update cascade on delete restrict,
    semester          text not null,
    group_type        public.group_type,
    course_type       public.course_type,
    class_code        text unique,
    class_code_enable boolean not null default false,
    status            smallint not null default 1
);
create index course_catalog_professor_idx on public.course_catalog (professor_id);

create table public.student_enrollment (
    student_id        uuid not null references public.student (student_id)
                          on update cascade on delete cascade,
    course_catalog_id text not null references public.course_catalog (course_catalog_id)
                          on update cascade on delete cascade,
    created_at        timestamptz not null default now(),
    primary key (student_id, course_catalog_id)
);
create index student_enrollment_course_idx on public.student_enrollment (course_catalog_id);

-- ---------------------------------------------------------------------
-- Perfil de la cuenta (1 = docente, 2 = estudiante)
-- ---------------------------------------------------------------------
create table public.user_profile (
    user_profile_id uuid primary key references auth.users (id) on delete cascade,
    created_at      timestamptz not null default now(),
    firstname       text,
    surname         text,
    email           text,
    status          smallint,
    user_type       smallint check (user_type in (1, 2)),
    is_full_profile boolean not null default false,
    short_name      text
);

-- ---------------------------------------------------------------------
-- Anuncios
-- ---------------------------------------------------------------------
create table public.post (
    post_id           bigint generated always as identity primary key,
    created_at        timestamptz not null default now(),
    author_id         uuid not null references public.professor (professor_id)
                          on update cascade on delete cascade,
    author_type       smallint not null default 1,
    author_name       text,
    email             text,
    course_catalog_id text not null references public.course_catalog (course_catalog_id)
                          on update cascade on delete cascade,
    title             text not null check (char_length(btrim(title)) between 1 and 120),
    content           text not null check (char_length(btrim(content)) between 1 and 2000),
    is_private        boolean not null default false,
    receiver_private  uuid references public.student (student_id)
                          on update cascade on delete cascade,
    allow_comments    boolean not null default true,
    trigger_timestamp timestamp,
    post_id_ref       bigint,
    -- Parte 3
    priority          smallint not null default 2 check (priority in (1, 2, 3)), -- 1 alta, 2 media, 3 baja
    archived_at       timestamptz,
    client_uuid       uuid unique,   -- generado en el teléfono: evita duplicados en reintentos
    constraint post_private_receiver check (is_private = (receiver_private is not null))
);
create index post_course_created_idx on public.post (course_catalog_id, created_at desc);
create index post_receiver_idx on public.post (receiver_private) where receiver_private is not null;
create index post_author_idx on public.post (author_id);

-- ---------------------------------------------------------------------
-- Comentarios
-- ---------------------------------------------------------------------
create table public.comment (
    comment_id     bigint generated always as identity primary key,
    created_at     timestamptz not null default now(),
    post_id        bigint not null references public.post (post_id) on delete cascade,
    author_id      uuid not null,   -- docente o estudiante (sin FK única: puede ser cualquiera de los dos)
    author_type    smallint not null check (author_type in (1, 2)),
    author_name    text,
    email          text,
    content        text not null check (char_length(btrim(content)) between 1 and 1000),
    comment_id_ref bigint,
    review_status  smallint,
    is_private     boolean not null default false
);
create index comment_post_created_idx on public.comment (post_id, created_at);

-- ---------------------------------------------------------------------
-- Tokens FCM (docentes y estudiantes, varios dispositivos por usuario)
-- ---------------------------------------------------------------------
create table public.device_token (
    token      text primary key,
    user_id    uuid not null references auth.users (id) on delete cascade,
    platform   text not null default 'android',
    updated_at timestamptz not null default now()
);
create index device_token_user_idx on public.device_token (user_id);
