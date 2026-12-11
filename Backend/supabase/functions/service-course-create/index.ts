// El docente crea un curso dictado (grupo) de un curso existente o de uno nuevo.
// El servidor genera el identificador y un código de clase único (Parte 1: «el docente
// crea y configura el curso, activa el código y lo comparte»).
// Cuerpo: { course_id? | new_course?: {code, name}, semester, group_type, course_type, enrollment_open? }
// → { data: StudentEnrollment con class_code y class_code_enable }
import { adminClient, PROFESSOR, requireUser } from "../_shared/auth.ts";
import { asignarCodigoNuevo, COLUMNAS_CURSO } from "../_shared/cursos.ts";
import { fromDbError, handle, HttpError, json, readBody, requireString } from "../_shared/http.ts";

// Una letra de A a Z (mismo CHECK que course_catalog.group_type): ya no se limita a A–D.
const GRUPO_RE = /^[A-Z]$/;
const TIPOS = ["TEORIA", "PRACTICA", "LABORATORIO"];

interface Cuerpo {
  course_id?: unknown;
  new_course?: { code?: unknown; name?: unknown };
  semester?: unknown;
  group_type?: unknown;
  course_type?: unknown;
  enrollment_open?: unknown;
}

Deno.serve(handle(async (req) => {
  const ctx = await requireUser(req, PROFESSOR);
  const body = await readBody<Cuerpo>(req);
  const admin = adminClient();

  const semestre = requireString(body.semester, "semester", 5).toUpperCase();
  if (!/^\d{4}[AB]$/.test(semestre)) {
    throw new HttpError(400, "INVALID_DATA", "El semestre debe tener la forma 2026A o 2026B");
  }
  const grupo = requireString(body.group_type, "group_type", 1).toUpperCase();
  if (!GRUPO_RE.test(grupo)) throw new HttpError(400, "INVALID_DATA", "El grupo debe ser una letra de la A a la Z");
  const tipo = requireString(body.course_type, "course_type", 12).toUpperCase();
  if (!TIPOS.includes(tipo)) throw new HttpError(400, "INVALID_DATA", "Tipo inválido");
  const abierto = body.enrollment_open !== false;

  // 1. Curso: uno existente o uno nuevo (nombre + acrónimo).
  let courseId: string;
  let acronimo: string;
  let cursoCreado = false;
  if (typeof body.course_id === "string" && body.course_id.trim()) {
    const { data, error } = await admin.from("course").select("course_id, code")
      .eq("course_id", body.course_id.trim()).maybeSingle();
    if (error) throw fromDbError(error);
    if (!data) throw new HttpError(404, "COURSE_NOT_FOUND", "Ese curso no existe");
    courseId = data.course_id;
    acronimo = data.code ?? data.course_id;
  } else {
    const codigo = requireString(body.new_course?.code, "acrónimo", 10).toUpperCase();
    if (!/^[A-Z][A-Z0-9]{1,9}$/.test(codigo)) {
      throw new HttpError(400, "INVALID_DATA", "El acrónimo debe tener de 2 a 10 letras o números, sin espacios");
    }
    const nombre = requireString(body.new_course?.name, "nombre del curso", 120);
    if (nombre.length < 3) throw new HttpError(400, "INVALID_DATA", "El nombre del curso es muy corto");

    const { data: existente, error: errExiste } = await admin.from("course").select("course_id, name")
      .or(`course_id.ilike.${codigo},code.ilike.${codigo}`).limit(1).maybeSingle();
    if (errExiste) throw fromDbError(errExiste);
    if (existente) {
      throw new HttpError(409, "COURSE_EXISTS",
        `Ya existe el curso ${codigo} (${existente.name}). Elígelo de la lista.`);
    }
    const { error } = await admin.from("course").insert({ course_id: codigo, code: codigo, name: nombre });
    if (error?.code === "23505") {
      throw new HttpError(409, "COURSE_EXISTS", `Ya existe el curso ${codigo}. Elígelo de la lista.`);
    }
    if (error) throw fromDbError(error);
    courseId = codigo;
    acronimo = codigo;
    cursoCreado = true;
  }

  // 2. Curso dictado: un grupo por curso y semestre (id legible, como los precargados).
  const courseCatalogId = `${acronimo}-${semestre}-${grupo}`;
  try {
    const { error } = await admin.from("course_catalog").insert({
      course_catalog_id: courseCatalogId,
      professor_id: ctx.user.id,
      course_id: courseId,
      semester: semestre,
      group_type: grupo,
      course_type: tipo,
      class_code: null,
      class_code_enable: abierto,
      status: 1,
    });
    if (error?.code === "23505") {
      throw new HttpError(409, "GROUP_EXISTS", `El grupo ${grupo} de ${acronimo} en ${semestre} ya existe`);
    }
    if (error) throw fromDbError(error);
    await asignarCodigoNuevo(admin, courseCatalogId, acronimo);
  } catch (e) {
    // No dejar un curso nuevo huérfano si el grupo no se pudo crear.
    if (cursoCreado) await admin.from("course").delete().eq("course_id", courseId);
    throw e;
  }

  const { data, error } = await admin.from("student_enrollment_view")
    .select(COLUMNAS_CURSO).eq("course_catalog_id", courseCatalogId).single();
  if (error) throw fromDbError(error);
  return json({ data: { ...data, students: 0 } }, 201);
}));
