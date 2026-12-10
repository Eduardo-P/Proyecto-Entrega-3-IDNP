-- =====================================================================
-- AlertaUNI · Realtime
--
-- Publica las inserciones/cambios de post y comment para Postgres Changes.
-- Realtime evalúa la política SELECT de cada tabla con el JWT del
-- suscriptor antes de entregar un evento: un estudiante NO recibe anuncios
-- privados ajenos ni comentarios de anuncios que no puede ver.
-- =====================================================================

alter publication supabase_realtime add table public.post;
alter publication supabase_realtime add table public.comment;
