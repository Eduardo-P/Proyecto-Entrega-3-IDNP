package com.erns.alertauni.screen.course

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.School
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.erns.alertauni.data.model.StudentEnrollment
import com.erns.alertauni.screen.common.coloresCampo
import com.erns.alertauni.screen.common.escribirCorreo
import com.erns.alertauni.screen.post.components.CabeceraPantalla
import com.erns.alertauni.screen.post.components.CargandoMuro
import com.erns.alertauni.screen.post.components.CursoChip
import com.erns.alertauni.screen.post.components.EstadoMuro
import com.erns.alertauni.screen.post.components.IconosEstado
import com.erns.alertauni.ui.theme.AuText
import com.erns.alertauni.ui.theme.MyBorderColor
import com.erns.alertauni.ui.theme.MyForegroundColor
import com.erns.alertauni.ui.theme.MyMutedForegroundColor
import com.erns.alertauni.ui.theme.MyPrimaryColor
import com.erns.alertauni.ui.theme.MyPrimaryForegroundColor
import com.erns.alertauni.ui.theme.MyPrioHighBg
import com.erns.alertauni.ui.theme.MyPrioHighFg
import com.erns.alertauni.ui.theme.MyPrioMedBg
import com.erns.alertauni.ui.theme.MyPrioMedFg
import com.erns.alertauni.ui.theme.MySecondaryColor
import com.erns.alertauni.ui.theme.MySurfaceColor
import kotlinx.coroutines.delay

/**
 * Pestaña «Cursos» (diseño de la Parte 1, ahora con backend real).
 * Estudiante: cursos en los que está matriculado y «Unirme a un curso» por código de clase.
 * Docente: cursos que dicta, con su código de clase, el Switch para abrir o cerrar la
 * matrícula y «Regenerar»; el botón «Nuevo curso» abre el formulario.
 */
