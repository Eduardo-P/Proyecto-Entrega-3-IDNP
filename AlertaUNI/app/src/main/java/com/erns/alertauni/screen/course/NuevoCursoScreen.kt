package com.erns.alertauni.screen.course

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.outlined.School
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.erns.alertauni.screen.common.Espacio
import com.erns.alertauni.screen.common.Etiqueta
import com.erns.alertauni.screen.common.SelectorOpciones
import com.erns.alertauni.screen.common.coloresCampo
import com.erns.alertauni.ui.theme.AuText
import com.erns.alertauni.ui.theme.MyBackgroundColor
import com.erns.alertauni.ui.theme.MyForegroundColor
import com.erns.alertauni.ui.theme.MyMutedForegroundColor
import com.erns.alertauni.ui.theme.MyPrimaryColor
import com.erns.alertauni.ui.theme.MyPrimaryForegroundColor
import com.erns.alertauni.ui.theme.MyPrioHighFg
import com.erns.alertauni.ui.theme.MyPublicBg
import com.erns.alertauni.ui.theme.MyPublicFg
import com.erns.alertauni.ui.theme.MySurfaceColor

/**
 * «Nuevo curso» del docente: elige un curso de la lista o escribe uno nuevo, el semestre,
 * el grupo y el tipo. El servidor genera el código de clase, que se muestra al terminar
 * para copiarlo o compartirlo con los estudiantes.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NuevoCursoScreen(
    onVolver: () -> Unit,
    /** Curso creado (course_catalog_id): la lista de cursos lo recarga y resalta. */
    onCreado: (String) -> Unit,
    viewModel: NuevoCursoViewModel = hiltViewModel()
) {
    val catalogo by viewModel.catalogo.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }

    // Mientras se crea no se sale: el curso se crearía igual y el docente no vería su código.
    BackHandler(enabled = viewModel.enviando) {}

    LaunchedEffect(Unit) {
        viewModel.errores.collect { snackbar.showSnackbar(it) }
    }

    Scaffold(
        containerColor = MyBackgroundColor,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = { Text("Nuevo curso", style = AuText.Title) },
                navigationIcon = {
                    IconButton(onClick = onVolver, enabled = !viewModel.enviando) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MyPrimaryColor,
                    titleContentColor = MyPrimaryForegroundColor,
                    navigationIconContentColor = MyPrimaryForegroundColor
                )
            )
        },
        bottomBar = { BarraCrear(viewModel) }
    ) { padding ->
        Column(
            Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Etiqueta("Curso", error = viewModel.error(CampoCurso.CURSO) != null)
            SelectorOpciones(
                opciones = listOf(false to "De la lista", true to "Curso nuevo"),
                seleccionada = viewModel.cursoNuevo,
                onElegir = viewModel::onCursoNuevo
            )
            Espacio()
            // Divulgación progresiva: solo se piden nombre y acrónimo si el curso no existe.
            AnimatedVisibility(visible = !viewModel.cursoNuevo) {
                SelectorCursoCatalogo(catalogo, viewModel)
            }
            AnimatedVisibility(visible = viewModel.cursoNuevo) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    CampoTexto(
                        etiqueta = "Nombre del curso",
                        valor = viewModel.nombre,
                        onValor = viewModel::onNombre,
                        ejemplo = "Ej.: Ingeniería de Software",
                        error = viewModel.error(CampoCurso.NOMBRE),
                        capitalizacion = KeyboardCapitalization.Sentences
                    )
                    CampoTexto(
                        etiqueta = "Acrónimo",
                        valor = viewModel.acronimo,
                        onValor = viewModel::onAcronimo,
                        ejemplo = "Ej.: IS2",
                        error = viewModel.error(CampoCurso.ACRONIMO),
                        ayuda = "Aparece en las tarjetas y en el código de clase",
                        capitalizacion = KeyboardCapitalization.Characters
                    )
                }
            }

            Espacio()
            Etiqueta("Semestre")
            SelectorOpciones(
                opciones = viewModel.semestres.map { it to it },
                seleccionada = viewModel.semestre,
                onElegir = viewModel::onSemestre
            )

            Espacio()
            Etiqueta("Grupo", error = viewModel.error(CampoCurso.GRUPO) != null)
            SelectorGrupo(
                grupo = viewModel.grupo,
                error = viewModel.error(CampoCurso.GRUPO),
                onElegir = viewModel::onGrupo
            )

            Espacio()
            Etiqueta("Tipo")
            SelectorOpciones(
                opciones = NuevoCursoViewModel.TIPOS,
                seleccionada = viewModel.tipo,
                onElegir = viewModel::onTipo
            )

            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Matrícula abierta", style = AuText.LabelLarge, color = MyForegroundColor)
                    Text(
                        if (viewModel.matriculaAbierta) "Los estudiantes podrán unirse con el código desde ya"
                        else "Podrás abrirla después desde «Cursos que dicto»",
                        style = AuText.Caption, color = MyMutedForegroundColor
                    )
                }
                Switch(
                    checked = viewModel.matriculaAbierta,
                    onCheckedChange = viewModel::onMatriculaAbierta,
                    colors = SwitchDefaults.colors(checkedTrackColor = MyPrimaryColor)
                )
            }
        }
    }

    viewModel.creado?.let { curso ->
        val codigo = curso.classCode
        ExitoDialog(
            titulo = "Curso creado",
            detalle = if (curso.classCodeEnable == true) "Comparte este código con tus estudiantes para que se unan."
            else "La matrícula está cerrada: ábrela cuando quieras que se unan con este código.",
            textoBoton = "Listo",
            onContinuar = { onCreado(curso.course_catalog_id) }
        ) {
            Text(
                "${curso.courseCode} · Grupo ${curso.groupType} · ${curso.semester}",
                style = AuText.LabelLarge, color = MyForegroundColor
            )
            if (codigo != null) {
                CodigoClaseBox(
                    codigo = codigo,
                    habilitado = curso.classCodeEnable == true,
                    mensajeCompartir = mensajeInvitacion(curso, codigo),
                    onCopiado = {}
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SelectorCursoCatalogo(catalogo: CatalogoUiState, viewModel: NuevoCursoViewModel) {
    when (catalogo) {
        CatalogoUiState.Cargando -> Row(verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = MyPrimaryColor)
            Text("Cargando cursos…", style = AuText.Caption, color = MyMutedForegroundColor, modifier = Modifier.padding(start = 8.dp))
        }
        CatalogoUiState.Error -> Row(verticalAlignment = Alignment.CenterVertically) {
            Text("No se pudo cargar la lista.", style = AuText.Caption, color = MyPrioHighFg, modifier = Modifier.weight(1f))
            TextButton(onClick = viewModel::cargarCatalogo) { Text("Reintentar", color = MyPrimaryColor) }
        }
        is CatalogoUiState.Lista -> {
            var abierto by remember { mutableStateOf(false) }
            val elegido = catalogo.cursos.firstOrNull { it.courseId == viewModel.cursoId }
            val error = viewModel.error(CampoCurso.CURSO)
            ExposedDropdownMenuBox(expanded = abierto, onExpandedChange = { abierto = it }) {
                OutlinedTextField(
                    value = elegido?.let { "${it.code} · ${it.name}" } ?: "",
                    onValueChange = {},
                    readOnly = true,
                    placeholder = { Text("Elige el curso", style = AuText.Input) },
                    textStyle = AuText.Input,
                    leadingIcon = { Icon(Icons.Outlined.School, null, tint = MyMutedForegroundColor) },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = abierto) },
                    isError = error != null,
                    supportingText = {
                        Text(error ?: "¿No está en la lista? Elige «Curso nuevo».")
                    },
                    shape = RoundedCornerShape(8.dp),
                    colors = coloresCampo(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                )
                ExposedDropdownMenu(expanded = abierto, onDismissRequest = { abierto = false }, containerColor = MySurfaceColor) {
                    catalogo.cursos.forEach { c ->
                        DropdownMenuItem(
                            text = { Text("${c.code} · ${c.name}") },
                            onClick = { abierto = false; viewModel.onCurso(c.courseId) }
                        )
                    }
                }
            }
        }
    }
}

/**
 * Grupo como lista desplegable (A–J): con botones fijos solo cabían A–D y no había
 * forma de crear un «Grupo E» o «F». El servidor acepta cualquier letra.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SelectorGrupo(grupo: String?, error: String?, onElegir: (String) -> Unit) {
    var abierto by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(expanded = abierto, onExpandedChange = { abierto = it }) {
        OutlinedTextField(
            value = grupo?.let { "Grupo $it" } ?: "",
            onValueChange = {},
            readOnly = true,
            placeholder = { Text("Elige el grupo", style = AuText.Input) },
            textStyle = AuText.Input,
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = abierto) },
            isError = error != null,
            supportingText = error?.let { { Text(it) } },
            shape = RoundedCornerShape(8.dp),
            colors = coloresCampo(),
            modifier = Modifier
                .fillMaxWidth()
                .menuAnchor(MenuAnchorType.PrimaryNotEditable)
        )
        ExposedDropdownMenu(expanded = abierto, onDismissRequest = { abierto = false }, containerColor = MySurfaceColor) {
            NuevoCursoViewModel.GRUPOS.forEach { g ->
                DropdownMenuItem(
                    text = { Text("Grupo $g") },
                    onClick = { abierto = false; onElegir(g) }
                )
            }
        }
    }
}

@Composable
private fun CampoTexto(
    etiqueta: String,
    valor: String,
    onValor: (String) -> Unit,
    ejemplo: String,
    error: String?,
    capitalizacion: KeyboardCapitalization,
    ayuda: String? = null
) {
    Etiqueta(etiqueta, error = error != null)
    OutlinedTextField(
        value = valor,
        onValueChange = onValor,
        modifier = Modifier.fillMaxWidth(),
        placeholder = { Text(ejemplo, style = AuText.Input) },
        singleLine = true,
        textStyle = AuText.Input,
        isError = error != null,
        supportingText = (error ?: ayuda)?.let { { Text(it) } },
        trailingIcon = error?.let { { Icon(Icons.Filled.Error, null) } },
        keyboardOptions = KeyboardOptions(capitalization = capitalizacion),
        shape = RoundedCornerShape(8.dp),
        colors = coloresCampo()
    )
}

/** Resumen de lo que se va a crear + botón (como el destinatario en «Nuevo anuncio»). */
@Composable
private fun BarraCrear(viewModel: NuevoCursoViewModel) {
    val acronimo = viewModel.acronimoActual
    val grupo = viewModel.grupo
    val tipo = NuevoCursoViewModel.TIPOS.first { it.first == viewModel.tipo }.second
    Column(
        Modifier
            .fillMaxWidth()
            .background(MyBackgroundColor)
            .navigationBarsPadding()
            .imePadding()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .background(MyPublicBg, RoundedCornerShape(10.dp))
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Outlined.School, null, tint = MyPublicFg)
            Column(Modifier.padding(start = 12.dp)) {
                Text(
                    if (acronimo != null && grupo != null) "$acronimo · Grupo $grupo · ${viewModel.semestre}"
                    else "Completa curso y grupo",
                    style = AuText.LabelLarge, color = MyPublicFg, maxLines = 1, overflow = TextOverflow.Ellipsis
                )
                Text(
                    "$tipo · matrícula ${if (viewModel.matriculaAbierta) "abierta" else "cerrada"} · el código se genera solo",
                    style = AuText.Caption, color = MyPublicFg
                )
            }
        }
        Button(
            onClick = viewModel::crear,
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp),
            colors = ButtonDefaults.buttonColors(containerColor = MyPrimaryColor),
            shape = RoundedCornerShape(22.dp)
        ) {
            if (viewModel.enviando) {
                CircularProgressIndicator(Modifier.size(20.dp), color = MyPrimaryForegroundColor, strokeWidth = 2.dp)
            } else {
                Text("Crear curso", style = AuText.LabelLarge)
            }
        }
    }
}
