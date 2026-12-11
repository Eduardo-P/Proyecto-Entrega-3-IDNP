# AlertaUNI — Proyecto Integrador Parte 3 (IDNP, UNSA)

Aplicación Android para que los **docentes** publiquen anuncios (públicos para un curso o privados para uno o varios estudiantes) y los **estudiantes** los reciban, los comenten y vean sus cursos.

Esta entrega conecta la app a un **backend real en Supabase** e incorpora lo que pide el enunciado:
- muro y comentarios en **tiempo real**;
- **borradores automáticos**;
- **envío sin conexión** con reintentos y sin duplicados;
- **notificaciones push** con Firebase Cloud Messaging.

| | |
|---|---|
| **APK** | [Releases → v1.3.3](https://github.com/Eduardo-P/Proyecto-Entrega-3-IDNP/releases/tag/v1.3.3) (`AlertaUNI.apk`) |
| **Cuentas de prueba** | Docente `esuarezlo@unsa.edu.pe` · Estudiante `esuarezlo@gmail.com` (inicio de sesión con Google) |
| **Diagrama de base de datos** | [`Docs/base_de_datos.png`](Docs/base_de_datos.png) · fuente [`Docs/base_de_datos.mmd`](Docs/base_de_datos.mmd) |

## Grupo A4

| Integrante | Correo |
|---|---|
| Choquehuanca Zapana, Hernan Andy | `hchoquehuancaz@unsa.edu.pe` |
| Portugal Portugal, Eduardo Sebastian | `eportugalpor@unsa.edu.pe` |
| Quispe Huaman, Rodrigo Ferdinand | `roquispehu@unsa.edu.pe` |
| Quispe Marca, Edysson Darwin | `equispemar@unsa.edu.pe` |
| Salas Aguilar, Juan Victor | `jsalasag@unsa.edu.pe` |

## Contenido

**Lo que pide el enunciado**
1. [Instalación](#1-instalación)
2. [Configuración](#2-configuración)
3. [Funcionalidades implementadas](#3-funcionalidades-implementadas)

**Documentación técnica**

4. [Cuentas de prueba y datos precargados](#4-cuentas-de-prueba-y-datos-precargados)
5. [Análisis del problema](#5-análisis-del-problema)
6. [Arquitectura](#6-arquitectura)
7. [Backend y base de datos](#7-backend-y-base-de-datos)
8. [Requisitos funcionales (3.1–3.6)](#8-requisitos-funcionales-3136)
9. [Buenas prácticas y mecanismos técnicos](#9-buenas-prácticas-y-mecanismos-técnicos)
10. [Pruebas](#10-pruebas)
11. [Lista de verificación del enunciado](#11-lista-de-verificación-del-enunciado)
12. [Limitaciones](#12-limitaciones)
13. [Estructura del repositorio](#13-estructura-del-repositorio)

---

## 1. Instalación

### Instalar el APK (para probar la app)
1. Descargar `AlertaUNI.apk` de la [Release v1.3.3](https://github.com/Eduardo-P/Proyecto-Entrega-3-IDNP/releases/tag/v1.3.3) en un teléfono o emulador **con Google Play**, Android 9 (API 28) o superior.
2. Abrirlo y aceptar «Instalar apps desconocidas». Si había una versión anterior instalada, conviene borrar antes los datos de la app.
3. Abrir AlertaUNI, pulsar **Iniciar sesión con Google** y elegir una de las [cuentas de prueba](#4-cuentas-de-prueba-y-datos-precargados). «Recordar cuenta» hace que la próxima vez entre directo.
4. En Android 13 o superior, **aceptar el permiso de notificaciones**.
5. En teléfonos Xiaomi, Huawei y similares, dejar la batería de AlertaUNI en «Sin restricciones», para que las notificaciones lleguen con la app cerrada.

El APK es de depuración y está firmado con la clave del equipo, que es la registrada en Google para el inicio de sesión. Usa el backend del equipo, así que no necesita ninguna configuración.

### Compilar desde el código
Requisitos: Android Studio con JDK 17 o superior y Android SDK 36.

1. Clonar el repositorio:
   ```bash
   git clone https://github.com/Eduardo-P/Proyecto-Entrega-3-IDNP.git
   ```
2. Abrir la carpeta `AlertaUNI/` en Android Studio.
3. Hacer la [configuración](#2-configuración): colocar `google-services.json` y añadir las claves a `local.properties`.
4. Compilar e instalar desde Android Studio, o con `./gradlew assembleDebug`. El APK queda en `app/build/outputs/apk/debug/app-debug.apk`.

---

## 2. Configuración

Los archivos de configuración tienen claves, por eso **no están en git** y cada quien los coloca en su copia.

### 2.1 App Android (con el backend existente)

| Archivo | Qué poner |
|---|---|
| `AlertaUNI/app/google-services.json` | El archivo del proyecto Firebase del equipo, que se descarga de la consola de Firebase. |
| `AlertaUNI/local.properties` | Las líneas de [`local.properties.example`](AlertaUNI/local.properties.example). |

Las líneas de `local.properties` son:

```properties
supabase.url=https://<ref>.supabase.co
supabase.key=<clave anon del proyecto>     # es pública; la service_role NUNCA va en la app
google.webClientId=<id del cliente OAuth Web>.apps.googleusercontent.com
```

Gradle las expone a la app como `BuildConfig`. El inicio de sesión con Google solo funciona si la huella **SHA-1** de la clave que firma el APK está registrada en el cliente OAuth Android del proyecto de Google Cloud.

### 2.2 Backend propio desde cero (opcional)

Todo el backend está versionado en [`Backend/supabase/`](Backend/supabase), así que se puede reconstruir con [Node.js](https://nodejs.org) y la CLI de Supabase (`npx supabase`).

1. **Supabase:** crear un proyecto en supabase.com y, desde `Backend/`, ejecutar:
   ```bash
   npx supabase login
   npx supabase link --project-ref <ref>
   npx supabase db push --include-seed   # 10 migraciones + datos precargados (seed.sql)
   npx supabase functions deploy         # las 18 Edge Functions
   ```
2. **Firebase:** crear un proyecto, registrar la app Android `com.erns.alertauni.a4` con su SHA-1 y descargar `google-services.json`.
3. **Google Sign-In:** en el proyecto de Google Cloud que crea Firebase:
   - configurar la pantalla de consentimiento OAuth, añadiendo los correos de prueba o publicándola;
   - crear un cliente OAuth **Web** y uno **Android** (paquete + SHA-1);
   - en Supabase → Authentication → Providers → Google, habilitar Google con el cliente Web.
4. **Notificaciones (FCM):** generar una clave de cuenta de servicio en Firebase (Configuración → Cuentas de servicio) y guardarla como **secret de Supabase**, nunca en el repositorio. Después, borrar el archivo local.
   ```bash
   npx supabase secrets set FCM_SERVICE_ACCOUNT_B64="$(base64 -w0 cuenta-servicio.json)"
   ```
5. **Usuarios:** solo pueden entrar los correos que existen en `professor` o `student` (ver [`seed.sql`](Backend/supabase/seed.sql)). En su primer inicio de sesión, un trigger los vincula con su cuenta de Supabase Auth.
6. **Restablecer los datos de ejemplo:** vaciar las tablas de datos y volver a ejecutar `seed.sql`. Es idempotente y al final vuelve a vincular las cuentas que ya iniciaron sesión.

---

## 3. Funcionalidades implementadas

Las funcionalidades siguen el orden del enunciado. En cada interfaz van primero las que pide el enunciado y después las que agregó el equipo.

### 3.1 Interfaz del docente

#### a) Creación de anuncios públicos y privados (mejorada)
- Todo se hace en **un solo formulario**, que primero pregunta **¿A quién va dirigido?**: Público (todo el curso) o Privado.
- Se elige el curso, con su grupo y semestre, para no confundir dos grupos del mismo curso.
- En los privados se eligen **uno o varios estudiantes** en una hoja inferior. Esa hoja:
  - lista solo a los matriculados del curso;
  - permite buscar por nombre o código;
  - tiene casillas y «Seleccionar todos».

  Los elegidos se ven como chips que se pueden quitar.
- Se fijan la prioridad (**Alta / Media / Baja**), el título, el contenido (hasta 2000 caracteres) y si se permiten comentarios.
- El destinatario se confirma tres veces:
  - en el resumen («Lo recibirán 2 estudiantes: …»);
  - en el botón («Enviar a 2 estudiantes»);
  - en un diálogo de confirmación, solo en los privados.
- Los errores se marcan en línea en cada campo; el botón nunca «no hace nada».
- Un privado para varios estudiantes es **un solo anuncio**: todos ven a quiénes va y comparten el hilo de comentarios con el docente.

| Privado para 2 estudiantes | Selector múltiple | Confirmación | Validación en línea |
|:-:|:-:|:-:|:-:|
| <img src="Docs/capturas/c05_formulario_privado.png" width="190"> | <img src="Docs/capturas/c06_selector_varios.png" width="190"> | <img src="Docs/capturas/c07_confirmacion_privado.png" width="190"> | <img src="Docs/capturas/c08_validacion.png" width="190"> |

#### b) Visualización y gestión del muro de anuncios (mejorada)
- Los anuncios van del más reciente al más antiguo, agrupados por fecha (Hoy, Ayer, Esta semana…).
- Cada tarjeta muestra:
  - el acrónimo del curso;
  - el tipo: Público o Privado, con «Para: …»;
  - la prioridad, con una franja de color y un chip;
  - un resumen de 2 líneas, la fecha amigable y el número de comentarios, que se actualiza en vivo.
- **Búsqueda** por título o contenido, sin distinguir mayúsculas ni tildes, con resaltado y contador de resultados.
- **Filtros** por curso, tipo, prioridad y archivados, que se pueden combinar.
- El **menú ⋮** de cada anuncio permite ver comentarios, habilitar o deshabilitar comentarios y archivar. Archivar no pide confirmación: ofrece «Deshacer», y un archivado se puede restaurar. Todo se guarda en el servidor.

| Muro | Búsqueda | Menú ⋮ | Archivar y «Deshacer» |
|:-:|:-:|:-:|:-:|
| <img src="Docs/capturas/c01_muro_docente.png" width="190"> | <img src="Docs/capturas/c03_busqueda.png" width="190"> | <img src="Docs/capturas/c04_menu_acciones.png" width="190"> | <img src="Docs/capturas/c02_archivados_deshacer.png" width="190"> |

#### c) Consulta y publicación de comentarios
- Al tocar un anuncio se abre su pantalla: arriba el contenido completo y debajo un **hilo tipo chat**.
- Los comentarios van en orden cronológico, con lo nuevo abajo, y los de otros llegan en tiempo real.
- El docente comenta como cualquier participante. Sus mensajes van a la derecha, en verde.
- Desde el menú ⋮ puede **cerrar los comentarios**. Entonces nadie puede comentar, ni él mismo; los anteriores siguen visibles.

| Comentarios del docente |
|:-:|
| <img src="Docs/capturas/c12_comentarios_docente.png" width="190"> |

#### Otras funcionalidades del docente
- **Borradores automáticos** (requisito 3.2): lo que se escribe se guarda solo como borrador. La pantalla «Borradores» los lista para continuarlos o eliminarlos. Un borrador nunca se publica solo.
- **Envío sin conexión** (requisito 3.3): si no hay red al enviar, el anuncio queda en el muro como **«Pendiente de envío»** y se envía solo al volver la conexión, aunque la app esté cerrada.
- **Cursos que dicto** (agregada por el equipo, idea de la Parte 1):
  - cada grupo muestra su **código de clase**, que se puede copiar y compartir, y su número de estudiantes;
  - un interruptor **abre o cierra la matrícula**;
  - **Regenerar** crea un código nuevo e invalida el anterior.
- **Nuevo curso** (agregada): se elige uno del catálogo o se crea uno nuevo, con semestre (el actual o el siguiente), grupo (A–J) y tipo (Teoría, Práctica o Laboratorio). El servidor genera el código de clase.
- **Contactos**: sus estudiantes, por curso, con acceso a escribirles por correo. Desde la ficha de un estudiante se abre el formulario con ese estudiante ya elegido.

| Borradores | Pendiente de envío | Cursos que dicto | Nuevo curso | Contactos |
|:-:|:-:|:-:|:-:|:-:|
| <img src="Docs/capturas/c10_borradores.png" width="150"> | <img src="Docs/capturas/c11_pendiente_envio.png" width="150"> | <img src="Docs/capturas/c18_cursos_docente.png" width="150"> | <img src="Docs/capturas/c22_nuevo_curso.png" width="150"> | <img src="Docs/capturas/c21_contactos_docente.png" width="150"> |

### 3.2 Interfaz del estudiante

#### a) Visualización del muro de anuncios (mejorada)
- Muestra los anuncios **públicos de sus cursos** y los **privados dirigidos a él**. Los privados se marcan «Solo para ti» o, si van a varios, «Para ti y 1 más».
- Ningún otro estudiante ve esos privados; lo garantiza el servidor.
- Usa las mismas tarjetas que el docente, sin acciones de gestión.
- Tiene la misma búsqueda y los mismos filtros, menos el de archivados, porque el estudiante no ve los anuncios archivados.
- Se actualiza en tiempo real.

| Muro del estudiante |
|:-:|
| <img src="Docs/capturas/c14_muro_estudiante.png" width="190"> |

#### b) Consulta y publicación de comentarios
- Ve el hilo del anuncio y puede **publicar** en tiempo real. Sus mensajes van a la derecha.
- En un privado para varios, todos los destinatarios comparten el hilo con el docente.
- Si el docente cerró los comentarios, la caja de texto aparece **bloqueada** con un candado y la explicación «El docente cerró los comentarios».

| Comenta en el hilo | Comentarios cerrados |
|:-:|:-:|
| <img src="Docs/capturas/c15_comentarios_estudiante.png" width="190"> | <img src="Docs/capturas/c13_comentarios_cerrados.png" width="190"> |

#### c) Lista de cursos en los que está registrado
«Mis cursos» lista los cursos en los que está matriculado, con tipo, grupo, semestre, docente y el correo del docente.

| Mis cursos |
|:-:|
| <img src="Docs/capturas/c16_cursos_estudiante.png" width="190"> |

#### Otras funcionalidades del estudiante
- **Unirme a un curso** (agregada, idea de la Parte 1): busca un curso por código de clase. El resultado es claro en cada caso: curso encontrado (con vista previa del curso y el docente), código inexistente, matrícula cerrada o ya inscrito. Al unirse, los anuncios del curso aparecen en su muro.
- **Mis docentes**: sus docentes con los cursos que le dictan y acceso a escribirles por correo.

| Unirse por código | Mis docentes |
|:-:|:-:|
| <img src="Docs/capturas/c17_unirse_curso.png" width="190"> | <img src="Docs/capturas/c25_contactos_estudiante.png" width="190"> |

### 3.3 Ambos roles

#### Notificaciones de nuevos anuncios (requisito 3.6)
- Llegan al docente y a los estudiantes cuando se publica un anuncio que les corresponde:
  - **público:** los matriculados del curso;
  - **privado:** solo los elegidos.
- Muestran el **curso, el título y un resumen breve**, nunca el contenido completo.
- Llegan **aunque la app esté cerrada**, y al tocarlas se abre **ese anuncio**.
- En Android 13 o superior, el permiso se pide después de iniciar sesión.

| Permiso (Android 13+) | Al tocarla se abre el anuncio |
|:-:|:-:|
| <img src="Docs/capturas/c20_permiso_notificaciones.png" width="190"> | <img src="Docs/capturas/c15_comentarios_estudiante.png" width="190"> |

Notificación recibida:

<img src="Docs/capturas/c19_notificacion.png" width="420">

#### Actualización automática y trabajo sin conexión (requisitos 3.1, 3.4 y 3.5)
- **Anuncios y comentarios nuevos aparecen solos**, sin recargar ni volver a descargar todo. Por ser en vivo, no se aprecia en una captura; se comprobó con dos dispositivos (ver [Pruebas](#10-pruebas)).
- **Solo se descarga lo necesario:** tras iniciar sesión, los anuncios del usuario; los comentarios, solo al abrir un anuncio.
- **Sin conexión:** el muro guardado se puede consultar y lo enviado sale solo al volver la red (ver la captura «Pendiente de envío» arriba).

#### Sesión
- Con **«Recordar cuenta»**, la app entra directo al abrirse, incluso sin red.
- Tocando el nombre en la cabecera se ve el correo y se puede **cerrar sesión**, con confirmación. Al cerrar sesión, el teléfono deja de recibir las notificaciones de esa cuenta.

| Menú de la cuenta | Cerrar sesión |
|:-:|:-:|
| <img src="Docs/capturas/c23_menu_cuenta.png" width="190"> | <img src="Docs/capturas/c24_cerrar_sesion.png" width="190"> |

---

## 4. Cuentas de prueba y datos precargados

| Rol | Correo | Qué tiene |
|---|---|---|
| Docente | `esuarezlo@unsa.edu.pe` | Dicta IDNP, ADA y EDA (grupo A, 2026B). 11 anuncios, 4 de ellos privados, con comentarios de ejemplo. |
| Estudiante | `esuarezlo@gmail.com` | Matriculado en IDNP-A y ADA-A (de esa docente), BD-A e IS2-A. Ve 6 anuncios públicos y 3 privados dirigidos a él; EDA no aparece porque no está matriculado. |

- **Sin registro de usuarios:** el enunciado indica que los estudiantes ya están en la base, así que solo pueden entrar los correos precargados. Cualquier otro ve «Cuenta no registrada».
- **El rol lo decide el servidor**, no la app: los correos `@unsa.edu.pe` son docentes y los `@gmail.com` son estudiantes.
- **Nombres:** los docentes llevan su nombre institucional. Cada estudiante toma el nombre de su cuenta de Google la primera vez que inicia sesión; hasta entonces la app muestra su correo, nunca un nombre inventado.
- **Más datos:** la base trae otros 5 docentes y 5 estudiantes del equipo, 9 cursos, 15 grupos dictados, 79 matrículas, 23 anuncios (7 privados, 1 archivado) y 16 comentarios. Ver [`seed.sql`](Backend/supabase/seed.sql).

---

## 5. Análisis del problema

### Necesidades y restricciones
- **El docente** necesita publicar sin perder lo que escribe, aunque cierre la app o se quede sin señal, y tener la certeza de **quién** recibirá cada anuncio.
- **El estudiante** necesita enterarse a tiempo de lo que le corresponde (los anuncios de sus cursos y los privados dirigidos a él) y poder responder.
- **Red intermitente:** en el campus la conexión se corta con frecuencia. Un envío no puede depender de que la pantalla siga abierta ni de que haya red justo en ese momento.
- **Privacidad:** un anuncio privado solo lo ven su autor y sus destinatarios. Ocultarlo en la interfaz no basta: la regla debe cumplirse en el servidor.
- **Batería y datos:** no consultar el servidor periódicamente (*polling*) ni descargar lo que la pantalla actual no necesita.

### Aplicaciones similares y lo que se tomó de ellas

| Aplicación | Lo que hace bien | Cómo se aplicó en AlertaUNI |
|---|---|---|
| Google Classroom | Un tablón por clase con lo más reciente arriba; el estudiante se une con un código. | Muro ordenado y agrupado por fecha. El estudiante se une con un código de clase que el docente puede abrir, cerrar o regenerar. |
| WhatsApp | Chat cronológico con lo nuevo abajo; un reloj marca lo que aún no se envía. | Comentarios tipo chat: lo nuevo abajo, desplazamiento automático y aviso «N nuevos». Los anuncios sin confirmar aparecen como «Pendiente de envío» con un reloj de arena. |
| Gmail (Android) | Lo enviado sin conexión queda en la bandeja de salida y sale solo al volver la red. | Tabla local de pendientes (*outbox*) que WorkManager envía cuando hay conexión, aunque la app esté cerrada. |
| Editores de documentos | Guardan solos mientras se escribe e indican «Guardado». | Borrador automático con `debounce` y el texto «Borrador guardado automáticamente · hora». |

### Decisión de alcance: un anuncio privado para varios estudiantes
Además de lo pedido, los privados pueden ir a **uno o varios estudiantes** del curso, por ejemplo a los integrantes de un grupo de proyecto.

Es **un solo anuncio**, no una copia por estudiante. Así:
- el docente ve una sola tarjeta;
- los destinatarios ven a quiénes va («Para ti y 1 más»);
- todos comparten un único hilo de comentarios.

Ningún otro estudiante del curso lo ve (ver [privacidad](#autenticación-y-privacidad-en-el-servidor)).

---

## 6. Arquitectura

La app usa **MVVM** con una sola Activity, Jetpack Compose y Hilt. La decisión central es que **Room es la fuente única de verdad del muro**:
- la interfaz solo observa Room;
- la descarga inicial, los eventos en tiempo real y las confirmaciones del envío en segundo plano **escriben** en Room;
- como resultado, nunca hay dos listas que se contradigan y el muro sigue disponible sin conexión.

```mermaid
flowchart LR
    UI["Compose<br/>screen/*"] -- eventos --> VM["ViewModel<br/>StateFlow"]
    VM -- estado --> UI
    VM --> REPO["Repositorios<br/>data/repository"]
    REPO --> ROOM[("Room v4<br/>muro_post · drafts · pending_post · notificaciones")]
    ROOM -- Flow --> VM
    REPO --> REMOTE["data/remote<br/>Edge Functions · Realtime"]
    REPO --> WM["WorkManager<br/>sync/*"]
    WM --> REMOTE
    REMOTE <--> SB[("Supabase<br/>Postgres + RLS · Auth · Realtime")]
    SB -- FCM HTTP v1 --> FCM["Firebase Cloud Messaging"]
    FCM --> SVC["MiFirebaseService"]
    SVC -- abre el anuncio --> UI
```

| Capa | Paquete | Contenido |
|---|---|---|
| UI | `screen/`, `ui/theme`, `navigation/` | Pantallas Compose sin lógica de negocio, tema y navegación por rol |
| Presentación | `screen/**/…ViewModel.kt` | ViewModels con Hilt que exponen `StateFlow` |
| Dominio | `domain/muro`, `domain/manager` | Filtros, búsqueda y agrupación del muro; destinatarios; nombres; sesión |
| Datos | `data/repository`, `data/local`, `data/remote` | Room, Edge Functions y canales Realtime |
| Segundo plano | `sync/` | Workers de envío de pendientes y de registro del token FCM |
| Servicios | `services/` | `MiFirebaseService`, canal y construcción de notificaciones |

| Tecnología | Uso |
|---|---|
| Jetpack Compose + Material 3 | Todas las pantallas |
| ViewModel + `StateFlow` | Estado de cada pantalla y separación entre interfaz y lógica |
| Room v4 (migraciones reales) | Muro, borradores y pendientes de envío, aislados por cuenta |
| DataStore | Sesión, rol, token FCM y caché de cursos y estudiantes para elegir destinatario sin red |
| WorkManager (`CoroutineWorker` + Hilt) | Envío de pendientes con reintentos y registro del token FCM |
| Supabase: Postgres + RLS | Base de datos, con la privacidad aplicada en el servidor |
| Supabase: Edge Functions (TypeScript) | 18 servicios (publicar, archivar, comentarios, cursos, token…) |
| Supabase: Realtime | Anuncios y comentarios por websocket |
| Supabase Auth + Google | Inicio de sesión; la cuenta se vincula por correo con la fila precargada |
| Firebase Cloud Messaging (API HTTP v1) | Notificaciones de anuncios nuevos, también con la app cerrada |

---

## 7. Backend y base de datos

El backend se creó desde cero a partir de lo que la app base esperaba. Todo está en [`Backend/supabase/`](Backend/supabase):
- 10 migraciones SQL;
- `seed.sql`;
- 18 Edge Functions.

Los secretos (la cuenta de servicio de Firebase y la `service_role`) se guardan como *secrets* de Supabase y nunca se suben al repositorio.

### Diagrama de base de datos

![Diagrama ER](Docs/base_de_datos.png)

| Tabla | Para qué |
|---|---|
| `professor`, `student`, `user_profile` | Docentes y estudiantes precargados, vinculados por correo con su cuenta de Supabase Auth |
| `course`, `course_catalog` | Curso (nombre, acrónimo) y grupo dictado (semestre, grupo A–Z, tipo, docente, código de clase, matrícula abierta) |
| `student_enrollment` | Matrículas |
| `post` | Anuncios. Nuevo en esta entrega: `priority` (1 alta, 2 media, 3 baja), `archived_at`, `client_uuid UNIQUE` |
| `post_receiver` | **Nueva.** Destinatarios de un privado (uno o varios) |
| `comment` | Comentarios; solo se aceptan si el anuncio tiene `allow_comments = true` |
| `device_token` | **Nueva.** Tokens FCM de docentes y estudiantes, varios dispositivos por usuario |

Todas las claves foráneas están declaradas.

### Servicios (Edge Functions)

| Función | Qué hace |
|---|---|
| `service-posts`, `service-post-get` | Muro del usuario (con `since` para traer solo lo nuevo) y un anuncio por id (para tiempo real y notificaciones) |
| `service-post-add`, `service-post-private-add` | Publican de forma idempotente (`client_uuid`) con la RPC `publicar_post` y envían FCM a quien corresponde |
| `service-post-archive`, `service-post-comments` | Archivan o restauran un anuncio; habilitan o deshabilitan sus comentarios |
| `service-comments`, `service-comment-add` | Listan los comentarios de un anuncio y publican uno (rechazan con `COMMENTS_DISABLED` si están cerrados) |
| `service-device-token` | Registra, reasigna o elimina el token FCM del dispositivo |
| `service-check-profile` | Comprueba que la cuenta de Google esté precargada y devuelve el rol |
| `service-course-catalog`, `service-course-student`, `service-student-enrollment` | Cursos del docente, estudiantes de un curso y cursos del estudiante |
| `service-find-course-catalog`, `service-course-enroll` | Buscar un curso por código de clase y matricularse |
| `service-course-list`, `service-course-create`, `service-course-code` | El docente crea cursos y gestiona el código de clase |

### Autenticación y privacidad en el servidor
El inicio de sesión es con Google mediante Supabase Auth.

Los usuarios están precargados, pero su id de Auth no existe hasta que entran por primera vez. Por eso un **trigger** sobre `auth.users` busca la fila precargada con el mismo correo y le asigna ese id. Desde entonces, todas las políticas usan `auth.uid()`.

La **privacidad** se garantiza con **Row Level Security** en todas las tablas, y Postgres la aplica a toda vía de acceso: Edge Functions, API y Realtime. Un anuncio solo lo pueden leer:
- su autor;
- los estudiantes que figuran en `post_receiver`;
- si es público, los matriculados en su curso.

Las comprobaciones que cruzan tablas se hacen con funciones `SECURITY DEFINER` del esquema `private`, para evitar recursión entre políticas.

### Publicación idempotente y atómica
El teléfono genera un `client_uuid` al pulsar Enviar y lo repite en cada reintento. En el servidor, `post.client_uuid` es `UNIQUE`.

Si la red se corta después de que el servidor guardó el anuncio, pero antes de que llegue la respuesta, el reintento no crea otra fila: devuelve la existente y no vuelve a notificar.

El anuncio y sus destinatarios se insertan en la **misma transacción**, así Realtime nunca emite un privado sin destinatarios.

```sql
-- Núcleo de la RPC publicar_post (simplificado)
insert into public.post (client_uuid, course_catalog_id, title, content,
                         priority, allow_comments, is_private, author_id)
values (p_client_uuid, p_course_catalog_id, p_title, p_content,
        p_priority, p_allow_comments, cardinality(p_receivers) > 0, auth.uid())
on conflict (client_uuid) do nothing
returning post_id into v_post_id;

if v_post_id is null then              -- reintento: ya existía
  select post_id into v_post_id from public.post where client_uuid = p_client_uuid;
  return query select v_post_id, true; -- es_duplicado = true
  return;
end if;

insert into public.post_receiver (post_id, student_id)   -- misma transacción
select v_post_id, unnest(p_receivers);                   -- la RLS exige que estén matriculados
```

---

## 8. Requisitos funcionales (3.1–3.6)

Cada apartado sigue el orden de los requisitos 3.1 a 3.6 del enunciado y tiene tres partes:
- **Qué pide** el enunciado;
- **Cómo se cumple**;
- **Evidencia**: capturas y líneas reales del registro de la app (Logcat), tomadas del emulador contra el backend real.

### 3.1 Actualización del muro

> **Qué pide:** los anuncios más recientes primero. Si llega un anuncio nuevo con el muro abierto, se incorpora automáticamente sin volver a descargar todos. La interfaz se actualiza sola mediante estados observables.

**Cómo se cumple**
- **Al entrar**, se descarga el muro una sola vez y se guarda en Room. La interfaz observa Room como un `Flow` ordenado del más reciente al más antiguo.
- **Con el muro abierto**, un canal de **Supabase Realtime** recibe cada `INSERT` o `UPDATE` de `post`. La RLS hace que solo lleguen los que corresponden al usuario.
- **Ante un anuncio nuevo**, se pide **solo ese** anuncio (`service-post-get`) y se guarda en Room con *upsert*. La lista se recompone sola, sin volver a descargarla toda.
- **Comentarios nuevos:** actualizan de la misma forma el contador de la tarjeta.
- **Desplazamiento:** si el usuario estaba arriba, la lista se mueve para mostrar el anuncio nuevo; si estaba leyendo más abajo, no se le mueve.
- **Reconexión:** si el canal se cae (sin red, o tras un rato fuera del muro), al volver a suscribirse se hace una única puesta al día para recuperar lo perdido.

**Evidencia.** Con el muro del estudiante abierto, se insertó un anuncio en el servidor. Apareció arriba, marcado «Ahora», sin recargar ni deslizar. Después, al llegar un comentario a ese anuncio, su contador pasó a «1 comentario».

| Antes | Llega el anuncio nuevo | Llega un comentario |
|:-:|:-:|:-:|
| <img src="Docs/capturas/c26_muro_antes.png" width="190"> | <img src="Docs/capturas/c27_muro_despues.png" width="190"> | <img src="Docs/capturas/c28_contador_en_vivo.png" width="190"> |

```text
D/Realtime:       Canal 'muro' suscrito
D/PostRepository: Muro descargado: 15 anuncios para la cuenta        ← una sola descarga completa
D/PostRepository: Realtime: anuncio 25 incorporado al muro           ← solo el nuevo
D/PostRepository: Realtime: contador de comentarios del anuncio 25 actualizado
```

También se comprobó con dos dispositivos: el docente publicó en uno y el anuncio apareció solo en el muro del estudiante en el otro (ver [Pruebas](#10-pruebas)).

### 3.2 Borradores automáticos

> **Qué pide:** mientras el docente redacta y aún no envía, el contenido se guarda automáticamente como borrador. Si abandona la interfaz o cierra la app, puede recuperarlo. Los borradores no se publican automáticamente.

**Cómo se cumple**
- **Cuándo se guarda:** en la tabla `drafts` de Room, 1,2 s después de la última pulsación (`debounce`). También se guarda al salir de la app (`ON_STOP`) o al pulsar Atrás.
- **Cómo se ve:** la pantalla indica «Borrador guardado automáticamente · hora».
- **Cómo se recupera:** al volver a abrir el formulario se ofrece recuperar el borrador. La pantalla «Borradores» lista todos los guardados para continuarlos o eliminarlos.
- **Nunca se publica solo:** la única vía para publicar es el botón Enviar. Al pulsarlo, el borrador se elimina en la misma transacción que crea el pendiente.

**Evidencia**

| Guardado automático (arriba) | Pantalla «Borradores» |
|:-:|:-:|
| <img src="Docs/capturas/c05_formulario_privado.png" width="190"> | <img src="Docs/capturas/c10_borradores.png" width="190"> |

```text
D/NuevoAnuncioVM: Borrador 9 guardado automáticamente     ← al dejar de escribir el título
D/NuevoAnuncioVM: Borrador 9 guardado automáticamente     ← al dejar de escribir el contenido (mismo borrador)
```

### 3.3 Envío sin conexión

> **Qué pide:** al presionar Enviar, el anuncio se guarda localmente y queda pendiente si no hay Internet. Se reintenta automáticamente al volver la conexión, incluso si el docente cerró la app. El estado se actualiza al confirmar el servidor, sin publicaciones duplicadas. Hay que diferenciar borrador de pendiente.

**Cómo se cumple**
- **Al pulsar Enviar**, el anuncio se guarda en la tabla `pending_post` con estado `PENDIENTE` y un `client_uuid` generado en el teléfono. Se programa un trabajo de **WorkManager**:
  - con la restricción `NetworkType.CONNECTED`;
  - con un trabajo único por `client_uuid` (`enqueueUniqueWork`, `KEEP`);
  - con espera exponencial entre reintentos (15 s, 30 s, 60 s…).
- **Cuándo se envía:** WorkManager persiste la solicitud, así que el envío ocurre al volver la red aunque el docente haya salido de la pantalla o cerrado la app.
- **Estados:** `PENDIENTE` → `ENVIANDO` → `ENVIADO`. Si el servidor lo rechaza definitivamente, queda en `ERROR`, con el motivo y la opción «Reintentar».
- **Cómo se ve:** mientras no se confirma, aparece arriba del muro con reloj de arena, borde punteado y el texto «Se enviará solo cuando haya conexión, aunque cierres la app».
- **Sin duplicados:** `post.client_uuid` es único en el servidor y el reintento recibe el anuncio existente ([ver la RPC](#publicación-idempotente-y-atómica)). En Room se hace *upsert* por (cuenta, `post_id`).

| | Borrador | Pendiente de envío |
|---|---|---|
| Qué es | Aún no se pulsó Enviar | Se pulsó Enviar y el servidor aún no confirma |
| Dónde se guarda | Tabla `drafts` | Tabla `pending_post` |
| Dónde se ve | Pantalla «Borradores» | Tarjeta «Pendiente de envío» en el muro |
| Cómo sale | Al pulsar Enviar o al descartarlo | Al confirmarse (`ENVIADO`) |

**Evidencia.** Se activó el modo avión, se pulsó Enviar, se envió la app a segundo plano y se desactivó el modo avión:

| Pendiente de envío (sin red) |
|:-:|
| <img src="Docs/capturas/c11_pendiente_envio.png" width="190"> |

```text
D/PostRepository:        Anuncio en cola como pendiente: fd2e74ca-…   ← se pulsó Enviar sin red
D/PublicarAnuncioWorker: Intento #1 de enviar fd2e74ca-…              ← volvió la red: WorkManager lo ejecuta
D/PublicadorPendientes:  Confirmado fd2e74ca-… → post 26 (duplicado=false)
```

También se probó con la app cerrada (quitada de recientes): el anuncio se envió solo al volver la red, una sola vez.

### 3.4 Comentarios en tiempo real

> **Qué pide:** con los comentarios abiertos, los nuevos aparecen sin volver a descargar toda la lista, en orden cronológico y con los nuevos abajo (como WhatsApp). Al salir se liberan los recursos de las suscripciones.

**Cómo se cumple**
- **Carga y canal:** al entrar a un anuncio se descargan sus comentarios. Después, un canal Realtime filtrado por `post_id` añade cada comentario nuevo en orden cronológico, con lo nuevo abajo:
  - si el usuario estaba viendo el final, la lista baja sola;
  - si estaba leyendo arriba, aparece el botón «N nuevos».
- **Comentario propio:** llega dos veces (la respuesta del servicio y el evento), pero se guarda por id y se muestra una sola vez.
- **Teclado:** al abrirlo, la lista se desplaza para que no tape los últimos comentarios.
- **Comentarios cerrados:** nadie puede comentar. El servidor lo valida y la app bloquea la entrada con una explicación.
- **Liberación al salir:** el canal se libera con `removeChannel` en un bloque `finally`, aunque la salida sea inesperada.

**Evidencia.** Con los comentarios abiertos, llegó un comentario nuevo y apareció abajo sin recargar. Al pulsar Volver, el canal se liberó:

| Comentario recibido en vivo | Comentarios del estudiante | Comentarios cerrados |
|:-:|:-:|:-:|
| <img src="Docs/capturas/c29_comentario_en_vivo.png" width="190"> | <img src="Docs/capturas/c15_comentarios_estudiante.png" width="190"> | <img src="Docs/capturas/c13_comentarios_cerrados.png" width="190"> |

```text
D/Realtime:         Canal 'comentarios-25' suscrito                ← al entrar
D/CommentViewModel: Realtime: comentario 20 recibido               ← llega solo, sin redescargar
D/Realtime:         Canal 'comentarios-25' liberado (removeChannel)  ← al pulsar Volver
```

También se comprobó con dos dispositivos: el comentario de otro usuario apareció solo, abajo y en orden.

### 3.5 Descarga de información

> **Qué pide:** tras iniciar sesión se descargan los anuncios que corresponden al usuario. Los comentarios de un anuncio se descargan solo al entrar a su interfaz. Evitar descargar información innecesaria.

**Cómo se cumple**
- Tras iniciar sesión **solo se descargan los anuncios del usuario**: el servidor filtra con RLS los privados ajenos y los de cursos en los que no está.
- Después solo se piden los posteriores al más reciente guardado (`since`) o el anuncio que cambió.
- Los comentarios **no** se descargan con el muro ni se guardan en Room: se piden únicamente al entrar a su pantalla. Su canal existe solo mientras esa pantalla está abierta.
- Los cursos y estudiantes se guardan en una caché pequeña en DataStore, para elegir destinatario sin conexión.

**Evidencia.** Al abrir la app como el estudiante `eduardoportugalxd369`:
- se descargaron 15 anuncios: los públicos activos de sus cursos;
- no se descargó ninguno de los 7 privados de esos cursos, porque no es destinatario de ninguno;
- no se descargó el archivado;
- no se descargó ningún comentario hasta abrir un anuncio.

```text
D/LoginViewModel: Sesión recordada: se entra sin elegir la cuenta
D/Realtime:       Canal 'muro' suscrito
D/PostRepository: Muro descargado: 15 anuncios para la cuenta     ← solo lo suyo, una vez
…
D/Realtime:       Canal 'comentarios-25' suscrito                ← los comentarios, solo al abrir el anuncio
```

| Muro del estudiante (solo sus anuncios) |
|:-:|
| <img src="Docs/capturas/c14_muro_estudiante.png" width="190"> |

### 3.6 Notificaciones de nuevos anuncios

> **Qué pide:** el docente y los estudiantes reciben una notificación cuando se publica un anuncio que les corresponde, con título y resumen breve (sin el contenido completo ni adjuntos). Al seleccionarla se abre la app en ese anuncio. Debe recibirse aunque la app no esté abierta. Usar FCM.

**Cómo se cumple**
- **Destinatarios:** al publicarse un anuncio, la Edge Function envía FCM con la API HTTP v1 a los tokens de `device_token` que correspondan:
  - **público:** los matriculados del curso y el docente;
  - **privado:** solo los estudiantes elegidos y el docente.
- **Contenido:** el título es «CURSO · título», con un resumen de unos 100 caracteres cortado en una palabra, y el `post_id`. Nunca lleva el contenido completo ni adjuntos.
- **Con la app cerrada:** el mensaje combina un bloque `notification` y un bloque `data`, con prioridad alta y el canal `anuncios`. Así Android lo muestra sin ejecutar código de la app.
- **Al tocarla:** `MainActivity` recibe el `post_id` (en `onCreate` o en `onNewIntent`) y abre ese anuncio, aunque antes deba pasar por el inicio de sesión.
- **Token y permiso:** el token se registra con un Worker al iniciar sesión y en `onNewToken`, y se borra al cerrar sesión. El permiso `POST_NOTIFICATIONS` se pide después del inicio de sesión.

**Evidencia.** Notificación del anuncio privado «Grupo del proyecto final»: muestra el curso, el título y el resumen recortado. Al tocarla se abre ese anuncio.

| Permiso (Android 13+) | Al tocarla se abre ese anuncio |
|:-:|:-:|
| <img src="Docs/capturas/c20_permiso_notificaciones.png" width="190"> | <img src="Docs/capturas/c15_comentarios_estudiante.png" width="190"> |

<img src="Docs/capturas/c19_notificacion.png" width="420">

También se comprobó con dos dispositivos:
- la notificación llegó al estudiante con la app cerrada y quitada de recientes;
- de un anuncio de 174 caracteres llegó solo un resumen;
- al tocarla se abrió ese anuncio;
- en un privado para 2 estudiantes, avisó solo a los elegidos.

---

## 9. Buenas prácticas y mecanismos técnicos

### ViewModel y estado observable
- **Un estado por pantalla:** cada pantalla expone un único `StateFlow`. Por ejemplo, el muro usa `MuroUiState`: Cargando, Error, Muro vacío, Sin resultados o Contenido. Se construye con `combine` a partir del muro (Room), los pendientes, la sincronización y los filtros, y la pantalla lo dibuja con un `when`. Así es imposible mostrar «lista vacía» mientras se carga.
- **Recolección ligada al ciclo de vida:** la pantalla recoge el estado con `collectAsStateWithLifecycle()`. El ViewModel lo comparte con `stateIn(viewModelScope, WhileSubscribed(5_000))`. Así se detienen las consultas y el canal cuando nadie mira, pero sobreviven a una rotación.
- **Eventos de un solo uso:** navegar o mostrar un *snackbar* va por un `Channel`. Con un `StateFlow` se repetirían al rotar.
- **Acciones optimistas:** archivar y habilitar o deshabilitar comentarios cambian la tarjeta al instante y se revierten si el servidor falla.

```kotlin
val uiState: StateFlow<MuroUiState> = channelFlow {
    launch { enVivo.collect {} }        // canal realtime: vive mientras se observe
    estado.collect { send(it) }         // combine(muro, pendientes, sync, filtro)
}.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), MuroUiState.Cargando)
```

### Side Effects

| Efecto (key) | Dónde | Por qué ese y no otro |
|---|---|---|
| `DisposableEffect(lifecycleOwner)` | `NuevoAnuncioScreen`: guarda el borrador en `ON_STOP` | Registra un observador del ciclo de vida que **hay que quitar**. `onDispose` lo garantiza; con `LaunchedEffect` el observador quedaría vivo (fuga). |
| `DisposableEffect(Unit)` | `MainMenuScreen`: restaura los iconos de la barra de estado al cerrar sesión | Deshacer un cambio sobre la ventana al salir de la pantalla. |
| `LaunchedEffect(comentarios.size)` | `PostCommentScreen`: baja al último comentario o muestra «N nuevos» | Necesita una corrutina para el desplazamiento animado. Corre una vez por cada cambio de tamaño, no en cada recomposición. |
| `LaunchedEffect(estado)` + `snapshotFlow` | `PostCommentScreen`: acompaña al teclado para que no tape los últimos comentarios | Convierte la altura visible de la lista en un `Flow`. `scrollBy` es `suspend`. |
| `LaunchedEffect(resaltado)` | `PostScreen`: lleva al anuncio recién enviado y lo resalta 6 s | Si llega otro envío, la key cambia: se cancela la corrutina anterior y empieza otra. |
| `LaunchedEffect(id de la notificación)` | `MainMenuScreen`: navega al anuncio tocado en la notificación | Si llega otra notificación, la key cambia y se navega a la nueva. |
| `LaunchedEffect` + `snapshotFlow` | Muro: detecta que llegó un anuncio arriba | Reacciona solo cuando cambia el estado de la lista. |
| `SideEffect` | `PostScreen`: entrega la acción del FAB al `Scaffold` padre | Sincroniza un valor con un objeto externo tras cada composición confirmada. No hay nada que suspender ni que liberar. |

```kotlin
// Borrador al salir de la app: registrar y liberar el observador
DisposableEffect(lifecycleOwner) {
    val obs = LifecycleEventObserver { _, e ->
        if (e == Lifecycle.Event.ON_STOP) viewModel.guardarAhora()
    }
    lifecycleOwner.lifecycle.addObserver(obs)
    onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
}
```

### Coroutines y Dispatchers
- **Funciones `suspend`:** toda operación lenta lo es, así que mientras espera no bloquea el hilo principal.
- **Alcances:** `viewModelScope` para las operaciones de pantalla y el del `CoroutineWorker` para el trabajo en segundo plano. No se usa `GlobalScope`.
- **`Dispatchers.IO`**, inyectado con Hilt, para Room y la red, que pasan casi todo el tiempo esperando.
- **`Dispatchers.Default`**, con `flowOn`, para normalizar tildes, buscar, filtrar y agrupar el muro, que es cálculo de CPU.
- **`Mutex`:** impide que un guardado tardío del borrador ocurra después de Enviar y lo «resucite».
- **`withContext(NonCancellable)`:** protege las escrituras que deben completarse aunque la corrutina se cancele, como liberar un canal o devolver un pendiente a `PENDIENTE`.

```kotlin
// Canal realtime como Flow: la liberación está garantizada al cancelarse
try {
    withTimeoutOrNull(15_000) { canal.subscribe(blockUntilSubscribed = true) }
        ?: throw IllegalStateException("sin confirmación de suscripción")
    send(Suscrito); awaitCancellation()
} finally {
    withContext(NonCancellable) {
        supabaseClient.realtime.removeChannel(canal)
        Log.d(TAG, "Canal '$nombre' liberado (removeChannel)")
    }
}
```

### Tareas en segundo plano y WorkManager
- **Por qué no una corrutina:** una corrutina del ViewModel muere con el ViewModel, y siempre muere si el sistema cierra el proceso. No sirve para «reintentar aunque se cierre la app».
- **Por qué WorkManager:** **persiste** la solicitud, espera la red y, si hace falta, crea un proceso nuevo solo para ejecutarla.
- **Por qué no un servicio en primer plano:** exige una notificación permanente y no espera la red por sí solo.
- **Los dos Workers** usan Hilt (`@HiltWorker`):
  - `PublicarAnuncioWorker` envía los pendientes;
  - `RegistrarTokenWorker` registra el token FCM.

```kotlin
val request = OneTimeWorkRequestBuilder<PublicarAnuncioWorker>()
    .setConstraints(Constraints.Builder()
        .setRequiredNetworkType(NetworkType.CONNECTED).build())
    .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.SECONDS)
    .setInputData(workDataOf(KEY_CLIENT_UUID to clientUuid))
    .build()
WorkManager.getInstance(context)
    .enqueueUniqueWork("publicar_anuncio_$clientUuid", ExistingWorkPolicy.KEEP, request)
```

> **Error real encontrado y corregido:** si la red volvía con la app minimizada, la sesión de Supabase quedaba en carga y el Worker esperaba para siempre. Ahora la espera tiene un límite de 3 s; si se agota, la sesión se recarga desde el almacenamiento. Toda espera en segundo plano necesita un límite de tiempo.

### Almacenamiento local

| Tabla de Room | Qué guarda | Cuándo entra | Cuándo sale |
|---|---|---|---|
| `muro_post` | Anuncios publicados y confirmados | Descarga, evento en tiempo real o confirmación del Worker | Cuando una descarga completa ya no lo trae |
| `drafts` | Borradores: aún no se pulsó Enviar | Guardado automático mientras se escribe | Al pulsar Enviar o al descartarlo |
| `pending_post` | Pendientes: se pulsó Enviar y el servidor aún no confirma | Al pulsar Enviar | Al confirmarse (`ENVIADO`) |

- **Por cuenta:** todas las consultas se filtran por la cuenta actual.
- **Migraciones reales, sin `fallbackToDestructiveMigration`:** la base local ya existía con la tabla `notificaciones` de la app base.
  - `2→3` creó las tablas del muro, los borradores y los pendientes;
  - `3→4` convirtió el destinatario único en una lista, para los privados a varios estudiantes.

  Ambas migraciones tienen pruebas instrumentadas.
- **DataStore:** guarda la sesión, el rol, el token FCM y la caché del catálogo. Son datos pequeños que se leen enteros, por lo que no justifican tablas.

---

## 10. Pruebas

### Automáticas
- **27 pruebas unitarias** (`./gradlew testDebugUnitTest`). Cubren:
  - búsqueda, filtros y agrupación del muro;
  - fechas en la zona del teléfono;
  - texto de destinatarios («Para ti y …») y formato de nombres;
  - clasificación de errores del Worker;
  - cálculo de semestres.
- **12 pruebas instrumentadas** (`./gradlew connectedDebugAndroidTest`). Cubren:
  - los DAOs, incluido el aislamiento por cuenta;
  - que confirmar dos veces no duplique en el muro;
  - las migraciones `2→3` y `3→4` conservando los datos.
- **Backend:** privacidad (RLS), idempotencia y atomicidad de `publicar_post`, verificadas con consultas contra la base.

### Manuales en dispositivo
Se hicieron en un emulador y en un teléfono físico contra el backend real, con varias cuentas a la vez:

| Prueba | Resultado |
|---|---|
| El docente publica en un dispositivo y el estudiante, con el muro abierto en otro, lo ve aparecer arriba sin recargar, una sola vez | Aprobado |
| Privado para 2 estudiantes: lo reciben los dos (muro y notificación) y no un tercer estudiante del mismo curso | Aprobado |
| Un estudiante no destinatario no ve ninguno de los privados de sus cursos | Aprobado |
| Los comentarios de otros usuarios aparecen solos, abajo y en orden | Aprobado |
| Notificación con la app abierta y con la app cerrada (quitada de recientes): resumen recortado; al tocarla abre ese anuncio | Aprobado |
| Modo avión → Enviar → cerrar la app → reconectar: se envía solo y una sola vez | Aprobado |
| Borrador recuperado tras forzar el cierre de la app; nunca se publica solo | Aprobado |
| Al salir de los comentarios se libera el canal (Logcat) | Aprobado |
| Cerrar sesión borra el token del dispositivo | Aprobado |

No se puede forzar a mano un corte de red justo mientras el servidor responde. Ese caso lo cubre el diseño: el `client_uuid` es único y el reintento recibe el anuncio existente.

---

## 11. Lista de verificación del enunciado

| # | Criterio | Dónde se implementa | Estado |
|---|---|---|---|
| 1 | Crear anuncios públicos y privados | `screen/post/nuevo/`, `service-post-add`, `service-post-private-add` | ✅ |
| 2 | Muro de anuncios del docente | `screen/post/PostScreen.kt`, `domain/muro/` | ✅ |
| 3 | Comentarios del docente | `screen/post/PostCommentScreen.kt` | ✅ |
| 4 | Muro de anuncios del estudiante | Mismo muro, navegación por rol; RLS en el servidor | ✅ |
| 5 | Comentarios del estudiante | `PostCommentScreen`, `service-comment-add` (respeta `allow_comments`) | ✅ |
| 6 | Visualización de cursos registrados | `screen/course/StudentCourseScreen.kt` | ✅ |
| 7 | Actualización automática del muro | `RealtimeDataSource`, `PostRepositoryImpl` → Room | ✅ |
| 8 | Guardado automático de borradores | `NuevoAnuncioViewModel`, tabla `drafts` | ✅ |
| 9 | Envío de anuncios sin conexión | Tabla `pending_post`, `EnvioScheduler` | ✅ |
| 10 | Reintento automático de anuncios pendientes | `PublicarAnuncioWorker` (WorkManager) | ✅ |
| 11 | Prevención de publicaciones duplicadas | `client_uuid UNIQUE` + `ON CONFLICT`, *upsert* en Room | ✅ |
| 12 | Actualización automática de comentarios | Canal Realtime por `post_id` | ✅ |
| 13 | Liberación de recursos al salir de comentarios | `removeChannel` en `finally` | ✅ |
| 14 | Descarga de anuncios después del inicio de sesión | `service-posts`, filtrado en el servidor | ✅ |
| 15 | Descarga de comentarios al ingresar a su interfaz | `service-comments` al abrir el anuncio | ✅ |
| 16 | Notificaciones de nuevos anuncios | `Backend/supabase/functions/_shared/fcm.ts`, `MiFirebaseService` | ✅ |
| 17 | Notificaciones con título y resumen | Resumen de unos 100 caracteres, sin el contenido completo | ✅ |
| 18 | Navegación al anuncio desde la notificación | `post_id` en el Intent, `onNewIntent` | ✅ |
| 19 | Buenas prácticas y mecanismos técnicos | [Sección 9](#9-buenas-prácticas-y-mecanismos-técnicos) | ✅ |

---

## 12. Limitaciones

- **«Forzar detención»** desde los Ajustes de Android cancela los trabajos de WorkManager y bloquea FCM hasta que se vuelva a abrir la app. Es una regla de Android; cerrar la app desde Recientes no tiene ese efecto.
- **El APK es de depuración** y no está minimizado. Un APK de producción exigiría registrar en Google la huella de su propia firma.
- **Inicio de sesión con Google:** si la pantalla de consentimiento OAuth está en modo de prueba, solo pueden entrar los correos agregados como usuarios de prueba.
- **Mejoras posibles:**
  - búsqueda en el servidor para muros muy grandes (índice `pg_trgm`);
  - adjuntos en los anuncios.

---

## 13. Estructura del repositorio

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
Docs/
  base_de_datos.mmd/.png   diagrama de base de datos
  capturas/                capturas de la app usadas en este README
```