@Composable
fun StudentCourseScreen(
    snackbarHostState: SnackbarHostState,
    onFabActionReady: (() -> Unit) -> Unit,
    onNuevoCurso: () -> Unit,
    viewModel: CourseViewModel = hiltViewModel()
) {
    val estado by viewModel.estado.collectAsStateWithLifecycle()
    val enroll by viewModel.enroll.collectAsStateWithLifecycle()
    val usuario by viewModel.username.collectAsStateWithLifecycle()
    val esDocente by viewModel.esDocente.collectAsStateWithLifecycle()
    val ocupados by viewModel.ocupados.collectAsStateWithLifecycle()
    val regenerado by viewModel.regenerado.collectAsStateWithLifecycle()
    val resaltado by viewModel.resaltado.collectAsStateWithLifecycle()
    var porRegenerar by remember { mutableStateOf<StudentEnrollment?>(null) }
    val lista = rememberLazyListState()

    // El FAB vive en el Scaffold padre: se le publica la acción tras cada composición.
    SideEffect { onFabActionReady(viewModel::abrirUnirse) }

    LaunchedEffect(Unit) {
        viewModel.mensajes.collect { snackbarHostState.showSnackbar(it) }
    }

    // Curso recién creado: se lleva la lista hasta él y se resalta unos segundos.
    // Key = id resaltado: corre de nuevo solo si llega otro curso creado.
    LaunchedEffect(resaltado, estado) {
        val id = resaltado ?: return@LaunchedEffect
        val cursos = (estado as? CursosUiState.Contenido)?.cursos ?: return@LaunchedEffect
        val i = cursos.indexOfFirst { it.course_catalog_id == id }
        if (i < 0) return@LaunchedEffect
        lista.animateScrollToItem(i + 1) // +1: el ítem «N cursos»
        delay(2500)
        viewModel.limpiarResaltado()
    }

    if (viewModel.unirseAbierto) {
        when (val e = enroll) {
            is EnrollUiState.Enrolled -> ExitoDialog(
                titulo = "¡Te uniste al curso!",
                detalle = "Ya verás sus anuncios en tu muro y podrás comentarlos.",
                textoBoton = "Continuar",
                onContinuar = viewModel::terminarUnirse
            ) {
                Text(
                    "${e.curso.courseCode} · ${nombreCurso(e.curso.courseName)}",
                    style = AuText.LabelLarge, color = MyForegroundColor
                )
            }
            else -> UnirseCursoDialog(
                estado = e,
                codigo = viewModel.codigo,
                onCodigo = viewModel::onCodigo,
                onBuscar = viewModel::buscar,
                onUnirme = viewModel::unirme,
                onCerrar = viewModel::cerrarUnirse
            )
        }
    }

    porRegenerar?.let { curso ->
        AlertDialog(
            onDismissRequest = { porRegenerar = null },
            containerColor = MySurfaceColor,
            icon = { Icon(Icons.Filled.Refresh, null, tint = MyPrioMedFg) },
            title = { Text("¿Generar un código nuevo?", style = AuText.Headline) },
            text = {
                Text(
                    "El código ${curso.classCode ?: ""} de ${curso.courseCode} · Grupo ${curso.groupType} dejará de " +
                        "funcionar. Los estudiantes que ya se unieron no se ven afectados.",
                    style = AuText.Body, color = MyMutedForegroundColor
                )
            },
            confirmButton = {
                Button(
                    onClick = { viewModel.regenerarCodigo(curso); porRegenerar = null },
                    colors = ButtonDefaults.buttonColors(containerColor = MyPrimaryColor)
                ) { Text("Generar nuevo") }
            },
            dismissButton = {
                TextButton(onClick = { porRegenerar = null }) { Text("Cancelar", color = MyPrimaryColor) }
            }
        )
    }

    regenerado?.let { r ->
        ExitoDialog(
            titulo = "Código nuevo",
            detalle = "El código anterior ya no funciona. Comparte este con tus estudiantes.",
            textoBoton = "Listo",
            onContinuar = viewModel::cerrarRegenerado
        ) {
            CodigoClaseBox(
                codigo = r.codigo,
                habilitado = true,
                mensajeCompartir = mensajeInvitacion(r.curso, r.codigo),
                onCopiado = {}
            )
        }
    }

    Column(Modifier.fillMaxSize().background(MySecondaryColor)) {
        CabeceraPantalla(usuario, if (esDocente) "Cursos que dicto" else "Mis cursos")
        when (val e = estado) {
            CursosUiState.Cargando -> CargandoMuro()
            is CursosUiState.Error -> EstadoMuro(
                icono = IconosEstado.error,
                titulo = "No se pudieron cargar tus cursos",
                detalle = e.mensaje,
                accionPrincipal = "Reintentar" to viewModel::cargar
            )
            is CursosUiState.Contenido -> if (e.cursos.isEmpty()) EstadoMuro(
                icono = Icons.Outlined.School,
                titulo = if (esDocente) "Aún no dictas cursos" else "Aún no estás en ningún curso",
                detalle = if (esDocente) "Crea tu curso y comparte su código de clase con tus estudiantes."
                else "Pide a tu docente el código de clase y pulsa «Unirme a un curso».",
                accionPrincipal = if (esDocente) "Nuevo curso" to onNuevoCurso
                else "Unirme a un curso" to viewModel::abrirUnirse
            ) else LazyColumn(
                Modifier.fillMaxSize(),
                state = lista,
                // 88 dp abajo: el FAB no tapa la última tarjeta.
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 88.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item(key = "resumen") {
                    Text(
                        if (e.cursos.size == 1) "1 curso" else "${e.cursos.size} cursos",
                        style = AuText.Label, color = MyMutedForegroundColor
                    )
                }
                items(e.cursos, key = { it.course_catalog_id }) { curso ->
                    if (esDocente) {
                        CursoDocenteCard(
                            curso = curso,
                            ocupado = curso.course_catalog_id in ocupados,
                            resaltado = curso.course_catalog_id == resaltado,
                            onMatricula = { viewModel.cambiarMatricula(curso, it) },
                            onRegenerar = { porRegenerar = curso },
                            onCopiado = { viewModel.avisar("Código copiado") }
                        )
                    } else {
                        CursoCard(curso)
                    }
                }
            }
        }
    }
}

@Composable
private fun TarjetaCurso(resaltado: Boolean = false, contenido: @Composable () -> Unit) {
    Card(
        Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MySurfaceColor),
        border = BorderStroke(if (resaltado) 2.dp else 1.dp, if (resaltado) MyPrimaryColor else MyBorderColor),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) { contenido() }
    }
}

