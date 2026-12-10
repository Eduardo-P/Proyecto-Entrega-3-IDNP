// Publica un comentario. Valida que el anuncio sea visible y que tenga los
// comentarios habilitados (decisión: si están deshabilitados nadie comenta,
// tampoco el docente autor). La RLS lo vuelve a exigir en la base.
// Cuerpo: { post_id, content, is_private? } → { success, data: <CommentResponse> }
// Devuelve el comentario creado (con id) para que la app lo reconcilie con
// el evento realtime sin duplicarlo.
import { requireUser } from "../_shared/auth.ts";
import { fromDbError, handle, HttpError, json, readBody, requirePostId, requireString } from "../_shared/http.ts";

Deno.serve(handle(async (req) => {
  const ctx = await requireUser(req);
  const body = await readBody<{ post_id?: unknown; content?: unknown; is_private?: unknown }>(req);
  const postId = requirePostId(body.post_id);
  const content = requireString(body.content, "content", 1000);

  const { data: post, error: errPost } = await ctx.supabase
    .from("post").select("post_id, allow_comments").eq("post_id", postId).maybeSingle();
  if (errPost) throw fromDbError(errPost);
  if (!post) throw new HttpError(404, "POST_NOT_FOUND", "El anuncio no existe o no tienes acceso");
  if (!post.allow_comments) {
    throw new HttpError(403, "COMMENTS_DISABLED", "Los comentarios de este anuncio están deshabilitados");
  }

  const { data: creado, error } = await ctx.supabase
    .from("comment")
    .insert({
      post_id: postId,
      author_id: ctx.user.id,
      author_type: ctx.userType,
      author_name: ctx.fullName,
      email: ctx.user.email,
      content,
      is_private: body.is_private === true,
    })
    .select("comment_id")
    .single();
  if (error) throw fromDbError(error);

  const { data: comentario, error: errLectura } = await ctx.supabase
    .from("comments_view").select("*").eq("id", creado.comment_id).single();
  if (errLectura) throw fromDbError(errLectura);

  return json({ success: true, data: comentario });
}));
