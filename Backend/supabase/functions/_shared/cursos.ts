// Utilidades de cursos dictados: código de clase y datos que ve el docente.
import { SupabaseClient } from "jsr:@supabase/supabase-js@2";
import { fromDbError, HttpError } from "./http.ts";

// Sin caracteres que se confunden al dictarlos o copiarlos de la pizarra (0/O, 1/I/L).
const ALFABETO = "ABCDEFGHJKMNPQRSTUVWXYZ23456789";

/**
 * Código de clase: acrónimo del curso + 4 caracteres aleatorios (p. ej. IDNP7KQ2).
 * El acrónimo ayuda al estudiante a reconocerlo; la parte aleatoria impide adivinarlo
 * (un código predecible como IDNP26A permitiría unirse sin que el docente lo comparta).
 */
export function generarCodigoClase(acronimo: string): string {
  const prefijo = acronimo.toUpperCase().replace(/[^A-Z0-9]/g, "").slice(0, 6) || "CURSO";
  const bytes = crypto.getRandomValues(new Uint8Array(4));
  return prefijo + Array.from(bytes, (b) => ALFABETO[b % ALFABETO.length]).join("");
}

/** Columnas de student_enrollment_view que la app decodifica como StudentEnrollment. */
export const COLUMNAS_CURSO =
  "course_catalog_id, course_id, course_code, course_name, semester, course_type, group_type, firstname, surname, email, class_code, class_code_enable";

/** Curso dictado por el docente o 404 (no revela si existe un curso ajeno). */
export async function cursoDelDocente(admin: SupabaseClient, courseCatalogId: string, professorId: string) {
  const { data, error } = await admin
    .from("course_catalog")
    .select("course_catalog_id, course_id, professor_id, class_code, class_code_enable, course(code)")
    .eq("course_catalog_id", courseCatalogId)
    .maybeSingle();
  if (error) throw fromDbError(error);
  if (!data || data.professor_id !== professorId) {
    throw new HttpError(404, "COURSE_NOT_FOUND", "No dictas ese curso");
  }
  return data as {
    course_catalog_id: string; course_id: string; professor_id: string;
    class_code: string | null; class_code_enable: boolean; course: { code: string | null } | null;
  };
}

/**
 * Asigna un código nuevo y único. La columna class_code es UNIQUE: si el azar repite
 * uno existente, Postgres rechaza el UPDATE (23505) y se prueba con otro.
 */
export async function asignarCodigoNuevo(
  admin: SupabaseClient, courseCatalogId: string, acronimo: string, extra: Record<string, unknown> = {},
): Promise<string> {
  for (let intento = 0; intento < 5; intento++) {
    const codigo = generarCodigoClase(acronimo);
    const { error } = await admin.from("course_catalog")
      .update({ class_code: codigo, ...extra })
      .eq("course_catalog_id", courseCatalogId);
    if (!error) return codigo;
    if (error.code !== "23505") throw fromDbError(error);
  }
  throw new HttpError(500, "CODE_GENERATION_FAILED", "No se pudo generar un código único, inténtalo de nuevo");
}
