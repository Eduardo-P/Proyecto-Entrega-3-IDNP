// Registra o elimina el token FCM del dispositivo para el usuario actual.
// Cuerpo: { token, action?: "register" | "unregister" }
//  - register (por defecto): al iniciar sesión y en onNewToken. Si el
//    teléfono estaba asociado a otra cuenta, el token se reasigna.
//  - unregister: al cerrar sesión, para que ese teléfono deje de recibir
//    avisos de esta cuenta.
import { requireUser } from "../_shared/auth.ts";
import { fromDbError, handle, HttpError, json, readBody, requireString } from "../_shared/http.ts";

Deno.serve(handle(async (req) => {
  const ctx = await requireUser(req);
  const body = await readBody<{ token?: unknown; action?: unknown }>(req);
  const token = requireString(body.token, "token", 4096);
  const action = body.action ?? "register";

  if (action === "register") {
    const { error } = await ctx.supabase.rpc("register_device_token", { p_token: token, p_platform: "android" });
    if (error) throw fromDbError(error);
  } else if (action === "unregister") {
    const { error } = await ctx.supabase.from("device_token").delete().eq("token", token);
    if (error) throw fromDbError(error);
  } else {
    throw new HttpError(400, "INVALID_DATA", "action debe ser register o unregister");
  }
  return json({ success: true });
}));
