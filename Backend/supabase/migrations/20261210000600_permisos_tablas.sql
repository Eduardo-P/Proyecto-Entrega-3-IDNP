-- =====================================================================
-- AlertaUNI · Permisos de tabla para los roles de la API
--
-- Los proyectos Supabase nuevos ya no dan SELECT/INSERT/UPDATE/DELETE
-- por defecto a anon/authenticated/service_role sobre las tablas que crea
-- una migración (privilegios por defecto = solo TRUNCATE/REFERENCES/
-- TRIGGER/MAINTAIN). Sin GRANT explícito, Postgres rechaza la consulta
-- ("permission denied for table ...") ANTES de evaluar la RLS.
--
-- Modelo: el GRANT dice qué operaciones existen para el rol; la RLS
-- (20261210000300_rls.sql) dice sobre qué filas. Se concede lo mínimo.
-- anon no recibe nada: toda la app exige sesión.
-- =====================================================================

-- authenticated: lectura (filtrada por RLS)
grant select on
    public.course, public.course_catalog, public.student_enrollment,
    public.professor, public.student, public.user_profile,
    public.post, public.comment, public.device_token
to authenticated;

-- authenticated: escrituras que la app hace con el JWT del usuario
grant insert on public.post, public.comment to authenticated;
grant update (archived_at, allow_comments) on public.post to authenticated;
grant delete on public.device_token to authenticated;   -- cerrar sesión
-- (device_token se inserta/actualiza solo vía register_device_token, SECURITY DEFINER)

-- Vistas (security_invoker: además se exigen los permisos de las tablas)
grant select on
    public.course_catalog_view, public.student_enrollment_view,
    public.student_course_view, public.comments_view, public.posts_view
to authenticated;

-- service_role: solo lo usan las Edge Functions (buscar curso por código,
-- matricular, leer tokens FCM de los destinatarios). Ignora la RLS, pero
-- igual necesita GRANT de tabla.
grant select, insert, update, delete on all tables in schema public to service_role;
