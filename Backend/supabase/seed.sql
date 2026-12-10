-- =====================================================================
-- AlertaUNI · Datos precargados (enunciado §5: los estudiantes ya están en la BD)
--
-- Idempotente: se puede ejecutar varias veces. Todas las referencias a
-- docentes/estudiantes se resuelven POR CORREO, porque al iniciar sesión su
-- uuid provisional se reemplaza por el de Supabase Auth (vínculo por correo).
-- Las filas con apellido '(pendiente)' toman nombre y apellidos de su cuenta
-- de Google la primera vez que inician sesión.
--
-- Cuentas de prueba obligatorias: docente esuarezlo@unsa.edu.pe,
-- estudiante esuarezlo@gmail.com. El resto: equipo y estudiantes ficticios
-- (@example.com, nunca inician sesión).
-- =====================================================================

-- ---------------------------------------------------------------------
-- Docentes
-- ---------------------------------------------------------------------
insert into public.professor (firstname, surname1, surname2, email) values
    ('Ernesto', 'Suárez',      'López', 'esuarezlo@unsa.edu.pe'),
    ('Docente', '(pendiente)', null,    'eportugalpor@unsa.edu.pe')
on conflict do nothing;

-- ---------------------------------------------------------------------
-- Estudiantes
-- ---------------------------------------------------------------------
insert into public.student (firstname, surname1, surname2, email, codigo) values
    -- cuenta de prueba obligatoria
    ('Estudiante', '(pendiente)', null, 'esuarezlo@gmail.com',             '20260001'),
    -- equipo
    ('Estudiante', '(pendiente)', null, 'jsalasag@unsa.edu.pe',            '20260002'),
    ('Estudiante', '(pendiente)', null, 'equispemar@unsa.edu.pe',          '20260003'),
    ('Estudiante', '(pendiente)', null, 'hchoquehuancaz@unsa.edu.pe',      '20260004'),
    ('Estudiante', '(pendiente)', null, 'roquispehu@unsa.edu.pe',          '20260005'),
    ('Estudiante', '(pendiente)', null, 'eduardoportugalxd369@gmail.com',  '20260006'),
    -- ficticios
    ('María',  'Quispe',  'Mamani', 'maria.quispe@example.com',   '20260101'),
    ('José',   'Huamán',  'Ccori',  'jose.huaman@example.com',    '20260102'),
    ('Lucía',  'Flores',  'Apaza',  'lucia.flores@example.com',   '20260103'),
    ('Diego',  'Condori', 'Vargas', 'diego.condori@example.com',  '20260104'),
    ('Ana',    'Torres',  'Ramos',  'ana.torres@example.com',     '20260105'),
    ('Carlos', 'Mendoza', 'Ríos',   'carlos.mendoza@example.com', '20260106')
on conflict do nothing;

-- ---------------------------------------------------------------------
-- Cursos
-- ---------------------------------------------------------------------
insert into public.course (course_id, name, code) values
    ('IDNP', 'Introducción al Desarrollo de Nuevas Plataformas', 'IDNP'),
    ('ADA',  'Análisis y Diseño de Algoritmos',                  'ADA'),
    ('EDA',  'Estructura de Datos y Algoritmos',                 'EDA')
on conflict do nothing;

-- Grupo A: esuarezlo@unsa.edu.pe · Grupo B: eportugalpor@unsa.edu.pe (pruebas del equipo)
insert into public.course_catalog
    (course_catalog_id, professor_id, course_id, semester, group_type, course_type, class_code, class_code_enable)
select v.cc_id, p.professor_id, v.course_id, '2026B', v.grupo::public.group_type, 'TEORIA', v.code, true
from (values
    ('IDNP-2026B-A', 'IDNP', 'A', 'IDNP26A', 'esuarezlo@unsa.edu.pe'),
    ('ADA-2026B-A',  'ADA',  'A', 'ADA26A',  'esuarezlo@unsa.edu.pe'),
    ('EDA-2026B-A',  'EDA',  'A', 'EDA26A',  'esuarezlo@unsa.edu.pe'),
    ('IDNP-2026B-B', 'IDNP', 'B', 'IDNP26B', 'eportugalpor@unsa.edu.pe'),
    ('ADA-2026B-B',  'ADA',  'B', 'ADA26B',  'eportugalpor@unsa.edu.pe'),
    ('EDA-2026B-B',  'EDA',  'B', 'EDA26B',  'eportugalpor@unsa.edu.pe')
) as v(cc_id, course_id, grupo, code, prof_email)
join public.professor p on lower(p.email) = v.prof_email
on conflict do nothing;

