// Archiva o restaura un anuncio (solo su autor).
// Cuerpo: { post_id, archived: boolean } → { data: <fila del muro> }
import { PROFESSOR, requireUser } from "../_shared/auth.ts";
import { fromDbError, handle, HttpError, json, readBody, requirePostId } from "../_shared/http.ts";
import { leerPost } from "../_shared/posts.ts";

Deno.serve(handle(async (req) => {
  const ctx = await requireUser(req, PROFESSOR);
  const body = await readBody<{ post_id?: unknown; archived?: unknown }>(req);
  const postId = requirePostId(body.post_id);
  if (typeof body.archived !== "boolean") {
    throw new HttpError(400, "INVALID_DATA", "archived debe ser true o false");
  }

  // La RLS solo permite actualizar al autor y solo estas columnas.
  const { data, error } = await ctx.supabase
    .from("post")
    .update({ archived_at: body.archived ? new Date().toISOString() : null })
    .eq("post_id", postId)
    .select("post_id");
  if (error) throw fromDbError(error);
  if (!data || data.length === 0) {
    throw new HttpError(404, "POST_NOT_FOUND", "El anuncio no existe o no eres su autor");
  }
  return json({ data: await leerPost(ctx.supabase, postId) });
}));
