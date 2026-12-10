// Anuncios del usuario, más recientes primero (get_posts_fun).
// Cuerpo opcional: { since?: ISO-8601 } → solo los creados después (descarga
// incremental; evita volver a bajar todo el muro).
// El estudiante no recibe anuncios archivados por el docente.
import { myCourseCatalogIds, PROFESSOR, requireUser } from "../_shared/auth.ts";
import { fromDbError, handle, HttpError, json, readBody } from "../_shared/http.ts";

Deno.serve(handle(async (req) => {
  const ctx = await requireUser(req);
  const body = await readBody<{ since?: string }>(req);

  const courseIds = await myCourseCatalogIds(ctx);
  if (courseIds.length === 0) {
    return json({ data: [] });
  }

  let query = ctx.supabase.rpc("get_posts_fun", {
    course_ids: courseIds,
    receiver_sender: ctx.user.id,
  });
  if (body.since) {
    if (Number.isNaN(Date.parse(body.since))) {
      throw new HttpError(400, "INVALID_DATA", "since debe ser una fecha ISO-8601");
    }
    query = query.gt("created_at", body.since);
  }
  if (ctx.userType !== PROFESSOR) {
    query = query.is("archived_at", null);
  }

  const { data, error } = await query;
  if (error) throw fromDbError(error);
  return json({ data: data ?? [] });
}));
