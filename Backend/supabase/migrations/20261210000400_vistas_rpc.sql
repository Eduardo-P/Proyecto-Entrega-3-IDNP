-- =====================================================================
-- AlertaUNI · Vistas y RPC que las Edge Functions ya esperan
--
-- Nombres y columnas exactos según el código existente (.select/.eq/.order
-- de las funciones y modelos Kotlin), más las columnas nuevas de la Parte 3.
-- Todas las vistas usan security_invoker = true: se evalúan con los permisos
-- del usuario que consulta, así que respetan la RLS de las tablas.
-- Fechas en texto: 'YYYY-MM-DD HH24:MI:SS' en UTC (formato que la app ya parsea);
-- además se expone created_at (timestamptz) para ordenar.
-- =====================================================================

-- Cursos del usuario → CatalogCourseEntity (service-course-catalog)
create view public.course_catalog_view with (security_invoker = true) as
select cc.course_catalog_id,
       coalesce(c.code, c.course_id) as course_code,
       c.name                        as course_name,
       cc.semester,
       cc.group_type::text           as group_type,
       cc.course_type::text          as course_type,
       cc.professor_id
from public.course_catalog cc
join public.course c on c.course_id = cc.course_id;

-- Curso + docente → StudentEnrollment (service-student-enrollment / service-find-course-catalog)
create view public.student_enrollment_view with (security_invoker = true) as
select cc.course_catalog_id,
       c.course_id,
       coalesce(c.code, c.course_id)                 as course_code,
       c.name                                        as course_name,
       cc.semester,
       coalesce(cc.course_type::text, '')            as course_type,
       coalesce(cc.group_type::text, '')             as group_type,
       p.firstname,
       concat_ws(' ', p.surname1, p.surname2)        as surname,
       p.email,
       cc.class_code,
       cc.class_code_enable,
       cc.professor_id
from public.course_catalog cc
join public.course c    on c.course_id = cc.course_id
join public.professor p on p.professor_id = cc.professor_id;

-- Estudiantes de un curso → StudentEntity (service-course-student, ordena por surname)
create view public.student_course_view with (security_invoker = true) as
select se.course_catalog_id,
       s.student_id,
       coalesce(s.codigo, '')                   as codigo,
       s.firstname,
       concat_ws(' ', s.surname1, s.surname2)   as surname,
       s.email
from public.student_enrollment se
join public.student s on s.student_id = se.student_id;

-- Comentarios → CommentResponse (service-comments)
create view public.comments_view with (security_invoker = true) as
select c.comment_id                                                      as id,
       c.post_id,
       coalesce(c.author_name, '')                                       as author_name,
       c.content,
       coalesce(c.email, '')                                             as email,
       to_char(c.created_at at time zone 'UTC', 'YYYY-MM-DD HH24:MI:SS') as published_date,
       c.created_at,
       c.author_id,
       c.author_type
from public.comment c;

-- Fila del muro → PostEntity. La usan get_posts_fun, service-post-get y la
-- respuesta de service-post-add (mismo formato en todos lados).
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
       p.receiver_private,
       nullif(concat_ws(' ', s.firstname, s.surname1), '')               as receiver_name,
       p.priority,
       p.archived_at,
       p.client_uuid
from public.post p
join public.course_catalog cc on cc.course_catalog_id = p.course_catalog_id
join public.course c          on c.course_id = cc.course_id
left join public.student s    on s.student_id = p.receiver_private;

-- RPC que llama service-posts. Además de la RLS, filtra por los cursos y el
-- usuario recibidos (mismo contrato que la base) y ordena más recientes primero.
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
           or v.receiver_private = receiver_sender
           or v.author_id = receiver_sender)
    order by v.created_at desc, v.post_id desc;
$$;

revoke all on function public.get_posts_fun(text[], uuid) from public, anon;
grant execute on function public.get_posts_fun(text[], uuid) to authenticated;
grant select on public.course_catalog_view, public.student_enrollment_view,
                public.student_course_view, public.comments_view, public.posts_view
             to authenticated;
revoke all on public.course_catalog_view, public.student_enrollment_view,
              public.student_course_view, public.comments_view, public.posts_view
           from anon;
