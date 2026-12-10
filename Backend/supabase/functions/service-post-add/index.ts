// Publica un anuncio público o privado. IDEMPOTENTE por client_uuid.
//
// Cuerpo: { client_uuid, course_catalog_id, title, content, priority?,
//           allow_comments?, is_private?, receiver_private? }
// Respuesta: { success, duplicate, data: <fila del muro (posts_view)> }
//
// El teléfono genera client_uuid al pulsar Enviar y lo reusa en cada
// reintento del Worker. INSERT ... ON CONFLICT (client_uuid) DO NOTHING:
// si el anuncio ya llegó en un intento anterior, no se crea otro, se
// devuelve el existente (duplicate = true) y NO se vuelve a notificar.
// Corrige el bug de la base (courseCatalogIDs no definido).
import { adminClient, PROFESSOR, requireUser } from "../_shared/auth.ts";
import { fromDbError, handle, HttpError, json, readBody, requireString, requireUuid } from "../_shared/http.ts";
import { enSegundoPlano, notificarNuevoPost } from "../_shared/posts.ts";

interface Body {
  client_uuid?: string;
  course_catalog_id?: string;
  title?: string;
  content?: string;
  priority?: number;
  allow_comments?: boolean;
  is_private?: boolean;
  receiver_private?: string | null;
}

Deno.serve(handle(async (req) => {
  const ctx = await requireUser(req, PROFESSOR);
  const body = await readBody<Body>(req);

  const clientUuid = requireUuid(body.client_uuid, "client_uuid");
  const isPrivate = body.is_private === true || !!body.receiver_private;
  const priority = body.priority ?? 2;
  if (![1, 2, 3].includes(priority)) {
    throw new HttpError(400, "INVALID_DATA", "priority debe ser 1, 2 o 3");
  }

  const fila = {
    client_uuid: clientUuid,
    author_id: ctx.user.id,
    author_type: PROFESSOR,
    author_name: ctx.fullName,
    email: ctx.user.email,
    course_catalog_id: requireString(body.course_catalog_id, "course_catalog_id"),
    title: requireString(body.title, "title", 120),
    content: requireString(body.content, "content", 2000),
    priority,
    allow_comments: body.allow_comments ?? true,
    is_private: isPrivate,
    receiver_private: isPrivate ? requireUuid(body.receiver_private, "receiver_private") : null,
  };

  // Cliente del usuario: la RLS exige que dicte el curso y, si es privado,
  // que el destinatario esté matriculado en él.
  const { data: insertado, error } = await ctx.supabase
    .from("post")
    .upsert(fila, { onConflict: "client_uuid", ignoreDuplicates: true })
    .select("post_id");
  if (error) throw fromDbError(error);

  const duplicate = !insertado || insertado.length === 0;

  const { data: post, error: errLectura } = await ctx.supabase
    .from("posts_view")
    .select("*")
    .eq("client_uuid", clientUuid)
    .maybeSingle();
  if (errLectura) throw fromDbError(errLectura);
  if (!post) {
    // client_uuid ocupado por otro autor (prácticamente imposible con UUID v4).
    throw new HttpError(409, "CLIENT_UUID_CONFLICT", "client_uuid ya usado por otro anuncio");
  }

  if (!duplicate) {
    // La notificación no retrasa la respuesta: se envía en segundo plano.
    enSegundoPlano(notificarNuevoPost(adminClient(), post));
  }

  return json({ success: true, duplicate, data: post });
}));
