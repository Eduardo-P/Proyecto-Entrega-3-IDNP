-- =====================================================================
-- AlertaUNI · Datos precargados (enunciado §5: los estudiantes ya están en la BD)
--
-- Idempotente: se puede ejecutar varias veces. Todas las referencias a
-- docentes/estudiantes se resuelven POR CORREO, porque al iniciar sesión su
-- uuid provisional se reemplaza por el de Supabase Auth (vínculo por correo).
--
-- Regla de roles: correo institucional (@unsa.edu.pe) = docente;
-- correo personal (@gmail.com) = estudiante.
-- Nombres: los docentes llevan el de los registros de la universidad. Los
-- estudiantes NO llevan nombre en el seed: lo toman de su cuenta de Google la
-- primera vez que inician sesión (vincular_usuario). Hasta entonces la app
-- muestra su correo. Así nunca se muestra un nombre inventado.
-- Cuentas de prueba obligatorias: docente esuarezlo@unsa.edu.pe,
-- estudiante esuarezlo@gmail.com.
-- =====================================================================

-- ---------------------------------------------------------------------
-- Docentes (@unsa.edu.pe)
-- ---------------------------------------------------------------------
insert into public.professor (firstname, surname1, surname2, email) values
    ('Ernesto',                   'Suárez',       'López',    'esuarezlo@unsa.edu.pe'),
    ('Eduardo Sebastián Stephan', 'Portugal',     'Portugal', 'eportugalpor@unsa.edu.pe'),
    ('Edysson Darwin',            'Quispe',       'Marca',    'equispemar@unsa.edu.pe'),
    ('Hernan Andy',               'Choquehuanca', 'Zapana',   'hchoquehuancaz@unsa.edu.pe'),
    ('Juan Victor',               'Salas',        'Aguilar',  'jsalasag@unsa.edu.pe'),
    ('Rodrigo Ferdinand',         'Quispe',       'Huaman',   'roquispehu@unsa.edu.pe')
on conflict do nothing;

-- ---------------------------------------------------------------------
-- Estudiantes (@gmail.com)
-- ---------------------------------------------------------------------
insert into public.student (email, codigo) values
    ('esuarezlo@gmail.com',            '20260001'),   -- cuenta de prueba obligatoria
    ('eduardoportugalxd369@gmail.com', '20260002'),
    ('klgscap08@gmail.com',            '20260003'),
    ('victorsalas899@gmail.com',       '20260004'),
    ('rodrick9090@gmail.com',          '20260005'),
    ('ttv.hernan54@gmail.com',         '20260006')
on conflict do nothing;

-- ---------------------------------------------------------------------
-- Cursos
-- ---------------------------------------------------------------------
insert into public.course (course_id, name, code) values
    ('IDNP', 'Introducción al Desarrollo de Nuevas Plataformas', 'IDNP'),
    ('ADA',  'Análisis y Diseño de Algoritmos',                  'ADA'),
    ('EDA',  'Estructura de Datos y Algoritmos',                 'EDA'),
    ('BD',   'Base de Datos',                                    'BD'),
    ('PW',   'Programación Web',                                 'PW'),
    ('RED',  'Redes y Comunicación de Datos',                    'RED'),
    ('SO',   'Sistemas Operativos',                              'SO'),
    ('IS2',  'Ingeniería de Software II',                        'IS2'),
    ('IA',   'Inteligencia Artificial',                          'IA')
on conflict do nothing;

-- Cursos dictados en 2026B. esuarezlo@unsa.edu.pe conserva IDNP/ADA/EDA grupo A
-- (escenarios del informe); eportugalpor@unsa.edu.pe, el grupo B (pruebas con dos
-- dispositivos); el resto del equipo dicta los cursos nuevos.
insert into public.course_catalog
    (course_catalog_id, professor_id, course_id, semester, group_type, course_type, class_code, class_code_enable)
