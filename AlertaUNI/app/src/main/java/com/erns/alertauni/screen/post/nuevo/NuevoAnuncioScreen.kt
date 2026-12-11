package com.erns.alertauni.screen.post.nuevo

import com.erns.alertauni.domain.muro.Destinatarios

import com.erns.alertauni.screen.common.Espacio
import com.erns.alertauni.screen.common.Etiqueta
import com.erns.alertauni.screen.common.coloresCampo

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.AlertDialog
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
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.erns.alertauni.data.model.Prioridad
import com.erns.alertauni.screen.post.components.coloresPrioridad
import com.erns.alertauni.ui.theme.AuText
import com.erns.alertauni.ui.theme.esAlturaCompacta
import com.erns.alertauni.ui.theme.MyBackgroundColor
import com.erns.alertauni.ui.theme.MyBorderColor
import com.erns.alertauni.ui.theme.MyForegroundColor
import com.erns.alertauni.ui.theme.MyMutedForegroundColor
import com.erns.alertauni.ui.theme.MyPrimaryColor
import com.erns.alertauni.ui.theme.MyPrimaryForegroundColor
import com.erns.alertauni.ui.theme.MyPrioHigh
import com.erns.alertauni.ui.theme.MyPrioHighBg
import com.erns.alertauni.ui.theme.MyPrioHighFg
import com.erns.alertauni.ui.theme.MyPrivateBg
import com.erns.alertauni.ui.theme.MyPrivateFg
import com.erns.alertauni.ui.theme.MyPublicBg
import com.erns.alertauni.ui.theme.MyPublicFg
import com.erns.alertauni.ui.theme.MySurfaceColor

