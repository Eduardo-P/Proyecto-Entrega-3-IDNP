// Cursos del usuario (para el selector de curso del formulario).
// → { data: [{ course_catalog_id, course_code, course_name, semester, group_type }] }
// semester y group_type distinguen dos grupos del mismo curso (antes el selector
// mostraba dos «IDNP · …» idénticos).
import { myCourseCatalogIds, requireUser } from "../_shared/auth.ts";
import { fromDbError, handle, json } from "../_shared/http.ts";

Deno.serve(handle(async (req) => {
  const ctx = await requireUser(req);
  const ids = await myCourseCatalogIds(ctx);
  if (ids.length === 0) return json({ data: [] });

  const { data, error } = await ctx.supabase
    .from("course_catalog_view")
    .select("course_catalog_id, course_code, course_name, semester, group_type")
    .in("course_catalog_id", ids)
    .order("course_code")
    .order("semester", { ascending: false })
    .order("group_type");
  if (error) throw fromDbError(error);
  return json({ data: data ?? [] });
}));
