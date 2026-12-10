// Comprueba el perfil tras el login.
// → { data: { user_email, user_type: "PROFESSOR" | "STUDENT", user_id, firstname, surname } }
// Si el correo no está precargado responde 404 PROFILE_NOT_FOUND
// ("Tu cuenta no está registrada en AlertaUNI").
import { PROFESSOR, requireUser } from "../_shared/auth.ts";
import { handle, json } from "../_shared/http.ts";

Deno.serve(handle(async (req) => {
  const ctx = await requireUser(req);
  const { data: perfil } = await ctx.supabase
    .from("user_profile").select("firstname, surname").eq("user_profile_id", ctx.user.id).single();

  return json({
    data: {
      user_email: ctx.user.email,
      user_type: ctx.userType === PROFESSOR ? "PROFESSOR" : "STUDENT",
      user_id: ctx.user.id,
      firstname: perfil?.firstname ?? "",
      surname: perfil?.surname ?? "",
    },
  });
}));
