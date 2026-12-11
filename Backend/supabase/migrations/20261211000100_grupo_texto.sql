-- =====================================================================
-- Grupo de un curso dictado: de enum ('A','B','C','D') a texto con CHECK.
-- Con el enum, un «Grupo E» o «F» no se podía crear y cada grupo nuevo
-- exigía cambiar el esquema. Ahora vale cualquier letra de A a Z.
-- Las dos vistas que leen la columna se recrean igual (PostgreSQL no deja
-- cambiar el tipo de una columna usada por una vista).
-- =====================================================================

-- (supabase db push ejecuta el archivo dentro de una transacción)

drop view public.course_catalog_view;
drop view public.student_enrollment_view;

alter table public.course_catalog
    alter column group_type type text using group_type::text;

alter table public.course_catalog
    add constraint course_catalog_group_type_check check (group_type ~ '^[A-Z]$');

drop type public.group_type;

-- Cursos del usuario → CatalogCourseEntity (service-course-catalog)
create view public.course_catalog_view with (security_invoker = true) as
select cc.course_catalog_id,
       coalesce(c.code, c.course_id) as course_code,
       c.name                        as course_name,
       cc.semester,
       cc.group_type                 as group_type,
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
       coalesce(cc.group_type, '')                   as group_type,
       p.firstname,
       concat_ws(' ', p.surname1, p.surname2)        as surname,
       p.email,
       cc.class_code,
       cc.class_code_enable,
       cc.professor_id
from public.course_catalog cc
join public.course c    on c.course_id = cc.course_id
join public.professor p on p.professor_id = cc.professor_id;

-- Mismos permisos que antes: lectura para usuarios autenticados, nada para anon.
revoke all on public.course_catalog_view, public.student_enrollment_view from anon, authenticated;
grant select on public.course_catalog_view, public.student_enrollment_view to authenticated;
grant select, insert, update, delete on public.course_catalog_view, public.student_enrollment_view to service_role;