/**
 * Formulario único «Nuevo anuncio» (Figma F02–F05, maquetas mq01, mq02, mq15, mq16, mq17).
 * La primera pregunta es a quién va dirigido; el destinatario se repite en el resumen y en el botón.
 * Portado de la Parte 2: sin botón «Guardar borrador» (el guardado es automático) y
 * Enviar deja el anuncio como pendiente para WorkManager.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NuevoAnuncioScreen(
    onCerrar: () -> Unit,
    /** Se pulsó Enviar: el anuncio quedó pendiente; el muro lo resalta por su client_uuid. */
    onEnviado: (clientUuid: String, mensaje: String) -> Unit,
    /** Al salir sin enviar (con el aviso de borrador guardado, si lo hay). */
    onSalir: (mensaje: String?) -> Unit = { onCerrar() },
    viewModel: NuevoAnuncioViewModel = hiltViewModel()
) {
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var selectorAbierto by remember { mutableStateOf(false) }

    // El gesto/botón atrás del sistema guarda el borrador al instante antes de salir.
    BackHandler(onBack = viewModel::onVolver)

    // DisposableEffect + LifecycleEventObserver: si la app pasa a segundo plano (inicio,
    // otra app, llamada) se guarda el borrador en el acto, sin esperar al debounce; así
    // no se pierde aunque el sistema mate el proceso después. onDispose quita el
    // observador cuando la pantalla sale de la composición (no queda escuchando).
    // Key = lifecycleOwner: si cambiara, se quita el observador viejo y se registra otro.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observador = LifecycleEventObserver { _, evento ->
            if (evento == Lifecycle.Event.ON_STOP) viewModel.guardarAhora()
        }
        lifecycleOwner.lifecycle.addObserver(observador)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observador) }
    }

    LaunchedEffect(Unit) {
        viewModel.eventos.collect { e ->
            when (e) {
                is FormEvento.Enviado -> onEnviado(e.clientUuid, e.mensaje)
                is FormEvento.Error -> snackbar.showSnackbar(e.mensaje)
                is FormEvento.Salir -> onSalir(e.mensaje)
            }
        }
    }

    Scaffold(
        containerColor = MyBackgroundColor,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = { Text("Nuevo anuncio", style = AuText.Title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                actions = {
                    // El guardado es automático; lo único explícito es descartar el borrador.
                    if (ui.borradorId != null) {
                        TextButton(onClick = viewModel::onPedirDescartar) {
                            Icon(Icons.Outlined.Delete, null, tint = MyPrimaryForegroundColor, modifier = Modifier.size(18.dp))
                            Text("Descartar", style = AuText.LabelLarge, color = MyPrimaryForegroundColor, modifier = Modifier.padding(start = 6.dp))
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = viewModel::onVolver) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MyPrimaryColor,
                    titleContentColor = MyPrimaryForegroundColor,
                    navigationIconContentColor = MyPrimaryForegroundColor,
                    actionIconContentColor = MyPrimaryForegroundColor
                )
            )
        },
        bottomBar = {
            BarraEnvio(
                resumen = ui.resumen,
                textoBoton = ui.textoBoton,
                enviando = ui.enviando,
                onEnviar = viewModel::onEnviar
            )
        }
    ) { padding ->
        Column(
            Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            ui.ofertaBorrador?.let { oferta ->
                BannerRecuperar(oferta, viewModel::onRecuperarBorrador, viewModel::onIgnorarBorrador)
                Espacio()
            }
            AvisoGuardado(ui.avisoGuardado)

            Etiqueta("¿A quién va dirigido?")
            SelectorTipo(privado = ui.datos.privado, onPrivado = viewModel::onPrivado)

            Espacio()
            Etiqueta("Curso", error = ui.error(Campo.CURSO) != null)
            SelectorCurso(ui, viewModel::onCurso)

            // Divulgación progresiva: el estudiante solo se pide en un anuncio privado.
            AnimatedVisibility(visible = ui.datos.privado) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Espacio()
                    Etiqueta("Estudiantes", error = ui.error(Campo.ESTUDIANTE) != null)
                    CampoEstudiante(ui, onClick = { selectorAbierto = true }, onQuitar = viewModel::onQuitarEstudiante)
                }
            }

            Espacio()
            Etiqueta("Prioridad")
            SelectorPrioridad(ui.datos.prioridad, viewModel::onPrioridad)

            Espacio()
            Etiqueta("Título", error = ui.error(Campo.TITULO) != null)
            OutlinedTextField(
                value = ui.datos.titulo,
                onValueChange = viewModel::onTitulo,
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("Ej.: Práctica calificada 2", style = AuText.Input) },
                singleLine = true,
                textStyle = AuText.Input,
                isError = ui.error(Campo.TITULO) != null,
                supportingText = ui.error(Campo.TITULO)?.let { { Text(it) } },
                trailingIcon = ui.error(Campo.TITULO)?.let { { Icon(Icons.Filled.Error, null) } },
                shape = RoundedCornerShape(8.dp),
                colors = coloresCampo()
            )

            Etiqueta("Contenido", error = ui.error(Campo.CONTENIDO) != null)
            OutlinedTextField(
                value = ui.datos.contenido,
                onValueChange = viewModel::onContenido,
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("Escribe el contenido del anuncio…", style = AuText.Body) },
                minLines = 4,
                maxLines = 8,
                textStyle = AuText.Body,
                isError = ui.error(Campo.CONTENIDO) != null,
                supportingText = {
                    Row(Modifier.fillMaxWidth()) {
                        Text(ui.error(Campo.CONTENIDO) ?: "", modifier = Modifier.weight(1f))
                        Text("${ui.datos.contenido.length} / $MAX_CONTENIDO")
                    }
                },
                shape = RoundedCornerShape(8.dp),
                colors = coloresCampo()
            )

            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Permitir comentarios", style = AuText.LabelLarge, color = MyForegroundColor)
                    Text(
                        when {
                            !ui.datos.privado -> "Los estudiantes podrán responder"
                            ui.seleccionados.size > 1 -> "Los estudiantes elegidos podrán responder y leerse entre ellos"
                            else -> "El estudiante podrá responder"
                        },
                        style = AuText.Caption, color = MyMutedForegroundColor
                    )
                }
                Switch(
                    checked = ui.datos.permitirComentarios,
                    onCheckedChange = viewModel::onPermitirComentarios,
                    colors = SwitchDefaults.colors(checkedTrackColor = MyPrimaryColor)
                )
            }
        }
    }

    if (selectorAbierto) {
        SelectorEstudianteSheet(
            curso = ui.curso,
            estudiantes = ui.estudiantes,
            cargando = ui.cargandoEstudiantes,
            seleccionadosIds = ui.datos.estudianteIds,
            onElegir = { viewModel.onEstudiantes(it); selectorAbierto = false },
            onCerrar = { selectorAbierto = false }
        )
    }

    if (ui.confirmandoDescartar) {
        AlertDialog(
            onDismissRequest = viewModel::onCancelarDescartar,
            containerColor = MySurfaceColor,
            icon = { Icon(Icons.Outlined.Delete, null, tint = MyPrioHighFg) },
            title = { Text("¿Descartar el borrador?", style = AuText.Headline) },
            text = {
                Text(
                    "Se eliminará lo que escribiste y no se publicará nada.",
                    style = AuText.Body, color = MyMutedForegroundColor
                )
            },
            confirmButton = {
                Button(
                    onClick = viewModel::onDescartar,
                    colors = ButtonDefaults.buttonColors(containerColor = MyPrioHighFg)
                ) { Text("Descartar") }
            },
            dismissButton = {
                TextButton(onClick = viewModel::onCancelarDescartar) { Text("Seguir editando", color = MyPrimaryColor) }
            }
        )
    }

    if (ui.confirmandoPrivado) {
        ConfirmarPrivadoDialog(ui, viewModel::onConfirmarPrivado, viewModel::onCancelarConfirmacion)
    }
}

