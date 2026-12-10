// Compatibilidad: anuncio privado. Misma lógica que service-post-add
// (idempotente, con notificación); fuerza is_private = true.
// Se conserva porque la app base lo invoca (ApiConstants.ADD_POST_PRIVATE).
import { adminClient, PROFESSOR, requireUser } from "../_shared/auth.ts";
import { fromDbError, handle, HttpError, json, readBody, requireString, requireUuid } from "../_shared/http.ts";
import { enSegundoPlano, notificarNuevoPost } from "../_shared/posts.ts";

Deno.serve(handle(async (req) => {
  const ctx = await requireUser(req, PROFESSOR);
  const body = await readBody<Record<string, unknown>>(req);

  const clientUuid = requireUuid(body.client_uuid, "client_uuid");
  const priority = (body.priority as number | undefined) ?? 2;
  if (![1, 2, 3].includes(priority)) {
    throw new HttpError(400, "INVALID_DATA", "priority debe ser 1, 2 o 3");
  }

  const { data: insertado, error } = await ctx.supabase
    .from("post")
    .upsert({
      client_uuid: clientUuid,
      author_id: ctx.user.id,
      author_type: PROFESSOR,
      author_name: ctx.fullName,
      email: ctx.user.email,
      course_catalog_id: requireString(body.course_catalog_id, "course_catalog_id"),
      title: requireString(body.title, "title", 120),
      content: requireString(body.content, "content", 2000),
      priority,
      allow_comments: (body.allow_comments as boolean | undefined) ?? true,
      is_private: true,
      receiver_private: requireUuid(body.receiver_private, "receiver_private"),
    }, { onConflict: "client_uuid", ignoreDuplicates: true })
    .select("post_id");
  if (error) throw fromDbError(error);

  const duplicate = !insertado || insertado.length === 0;
  const { data: post, error: errLectura } = await ctx.supabase
    .from("posts_view").select("*").eq("client_uuid", clientUuid).maybeSingle();
  if (errLectura) throw fromDbError(errLectura);
  if (!post) throw new HttpError(409, "CLIENT_UUID_CONFLICT", "client_uuid ya usado por otro anuncio");

  if (!duplicate) {
    enSegundoPlano(notificarNuevoPost(adminClient(), post));
  }
  return json({ success: true, duplicate, data: post });
}));
