// Gestión del código de clase por el docente dueño del curso (Parte 1):
//  - enable / disable: abre o cierra la matrícula (class_code_enable). Con la matrícula
//    cerrada, service-find-course-catalog y service-course-enroll rechazan el código.
//  - regenerate: código nuevo; el anterior deja de funcionar al instante.
// Cuerpo: { course_catalog_id, action } → { data: { course_catalog_id, class_code, class_code_enable } }
import { adminClient, PROFESSOR, requireUser } from "../_shared/auth.ts";
import { asignarCodigoNuevo, cursoDelDocente } from "../_shared/cursos.ts";
import { fromDbError, handle, HttpError, json, readBody, requireString } from "../_shared/http.ts";

Deno.serve(handle(async (req) => {
  const ctx = await requireUser(req, PROFESSOR);
  const body = await readBody<{ course_catalog_id?: unknown; action?: unknown }>(req);
  const id = requireString(body.course_catalog_id, "course_catalog_id", 60);
  const accion = requireString(body.action, "action", 12);
  const admin = adminClient();
  const curso = await cursoDelDocente(admin, id, ctx.user.id);

  if (accion === "enable" || accion === "disable") {
    const habilitar = accion === "enable";
    // Un curso sin código (no debería pasar) recibe uno al abrir la matrícula.
    if (habilitar && !curso.class_code) {
      await asignarCodigoNuevo(admin, id, curso.course?.code ?? curso.course_id, { class_code_enable: true });
    } else {
      const { error } = await admin.from("course_catalog")
        .update({ class_code_enable: habilitar }).eq("course_catalog_id", id);
      if (error) throw fromDbError(error);
    }
  } else if (accion === "regenerate") {
    await asignarCodigoNuevo(admin, id, curso.course?.code ?? curso.course_id);
  } else {
    throw new HttpError(400, "INVALID_DATA", "action debe ser enable, disable o regenerate");
  }

  const { data, error } = await admin.from("course_catalog")
    .select("course_catalog_id, class_code, class_code_enable").eq("course_catalog_id", id).single();
  if (error) throw fromDbError(error);
  return json({ data });
}));