-- ---------------------------------------------------------------------
-- Matrículas
--   esuarezlo@gmail.com: IDNP-A y ADA-A (NO EDA-A, para comprobar que no ve sus anuncios)
--   equipo: los 6 grupos · ficticios: repartidos en el grupo A
-- ---------------------------------------------------------------------
insert into public.student_enrollment (student_id, course_catalog_id)
select s.student_id, v.cc_id
from (values
    ('esuarezlo@gmail.com', 'IDNP-2026B-A'),
    ('esuarezlo@gmail.com', 'ADA-2026B-A'),
    ('maria.quispe@example.com',   'IDNP-2026B-A'), ('maria.quispe@example.com',   'ADA-2026B-A'), ('maria.quispe@example.com', 'EDA-2026B-A'),
    ('jose.huaman@example.com',    'IDNP-2026B-A'), ('jose.huaman@example.com',    'ADA-2026B-A'), ('jose.huaman@example.com',  'EDA-2026B-A'),
    ('lucia.flores@example.com',   'IDNP-2026B-A'), ('lucia.flores@example.com',   'EDA-2026B-A'),
    ('diego.condori@example.com',  'IDNP-2026B-A'), ('diego.condori@example.com',  'EDA-2026B-A'),
    ('ana.torres@example.com',     'ADA-2026B-A'),  ('ana.torres@example.com',     'EDA-2026B-A'),
    ('carlos.mendoza@example.com', 'ADA-2026B-A'),  ('carlos.mendoza@example.com', 'EDA-2026B-A')
) as v(email, cc_id)
join public.student s on lower(s.email) = v.email
on conflict do nothing;

insert into public.student_enrollment (student_id, course_catalog_id)
select s.student_id, cc.course_catalog_id
from public.student s
cross join public.course_catalog cc
where lower(s.email) in ('jsalasag@unsa.edu.pe', 'equispemar@unsa.edu.pe', 'hchoquehuancaz@unsa.edu.pe',
                         'roquispehu@unsa.edu.pe', 'eduardoportugalxd369@gmail.com')
on conflict do nothing;

-- ---------------------------------------------------------------------
-- Anuncios de ejemplo (ids fijos para enlazar comentarios; idempotente)
-- prioridad: 1 alta, 2 media, 3 baja
-- ---------------------------------------------------------------------
insert into public.post
    (post_id, created_at, author_id, author_type, author_name, email, course_catalog_id,
     title, content, is_private, allow_comments, priority, archived_at)
overriding system value
select v.id, now() - v.hace, p.professor_id, 1, concat_ws(' ', p.firstname, p.surname1, p.surname2), p.email,
       v.cc_id, v.titulo, v.contenido, v.para is not null, v.comentarios, v.prioridad,
       case when v.archivado then now() - interval '30 days' end
from (values
    (1, interval '2 hours',  'esuarezlo@unsa.edu.pe', 'IDNP-2026B-A', 'Cambio de aula para el laboratorio',
        'La sesión de laboratorio de hoy se realizará en el aula 304 del pabellón de Sistemas. Traigan su laptop con Android Studio instalado.',
        null, true, 1, false),
    (2, interval '1 day',    'esuarezlo@unsa.edu.pe', 'IDNP-2026B-A', 'Entrega del Proyecto Integrador – Parte 3',
        'La entrega incluye el repositorio en GitHub, el README con instrucciones, el diagrama de base de datos y el APK. Revisen la lista de verificación del enunciado.',
        null, true, 2, false),
    (3, interval '3 days',   'esuarezlo@unsa.edu.pe', 'ADA-2026B-A',  'Material de lectura: divide y vencerás',
        'Se subió al aula virtual el capítulo 4 del libro base. Léanlo antes de la próxima clase; haremos ejercicios de recurrencias.',
        null, true, 3, false),
    (4, interval '4 days',   'esuarezlo@unsa.edu.pe', 'EDA-2026B-A',  'Práctica calificada de árboles AVL',
        'La práctica será el viernes a las 10:00. Temas: rotaciones simples y dobles, inserción y eliminación en árboles AVL.',
        null, true, 2, false),
    (5, interval '5 hours',  'esuarezlo@unsa.edu.pe', 'IDNP-2026B-A', 'Sobre tu avance del proyecto',
        'Revisé tu avance: la pantalla de comentarios está bien encaminada. Falta liberar la suscripción en tiempo real al salir.',
        'esuarezlo@gmail.com', true, 1, false),
    (6, interval '6 hours',  'esuarezlo@unsa.edu.pe', 'IDNP-2026B-A', 'Justificación de inasistencia',
        'Recibí tu justificación de la semana pasada. Queda registrada; recuerda ponerte al día con el laboratorio 7.',
        'maria.quispe@example.com', true, 2, false),
    (7, interval '2 days',   'esuarezlo@unsa.edu.pe', 'ADA-2026B-A',  'Notas del primer examen publicadas',
        'Las notas ya están en el sistema académico. Las consultas sobre la calificación se atienden en horario de asesoría, no por este medio.',
        null, false, 2, false),
    (8, interval '60 days',  'esuarezlo@unsa.edu.pe', 'IDNP-2026B-A', 'Bienvenida al curso',
        'Bienvenidos a IDNP 2026B. En este espacio publicaré los avisos del curso.',
        null, true, 3, true),
    (9, interval '8 days',   'esuarezlo@unsa.edu.pe', 'ADA-2026B-A',  'Revisión de tu examen',
        'Puedes pasar por la oficina el martes a las 15:00 para revisar tu examen.',
        'esuarezlo@gmail.com', true, 2, false),
    (10, interval '1 hour',  'esuarezlo@unsa.edu.pe', 'EDA-2026B-A',  'Suspensión de clase del jueves',
        'El jueves no habrá clase por actividades de la facultad. La recuperaremos el sábado a las 9:00.',
        null, true, 1, false),
    (11, interval '3 hours', 'eportugalpor@unsa.edu.pe', 'IDNP-2026B-B', 'Anuncio de prueba del grupo B',
        'Anuncio de ejemplo para las pruebas del equipo con dos dispositivos.',
        null, true, 2, false),
    (12, interval '1 day',   'eportugalpor@unsa.edu.pe', 'ADA-2026B-B',  'Mensaje privado de prueba',
        'Anuncio privado de ejemplo: solo lo ve su destinatario y el docente.',
        'jsalasag@unsa.edu.pe', true, 2, false),
    (13, interval '2 days',  'eportugalpor@unsa.edu.pe', 'EDA-2026B-B',  'Lectura recomendada',
        'Repasen el capítulo de tablas hash antes del laboratorio.',
        null, true, 3, false),
    (14, interval '7 hours', 'esuarezlo@unsa.edu.pe', 'IDNP-2026B-A', 'Equipo del laboratorio 8',
        'Ustedes tres forman el equipo del laboratorio 8. Coordinen por aquí la división del trabajo.',
        'varios', true, 2, false)
) as v(id, hace, prof_email, cc_id, titulo, contenido, para, comentarios, prioridad, archivado)
join public.professor p on lower(p.email) = v.prof_email
on conflict (post_id) do nothing;