@Composable
private fun EncabezadoCurso(curso: StudentEnrollment) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        CursoChip(curso.courseCode)
        Text(
            "${tipo(curso.courseType)} · Grupo ${curso.groupType} · ${curso.semester}",
            style = AuText.Label, color = MyMutedForegroundColor,
            maxLines = 1, overflow = TextOverflow.Ellipsis
        )
    }
    Text(nombreCurso(curso.courseName), style = AuText.Title, color = MyForegroundColor)
}

/** Tarjeta del estudiante: curso, grupo y su docente (con acceso a escribirle). */
@Composable
private fun CursoCard(curso: StudentEnrollment) {
    val context = LocalContext.current
    TarjetaCurso {
        EncabezadoCurso(curso)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(Icons.Filled.Person, null, tint = MyMutedForegroundColor, modifier = Modifier.size(16.dp))
            Text("${curso.firstname} ${curso.surname}", style = AuText.Body, color = MyForegroundColor)
        }
        Row(
            Modifier.clickable { escribirCorreo(context, curso.email) }.padding(vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(Icons.Outlined.Email, null, tint = MyPrimaryColor, modifier = Modifier.size(16.dp))
            Text(curso.email, style = AuText.Label, color = MyPrimaryColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/**
 * Tarjeta del docente (TeacherCourseCard de la Parte 1): código de clase, Switch de
 * matrícula (abierta = el código funciona) y «Regenerar» para invalidar el anterior.
 */
@Composable
private fun CursoDocenteCard(
    curso: StudentEnrollment,
    ocupado: Boolean,
    resaltado: Boolean,
    onMatricula: (Boolean) -> Unit,
    onRegenerar: () -> Unit,
    onCopiado: () -> Unit
) {
    val abierta = curso.classCodeEnable == true
    TarjetaCurso(resaltado) {
        EncabezadoCurso(curso)
        curso.students?.let { n ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Filled.Groups, null, tint = MyMutedForegroundColor, modifier = Modifier.size(16.dp))
                Text(
                    if (n == 1) "1 estudiante" else "$n estudiantes",
                    style = AuText.Label, color = MyMutedForegroundColor
                )
            }
        }
        CodigoClaseBox(
            codigo = curso.classCode,
            habilitado = abierta,
            mensajeCompartir = mensajeInvitacion(curso, curso.classCode ?: ""),
            onCopiado = onCopiado
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Switch(
                checked = abierta,
                onCheckedChange = onMatricula,
                enabled = !ocupado,
                colors = SwitchDefaults.colors(checkedTrackColor = MyPrimaryColor)
            )
            Column(Modifier.weight(1f).padding(start = 10.dp)) {
                Text(
                    if (abierta) "Matrícula abierta" else "Matrícula cerrada",
                    style = AuText.LabelLarge, color = MyForegroundColor
                )
                Text(
                    if (abierta) "Pueden unirse con el código" else "El código no funciona",
                    style = AuText.Caption, color = MyMutedForegroundColor
                )
            }
            TextButton(onClick = onRegenerar, enabled = !ocupado) {
                if (ocupado) {
                    CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = MyPrimaryColor)
                } else {
                    Icon(Icons.Filled.Refresh, null, tint = MyPrimaryColor, modifier = Modifier.size(18.dp))
                }
                Text("Regenerar", color = MyPrimaryColor, style = AuText.LabelLarge, modifier = Modifier.padding(start = 6.dp))
            }
        }
    }
}

/**
 * «Unirme a un curso»: cada estado de EnrollUiState tiene una presentación propia
 * (spinner al buscar o al matricular, rojo si no existe, naranja si ya está inscrito).
 */
@Composable
private fun UnirseCursoDialog(
    estado: EnrollUiState,
    codigo: String,
    onCodigo: (String) -> Unit,
    onBuscar: () -> Unit,
    onUnirme: () -> Unit,
    onCerrar: () -> Unit
) {
    val buscando = estado is EnrollUiState.Searching
    val matriculando = estado is EnrollUiState.Enrolling
    val curso = when (estado) {
        is EnrollUiState.Found -> estado.curso
        is EnrollUiState.Enrolling -> estado.curso
        is EnrollUiState.AlreadyEnrolled -> estado.curso
        is EnrollUiState.Error -> estado.curso
        else -> null
    }
    val puedeUnirse = estado is EnrollUiState.Found || (estado is EnrollUiState.Error && estado.curso != null)

    AlertDialog(
        onDismissRequest = { if (!matriculando) onCerrar() },
        containerColor = MySurfaceColor,
        title = { Text("Unirme a un curso", style = AuText.Headline, color = MyForegroundColor) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Escribe el código de clase que te dio tu docente.", style = AuText.Body, color = MyMutedForegroundColor)
                OutlinedTextField(
                    value = codigo,
                    onValueChange = onCodigo,
                    label = { Text("Código de clase") },
                    placeholder = { Text("Ej. IDNP7KQ2") },
                    singleLine = true,
                    enabled = !buscando && !matriculando,
                    isError = estado is EnrollUiState.NotFound || (estado is EnrollUiState.Error && estado.curso == null),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { onBuscar() }),
                    trailingIcon = {
                        if (buscando) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = MyPrimaryColor)
                        else TextButton(onClick = onBuscar, enabled = codigo.isNotBlank() && !matriculando) { Text("Buscar") }
                    },
                    shape = RoundedCornerShape(8.dp),
                    colors = coloresCampo(),
                    modifier = Modifier.fillMaxWidth()
                )
                when (estado) {
                    is EnrollUiState.NotFound -> Aviso(Icons.Filled.Error, estado.mensaje, MyPrioHighBg, MyPrioHighFg)
                    is EnrollUiState.AlreadyEnrolled ->
                        Aviso(Icons.Filled.Warning, "Ya estás inscrito en este curso.", MyPrioMedBg, MyPrioMedFg)
                    is EnrollUiState.Error -> Aviso(Icons.Filled.Error, estado.mensaje, MyPrioHighBg, MyPrioHighFg)
                    is EnrollUiState.Searching -> Aviso(Icons.Filled.Info, "Buscando el curso…", MySecondaryColor, MyPrimaryColor)
                    else -> Unit
                }
                curso?.let { c ->
                    // Vista previa: el estudiante confirma curso, grupo y docente antes de unirse.
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .background(MySecondaryColor, RoundedCornerShape(10.dp))
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            CursoChip(c.courseCode)
                            Text(
                                "${tipo(c.courseType)} · Grupo ${c.groupType} · ${c.semester}",
                                style = AuText.Label, color = MyMutedForegroundColor
                            )
                        }
                        Text(nombreCurso(c.courseName), style = AuText.Title, color = MyForegroundColor)
                        Text("Docente: ${c.firstname} ${c.surname}", style = AuText.Body, color = MyForegroundColor)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onUnirme,
                enabled = puedeUnirse,
                colors = ButtonDefaults.buttonColors(containerColor = MyPrimaryColor)
            ) {
                if (matriculando) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = MyPrimaryForegroundColor)
                else Text(if (estado is EnrollUiState.Error && estado.curso != null) "Reintentar" else "Unirme", style = AuText.LabelLarge)
            }
        },
        dismissButton = {
            TextButton(onClick = onCerrar, enabled = !matriculando) {
                Text(
                    if (estado is EnrollUiState.AlreadyEnrolled) "Cerrar" else "Cancelar",
                    style = AuText.LabelLarge, color = MyPrimaryColor
                )
            }
        }
    )
}

@Composable
private fun Aviso(icono: ImageVector, texto: String, fondo: Color, color: Color) {
    Row(
        Modifier
            .fillMaxWidth()
            .background(fondo, RoundedCornerShape(8.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icono, null, tint = color, modifier = Modifier.size(18.dp))
        Text(texto, style = AuText.Label, color = color, modifier = Modifier.padding(start = 8.dp))
    }
}

/** "TEORIA" → "Teoría"; otros valores se muestran capitalizados. */
private fun tipo(valor: String): String = when (valor.uppercase()) {
    "TEORIA", "TEORÍA" -> "Teoría"
    "LABORATORIO" -> "Laboratorio"
    "PRACTICA", "PRÁCTICA" -> "Práctica"
    else -> valor.lowercase().replaceFirstChar { it.uppercase() }
}

/** El catálogo guarda los nombres en mayúsculas: se muestran en tipo oración, más legibles. */
internal fun nombreCurso(nombre: String): String {
    val menores = setOf("de", "del", "la", "las", "los", "y", "e", "en", "a", "al")
    return nombre.lowercase().split(" ").mapIndexed { i, p ->
        if (i > 0 && p in menores) p else p.replaceFirstChar { it.uppercase() }
    }.joinToString(" ")
}
