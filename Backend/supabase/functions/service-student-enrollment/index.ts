// Cursos del usuario con datos del docente: matriculados (estudiante) o
// dictados (docente). Pantalla "Cursos" y lista de cursos de "Contactos".
// Esta función la llamaba la app base pero no existía en el repositorio.
// El docente recibe además el código de clase, si la matrícula está abierta y
// cuántos estudiantes tiene cada grupo; al estudiante no se le envía el código.
// → { data: [StudentEnrollment] }
import { myCourseCatalogIds, PROFESSOR, requireUser } from "../_shared/auth.ts";
import { COLUMNAS_CURSO } from "../_shared/cursos.ts";
import { fromDbError, handle, json } from "../_shared/http.ts";

Deno.serve(handle(async (req) => {
  const ctx = await requireUser(req);
  const ids = await myCourseCatalogIds(ctx);
  if (ids.length === 0) return json({ data: [] });

  const { data, error } = await ctx.supabase
    .from("student_enrollment_view")
    .select(COLUMNAS_CURSO)
    .in("course_catalog_id", ids)
    .order("course_code")
    .order("group_type");
  if (error) throw fromDbError(error);
  const cursos = data ?? [];

  if (ctx.userType !== PROFESSOR) {
    return json({ data: cursos.map(({ class_code: _c, class_code_enable: _e, ...resto }) => resto) });
  }
  // La RLS de student_enrollment deja al docente ver las matrículas de sus cursos.
  const { data: matriculas, error: errM } = await ctx.supabase
    .from("student_enrollment").select("course_catalog_id").in("course_catalog_id", ids);
  if (errM) throw fromDbError(errM);
  const conteo = new Map<string, number>();
  for (const m of matriculas ?? []) conteo.set(m.course_catalog_id, (conteo.get(m.course_catalog_id) ?? 0) + 1);
  return json({ data: cursos.map((c) => ({ ...c, students: conteo.get(c.course_catalog_id) ?? 0 })) });
}));