// ---------------- Secciones ----------------

/** Indicador discreto de que lo escrito ya está a salvo (no hay botón «Guardar»). */
@Composable
private fun AvisoGuardado(texto: String?) {
    Row(
        Modifier
            .fillMaxWidth()
            .height(20.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (texto != null) {
            Icon(Icons.Outlined.CloudDone, null, tint = MyMutedForegroundColor, modifier = Modifier.size(16.dp))
            Text(texto, style = AuText.Caption, color = MyMutedForegroundColor, modifier = Modifier.padding(start = 6.dp))
        } else {
            Text("Lo que escribas se guardará solo como borrador", style = AuText.Caption, color = MyMutedForegroundColor)
        }
    }
}

/** Ofrece (sin imponer) continuar el último borrador al abrir un formulario nuevo. */
@Composable
private fun BannerRecuperar(oferta: OfertaBorrador, onRecuperar: () -> Unit, onIgnorar: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .background(MyPublicBg, RoundedCornerShape(10.dp))
            .padding(start = 14.dp, end = 6.dp, top = 10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.EditNote, null, tint = MyPublicFg)
            Column(Modifier.padding(start = 10.dp).weight(1f)) {
                Text("¿Recuperar tu borrador?", style = AuText.LabelLarge, color = MyPublicFg)
                Text(
                    "«${oferta.titulo}» · editado ${oferta.editado}",
                    style = AuText.Caption, color = MyPublicFg, maxLines = 2, overflow = TextOverflow.Ellipsis
                )
            }
        }
        Row(Modifier.align(Alignment.End)) {
            TextButton(onClick = onIgnorar) { Text("Empezar de cero", color = MyPublicFg) }
            TextButton(onClick = onRecuperar) { Text("Recuperar", color = MyPublicFg, style = AuText.LabelLarge) }
        }
    }
}

