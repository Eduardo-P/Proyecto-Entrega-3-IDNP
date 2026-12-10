// Lógica común de anuncios: lectura en formato del muro y notificación.
import { SupabaseClient } from "jsr:@supabase/supabase-js@2";
import { HttpError } from "./http.ts";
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

interface PostNotificable {
  post_id: number;
  author_id: string;
  course_catalog_id: string;
  course_code: string;
  title: string;
  content: string;
  is_private: boolean;
  receiver_private: string | null;
}

/**
 * Notifica un anuncio recién creado a quienes corresponda:
 *  - público: estudiantes matriculados en el curso + docente autor;
 *  - privado: solo el estudiante destinatario + docente autor.
 * Usa service_role porque un docente no puede leer los tokens de otros.
 */
export async function notificarNuevoPost(admin: SupabaseClient, post: PostNotificable) {
  let destinatarios: string[];
  if (post.is_private && post.receiver_private) {
    destinatarios = [post.receiver_private, post.author_id];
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
