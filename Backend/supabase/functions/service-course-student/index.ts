// Estudiantes de un curso (selector de destinatario y Contactos del docente).
// Cuerpo: { course_catalog_id } → { data: [StudentEntity] } ordenado por apellido.
// La RLS solo deja ver estudiantes de los cursos que dicta el docente.
import { requireUser } from "../_shared/auth.ts";
import { fromDbError, handle, json, readBody, requireString } from "../_shared/http.ts";

Deno.serve(handle(async (req) => {
  const ctx = await requireUser(req);
  const body = await readBody<{ course_catalog_id?: unknown }>(req);

  const { data, error } = await ctx.supabase
    .from("student_course_view")
    .select("*")
    .eq("course_catalog_id", requireString(body.course_catalog_id, "course_catalog_id"))
    .order("surname", { ascending: true })
    .order("firstname", { ascending: true });
  if (error) throw fromDbError(error);
  return json({ data: data ?? [] });
}));