/** Público / Privado: dos opciones excluyentes, siempre visibles (SingleChoiceSegmentedButtonRow). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SelectorTipo(privado: Boolean, onPrivado: (Boolean) -> Unit) {
    val opciones = listOf(
        Triple(false, "Público", Icons.Filled.Groups),
        Triple(true, "Privado", Icons.Filled.Lock)
    )
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        opciones.forEachIndexed { i, (esPrivado, texto, icono) ->
            val activo = privado == esPrivado
            SegmentedButton(
                selected = activo,
                onClick = { onPrivado(esPrivado) },
                shape = SegmentedButtonDefaults.itemShape(i, opciones.size),
                icon = {
                    Icon(if (activo) Icons.Filled.Check else icono, contentDescription = null, modifier = Modifier.size(18.dp))
                },
                colors = SegmentedButtonDefaults.colors(
                    activeContainerColor = if (esPrivado) MyPrivateBg else MyPublicBg,
                    activeContentColor = if (esPrivado) MyPrivateFg else MyPublicFg,
                    inactiveContainerColor = MySurfaceColor,
                    inactiveContentColor = MyForegroundColor,
                    activeBorderColor = MyBorderColor,
                    inactiveBorderColor = MyBorderColor
                )
            ) { Text(texto, style = AuText.LabelLarge) }
        }
    }
}

/** Curso con su acrónimo y nombre (antes: «Selecciona una opción» y solo el nombre largo). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SelectorCurso(ui: FormUiState, onCurso: (String) -> Unit) {
    var abierto by remember { mutableStateOf(false) }
    val error = ui.error(Campo.CURSO)
    ExposedDropdownMenuBox(expanded = abierto, onExpandedChange = { abierto = it }) {
        OutlinedTextField(
            value = ui.curso?.let { c ->
                listOf(c.courseCode, c.grupoYSemestre, c.courseName).filter { it.isNotBlank() }.joinToString(" · ")
            } ?: "",
            onValueChange = {},
            readOnly = true,
            placeholder = { Text("Elige el curso", style = AuText.Input) },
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
        ExposedDropdownMenu(
            expanded = abierto,
            onDismissRequest = { abierto = false },
            containerColor = MySurfaceColor
        ) {
            ui.cursos.forEach { c ->
                DropdownMenuItem(
                    // Dos grupos del mismo curso se distinguen por grupo y semestre.
                    text = {
                        Column {
                            Text("${c.courseCode} · ${c.courseName}")
                            if (c.grupoYSemestre.isNotBlank()) {
                                Text(c.grupoYSemestre, style = AuText.Caption, color = MyMutedForegroundColor)
                            }
                        }
                    },
                    onClick = { abierto = false; onCurso(c.id) }
                )
            }
        }
    }
}

/**
 * Campo «Estudiantes» del privado: abre la hoja de selección. Con varios elegidos los
 * muestra como chips que se pueden quitar uno por uno sin reabrir la hoja.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CampoEstudiante(ui: FormUiState, onClick: () -> Unit, onQuitar: (String) -> Unit) {
    val error = ui.error(Campo.ESTUDIANTE)
    val elegidos = ui.seleccionados
    Column {
        Row(
            Modifier
                .fillMaxWidth()
                .height(56.dp)
                .background(MySurfaceColor, RoundedCornerShape(8.dp))
                .border(if (error != null) 2.dp else 1.dp, if (error != null) MyPrioHigh else MyBorderColor, RoundedCornerShape(8.dp))
                .clickable(enabled = ui.curso != null, onClick = onClick)
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            when (elegidos.size) {
                0 -> {
                    Icon(Icons.Filled.Person, null, tint = MyMutedForegroundColor)
                    Text(
                        if (ui.curso == null) "Primero elige el curso" else "Selecciona uno o varios estudiantes",
                        style = AuText.Input, color = MyMutedForegroundColor,
                        modifier = Modifier
                            .weight(1f)
                            .padding(start = 10.dp)
                    )
                }
                1 -> {
                    val e = elegidos[0]
                    Iniciales(e.nombre, seleccionado = true)
                    Text(
                        "${e.nombre} · ${e.codigo}",
                        style = AuText.Input, color = MyForegroundColor,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f)
                            .padding(start = 10.dp)
                    )
                }
                else -> {
                    // Hasta tres avatares superpuestos: se ve de un vistazo que son varios.
                    Box(Modifier.size(width = (32 + 18 * (minOf(elegidos.size, 3) - 1)).dp, height = 32.dp)) {
                        elegidos.take(3).forEachIndexed { i, e ->
                            Box(Modifier.offset(x = (18 * i).dp)) { Iniciales(e.nombre, seleccionado = true) }
                        }
                    }
                    Text(
                        "${NuevoAnuncioViewModel.alumnos(elegidos.size)} elegidos",
                        style = AuText.Input, color = MyForegroundColor,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f)
                            .padding(start = 10.dp)
                    )
                }
            }
            if (error != null) Icon(Icons.Filled.Error, null, tint = MyPrioHigh)
            Icon(Icons.Filled.ArrowDropDown, null, tint = MyMutedForegroundColor)
        }
        if (elegidos.size > 1) {
            FlowRow(
                Modifier.padding(top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                elegidos.forEach { e ->
                    Row(
                        Modifier
                            .background(MyPrivateBg, RoundedCornerShape(16.dp))
                            .padding(start = 10.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(NuevoAnuncioViewModel.nombreCorto(e), style = AuText.Label, color = MyPrivateFg)
                        Box(
                            Modifier
                                .size(28.dp)
                                .clickable { onQuitar(e.student_id) },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Filled.Close, contentDescription = "Quitar a ${e.nombrePila}", tint = MyPrivateFg, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        }
        Text(
            error ?: ui.curso?.let { "Solo estudiantes matriculados en ${it.codigoConGrupo}" } ?: "",
            style = AuText.Caption,
            color = if (error != null) MyPrioHighFg else MyMutedForegroundColor,
            modifier = Modifier.padding(start = 4.dp, top = 4.dp)
        )
    }
}

/** Tres opciones visibles con color + ícono + texto (sin desplegables). */
@Composable
private fun SelectorPrioridad(prioridad: Int, onPrioridad: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Prioridad.todas.forEach { p ->
            val activo = p == prioridad
            val c = coloresPrioridad(p)
            OutlinedButton(
                onClick = { onPrioridad(p) },
                modifier = Modifier
                    .weight(1f)
                    .height(40.dp),
                shape = RoundedCornerShape(8.dp),
                border = BorderStroke(if (activo) 2.dp else 1.dp, if (activo) c.franja else MyBorderColor),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = if (activo) c.fondo else MySurfaceColor,
                    contentColor = if (activo) c.texto else MyForegroundColor
                ),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 4.dp)
            ) {
                Icon(
                    if (activo) Icons.Filled.Check else Icons.Filled.Flag, null,
                    tint = if (activo) c.texto else c.franja, modifier = Modifier.size(16.dp)
                )
                Text(Prioridad.etiqueta(p), style = AuText.LabelLarge, modifier = Modifier.padding(start = 6.dp))
            }
        }
    }
}

