// Matricula al estudiante actual en un curso cuyo código de clase está
// habilitado. Esta función la llamaba la app base pero no existía.
// Cuerpo: { course_catalog_id } → { data: { created_at } }
import { adminClient, STUDENT, requireUser } from "../_shared/auth.ts";
import { fromDbError, handle, HttpError, json, readBody, requireString } from "../_shared/http.ts";

Deno.serve(handle(async (req) => {
  const ctx = await requireUser(req, STUDENT);
  const body = await readBody<{ course_catalog_id?: unknown }>(req);
  const courseCatalogId = requireString(body.course_catalog_id, "course_catalog_id");
  const admin = adminClient();

  const { data: curso, error: errCurso } = await admin
    .from("course_catalog").select("course_catalog_id, class_code_enable")
    .eq("course_catalog_id", courseCatalogId).maybeSingle();
  if (errCurso) throw fromDbError(errCurso);
  if (!curso || !curso.class_code_enable) {
    throw new HttpError(404, "COURSE_NOT_FOUND", "El curso no existe o no admite matrícula");
  }

  const { error } = await admin
    .from("student_enrollment")
    .upsert({ student_id: ctx.user.id, course_catalog_id: courseCatalogId },
            { onConflict: "student_id,course_catalog_id", ignoreDuplicates: true });
  if (error) throw fromDbError(error);

  const { data: fila, error: errFila } = await admin
    .from("student_enrollment").select("created_at")
    .eq("student_id", ctx.user.id).eq("course_catalog_id", courseCatalogId).single();
  if (errFila) throw fromDbError(errFila);
  return json({ data: { created: fila.created_at, created_at: fila.created_at } });
}));
