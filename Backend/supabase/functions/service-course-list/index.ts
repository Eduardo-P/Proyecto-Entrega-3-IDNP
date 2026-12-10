// Cursos del catálogo (tabla course) para el formulario «Nuevo curso» del docente.
// → { data: [{ course_id, code, name }] }
import { PROFESSOR, requireUser } from "../_shared/auth.ts";
import { fromDbError, handle, json } from "../_shared/http.ts";

Deno.serve(handle(async (req) => {
  const ctx = await requireUser(req, PROFESSOR);
  const { data, error } = await ctx.supabase
    .from("course").select("course_id, code, name").order("code");
  if (error) throw fromDbError(error);
  return json({ data: (data ?? []).map((c) => ({ ...c, code: c.code ?? c.course_id })) });
}));
