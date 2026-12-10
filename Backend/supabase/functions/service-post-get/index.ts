// Un anuncio por id, con el formato del muro. Lo usa la app al abrir una
// notificación (si el anuncio aún no está en Room) y para completar un
// evento realtime. La RLS impide leer anuncios privados ajenos.
// Cuerpo: { post_id }
import { requireUser } from "../_shared/auth.ts";
import { handle, json, readBody, requirePostId } from "../_shared/http.ts";
import { leerPost } from "../_shared/posts.ts";

Deno.serve(handle(async (req) => {
  const ctx = await requireUser(req);
  const body = await readBody<{ post_id?: unknown }>(req);
  const post = await leerPost(ctx.supabase, requirePostId(body.post_id));
  return json({ data: post });
}));