select v.cc_id, p.professor_id, v.course_id, '2026B', v.grupo, v.tipo::public.course_type, v.code, true
from (values
    ('IDNP-2026B-A', 'IDNP', 'A', 'TEORIA',      'IDNP26A', 'esuarezlo@unsa.edu.pe'),
    ('ADA-2026B-A',  'ADA',  'A', 'TEORIA',      'ADA26A',  'esuarezlo@unsa.edu.pe'),
    ('EDA-2026B-A',  'EDA',  'A', 'TEORIA',      'EDA26A',  'esuarezlo@unsa.edu.pe'),
    ('IDNP-2026B-B', 'IDNP', 'B', 'TEORIA',      'IDNP26B', 'eportugalpor@unsa.edu.pe'),
    ('ADA-2026B-B',  'ADA',  'B', 'TEORIA',      'ADA26B',  'eportugalpor@unsa.edu.pe'),
    ('EDA-2026B-B',  'EDA',  'B', 'TEORIA',      'EDA26B',  'eportugalpor@unsa.edu.pe'),
    ('BD-2026B-A',   'BD',   'A', 'TEORIA',      'BD26A',   'equispemar@unsa.edu.pe'),
    ('BD-2026B-B',   'BD',   'B', 'LABORATORIO', 'BD26B',   'equispemar@unsa.edu.pe'),
    ('PW-2026B-A',   'PW',   'A', 'PRACTICA',    'PW26A',   'equispemar@unsa.edu.pe'),
    ('RED-2026B-A',  'RED',  'A', 'TEORIA',      'RED26A',  'hchoquehuancaz@unsa.edu.pe'),
    ('SO-2026B-A',   'SO',   'A', 'TEORIA',      'SO26A',   'hchoquehuancaz@unsa.edu.pe'),
    ('IS2-2026B-A',  'IS2',  'A', 'TEORIA',      'IS226A',  'jsalasag@unsa.edu.pe'),
    ('IS2-2026B-E',  'IS2',  'E', 'PRACTICA',    'IS226E',  'jsalasag@unsa.edu.pe'),
    ('IA-2026B-A',   'IA',   'A', 'TEORIA',      'IA26A',   'roquispehu@unsa.edu.pe'),
    ('SO-2026B-B',   'SO',   'B', 'LABORATORIO', 'SO26B',   'roquispehu@unsa.edu.pe')
) as v(cc_id, course_id, grupo, tipo, code, prof_email)
join public.professor p on lower(p.email) = v.prof_email
on conflict do nothing;

-- ---------------------------------------------------------------------
-- Matrículas
--   esuarezlo@gmail.com: IDNP-A, ADA-A, BD-A e IS2-A
--     (NO EDA-A: así se comprueba que no ve los anuncios de un curso ajeno).
--   Resto de estudiantes: todos los cursos dictados.
-- ---------------------------------------------------------------------
insert into public.student_enrollment (student_id, course_catalog_id)
select s.student_id, v.cc_id
from (values
    ('esuarezlo@gmail.com', 'IDNP-2026B-A'),
    ('esuarezlo@gmail.com', 'ADA-2026B-A'),
    ('esuarezlo@gmail.com', 'BD-2026B-A'),
    ('esuarezlo@gmail.com', 'IS2-2026B-A')
) as v(email, cc_id)
join public.student s on lower(s.email) = v.email
on conflict do nothing;

