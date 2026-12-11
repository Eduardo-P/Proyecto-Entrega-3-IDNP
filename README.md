# AlertaUNI — Proyecto Integrador Parte 3 (IDNP, UNSA)

Aplicación Android para que los **docentes** publiquen anuncios (públicos para un curso o privados para uno o varios estudiantes) y los **estudiantes** los reciban, los comenten y vean sus cursos.

Esta entrega parte de la app base y de la interfaz diseñada en la Parte 2, y añade:
- un **backend real en Supabase** (base de datos con seguridad por filas, Edge Functions y Realtime);
- **muro y comentarios en tiempo real**;
- **borradores automáticos**;
- **envío sin conexión con reintentos y sin duplicados**;
- **notificaciones push con Firebase Cloud Messaging**.

Nada de lo pedido por el enunciado está simulado.

## Contenido

1. [Entregables](#entregables)
2. [Cuentas de prueba](#cuentas-de-prueba)
3. [Funcionalidades](#funcionalidades)
4. [Requisitos funcionales del enunciado](#requisitos-funcionales-del-enunciado)
5. [Arquitectura](#arquitectura)
6. [Mecanismos técnicos](#mecanismos-técnicos)
7. [Base de datos](#base-de-datos)
8. [Instalación y configuración](#instalación-y-configuración)
9. [Pruebas](#pruebas)
10. [Lista de verificación](#lista-de-verificación-del-enunciado)
11. [Estructura del repositorio](#estructura-del-repositorio)

---

## Entregables

| Entregable | Dónde |
|---|---|
| Código completo | Este repositorio: app en [`AlertaUNI/`](AlertaUNI), backend en [`Backend/supabase/`](Backend/supabase) |
| README | Este archivo: instalación, configuración y funcionalidades |
| Diagrama de base de datos | [`Docs/base_de_datos.png`](Docs/base_de_datos.png) y su fuente Mermaid [`Docs/base_de_datos.mmd`](Docs/base_de_datos.mmd) |
| APK | [Releases → v1.3.1](https://github.com/Eduardo-P/Proyecto-Entrega-3-IDNP/releases/tag/v1.3.1): `AlertaUNI.apk`, de depuración, firmado con la clave del equipo |

---

## Cuentas de prueba

El inicio de sesión es con **Google**. Las cuentas ya están precargadas en la base de datos (el enunciado indica que los estudiantes ya existen, así que no hay registro).

| Rol | Correo | Qué tiene |
|---|---|---|
| Docente | `esuarezlo@unsa.edu.pe` | Dicta IDNP, ADA y EDA (grupo A, 2026B). 11 anuncios, 4 de ellos privados, con comentarios de ejemplo. |
| Estudiante | `esuarezlo@gmail.com` | Matriculado en IDNP-A y ADA-A (de esa docente), BD-A e IS2-A. Ve 6 anuncios públicos y 3 privados dirigidos a él; EDA no aparece porque no está matriculado. |

Reglas de acceso:
- **Solo pueden entrar correos precargados.** Cualquier otro ve «Cuenta no registrada».
- **El rol lo decide el servidor**, no la app: los correos `@unsa.edu.pe` se cargaron como docentes y los `@gmail.com` como estudiantes.
- **Nombres:** los docentes llevan su nombre institucional. Cada estudiante toma el nombre de su cuenta de Google la primera vez que inicia sesión; hasta entonces la app muestra su correo, nunca un nombre inventado.

La base trae otros 5 docentes y 5 estudiantes del equipo para probar con varios dispositivos, en 9 cursos y 15 grupos. Ver [`Backend/supabase/seed.sql`](Backend/supabase/seed.sql).

---

## Funcionalidades

### Docente

- **Crear anuncios públicos y privados**, todo en un solo formulario:
  - Selector **Público / Privado** y curso con su grupo y semestre.
  - En privados, **uno o varios estudiantes** elegidos en una hoja inferior con búsqueda, casillas y «Seleccionar todos». Los elegidos se ven como chips que se pueden quitar.
  - Prioridad **Alta / Media / Baja**, título, contenido de hasta 2000 caracteres y opción de permitir comentarios.
  - Un **resumen del destinatario** siempre visible, por ejemplo «Lo recibirán los 5 estudiantes de IDNP grupo B» o «Lo recibirán 2 estudiantes: …».
  - En privados, una **confirmación** antes de enviar, para prevenir errores de destinatario.
  - Validación en línea de cada campo.
  - Un privado para varios estudiantes es **un solo anuncio**: todos ven a quiénes va y comparten el hilo de comentarios con el docente.
- **Muro de anuncios**:
  - Del más reciente al más antiguo, agrupado por fecha (Hoy, Ayer, Esta semana…).
  - Cada tarjeta muestra el acrónimo del curso, el tipo («Público» o «Privado · Para: Ana, Luis y 2 más») y la prioridad (franja de color y chip).
  - También un resumen de 2 líneas, la fecha amigable y el número de comentarios, que se actualiza en vivo.
  - Estados de carga, vacío y error.
- **Búsqueda y filtros**:
  - Búsqueda por título o contenido, sin distinguir mayúsculas ni tildes, con resaltado y contador de resultados.
  - Chips para filtrar por curso, tipo, prioridad y archivados.
- **Gestión desde el menú ⋮** de cada anuncio, guardada en el servidor:
  - ver comentarios;
  - habilitar o deshabilitar comentarios;
  - archivar, con «Deshacer»;
  - restaurar un archivado.
- **Borradores automáticos** mientras escribe, con una pantalla «Borradores». Los **pendientes de envío** se ven en el muro con su propio estilo.
- **Comentarios en tiempo real**, estilo chat.
- **Cursos que dicto**:
  - Cada grupo muestra su **código de clase**, que se puede copiar y compartir, y su número de estudiantes.
  - Un interruptor **abre o cierra la matrícula**.
  - **Regenerar** crea un código nuevo e invalida el anterior.
  - **Nuevo curso**: se elige uno del catálogo o se crea uno nuevo, con semestre actual o siguiente, grupo de la A a la J y tipo (Teoría, Práctica o Laboratorio).
- **Contactos**: sus estudiantes, por curso.

### Estudiante

- **Muro de anuncios** con:
  - los públicos de sus cursos;
  - los privados dirigidos a él, que dicen «Solo para ti» o, si van a varios, «Para ti y 2 más».

  Las tarjetas son las mismas del docente, sin acciones de gestión. Funciona en tiempo real y tiene búsqueda y filtros.
- **Comentarios**: puede verlos y publicarlos en tiempo real si el docente los permite. Si están deshabilitados, la caja de texto aparece bloqueada con una explicación.
- **Mis cursos**: los cursos en los que está matriculado, con su docente, grupo y semestre.
- **Unirme a un curso** por código de clase. La pantalla muestra estados claros: curso encontrado (con vista previa), código inexistente, matrícula cerrada o estudiante ya inscrito.
- **Mis docentes**: contactos, con acceso a escribirles por correo.

### Ambos roles

- **Notificaciones push** cuando se publica un anuncio que les corresponde. Llegan aunque la app esté cerrada y al tocarlas se abre ese anuncio.
- **Sesión**:
  - Con «Recordar cuenta» la app entra directo al abrirse, incluso sin red, mostrando los anuncios guardados.
  - Tocando el nombre en la cabecera se ve el correo y se puede **cerrar sesión**. Al cerrar sesión, el teléfono deja de recibir las notificaciones de esa cuenta.

---

## Requisitos funcionales del enunciado

### 3.1 Actualización del muro
- Lo que se muestra sale de **Room**, la base local del teléfono, que es la fuente única de verdad del muro. La UI lo observa como un `Flow` ordenado por fecha descendente.
- Un canal **Supabase Realtime** escucha los anuncios nuevos o modificados que el servidor permite ver al usuario. Cada cambio se guarda en Room con un *upsert*, y la lista se actualiza sola **sin volver a descargar** todo.
- Si el canal se reconecta tras perder la red, se hace un único refresco completo para recuperar lo perdido.

### 3.2 Borrador automático
- El formulario guarda el borrador en Room (tabla `drafts`) mientras se escribe, con `debounce` de 1,2 s, y también al pasar la app a segundo plano.
- Al volver a abrir el formulario se ofrece recuperarlo o descartarlo.
- **Nunca se publica solo**: se borra al pulsar Enviar o al descartarlo.

### 3.3 Envío sin conexión
- Al pulsar Enviar, el anuncio se guarda en Room como **pendiente** (tabla `pending_post`, distinta de `drafts`) con un `client_uuid` generado en el teléfono.
- Se encola un **WorkManager** (`PublicarAnuncioWorker`) con estas condiciones:
  - solo se ejecuta **con red**;
  - un trabajo único por `client_uuid`;
  - reintentos con backoff exponencial.
- Funciona aunque se salga de la pantalla o se cierre la app.
- Estados: `PENDIENTE → ENVIANDO → ENVIADO` (o `ERROR` con el motivo). Cuando el servidor confirma, el anuncio real entra al muro.
- **Sin duplicados:** `post.client_uuid` es `UNIQUE` y la inserción usa `ON CONFLICT DO NOTHING`. Si un reintento llega después de que el servidor ya guardó el anuncio, recibe el anuncio existente.
- **Borrador ≠ pendiente:**

  | | Borrador | Pendiente |
  |---|---|---|
  | Qué es | Aún no se pulsó Enviar | Se pulsó Enviar y el servidor no lo confirma |
  | Dónde se ve | Pantalla «Borradores» | Tarjeta «Pendiente de envío» con reloj en el muro |

### 3.4 Comentarios en tiempo real
- Al entrar se descargan los comentarios de ese anuncio y se abre un canal Realtime filtrado por su `post_id`.
- Se muestran en orden cronológico, los nuevos abajo, como en WhatsApp:
  - si el usuario está al final, la lista baja sola al nuevo;
  - si está leyendo más arriba, aparece un botón «N nuevos».
- Al abrir el teclado, la lista se desplaza para que no tape los últimos comentarios.
- **Al salir se libera el canal** (`removeChannel`, en un bloque `finally`). Se puede comprobar en Logcat: `Canal 'comentarios-<id>' liberado`.

### 3.5 Descarga de información
- Tras el login se descargan **solo los anuncios del usuario**, filtrados en el servidor.
- Los comentarios se descargan **solo al entrar** a la pantalla de ese anuncio.
- No se descarga contenido completo en las notificaciones ni listas que la pantalla no use.

### 3.6 Notificaciones (FCM)
- Al publicarse un anuncio, la Edge Function lo envía con la **API HTTP v1 de FCM** a los dispositivos registrados de los destinatarios que correspondan:
  - **anuncio público:** los matriculados del curso y el docente;
  - **anuncio privado:** solo los estudiantes elegidos y el docente.
- El aviso lleva el **curso, el título y un resumen de unos 100 caracteres**, nunca el contenido completo.
- El mensaje incluye un bloque `notification` y otro `data` con prioridad alta, así **llega con la app cerrada**. Lo presenta el sistema en el canal `anuncios`.
- Al tocarlo, el `post_id` del Intent **abre ese anuncio**, con la app cerrada, en segundo plano o abierta (`onNewIntent`).
- El token se registra al iniciar sesión y en `onNewToken` (tabla `device_token`, varios dispositivos por usuario) y se borra al cerrar sesión.
- En Android 13+ se pide el permiso `POST_NOTIFICATIONS`.

---

## Arquitectura

MVVM con una sola Activity, Jetpack Compose y Hilt.

```mermaid
flowchart LR
    UI["Compose<br/>screen/*"] -- eventos --> VM["ViewModel<br/>StateFlow"]
    VM -- estado --> UI
    VM --> REPO["Repositorios<br/>data/repository"]
    REPO --> ROOM[("Room v4<br/>muro_post · drafts · pending_post · notificaciones")]
    REPO --> REMOTE["data/remote<br/>Edge Functions · Realtime"]
    REPO --> WM["WorkManager<br/>sync/*"]
    WM --> REMOTE
    REMOTE <--> SB[("Supabase<br/>Postgres + RLS · Auth · Realtime")]
    SB -- FCM HTTP v1 --> FCM["Firebase Cloud Messaging"]
    FCM --> SVC["MiFirebaseService"]
```

| Capa | Paquete | Contenido |
|---|---|---|
| UI | `screen/`, `ui/theme`, `navigation/` | Pantallas Compose sin lógica de negocio, tema y navegación por rol |
| Presentación | `screen/**/…ViewModel.kt` | ViewModels con Hilt que exponen `StateFlow` |
| Dominio | `domain/muro`, `domain/manager` | Filtros, búsqueda y agrupación del muro; destinatarios; nombres; sesión y DataStore |
| Datos | `data/repository`, `data/local`, `data/remote` | Room (fuente única de verdad del muro), Edge Functions y canales Realtime |
| Segundo plano | `sync/` | Workers de publicación de pendientes y de registro del token FCM |
| Servicios | `services/` | `MiFirebaseService`, canal y construcción de notificaciones |

**Backend** (`Backend/supabase/`):
- Postgres con **RLS en todas las tablas**.
- Supabase Auth con Google: un trigger vincula la cuenta por correo con el docente o estudiante precargado.
- **18 Edge Functions** en Deno/TypeScript.
- Realtime sobre `post` y `comment`.

---

## Mecanismos técnicos

| Mecanismo | Dónde y por qué |
|---|---|
| **ViewModel + StateFlow** | Cada pantalla expone un estado inmutable que sobrevive a rotaciones. El muro combina el `Flow` de Room con la búsqueda y los filtros. Las acciones de archivar y de habilitar comentarios son optimistas y se revierten si el servidor falla. |
| **`SideEffect`** | El muro entrega al Scaffold padre la acción del botón flotante después de cada recomposición exitosa. |
| **`LaunchedEffect`** | Llevar la lista al anuncio recién enviado o resaltado; bajar al comentario nuevo (key = cantidad de comentarios); acompañar al teclado en los comentarios (`snapshotFlow` de la altura visible); abrir el anuncio de una notificación; pedir el permiso de notificaciones. |
| **`DisposableEffect`** | Observar el ciclo de vida del formulario para guardar el borrador al pasar a segundo plano (el observador se quita en `onDispose`). Restaurar el color de los iconos de la barra de estado al salir del menú principal. |
| **Coroutines** | Funciones `suspend` en repositorios y DAOs. `debounce` y `Mutex` para el borrador. `async`/`awaitAll` para la precarga del catálogo. Los canales Realtime son `Flow` fríos con `removeChannel` garantizado en `finally`. |
| **Dispatchers** | `IO`, inyectado, para Room y red. `Default`, con `flowOn`, para filtrar, buscar y agrupar el muro. Nunca trabajo pesado en `Main`. |
| **Tareas en segundo plano / WorkManager** | `PublicarAnuncioWorker`: un trabajo único por `client_uuid`, solo con red y con backoff exponencial. `RegistrarTokenWorker`. Los dos sobreviven al cierre de la app; una corrutina del ViewModel moriría con la pantalla. |
| **Almacenamiento local** | Room v4 con migraciones reales 2→3→4, sin borrado destructivo y conservando la tabla `notificaciones` de la base. `drafts` y `pending_post` son tablas distintas, siempre filtradas por la cuenta actual. DataStore guarda la sesión, el rol, el token y la caché del catálogo. |
| **Realtime** | Muro: INSERT y UPDATE de `post`, más INSERT de `comment` para actualizar el contador, guardados en Room. Comentarios: INSERT filtrado por `post_id`. La RLS impide recibir privados ajenos. |
| **FCM** | Envío desde Edge Functions con la API HTTP v1 (la cuenta de servicio está en los secrets de Supabase). `MiFirebaseService` presenta el aviso y pasa el `post_id` en el Intent. |

**Privacidad:** un anuncio privado solo lo ven su autor y sus destinatarios (tabla `post_receiver`). Lo garantiza la RLS de Postgres, que aplica a las Edge Functions, a la API y a Realtime, y no solo la interfaz.

---

## Base de datos

![Diagrama ER](Docs/base_de_datos.png)

Fuente: [`Docs/base_de_datos.mmd`](Docs/base_de_datos.mmd). Todas las claves foráneas están declaradas.

| Tabla | Para qué |
|---|---|
| `professor`, `student`, `user_profile` | Docentes y estudiantes precargados, vinculados por correo con su cuenta de Supabase Auth |
| `course`, `course_catalog` | Curso (nombre, acrónimo) y grupo dictado (semestre, grupo A–Z, tipo, docente, código de clase, matrícula abierta) |
| `student_enrollment` | Matrículas |
| `post` | Anuncios, con lo nuevo de esta entrega: `priority` (1 alta, 2 media, 3 baja), `archived_at`, `allow_comments` y `client_uuid UNIQUE` |
| `post_receiver` | Destinatarios de un privado (uno o varios) |
| `comment` | Comentarios; solo se aceptan si el anuncio tiene `allow_comments = true` |
| `device_token` | Tokens FCM de docentes y estudiantes, varios dispositivos por usuario |

Un anuncio y sus destinatarios se guardan en una sola transacción (RPC `publicar_post`), así Realtime nunca ve un privado sin destinatarios.

El backend se puede reconstruir desde el repositorio:
- las migraciones están en [`Backend/supabase/migrations/`](Backend/supabase/migrations);
- los datos precargados, en [`Backend/supabase/seed.sql`](Backend/supabase/seed.sql).

---

## Instalación y configuración

### Requisitos
- Android Studio con JDK 17+ y Android SDK 36.
- Dispositivo o emulador **con Google Play**, Android 9 (API 28) o superior.
- Node.js, para `npx supabase`, solo si se va a desplegar el backend.

### Solo probar
1. Descargar `AlertaUNI.apk` de la [Release v1.3.1](https://github.com/Eduardo-P/Proyecto-Entrega-3-IDNP/releases/tag/v1.3.1) e instalarlo, habilitando «Instalar apps desconocidas». Si había una versión anterior instalada, borrar los datos de la app.
2. Iniciar sesión con una de las [cuentas de prueba](#cuentas-de-prueba) y aceptar el permiso de notificaciones (Android 13+).
3. En teléfonos Xiaomi, Huawei y similares, dejar la batería de AlertaUNI «Sin restricciones», para que las notificaciones lleguen con la app cerrada.

### Compilar con el backend existente
1. Clonar el repositorio y abrir la carpeta `AlertaUNI/` en Android Studio.
2. Copiar `app/google-services.json` del proyecto Firebase del equipo. No está en git.
3. Añadir al final de `AlertaUNI/local.properties` las claves de [`AlertaUNI/local.properties.example`](AlertaUNI/local.properties.example). Ese archivo tampoco se sube a git.
   - `supabase.url`
   - `supabase.key`: la clave **anon**, que es pública. La `service_role` nunca va en la app.
   - `google.webClientId`
4. Ejecutar `./gradlew assembleDebug`. El APK queda en `app/build/outputs/apk/debug/app-debug.apk`.

El inicio de sesión con Google solo funciona si la huella SHA-1 de la clave que firma el APK está registrada en el cliente OAuth Android del proyecto de Google Cloud.

### Crear un backend propio desde cero
1. **Supabase:** crear un proyecto y, desde `Backend/`, ejecutar:
   ```bash
   npx supabase login
   npx supabase link --project-ref <ref>
   npx supabase db push --include-seed   # migraciones + datos precargados
   npx supabase functions deploy         # las 18 Edge Functions
   ```
2. **Firebase:** crear un proyecto, registrar la app Android `com.erns.alertauni.a4` con su SHA-1 y descargar `google-services.json`.
3. **Google Sign-In:** en el proyecto de Google Cloud que crea Firebase:
   - configurar la pantalla de consentimiento OAuth, añadiendo los correos de prueba o publicándola;
   - crear un cliente OAuth **Web** y uno **Android** (paquete + SHA-1);
   - en Supabase → Authentication → Providers → Google, habilitar Google con el cliente Web.
4. **FCM:** generar una clave de cuenta de servicio en Firebase (Configuración → Cuentas de servicio) y guardarla como secret de Supabase, **nunca** en el repositorio:
   ```bash
   npx supabase secrets set FCM_SERVICE_ACCOUNT_B64="$(base64 -w0 cuenta-servicio.json)"
   ```
   Después, borrar el archivo local.
5. **Usuarios:** para que un correo pueda entrar debe existir en `professor` o `student` (ver `seed.sql`). En su primer inicio de sesión, un trigger lo vincula con su cuenta de Supabase Auth.

Para volver a los datos de ejemplo, vaciar las tablas de datos y volver a ejecutar `seed.sql`. Es idempotente y al final vuelve a vincular las cuentas que ya iniciaron sesión.

---

## Pruebas

### Automáticas
- **Unitarias:** `./gradlew testDebugUnitTest`, 27 pruebas. Cubren:
  - filtros, búsqueda y agrupación del muro;
  - fechas en la zona del teléfono;
  - destinatarios («Para ti y …») y formato de nombres;
  - clasificación de errores del Worker;
  - cálculo de semestres.
- **Instrumentadas:** `./gradlew connectedDebugAndroidTest`. Cubren los DAOs de Room en memoria, incluido el aislamiento por cuenta, y las migraciones 2→3 y 3→4 conservando notificaciones, borradores y pendientes.
- **Backend:** RLS y publicación idempotente verificadas con consultas contra la base.

### Manuales en dispositivo

Se probaron en un emulador y en un teléfono físico, con varias cuentas a la vez:

| Prueba | Resultado |
|---|---|
| El docente publica en un dispositivo y el estudiante, con el muro abierto en otro, lo ve aparecer arriba sin recargar | Aprobado |
| Privado para 2 estudiantes: les llega a los dos y no a un tercer estudiante del mismo curso, ni por Realtime ni por notificación | Aprobado |
| Un estudiante no destinatario no ve ninguno de los privados de sus cursos | Aprobado |
| Comentarios de otros usuarios aparecen solos, abajo y en orden | Aprobado |
| Notificación con la app abierta y con la app cerrada (quitada de recientes): resumen recortado; al tocarla abre ese anuncio | Aprobado |
| Modo avión → Publicar → cerrar la app → reconectar: se envía solo y una sola vez | Aprobado |
| Borrador recuperado tras cerrar la app; nunca se publica solo | Aprobado |
| Cerrar sesión borra el token del dispositivo | Aprobado |

No se puede forzar a mano un corte de red justo mientras el servidor responde. Ese caso lo cubre el diseño: el `client_uuid` es único y el reintento recibe el anuncio existente.

---

## Lista de verificación del enunciado

| # | Criterio | Dónde | Estado |
|---|---|---|---|
| 1 | Crear anuncios públicos y privados | `screen/post/nuevo/`, `service-post-add`, `service-post-private-add` | ✅ |
| 2 | Muro de anuncios del docente | `screen/post/PostScreen*`, `domain/muro/` | ✅ |
| 3 | Comentarios del docente | `screen/post/PostComment*` | ✅ |
| 4 | Muro de anuncios del estudiante | mismo muro, navegación por rol | ✅ |
| 5 | Comentarios del estudiante | `PostCommentScreen`, `service-comment-add` (respeta `allow_comments`) | ✅ |
| 6 | Visualización de cursos registrados | `screen/course/StudentCourseScreen` | ✅ |
| 7 | Actualización automática del muro | `RealtimeDataSource`, `PostRepositoryImpl` → Room | ✅ (2 dispositivos) |
| 8 | Guardado automático de borradores | `NuevoAnuncioViewModel`, tabla `drafts` | ✅ |
| 9 | Envío de anuncios sin conexión | tabla `pending_post`, `EnvioScheduler` | ✅ |
| 10 | Reintento automático de anuncios pendientes | `PublicarAnuncioWorker` (WorkManager) | ✅ |
| 11 | Prevención de publicaciones duplicadas | `client_uuid UNIQUE` + `ON CONFLICT` | ✅ |
| 12 | Actualización automática de comentarios | canal Realtime por `post_id` | ✅ (2 dispositivos) |
| 13 | Liberación de recursos al salir de comentarios | `removeChannel` en `finally` (log en Logcat) | ✅ |
| 14 | Descarga de anuncios después del inicio de sesión | `service-posts`, filtrado en el servidor | ✅ |
| 15 | Descarga de comentarios al ingresar a su interfaz | `service-post-comments` al abrir el anuncio | ✅ |
| 16 | Notificaciones de nuevos anuncios | `_shared/fcm.ts`, `MiFirebaseService` | ✅ (app cerrada, 2 dispositivos) |
| 17 | Notificaciones con título y resumen | resumen de unos 100 caracteres, sin contenido completo | ✅ |
| 18 | Navegación al anuncio desde la notificación | `post_id` en el Intent, `onNewIntent` | ✅ |
| 19 | Buenas prácticas y mecanismos técnicos | ver [Mecanismos técnicos](#mecanismos-técnicos) | ✅ |

---

## Estructura del repositorio

```
AlertaUNI/                 app Android (Kotlin, Compose, Hilt, Room, WorkManager, supabase-kt, Firebase Messaging)
  app/src/main/java/com/erns/alertauni/
    screen/                pantallas y ViewModels (login, post, course, contact…)
    domain/                lógica del muro, destinatarios, nombres, sesión
    data/                  Room (local), Edge Functions y Realtime (remote), repositorios
    sync/                  WorkManager: envío de pendientes y registro del token
    services/              FCM y notificaciones
  app/src/test/            pruebas unitarias
  app/src/androidTest/     DAOs y migraciones de Room
Backend/supabase/
  migrations/              esquema, vínculo de cuentas, RLS, vistas/RPC, Realtime, permisos
  functions/               18 Edge Functions (service-*) y _shared (auth, respuestas, FCM, posts)
  seed.sql                 docentes, estudiantes, cursos, matrículas, anuncios y comentarios de ejemplo
  config.toml
Docs/                      diagrama de base de datos (Mermaid + PNG)
```
