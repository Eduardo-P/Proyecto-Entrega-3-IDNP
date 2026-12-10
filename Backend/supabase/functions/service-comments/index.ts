// Comentarios de UN anuncio en orden cronológico (el más reciente al final).
// Se llama solo al entrar a la pantalla de comentarios (enunciado §3.5).
// Cuerpo: { post_id } → { data: [CommentResponse] }
// Corrige la base: destructuraba `dbError` (inexistente) y no ordenaba.
import { requireUser } from "../_shared/auth.ts";
import { fromDbError, handle, json, readBody, requirePostId } from "../_shared/http.ts";

Deno.serve(handle(async (req) => {
  const ctx = await requireUser(req);
  const body = await readBody<{ post_id?: unknown }>(req);

  const { data, error } = await ctx.supabase
    .from("comments_view")
    .select("*")
    .eq("post_id", requirePostId(body.post_id))
    .order("created_at", { ascending: true })
    .order("id", { ascending: true });
  if (error) throw fromDbError(error);
  return json({ data: data ?? [] });
}));
