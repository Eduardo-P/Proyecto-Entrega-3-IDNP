// Compatibilidad: anuncio privado. Misma lógica que service-post-add
// (idempotente, con notificación); fuerza is_private = true.
// Se conserva porque la app base lo invoca (ApiConstants.ADD_POST_PRIVATE).
// Acepta receivers (varios estudiantes) o receiver_private (uno).
import { PROFESSOR, requireUser } from "../_shared/auth.ts";
import { handle, json, readBody } from "../_shared/http.ts";
import { PublicarBody, publicarAnuncio } from "../_shared/posts.ts";

Deno.serve(handle(async (req) => {
  const ctx = await requireUser(req, PROFESSOR);
  const body = await readBody<PublicarBody>(req);
  return json(await publicarAnuncio(ctx, body, true));
}));
