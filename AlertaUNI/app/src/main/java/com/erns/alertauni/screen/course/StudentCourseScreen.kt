package com.erns.alertauni.screen.course

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Person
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.erns.alertauni.data.model.StudentEnrollment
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
import com.erns.alertauni.ui.theme.MyPrioHighFg
import com.erns.alertauni.ui.theme.MySecondaryColor
import com.erns.alertauni.ui.theme.MySurfaceColor

/**
 * Pestaña «Cursos». Estudiante: cursos en los que está matriculado, con su docente, y
 * «Unirme a un curso» por código de clase. Docente: los cursos que dicta (sin unirse).
 * Rehecha sobre la pantalla base (tarjetas de alto fijo que cortaban el texto, cabecera
 * bajo la barra de estado, sin estados de carga/vacío/error).
 */
@Composable
fun StudentCourseScreen(
    snackbarHostState: SnackbarHostState,
    onFabActionReady: (() -> Unit) -> Unit,
    viewModel: CourseViewModel = hiltViewModel()
) {
    val estado by viewModel.estado.collectAsStateWithLifecycle()
    val unirse by viewModel.unirse.collectAsStateWithLifecycle()
    val usuario by viewModel.username.collectAsStateWithLifecycle()
    val esDocente by viewModel.esDocente.collectAsStateWithLifecycle()

    // El FAB vive en el Scaffold padre: se le publica la acción tras cada composición.
    SideEffect { onFabActionReady(viewModel::abrirUnirse) }

    LaunchedEffect(Unit) {
        viewModel.mensajes.collect { snackbarHostState.showSnackbar(it) }
    }

    if (unirse.abierto) {
        UnirseCursoDialog(
            estado = unirse,
            onCodigo = viewModel::onCodigo,
            onBuscar = viewModel::buscar,
            onUnirme = viewModel::unirme,
            onCerrar = viewModel::cerrarUnirse
        )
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
                titulo = if (esDocente) "No tienes cursos asignados" else "Aún no estás en ningún curso",
                detalle = if (esDocente) "Cuando se te asigne un curso aparecerá aquí."
                else "Pide a tu docente el código de clase y pulsa «Unirme a un curso».",
                accionPrincipal = if (esDocente) null else "Unirme a un curso" to viewModel::abrirUnirse
            ) else LazyColumn(
                Modifier.fillMaxSize(),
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
                    CursoCard(curso, mostrarDocente = !esDocente)
                }
            }
        }
    }
}

@Composable
private fun CursoCard(curso: StudentEnrollment, mostrarDocente: Boolean) {
    val context = LocalContext.current
    Card(
        Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MySurfaceColor),
        border = BorderStroke(1.dp, MyBorderColor),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CursoChip(curso.courseCode)
                Text(
                    "${tipo(curso.courseType)} · Grupo ${curso.groupType} · ${curso.semester}",
                    style = AuText.Label, color = MyMutedForegroundColor,
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
            }
            Text(nombreCurso(curso.courseName), style = AuText.Title, color = MyForegroundColor)
            if (mostrarDocente) {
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
    }
}

@Composable
private fun UnirseCursoDialog(
    estado: UnirseUiState,
    onCodigo: (String) -> Unit,
    onBuscar: () -> Unit,
    onUnirme: () -> Unit,
    onCerrar: () -> Unit
) {
    AlertDialog(
        onDismissRequest = { if (!estado.matriculando) onCerrar() },
        containerColor = MySurfaceColor,
        title = { Text("Unirme a un curso", style = AuText.Headline, color = MyForegroundColor) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Escribe el código de clase que te dio tu docente.", style = AuText.Body, color = MyMutedForegroundColor)
                OutlinedTextField(
                    value = estado.codigo,
                    onValueChange = onCodigo,
                    label = { Text("Código de clase") },
                    placeholder = { Text("Ej. IDNP26A") },
                    singleLine = true,
                    enabled = !estado.matriculando,
                    isError = estado.error != null,
                    supportingText = estado.error?.let { { Text(it, color = MyPrioHighFg) } },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { onBuscar() }),
                    trailingIcon = {
                        if (estado.buscando) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                        else TextButton(onClick = onBuscar, enabled = estado.puedeBuscar) { Text("Buscar") }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                estado.encontrado?.let { curso ->
                    // Vista previa: el estudiante confirma curso, grupo y docente antes de unirse.
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .background(MySecondaryColor, RoundedCornerShape(10.dp))
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            CursoChip(curso.courseCode)
                            Text("Grupo ${curso.groupType} · ${curso.semester}", style = AuText.Label, color = MyMutedForegroundColor)
                        }
                        Text(nombreCurso(curso.courseName), style = AuText.Title, color = MyForegroundColor)
                        Text("Docente: ${curso.firstname} ${curso.surname}", style = AuText.Body, color = MyForegroundColor)
                        if (estado.yaMatriculado) {
                            Spacer(Modifier.height(2.dp))
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(Icons.Filled.CheckCircle, null, tint = MyPrimaryColor, modifier = Modifier.size(16.dp))
                                Text("Ya estás en este curso", style = AuText.LabelLarge, color = MyPrimaryColor)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onUnirme,
                enabled = estado.puedeUnirse,
                colors = ButtonDefaults.buttonColors(containerColor = MyPrimaryColor)
            ) {
                if (estado.matriculando) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = MySurfaceColor)
                else Text("Unirme", style = AuText.LabelLarge)
            }
        },
        dismissButton = {
            TextButton(onClick = onCerrar, enabled = !estado.matriculando) {
                Text(if (estado.yaMatriculado) "Cerrar" else "Cancelar", style = AuText.LabelLarge, color = MyPrimaryColor)
            }
        }
    )
}

/** "TEORIA" → "Teoría"; otros valores se muestran capitalizados. */
private fun tipo(valor: String): String = when (valor.uppercase()) {
    "TEORIA", "TEORÍA" -> "Teoría"
    "LABORATORIO" -> "Laboratorio"
    "PRACTICA", "PRÁCTICA" -> "Práctica"
    else -> valor.lowercase().replaceFirstChar { it.uppercase() }
}

/** El catálogo guarda los nombres en mayúsculas: se muestran en tipo oración, más legibles. */
private fun nombreCurso(nombre: String): String {
    val menores = setOf("de", "del", "la", "las", "los", "y", "e", "en", "a", "al")
    return nombre.lowercase().split(" ").mapIndexed { i, p ->
        if (i > 0 && p in menores) p else p.replaceFirstChar { it.uppercase() }
    }.joinToString(" ")
}