insert into public.student_enrollment (student_id, course_catalog_id)
select s.student_id, cc.course_catalog_id
from public.student s
cross join public.course_catalog cc
where lower(s.email) in ('eduardoportugalxd369@gmail.com', 'klgscap08@gmail.com', 'victorsalas899@gmail.com',
                         'rodrick9090@gmail.com', 'ttv.hernan54@gmail.com')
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
    -- esuarezlo@unsa.edu.pe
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
        'rodrick9090@gmail.com', true, 2, false),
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
    (11, interval '7 hours', 'esuarezlo@unsa.edu.pe', 'IDNP-2026B-A', 'Equipo del laboratorio 8',
        'Ustedes tres forman el equipo del laboratorio 8. Coordinen por aquí la división del trabajo.',
        'varios', true, 2, false),
    -- eportugalpor@unsa.edu.pe
    (12, interval '3 hours', 'eportugalpor@unsa.edu.pe', 'IDNP-2026B-B', 'Anuncio de prueba del grupo B',
        'Anuncio de ejemplo para las pruebas del equipo con dos dispositivos.',
        null, true, 2, false),
    (13, interval '1 day',   'eportugalpor@unsa.edu.pe', 'ADA-2026B-B',  'Mensaje privado de prueba',
        'Anuncio privado de ejemplo: solo lo ve su destinatario y el docente.',
        'victorsalas899@gmail.com', true, 2, false),
    (14, interval '2 days',  'eportugalpor@unsa.edu.pe', 'EDA-2026B-B',  'Lectura recomendada',
        'Repasen el capítulo de tablas hash antes del laboratorio.',
        null, true, 3, false),
    -- equispemar@unsa.edu.pe
    (15, interval '4 hours', 'equispemar@unsa.edu.pe', 'BD-2026B-A', 'Laboratorio de consultas con JOIN',
        'En el laboratorio de mañana practicaremos INNER, LEFT y RIGHT JOIN sobre la base de datos de la biblioteca. Descarguen el script del aula virtual.',
        null, true, 2, false),
    (16, interval '2 days',  'equispemar@unsa.edu.pe', 'BD-2026B-B', 'Normalización hasta 3FN',
        'Traigan resuelto el ejercicio de normalización de la guía 5. Lo revisaremos al inicio de la sesión.',
        null, true, 3, false),
    (17, interval '20 hours','equispemar@unsa.edu.pe', 'PW-2026B-A', 'Entrega de la maqueta del proyecto final',
        'La maqueta en HTML y CSS se entrega el lunes hasta las 23:59. Debe ser responsiva y pasar el validador del W3C.',
        null, true, 1, false),
    -- hchoquehuancaz@unsa.edu.pe
    (18, interval '9 hours', 'hchoquehuancaz@unsa.edu.pe', 'RED-2026B-A', 'Práctica con Packet Tracer',
        'Instalen Cisco Packet Tracer antes de la clase. Configuraremos una red con dos subredes y un router.',
        null, true, 2, false),
    (19, interval '3 days',  'hchoquehuancaz@unsa.edu.pe', 'SO-2026B-A', 'Examen parcial: planificación de procesos',
        'El examen parcial incluye FCFS, SJF, Round Robin y prioridades. Será el miércoles a las 8:00 en el aula 201.',
        null, true, 1, false),
    -- jsalasag@unsa.edu.pe
    (20, interval '30 minutes', 'jsalasag@unsa.edu.pe', 'IS2-2026B-A', 'Historias de usuario del sprint 2',
        'Cada equipo debe subir sus historias de usuario con criterios de aceptación antes del viernes. Usen el formato visto en clase.',
        null, true, 2, false),
    (21, interval '1 day',   'jsalasag@unsa.edu.pe', 'IS2-2026B-E', 'Sobre tu informe de pruebas',
        'Tu informe de pruebas está incompleto: faltan los casos de prueba de la pantalla de registro. Corrígelo para el jueves.',
        'klgscap08@gmail.com', true, 2, false),
    -- roquispehu@unsa.edu.pe
    (22, interval '5 days',  'roquispehu@unsa.edu.pe', 'IA-2026B-A', 'Lectura: búsqueda A*',
        'Lean la sección de búsqueda informada del libro de Russell y Norvig. Discutiremos la heurística admisible en clase.',
        null, true, 3, false),
    (23, interval '10 hours','roquispehu@unsa.edu.pe', 'SO-2026B-B', 'Tu exposición del laboratorio',
        'Te toca exponer el laboratorio de semáforos el próximo martes. Prepara una demostración de 10 minutos.',
        'ttv.hernan54@gmail.com', true, 2, false)
) as v(id, hace, prof_email, cc_id, titulo, contenido, para, comentarios, prioridad, archivado)
join public.professor p on lower(p.email) = v.prof_email
on conflict (post_id) do nothing;

-- Destinatarios de los anuncios privados (el 11 va a varios estudiantes a la vez)
insert into public.post_receiver (post_id, student_id)
select v.post_id, s.student_id
from (values
    (5,  'esuarezlo@gmail.com'),
    (6,  'rodrick9090@gmail.com'),
    (9,  'esuarezlo@gmail.com'),
    (11, 'esuarezlo@gmail.com'),
    (11, 'klgscap08@gmail.com'),
    (11, 'victorsalas899@gmail.com'),
    (13, 'victorsalas899@gmail.com'),
    (21, 'klgscap08@gmail.com'),
    (23, 'ttv.hernan54@gmail.com')
) as v(post_id, email)
join public.student s on lower(s.email) = v.email
on conflict do nothing;