-- Destinatarios de los anuncios privados (el 14 va a varios estudiantes a la vez)
insert into public.post_receiver (post_id, student_id)
select v.post_id, s.student_id
from (values
    (5,  'esuarezlo@gmail.com'),
    (6,  'maria.quispe@example.com'),
    (9,  'esuarezlo@gmail.com'),
    (12, 'jsalasag@unsa.edu.pe'),
    (14, 'esuarezlo@gmail.com'),
    (14, 'maria.quispe@example.com'),
    (14, 'jose.huaman@example.com')
) as v(post_id, email)
join public.student s on lower(s.email) = v.email
on conflict do nothing;

select setval(pg_get_serial_sequence('public.post', 'post_id'),
              greatest((select max(post_id) from public.post), 1));

-- ---------------------------------------------------------------------
-- Comentarios de ejemplo (de estudiantes ficticios y del docente)
-- ---------------------------------------------------------------------
insert into public.comment
    (comment_id, created_at, post_id, author_id, author_type, author_name, email, content)
overriding system value
select v.id, now() - v.hace, v.post_id, coalesce(s.student_id, p.professor_id),
       case when p.professor_id is not null then 1 else 2 end,
       case when s.student_id is not null then concat_ws(' ', s.firstname, s.surname1)
            else concat_ws(' ', p.firstname, p.surname1) end,
       v.email, v.contenido
from (values
    (1, interval '20 hours', 2, 'maria.quispe@example.com', '¿La entrega es solo por GitHub o también por el aula virtual?'),
    (2, interval '19 hours', 2, 'esuarezlo@unsa.edu.pe',    'Por GitHub: el enlace al repositorio con el APK publicado.'),
    (3, interval '10 hours', 2, 'jose.huaman@example.com',  '¿El diagrama de base de datos puede estar en Mermaid?'),
    (4, interval '9 hours',  2, 'esuarezlo@unsa.edu.pe',    'Sí, siempre que se vea en el repositorio.'),
    (5, interval '90 minutes', 1, 'lucia.flores@example.com', 'Gracias, profesor. ¿Es el aula del tercer piso?'),
    (6, interval '5 hours',  6, 'maria.quispe@example.com', 'Gracias, me pondré al día esta semana.'),
    (7, interval '2 days',   3, 'ana.torres@example.com',   '¿El capítulo 4 incluye el teorema maestro?')
) as v(id, hace, post_id, email, contenido)
left join public.student s   on lower(s.email) = v.email
left join public.professor p on lower(p.email) = v.email
where exists (select 1 from public.post where post_id = v.post_id)
on conflict (comment_id) do nothing;

select setval(pg_get_serial_sequence('public.comment', 'comment_id'),
              greatest((select max(comment_id) from public.comment), 1));

-- Vincula las cuentas que ya hubieran iniciado sesión antes de cargar los datos.
select private.vincular_todos();