/** Resumen fijo del destinatario + botón que lo repite (redundancia deliberada en lo crítico). */
@Composable
private fun BarraEnvio(
    resumen: ResumenDestinatario,
    textoBoton: String,
    enviando: Boolean,
    onEnviar: () -> Unit
) {
    val (fondo, color, icono) = when (resumen.tono) {
        ResumenDestinatario.Tono.PUBLICO -> Triple(MyPublicBg, MyPublicFg, Icons.Filled.Groups)
        ResumenDestinatario.Tono.PRIVADO -> Triple(MyPrivateBg, MyPrivateFg, Icons.Filled.Lock)
        ResumenDestinatario.Tono.ERROR -> Triple(MyPrioHighBg, MyPrioHighFg, Icons.Filled.Error)
        ResumenDestinatario.Tono.NEUTRO -> Triple(MyBorderColor, MyMutedForegroundColor, Icons.Filled.Groups)
    }
    // Teléfono en horizontal (poca altura): resumen y botón en una sola fila, para que la
    // zona fija no tape más de la mitad del formulario. En vertical, uno sobre otro.
    val compacta = esAlturaCompacta()
    val resumenFila: @Composable (Modifier) -> Unit = { mod ->
        Row(
            mod
                .background(fondo, RoundedCornerShape(10.dp))
                .padding(horizontal = 14.dp, vertical = if (compacta) 6.dp else 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icono, null, tint = color)
            Column(Modifier.padding(start = 12.dp)) {
                Text(resumen.titulo, style = AuText.LabelLarge, color = color,
                    maxLines = if (compacta) 1 else Int.MAX_VALUE, overflow = TextOverflow.Ellipsis)
                Text(resumen.detalle, style = AuText.Caption, color = color,
                    maxLines = if (compacta) 1 else Int.MAX_VALUE, overflow = TextOverflow.Ellipsis)
            }
        }
    }
    val boton: @Composable (Modifier) -> Unit = { mod ->
        Button(
            onClick = onEnviar,
            modifier = mod.height(44.dp),
            colors = ButtonDefaults.buttonColors(containerColor = MyPrimaryColor),
            shape = RoundedCornerShape(22.dp)
        ) {
            if (enviando) {
                CircularProgressIndicator(Modifier.size(20.dp), color = MyPrimaryForegroundColor, strokeWidth = 2.dp)
            } else {
                Text(textoBoton, style = AuText.LabelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
    val contenedor = Modifier
        .fillMaxWidth()
        .background(MyBackgroundColor)
        .navigationBarsPadding()
        .imePadding()
        .padding(horizontal = 16.dp, vertical = if (compacta) 8.dp else 12.dp)
    if (compacta) {
        Row(contenedor, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            resumenFila(Modifier.weight(1f))
            boton(Modifier.widthIn(min = 220.dp))
        }
    } else {
        Column(contenedor, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            resumenFila(Modifier.fillMaxWidth())
            boton(Modifier.fillMaxWidth())
        }
    }
}

@Composable
fun Iniciales(nombre: String, seleccionado: Boolean, tam: androidx.compose.ui.unit.Dp = 32.dp) {
    // Solo palabras que empiezan con letra: "(pendiente), Estudiante" → "E", no "E(".
    val ini = nombre.split(' ', ',')
        .mapNotNull { palabra -> palabra.firstOrNull { it.isLetter() }?.takeIf { palabra.first().isLetter() } }
        .take(2)
        .joinToString("") { it.uppercase() }
        .ifEmpty { "?" }
    Box(
        Modifier
            .size(tam)
            .background(if (seleccionado) MyPrivateFg else MyPrivateBg, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Text(ini, style = AuText.Label, color = if (seleccionado) MyPrimaryForegroundColor else MyPrivateFg)
    }
}

/** Confirmación SOLO para privados (mq16): repite destinatario, curso, título y prioridad. */
@Composable
private fun ConfirmarPrivadoDialog(ui: FormUiState, onConfirmar: () -> Unit, onRevisar: () -> Unit) {
    val elegidos = ui.seleccionados.takeIf { it.isNotEmpty() } ?: return
    val varios = elegidos.size > 1
    val prioridad = coloresPrioridad(ui.datos.prioridad)
    AlertDialog(
        onDismissRequest = onRevisar,
        containerColor = MySurfaceColor,
        icon = {
            Box(
                Modifier
                    .size(48.dp)
                    .background(MyPrivateBg, CircleShape),
                contentAlignment = Alignment.Center
            ) { Icon(Icons.Filled.Lock, null, tint = MyPrivateFg) }
        },
        title = { Text("¿Enviar anuncio privado?", style = AuText.Headline) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .background(MyBackgroundColor, RoundedCornerShape(8.dp))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilaDato(
                        "Para",
                        if (varios) "${NuevoAnuncioViewModel.alumnos(elegidos.size)}: " +
                            Destinatarios.texto(elegidos.map { NuevoAnuncioViewModel.nombreCorto(it) }, max = 3)
                        else NuevoAnuncioViewModel.nombreCompleto(elegidos[0]),
                        // Destinatarios: lo más importante de confirmar, que no se corte.
                        maxLineas = 4
                    )
                    FilaDato("Curso", ui.curso?.courseCode ?: "")
                    FilaDato("Título", ui.datos.titulo.trim())
                    FilaDato("Prioridad", Prioridad.etiqueta(ui.datos.prioridad), prioridad.texto)
                }
                Text(
                    if (varios) "Solo estos estudiantes podrán verlo. Verán a quiénes se envió y compartirán los comentarios. Ningún otro estudiante del curso lo recibirá."
                    else "Solo este estudiante podrá verlo y responderlo. Ningún otro estudiante del curso lo recibirá.",
                    style = AuText.Body, color = MyMutedForegroundColor
                )
            }
        },
        confirmButton = {
            Button(onClick = onConfirmar, colors = ButtonDefaults.buttonColors(containerColor = MyPrimaryColor)) {
                Text(if (varios) "Enviar a ${elegidos.size}" else "Enviar a ${elegidos[0].nombrePila}")
            }
        },
        dismissButton = { TextButton(onClick = onRevisar) { Text("Revisar", color = MyPrimaryColor) } }
    )
}

@Composable
private fun FilaDato(etiqueta: String, valor: String, color: Color = MyForegroundColor, maxLineas: Int = 2) {
    Row {
        Text(etiqueta, style = AuText.Caption, color = MyMutedForegroundColor, modifier = Modifier.size(width = 72.dp, height = 20.dp))
        Text(valor, style = AuText.LabelLarge, color = color, maxLines = maxLineas, overflow = TextOverflow.Ellipsis)
    }
}
