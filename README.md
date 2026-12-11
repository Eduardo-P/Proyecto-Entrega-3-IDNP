# AlertaUNI — Proyecto Integrador Parte 3 (IDNP, UNSA)

Aplicación Android para que los **docentes** publiquen anuncios (públicos para un curso o privados para uno o varios estudiantes) y los **estudiantes** los reciban, los comenten y vean sus cursos. Esta entrega añade un backend real en Supabase, tiempo real, trabajo sin conexión y notificaciones push.

**APK:** [Releases → v1.3](https://github.com/Eduardo-P/Proyecto-Entrega-3-IDNP/releases/tag/v1.3) (`AlertaUNI.apk`, firmado con la clave de depuración del equipo).

**Cuentas de prueba** (precargadas, inicio de sesión con Google):

| Rol | Correo | Datos |
|---|---|---|
| Docente | `esuarezlo@unsa.edu.pe` | dicta IDNP, ADA y EDA (grupo A) |
| Estudiante | `esuarezlo@gmail.com` | matriculado en dos de esos cursos |

Solo pueden entrar correos precargados en la base de datos; cualquier otro ve «Cuenta no registrada». El rol (docente/estudiante) lo decide el servidor, no la app.

---

## Funcionalidades

### Docente
- **Muro de anuncios** ordenado del más reciente al más antiguo, agrupado por fecha (Hoy, Esta semana…). Tarjetas con curso, tipo (Público / Privado con «Para: Ana, Luis y 2 más»), prioridad (franja de color + chip), resumen de 2 líneas, fecha amigable y número de comentarios.
- **Búsqueda y filtros**: búsqueda fija por título o contenido (sin distinguir mayúsculas ni tildes, con resaltado y contador) y chips de curso, tipo, prioridad y archivados.
- **Nuevo anuncio**: un solo formulario Público/Privado; curso (con su grupo y semestre); contenido de hasta 2000 caracteres; uno o varios estudiantes elegidos en una hoja inferior con búsqueda, casillas y «Seleccionar todos» (los elegidos se ven como chips que se pueden quitar); prioridad Alta/Media/Baja; permitir comentarios; resumen del destinatario («Lo recibirán los 5 estudiantes de IDNP») y confirmación en los privados. Un privado para varios estudiantes es **un solo anuncio**: todos ven a quiénes va y comparten el hilo de comentarios con el docente.
- **Borrador automático** mientras se escribe; al volver se ofrece recuperarlo. Pantalla «Borradores». Un borrador nunca se publica solo.
- **Envío sin conexión**: al publicar sin red el anuncio queda «Pendiente de envío» y se envía solo al volver la conexión, aunque la app esté cerrada, sin duplicarse.
- **Menú ⋮** de cada anuncio: ver comentarios, habilitar/deshabilitar comentarios, archivar (con «Deshacer») y restaurar. Todo se guarda en el servidor.
- **Comentarios** en tiempo real, estilo chat; contactos (estudiantes por curso).
- **Cursos que dicto** (idea de la Parte 1): cada grupo muestra su **código de clase** (copiar y compartir), el número de estudiantes, un Switch para **abrir o cerrar la matrícula** (cerrada = el código no funciona) y **Regenerar** (el código anterior deja de funcionar).
- **Nuevo curso**: elegir un curso del catálogo o crear uno nuevo (nombre + acrónimo), semestre (el actual y el siguiente, calculados con la fecha), grupo (A–J en la app; el servidor acepta A–Z) y tipo (Teoría/Práctica/Laboratorio). El servidor genera un código aleatorio y único y valida que el grupo no exista.

### Estudiante
- **Muro** con los anuncios públicos de sus cursos y los privados dirigidos a él («Solo para ti» o, si va a varios, «Para ti y 2 más»), en tiempo real, con búsqueda y filtros (sin gestión ni archivados).
- **Comentarios**: ver y publicar en tiempo real si el docente los permite; si no, la entrada aparece bloqueada con una explicación.
- **Mis cursos**: cursos en los que está matriculado, con su docente.
- **Unirme a un curso** por código de clase, con los estados diseñados en la Parte 1: buscando, curso encontrado (vista previa con docente y grupo), código no encontrado o matrícula cerrada (rojo), ya inscrito (naranja), matriculando, error con reintento y diálogo de éxito. Al unirse, los anuncios del curso aparecen en su muro.
- **Mis docentes** (contactos) con acceso a escribirles por correo.

### Ambos
- **Notificaciones push** al publicarse un anuncio que les corresponde (público: matriculados del curso y docente; privado: los estudiantes elegidos y el docente). Muestran el curso, el título y un resumen corto; al tocarlas se abre ese anuncio. Llegan con la app cerrada.
- **Descarga mínima**: tras iniciar sesión solo se descargan los anuncios del usuario; los comentarios, solo al abrir un anuncio.
- **Sesión**: «Recordar cuenta» entra directo al abrir la app (sin red, con los anuncios guardados). Tocando el nombre de la cabecera se ve el correo y se puede **cerrar sesión** (el teléfono deja de recibir las notificaciones de esa cuenta).
- **Nombres**: los docentes llevan el nombre registrado; cada estudiante toma el de su cuenta de Google en su primer inicio de sesión. Hasta entonces se muestra su correo, nunca un nombre inventado.

---

## Arquitectura

MVVM con una sola Activity y Jetpack Compose.

```mermaid
flowchart LR
    UI["Compose<br/>screen/*"] -- eventos --> VM["ViewModel<br/>StateFlow"]
    VM -- estado --> UI
    VM --> REPO["Repositorios<br/>data/repository"]
    REPO --> ROOM[("Room<br/>muro_post · drafts · pending_post · notificaciones")]
    REPO --> REMOTE["data/remote<br/>Edge Functions · Realtime"]
    REPO --> WM["WorkManager<br/>sync/*"]
    WM --> REMOTE
    REMOTE <--> SB[("Supabase<br/>Postgres + RLS · Auth · Realtime")]
    SB -- FCM HTTP v1 --> FCM["Firebase Cloud Messaging"]
    FCM --> SVC["MiFirebaseService"]
```

| Capa | Paquete | Contenido |
|---|---|---|
| UI | `screen/`, `ui/theme`, `navigation/` | Pantallas Compose sin lógica de negocio, tema, navegación por rol |
| Presentación | `screen/**/…ViewModel.kt` | ViewModels Hilt con `StateFlow` |
| Dominio | `domain/muro`, `domain/manager` | Filtros/búsqueda/agrupación del muro, DataStore de la cuenta |
| Datos | `data/repository`, `data/local`, `data/remote` | Room (fuente única de verdad del muro), Edge Functions, canales Realtime |
| Segundo plano | `sync/` | Workers de publicación pendiente y de registro del token FCM |
| Servicios | `services/` | `MiFirebaseService`, canal y construcción de notificaciones |

**Backend** (`Backend/supabase/`): Postgres con RLS en todas las tablas, Supabase Auth con Google, 18 Edge Functions (Deno/TypeScript) y Realtime sobre `post` y `comment`.

### Mecanismos técnicos

| Mecanismo | Uso |
|---|---|
| **ViewModel + StateFlow** | Cada pantalla expone un estado inmutable; el muro es un `Flow` de Room combinado con búsqueda y filtros. Acciones optimistas (archivar, comentarios) con reversión si falla el servidor. |
| **`SideEffect`** | El muro entrega al Scaffold padre la acción del botón flotante tras cada recomposición. |
| **`LaunchedEffect`** | Llevar la lista al anuncio recién enviado, autoscroll al comentario nuevo, abrir el anuncio de una notificación, pedir el permiso de notificaciones. |
| **`DisposableEffect`** | Observador del ciclo de vida del formulario: guarda el borrador al pasar a segundo plano y se quita en `onDispose`. |
| **Coroutines** | `suspend` en repositorios y DAOs; `debounce` + `Mutex` para el borrador; `async/awaitAll` para la precarga del catálogo; canales Realtime como `Flow` frío con `removeChannel` garantizado en `finally`. |
| **Dispatchers** | `IO` (inyectado) para Room y red; `Default` (`flowOn`) para filtrar, buscar y agrupar el muro; nunca trabajo pesado en `Main`. |
| **WorkManager** | `PublicarAnuncioWorker` (un trabajo único por `client_uuid`, solo con red, backoff exponencial) y `RegistrarTokenWorker`. Sobreviven al cierre de la app. |
| **Room** | v3 con migración real 2→3 (sin borrado destructivo): `muro_post`, `drafts` (borradores) y `pending_post` (pendientes) son tablas distintas, siempre filtradas por cuenta. |
| **DataStore** | Cuenta actual, tipo de usuario, token FCM y caché del catálogo para elegir curso/estudiante sin conexión. |
| **Realtime** | Muro: INSERT/UPDATE de `post` → Room. Comentarios: INSERT filtrado por `post_id`, canal liberado al salir de la pantalla. La RLS impide recibir privados ajenos. |
| **FCM** | Mensaje `notification` + `data` con prioridad alta enviado por las Edge Functions con la API HTTP v1; canal `anuncios`; `post_id` en el Intent para abrir el anuncio. |

**Sin duplicados:** el teléfono genera `client_uuid` al pulsar Publicar y lo envía en cada intento; en el servidor `post.client_uuid` es `UNIQUE` y la inserción usa `ON CONFLICT DO NOTHING`, devolviendo el anuncio existente.

**Privacidad:** un anuncio privado solo es visible para su autor y sus destinatarios (tabla `post_receiver`), garantizado por RLS en Postgres (aplica a las Edge Functions, a la API y a Realtime), no por la interfaz.

---

## Base de datos

Diagrama ER actualizado: [`Docs/base_de_datos.mmd`](Docs/base_de_datos.mmd) (Mermaid) y [`Docs/base_de_datos.png`](Docs/base_de_datos.png).

![Diagrama ER](Docs/base_de_datos.png)

Novedades respecto al proyecto base: `post.priority`, `post.archived_at`, `post.client_uuid` (UNIQUE), claves foráneas declaradas de `post` tabla `device_token` (tokens FCM de docentes y estudiantes, varios dispositivos por usuario) y tabla `post_receiver` (destinatarios de un privado, uno o varios; reemplaza a `post.receiver_private`). El anuncio y sus destinatarios se guardan en una sola transacción (RPC `publicar_post`), así Realtime nunca ve un privado sin destinatarios. Las migraciones están en [`Backend/supabase/migrations/`](Backend/supabase/migrations) y los datos precargados en [`Backend/supabase/seed.sql`](Backend/supabase/seed.sql).

---

## Instalación y configuración

### Requisitos
- Android Studio (JDK 17+), Android SDK 36; dispositivo o emulador con **Google Play** (Android 9 / API 28 o superior).
- Node.js (para `npx supabase`) si se va a desplegar el backend.

### Solo probar
Instalar el APK de la Release e iniciar sesión con una de las cuentas de prueba. En Android 13+ aceptar el permiso de notificaciones.

### Compilar con el backend existente
1. Clonar el repositorio y abrir la carpeta `AlertaUNI/` en Android Studio.
2. Copiar `app/google-services.json` del proyecto Firebase del equipo (no está en git).
3. Añadir al final de `AlertaUNI/local.properties` las claves indicadas en [`AlertaUNI/local.properties.example`](AlertaUNI/local.properties.example): `supabase.url`, `supabase.key` (clave **anon**, pública) y `google.webClientId`. Ese archivo no se sube a git.
4. `./gradlew assembleDebug` → `app/build/outputs/apk/debug/app-debug.apk`.

El inicio de sesión con Google solo funciona si la huella SHA-1 de la clave que firma el APK está registrada en el cliente OAuth Android del proyecto de Google Cloud.

### Crear un backend propio desde cero
1. **Supabase**: crear un proyecto y, desde `Backend/`:
   ```bash
   npx supabase login
   npx supabase link --project-ref <ref>
   npx supabase db push --include-seed   # migraciones + datos precargados (seed.sql)
   npx supabase functions deploy         # las 18 Edge Functions
   ```
2. **Firebase**: crear un proyecto, registrar la app Android `com.erns.alertauni.a4` con su SHA-1 y descargar `google-services.json`.
3. **Google Sign-In**: en el proyecto de Google Cloud creado por Firebase, configurar la pantalla de consentimiento OAuth (añadir los correos de prueba o publicarla) y crear un cliente OAuth **Web** y uno **Android** (paquete + SHA-1). En Supabase → Authentication → Providers → Google, habilitar Google con el cliente Web.
4. **FCM**: generar una clave de cuenta de servicio en Firebase (Configuración → Cuentas de servicio) y guardarla como secret de Supabase, **nunca** en el repositorio:
   ```bash
   npx supabase secrets set FCM_SERVICE_ACCOUNT_B64="$(base64 -w0 cuenta-servicio.json)"
   ```
   Después borrar el archivo local.
5. Para que un correo pueda entrar, debe existir en `professor` o `student` (ver `seed.sql`); en el primer inicio de sesión un trigger lo vincula con su cuenta de Supabase Auth.

### Pruebas
- Unitarias: `./gradlew testDebugUnitTest` (clasificación de errores del Worker, filtros y búsqueda del muro, fechas).
- Instrumentadas: `./gradlew connectedDebugAndroidTest` (DAOs de Room en memoria con aislamiento por cuenta, migración 2→3).

---

## Lista de verificación del enunciado

| # | Criterio | Estado |
|---|---|---|
| 1 | Crear anuncios públicos y privados | ✅ |
| 2 | Muro de anuncios del docente | ✅ |
| 3 | Comentarios del docente | ✅ |
| 4 | Muro de anuncios del estudiante | ✅ |
| 5 | Comentarios del estudiante | ✅ |
| 6 | Visualización de cursos registrados | ✅ |
| 7 | Actualización automática del muro | ✅ Implementado (probado en un dispositivo) |
| 8 | Guardado automático de borradores | ✅ |
| 9 | Envío de anuncios sin conexión | ✅ |
| 10 | Reintento automático de anuncios pendientes | ✅ |
| 11 | Prevención de publicaciones duplicadas | ✅ |
| 12 | Actualización automática de comentarios | ✅ Implementado (probado en un dispositivo) |
| 13 | Liberación de recursos al salir de comentarios | ✅ |
| 14 | Descarga de anuncios después del inicio de sesión | ✅ |
| 15 | Descarga de comentarios al ingresar a su interfaz | ✅ |
| 16 | Notificaciones de nuevos anuncios | ✅ |
| 17 | Notificaciones con título y resumen | ✅ |
| 18 | Navegación al anuncio desde la notificación | ✅ |
| 19 | Buenas prácticas y mecanismos técnicos | ✅ |

---

## Estructura del repositorio

```
AlertaUNI/                 app Android (Kotlin, Compose, Hilt, Room, WorkManager, supabase-kt, Firebase Messaging)
Backend/supabase/
  migrations/              esquema, vínculo de cuentas, RLS, vistas/RPC, Realtime, permisos
  functions/               Edge Functions (service-*) y _shared (auth, respuestas, FCM, posts)
  seed.sql                 cursos, docentes, estudiantes, matrículas, anuncios y comentarios de ejemplo
  config.toml
Docs/                      diagrama de base de datos
```
