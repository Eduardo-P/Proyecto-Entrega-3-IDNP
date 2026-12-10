// Envío de notificaciones con Firebase Cloud Messaging (API HTTP v1).
//
// La cuenta de servicio de Firebase se guarda como secreto de Supabase
// (nunca en el repo ni en la app):
//   FCM_SERVICE_ACCOUNT_B64 = JSON de la cuenta de servicio en base64   (recomendado)
//   FCM_SERVICE_ACCOUNT     = JSON de la cuenta de servicio tal cual     (alternativa)
// Con ella se firma un JWT (RS256, WebCrypto) que Google cambia por un
// access token OAuth2 de corta duración para llamar a FCM.
import { SupabaseClient } from "jsr:@supabase/supabase-js@2";

interface ServiceAccount {
  project_id: string;
  client_email: string;
  private_key: string;
  token_uri?: string;
}

let cuentaCache: ServiceAccount | null = null;
let tokenCache: { token: string; exp: number } | null = null;

function cuentaServicio(): ServiceAccount {
  if (cuentaCache) return cuentaCache;
  const b64 = Deno.env.get("FCM_SERVICE_ACCOUNT_B64");
  const raw = b64 ? new TextDecoder().decode(base64Decode(b64.trim())) : Deno.env.get("FCM_SERVICE_ACCOUNT");
  if (!raw) throw new Error("Falta el secreto FCM_SERVICE_ACCOUNT_B64 (o FCM_SERVICE_ACCOUNT)");
  cuentaCache = JSON.parse(raw) as ServiceAccount;
  return cuentaCache;
}

function base64Decode(s: string): Uint8Array<ArrayBuffer> {
  const bin = atob(s);
  const out = new Uint8Array(new ArrayBuffer(bin.length));
  for (let i = 0; i < bin.length; i++) out[i] = bin.charCodeAt(i);
  return out;
}

function base64Url(data: Uint8Array | string): string {
  const bytes = typeof data === "string" ? new TextEncoder().encode(data) : data;
  let bin = "";
  for (const b of bytes) bin += String.fromCharCode(b);
  return btoa(bin).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/, "");
}

async function accessToken(): Promise<string> {
  const ahora = Math.floor(Date.now() / 1000);
  if (tokenCache && tokenCache.exp - 60 > ahora) return tokenCache.token;

  const sa = cuentaServicio();
  const tokenUri = sa.token_uri ?? "https://oauth2.googleapis.com/token";
  const header = base64Url(JSON.stringify({ alg: "RS256", typ: "JWT" }));
  const claims = base64Url(JSON.stringify({
    iss: sa.client_email,
    scope: "https://www.googleapis.com/auth/firebase.messaging",
    aud: tokenUri,
    iat: ahora,
    exp: ahora + 3600,
  }));

  const pem = sa.private_key.replace(/-----[^-]+-----/g, "").replace(/\s+/g, "");
  const key = await crypto.subtle.importKey(
    "pkcs8",
    base64Decode(pem),
    { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256" },
    false,
    ["sign"],
  );
  const firma = new Uint8Array(
    await crypto.subtle.sign("RSASSA-PKCS1-v1_5", key, new TextEncoder().encode(`${header}.${claims}`)),
  );
  const jwt = `${header}.${claims}.${base64Url(firma)}`;

  const res = await fetch(tokenUri, {
    method: "POST",
    headers: { "Content-Type": "application/x-www-form-urlencoded" },
    body: new URLSearchParams({
      grant_type: "urn:ietf:params:oauth:grant-type:jwt-bearer",
      assertion: jwt,
    }),
  });
  if (!res.ok) throw new Error(`OAuth2 de Google respondió ${res.status}: ${await res.text()}`);
  const data = await res.json();
  tokenCache = { token: data.access_token, exp: ahora + (data.expires_in ?? 3600) };
  return tokenCache.token;
}

export interface Aviso {
  title: string;
  body: string;                       // resumen breve, nunca el contenido completo
  data: Record<string, string>;       // p. ej. { type: "new_post", post_id: "15" }
  tag?: string;                       // agrupa/reemplaza notificaciones del mismo anuncio
}

/**
 * Envía el aviso a cada token. Mensaje con bloque `notification` + `data`:
 * con la app en segundo plano o cerrada, Android muestra la notificación
 * solo (canal "anuncios") y al tocarla abre MainActivity con los `data`
 * como extras del Intent; con la app abierta llega a onMessageReceived.
 * Los tokens que FCM marca como inválidos se borran de device_token.
 */
export async function enviarAviso(admin: SupabaseClient, tokens: string[], aviso: Aviso) {
  if (tokens.length === 0) return { enviados: 0, invalidos: 0 };
  const sa = cuentaServicio();
  const token = await accessToken();
  const url = `https://fcm.googleapis.com/v1/projects/${sa.project_id}/messages:send`;

  let enviados = 0;
  const invalidos: string[] = [];

  await Promise.all(tokens.map(async (t) => {
    const res = await fetch(url, {
      method: "POST",
      headers: { Authorization: `Bearer ${token}`, "Content-Type": "application/json" },
      body: JSON.stringify({
        message: {
          token: t,
          notification: { title: aviso.title, body: aviso.body },
          data: aviso.data,
          android: {
            priority: "HIGH",
            notification: { channel_id: "anuncios", tag: aviso.tag },
          },
        },
      }),
    });
    if (res.ok) {
      enviados++;
      return;
    }
    const detalle = await res.text();
    // UNREGISTERED / INVALID_ARGUMENT sobre el token → ya no sirve.
    if (res.status === 404 || (res.status === 400 && /registration token|UNREGISTERED|INVALID_ARGUMENT/i.test(detalle))) {
      invalidos.push(t);
    } else {
      console.error(`FCM ${res.status} para un token:`, detalle);
    }
  }));

  if (invalidos.length) {
    await admin.from("device_token").delete().in("token", invalidos);
  }
  return { enviados, invalidos: invalidos.length };
}

/** Resumen de ≈100 caracteres, cortado en palabra. */
export function resumen(texto: string, max = 100): string {
  const limpio = texto.replace(/\s+/g, " ").trim();
  if (limpio.length <= max) return limpio;
  const corte = limpio.slice(0, max - 1);
  const espacio = corte.lastIndexOf(" ");
  return (espacio > max * 0.6 ? corte.slice(0, espacio) : corte).trimEnd() + "…";
}
