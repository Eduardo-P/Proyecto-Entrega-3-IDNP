// Respuestas HTTP comunes de las Edge Functions de AlertaUNI.
// Los errores siempre llevan {code, message}: la app los decodifica como BackendError.

export function json(body: unknown, status = 200): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: { "Content-Type": "application/json" },
  });
}

/** Error controlado: se lanza con `throw` y `handle()` lo devuelve tal cual. */
export class HttpError extends Error {
  constructor(public status: number, public code: string, message: string) {
    super(message);
  }
}

/** Lee el cuerpo JSON; si no hay cuerpo (invoke sin body) devuelve {}. */
export async function readBody<T = Record<string, unknown>>(req: Request): Promise<T> {
  const text = await req.text();
  if (!text.trim()) return {} as T;
  try {
    return JSON.parse(text) as T;
  } catch {
    throw new HttpError(400, "BAD_JSON", "El cuerpo de la petición no es JSON válido");
  }
}

/** Traduce errores de Postgres/PostgREST a respuestas entendibles. */
export function fromDbError(error: { code?: string; message?: string }): HttpError {
  switch (error.code) {
    case "42501": // RLS / permisos
      return new HttpError(403, "FORBIDDEN", "No tienes permiso para esta operación");
    case "23514": // CHECK
    case "23502": // NOT NULL
    case "22P02": // tipo inválido (uuid, número…)
      return new HttpError(400, "INVALID_DATA", error.message ?? "Datos inválidos");
    case "23503": // FK
      return new HttpError(400, "INVALID_REFERENCE", error.message ?? "Referencia inválida");
    default:
      return new HttpError(500, "DB_ERROR", error.message ?? "Error de base de datos");
  }
}

/** Envuelve el handler: convierte cualquier excepción en una respuesta JSON. */
export function handle(fn: (req: Request) => Promise<Response>) {
  return async (req: Request): Promise<Response> => {
    try {
      return await fn(req);
    } catch (e) {
      if (e instanceof HttpError) {
        return json({ code: e.code, message: e.message }, e.status);
      }
      console.error("Error no controlado:", e);
      const message = e instanceof Error ? e.message : String(e);
      return json({ code: "INTERNAL", message }, 500);
    }
  };
}

export function requireString(v: unknown, campo: string, max?: number): string {
  if (typeof v !== "string" || !v.trim()) {
    throw new HttpError(400, "INVALID_DATA", `Falta el campo ${campo}`);
  }
  const s = v.trim();
  if (max && s.length > max) {
    throw new HttpError(400, "INVALID_DATA", `${campo} supera ${max} caracteres`);
  }
  return s;
}

export function requirePostId(v: unknown): number {
  const n = typeof v === "string" ? Number(v) : v;
  if (typeof n !== "number" || !Number.isInteger(n) || n <= 0) {
    throw new HttpError(400, "INVALID_DATA", "post_id inválido");
  }
  return n;
}

const UUID_RE = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;
export function requireUuid(v: unknown, campo: string): string {
  if (typeof v !== "string" || !UUID_RE.test(v)) {
    throw new HttpError(400, "INVALID_DATA", `${campo} debe ser un UUID`);
  }
  return v.toLowerCase();
}
