// Publica un anuncio público o privado (para uno o varios estudiantes).
// IDEMPOTENTE por client_uuid.
//
// Cuerpo: { client_uuid, course_catalog_id, title, content, priority?,
//           allow_comments?, is_private?, receivers?: uuid[],
//           receiver_private?: uuid  (compatibilidad v1.x: un solo destinatario) }
// Respuesta: { success, duplicate, data: <fila del muro (posts_view)> }
//
// El teléfono genera client_uuid al pulsar Enviar y lo reusa en cada
// reintento del Worker. El RPC publicar_post hace INSERT ... ON CONFLICT
// (client_uuid) DO NOTHING junto con los destinatarios en una transacción:
// si el anuncio ya llegó en un intento anterior, no se crea otro, se devuelve
// el existente (duplicate = true) y NO se vuelve a notificar.
import { PROFESSOR, requireUser } from "../_shared/auth.ts";
import { handle, json, readBody } from "../_shared/http.ts";
import { PublicarBody, publicarAnuncio } from "../_shared/posts.ts";

Deno.serve(handle(async (req) => {
  const ctx = await requireUser(req, PROFESSOR);
  const body = await readBody<PublicarBody>(req);
  return json(await publicarAnuncio(ctx, body));
}));
