// Busca un curso por código de clase (el estudiante aún NO está matriculado,
// así que la RLS no le deja verlo: se consulta con service_role y solo se
// devuelve el curso si el código está habilitado).
// Cuerpo: { class_code } → { data: StudentEnrollment }
import { adminClient, STUDENT, requireUser } from "../_shared/auth.ts";
import { fromDbError, handle, HttpError, json, readBody, requireString } from "../_shared/http.ts";

Deno.serve(handle(async (req) => {
  await requireUser(req, STUDENT);
  const body = await readBody<{ class_code?: unknown }>(req);

  const { data, error } = await adminClient()
    .from("student_enrollment_view")
    .select("course_catalog_id, course_id, course_code, course_name, semester, course_type, group_type, firstname, surname, email")
    .eq("class_code", requireString(body.class_code, "class_code", 40))
    .eq("class_code_enable", true)
    .maybeSingle();
  if (error) throw fromDbError(error);
  if (!data) throw new HttpError(404, "COURSE_NOT_FOUND", "No hay un curso habilitado con ese código");
  return json({ data });
}));
