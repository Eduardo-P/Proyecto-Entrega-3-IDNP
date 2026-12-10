// Autenticación común: valida el JWT de Supabase Auth y carga el perfil.
// Reemplaza a los antiguos auth.ts / auth2.ts (que hacían `return` en vez de
// `throw` sin token y referenciaban una variable inexistente).
import { createClient, SupabaseClient, User } from "jsr:@supabase/supabase-js@2";
import { HttpError } from "./http.ts";

export const PROFESSOR = 1;
export const STUDENT = 2;

export interface AuthContext {
  user: User;
  userType: number;            // 1 docente, 2 estudiante
  fullName: string;            // nombre del perfil (precargado / Google)
  supabase: SupabaseClient;    // cliente con el JWT del usuario → aplica RLS
}

/** Cliente con el JWT del usuario: toda consulta pasa por la RLS. */
export function userClient(req: Request): SupabaseClient {
  const authHeader = req.headers.get("Authorization");
  if (!authHeader) {
    throw new HttpError(401, "NO_TOKEN", "Falta el token de sesión");
  }
  return createClient(
    Deno.env.get("SUPABASE_URL") ?? "",
    Deno.env.get("SUPABASE_ANON_KEY") ?? "",
    { global: { headers: { Authorization: authHeader } } },
  );
}

/**
 * Cliente service_role. Solo para lo que el usuario NO puede hacer con su
 * propio JWT y ya se validó aquí: buscar un curso por código de clase,
 * matricularse, y obtener los tokens FCM de los destinatarios.
 * La clave vive en los secretos de Supabase; nunca sale del servidor.
 */
export function adminClient(): SupabaseClient {
  return createClient(
    Deno.env.get("SUPABASE_URL") ?? "",
    Deno.env.get("SUPABASE_SERVICE_ROLE_KEY") ?? "",
    { auth: { persistSession: false } },
  );
}

/** Exige sesión válida y perfil completo; opcionalmente un tipo de usuario. */
export async function requireUser(req: Request, requiredType?: number): Promise<AuthContext> {
  const supabase = userClient(req);

  const { data: { user }, error: authError } = await supabase.auth.getUser();
  if (authError || !user) {
    throw new HttpError(401, "INVALID_TOKEN", "Sesión inválida o expirada");
  }

  const { data: perfil, error: perfilError } = await supabase
    .from("user_profile")
    .select("user_type, is_full_profile, firstname, surname")
    .eq("user_profile_id", user.id)
    .maybeSingle();

  if (perfilError) {
    throw new HttpError(500, "DB_ERROR", perfilError.message);
  }
  if (!perfil) {
    // El correo no está precargado como docente ni estudiante (decisión: bloquear).
    throw new HttpError(404, "PROFILE_NOT_FOUND", "Tu cuenta no está registrada en AlertaUNI");
  }
  if (perfil.is_full_profile !== true) {
    throw new HttpError(404, "PROFILE_INCOMPLETE", "Perfil incompleto");
  }
  if (requiredType && perfil.user_type !== requiredType) {
    throw new HttpError(403, "FORBIDDEN",
      requiredType === PROFESSOR ? "Solo un docente puede hacer esto" : "Solo un estudiante puede hacer esto");
  }

  const fullName = [perfil.firstname, perfil.surname].filter(Boolean).join(" ").trim()
    || (user.user_metadata?.name as string | undefined) || user.email || "";

  return { user, userType: perfil.user_type, fullName, supabase };
}

/** Ids de los cursos del usuario (dictados o matriculados). */
export async function myCourseCatalogIds(ctx: AuthContext): Promise<string[]> {
  const q = ctx.userType === PROFESSOR
    ? ctx.supabase.from("course_catalog").select("course_catalog_id").eq("professor_id", ctx.user.id)
    : ctx.supabase.from("student_enrollment").select("course_catalog_id").eq("student_id", ctx.user.id);
  const { data, error } = await q;
  if (error) throw new HttpError(500, "DB_ERROR", error.message);
  return (data ?? []).map((r: { course_catalog_id: string }) => r.course_catalog_id);
}
