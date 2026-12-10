// Lógica común de anuncios: lectura en formato del muro y notificación.
import { SupabaseClient } from "jsr:@supabase/supabase-js@2";
import { AuthContext, adminClient } from "./auth.ts";
import { fromDbError, HttpError, requireString, requireUuid } from "./http.ts";
import { enviarAviso, resumen } from "./fcm.ts";

// Global del runtime de Supabase Edge Functions.
declare const EdgeRuntime: { waitUntil(p: Promise<unknown>): void } | undefined;

/**
 * Ejecuta una tarea después de responder (p. ej. enviar notificaciones):
 * EdgeRuntime.waitUntil mantiene viva la función hasta que termine, sin
 * retrasar la respuesta al teléfono.
 */
export function enSegundoPlano(tarea: Promise<unknown>) {
  const segura = tarea.catch((e) => console.error("Tarea en segundo plano falló:", e));
  if (typeof EdgeRuntime !== "undefined") EdgeRuntime.waitUntil(segura);
}

/** Un anuncio en el mismo formato que get_posts_fun (vista posts_view, con RLS). */
export async function leerPost(supabase: SupabaseClient, postId: number) {
  const { data, error } = await supabase.from("posts_view").select("*").eq("post_id", postId).maybeSingle();
  if (error) throw new HttpError(500, "DB_ERROR", error.message);
  if (!data) throw new HttpError(404, "POST_NOT_FOUND", "El anuncio no existe o no tienes acceso");
  return data;
}

/** Máximo de estudiantes en un anuncio privado (más que eso: que sea público). */
const MAX_DESTINATARIOS = 200;

/** Cuerpo de service-post-add / service-post-private-add. */
export interface PublicarBody {
  client_uuid?: string;
  course_catalog_id?: string;
  title?: string;
  content?: string;
  priority?: number;
  allow_comments?: boolean;
  is_private?: boolean;
  /** Estudiantes destinatarios de un anuncio privado (uno o varios). */
  receivers?: string[];
  /** Compatibilidad con la app v1.x: un solo destinatario. */
  receiver_private?: string | null;
}

/**
 * Publica un anuncio (público o privado para uno o varios estudiantes).
 * IDEMPOTENTE por client_uuid: el RPC publicar_post inserta el anuncio y sus
 * destinatarios en una sola transacción con ON CONFLICT (client_uuid) DO NOTHING;
 * un reintento devuelve el anuncio existente (duplicate = true) y no se notifica
 * de nuevo. La RLS valida que el docente dicte el curso y que cada destinatario
 * esté matriculado en él.
 */
export async function publicarAnuncio(ctx: AuthContext, body: PublicarBody, forzarPrivado = false) {
  const clientUuid = requireUuid(body.client_uuid, "client_uuid");
  const priority = body.priority ?? 2;
  if (![1, 2, 3].includes(priority)) {
    throw new HttpError(400, "INVALID_DATA", "priority debe ser 1, 2 o 3");
  }

  const crudos = body.receivers ?? (body.receiver_private ? [body.receiver_private] : []);
  if (!Array.isArray(crudos)) throw new HttpError(400, "INVALID_DATA", "receivers debe ser una lista");
  const receivers = [...new Set(crudos.map((r, i) => requireUuid(r, `receivers[${i}]`)))];
  const esPrivado = forzarPrivado || body.is_private === true || receivers.length > 0;
  if (esPrivado && receivers.length === 0) {
    throw new HttpError(400, "INVALID_DATA", "Un anuncio privado necesita al menos un estudiante");
  }
  if (receivers.length > MAX_DESTINATARIOS) {
    throw new HttpError(400, "INVALID_DATA", `Máximo ${MAX_DESTINATARIOS} estudiantes; para más, publícalo para todo el curso`);
  }

  const { data: filas, error } = await ctx.supabase.rpc("publicar_post", {
    p_client_uuid: clientUuid,
    p_course_catalog_id: requireString(body.course_catalog_id, "course_catalog_id"),
    p_title: requireString(body.title, "title", 120),
    p_content: requireString(body.content, "content", 2000),
    p_priority: priority,
    p_allow_comments: body.allow_comments ?? true,
    p_receivers: receivers,
    p_author_name: ctx.fullName,
    p_email: ctx.user.email,
  });
  if (error) {
    if (error.code === "42501" && receivers.length > 0) {
      throw new HttpError(403, "INVALID_RECEIVER", "Algún estudiante elegido no está matriculado en el curso");
    }
    throw fromDbError(error);
  }
  const fila = (filas as { nuevo_post_id: number; es_duplicado: boolean }[] | null)?.[0];
  if (!fila) {
    // client_uuid ocupado por otro autor (prácticamente imposible con UUID v4).
    throw new HttpError(409, "CLIENT_UUID_CONFLICT", "client_uuid ya usado por otro anuncio");
  }

  const post = await leerPost(ctx.supabase, fila.nuevo_post_id);
  if (!fila.es_duplicado) {
    // La notificación no retrasa la respuesta: se envía en segundo plano.
    enSegundoPlano(notificarNuevoPost(adminClient(), post));
  }
  return { success: true, duplicate: fila.es_duplicado, data: post };
}

interface PostNotificable {
  post_id: number;
  author_id: string;
  course_catalog_id: string;
  course_code: string;
  title: string;
  content: string;
  is_private: boolean;
}

/**
 * Notifica un anuncio recién creado a quienes corresponda:
 *  - público: estudiantes matriculados en el curso + docente autor;
 *  - privado: sus estudiantes destinatarios (post_receiver) + docente autor.
 * Usa service_role porque un docente no puede leer los tokens de otros.
 */
export async function notificarNuevoPost(admin: SupabaseClient, post: PostNotificable) {
  let destinatarios: string[];
  if (post.is_private) {
    const { data, error } = await admin
      .from("post_receiver")
      .select("student_id")
      .eq("post_id", post.post_id);
    if (error) throw error;
    destinatarios = [...(data ?? []).map((r: { student_id: string }) => r.student_id), post.author_id];
  } else {
    const { data, error } = await admin
      .from("student_enrollment")
      .select("student_id")
      .eq("course_catalog_id", post.course_catalog_id);
    if (error) throw error;
    destinatarios = [...(data ?? []).map((r: { student_id: string }) => r.student_id), post.author_id];
  }

  const { data: filas, error } = await admin
    .from("device_token")
    .select("token")
    .in("user_id", [...new Set(destinatarios)]);
  if (error) throw error;

  const resultado = await enviarAviso(admin, (filas ?? []).map((f: { token: string }) => f.token), {
    title: `${post.course_code} · ${post.title}`,
    body: resumen(post.content, 100),
    data: { type: "new_post", post_id: String(post.post_id) },
    tag: `post_${post.post_id}`,
  });
  console.log(`Aviso del post ${post.post_id}: ${resultado.enviados} enviados, ${resultado.invalidos} tokens inválidos`);
}