select setval(pg_get_serial_sequence('public.post', 'post_id'),
              greatest((select max(post_id) from public.post), 1));

-- ---------------------------------------------------------------------
-- Comentarios de ejemplo (de estudiantes y docentes)
-- ---------------------------------------------------------------------
insert into public.comment
    (comment_id, created_at, post_id, author_id, author_type, author_name, email, content)
overriding system value
select v.id, now() - v.hace, v.post_id, coalesce(s.student_id, p.professor_id),
       case when p.professor_id is not null then 1 else 2 end,
       -- Estudiante aún sin nombre → su correo (vincular_usuario lo cambia por el
       -- de Google cuando inicia sesión).
       case when s.student_id is not null then coalesce(nullif(concat_ws(' ', s.firstname, s.surname1), ''), s.email)
            else concat_ws(' ', p.firstname, p.surname1) end,
       v.email, v.contenido
from (values
    (1,  interval '20 hours',   2,  'rodrick9090@gmail.com',      '¿La entrega es solo por GitHub o también por el aula virtual?'),
    (2,  interval '19 hours',   2,  'esuarezlo@unsa.edu.pe',      'Por GitHub: el enlace al repositorio con el APK publicado.'),
    (3,  interval '10 hours',   2,  'victorsalas899@gmail.com',   '¿El diagrama de base de datos puede estar en Mermaid?'),
    (4,  interval '9 hours',    2,  'esuarezlo@unsa.edu.pe',      'Sí, siempre que se vea en el repositorio.'),
    (5,  interval '90 minutes', 1,  'klgscap08@gmail.com',        'Gracias, profesor. ¿Es el aula del tercer piso?'),
    (6,  interval '5 hours',    6,  'rodrick9090@gmail.com',      'Gracias, me pondré al día esta semana.'),
    (7,  interval '2 days',     3,  'ttv.hernan54@gmail.com',     '¿El capítulo 4 incluye el teorema maestro?'),
    (8,  interval '6 hours',    11, 'klgscap08@gmail.com',        'Yo me encargo de la pantalla de comentarios.'),
    (9,  interval '5 hours',    11, 'victorsalas899@gmail.com',   'Entonces yo hago las notificaciones.'),
    (10, interval '3 hours',    15, 'esuarezlo@gmail.com',        '¿El script funciona en PostgreSQL o solo en MySQL?'),
    (11, interval '2 hours',    15, 'equispemar@unsa.edu.pe',     'Funciona en ambos; usen PostgreSQL, que es el del laboratorio.'),
    (12, interval '15 hours',   17, 'eduardoportugalxd369@gmail.com', '¿Se puede usar Bootstrap o tiene que ser CSS puro?'),
    (13, interval '14 hours',   17, 'equispemar@unsa.edu.pe',     'CSS puro: la idea es practicar Flexbox y Grid.'),
    (14, interval '8 hours',    18, 'ttv.hernan54@gmail.com',     '¿Sirve la versión 8.2 de Packet Tracer?'),
    (15, interval '20 minutes', 20, 'esuarezlo@gmail.com',        '¿Las historias van en el tablero de Trello del equipo?'),
    (16, interval '9 hours',    23, 'ttv.hernan54@gmail.com',     'Entendido, profesor. Llevaré la demostración en mi laptop.')
) as v(id, hace, post_id, email, contenido)
left join public.student s   on lower(s.email) = v.email
left join public.professor p on lower(p.email) = v.email
where exists (select 1 from public.post where post_id = v.post_id)
on conflict (comment_id) do nothing;

select setval(pg_get_serial_sequence('public.comment', 'comment_id'),
              greatest((select max(comment_id) from public.comment), 1));

-- Vincula las cuentas que ya hubieran iniciado sesión antes de cargar los datos.
select private.vincular_todos();
