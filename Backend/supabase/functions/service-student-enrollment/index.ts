// Cursos del usuario con datos del docente: matriculados (estudiante) o
// dictados (docente). Pantalla "Cursos" y lista de cursos de "Contactos".
// Esta función la llamaba la app base pero no existía en el repositorio.
// → { data: [StudentEnrollment] }
import { myCourseCatalogIds, requireUser } from "../_shared/auth.ts";
import { fromDbError, handle, json } from "../_shared/http.ts";

Deno.serve(handle(async (req) => {
  const ctx = await requireUser(req);
  const ids = await myCourseCatalogIds(ctx);
  if (ids.length === 0) return json({ data: [] });

  const { data, error } = await ctx.supabase
    .from("student_enrollment_view")
    .select("course_catalog_id, course_id, course_code, course_name, semester, course_type, group_type, firstname, surname, email")
    .in("course_catalog_id", ids)
    .order("course_code")
    .order("group_type");
  if (error) throw fromDbError(error);
  return json({ data: data ?? [] });
}));
