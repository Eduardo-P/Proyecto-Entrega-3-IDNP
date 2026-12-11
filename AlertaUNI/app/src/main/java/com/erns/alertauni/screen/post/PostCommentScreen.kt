package com.erns.alertauni.screen.post

import com.erns.alertauni.domain.muro.Destinatarios
import com.erns.alertauni.domain.muro.Nombres
import androidx.compose.foundation.clickable

import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow

import androidx.compose.runtime.mutableStateOf

import androidx.compose.runtime.saveable.rememberSaveable

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.outlined.CommentsDisabled
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.erns.alertauni.screen.post.components.CursoChip
import com.erns.alertauni.screen.post.components.PrioridadChip
import com.erns.alertauni.screen.post.components.TipoChip
import com.erns.alertauni.screen.post.components.comentariosTexto
import com.erns.alertauni.ui.theme.AuText
import com.erns.alertauni.ui.theme.MyForegroundColor
import com.erns.alertauni.ui.theme.MyMutedColor
import com.erns.alertauni.ui.theme.MyMutedForegroundColor
import com.erns.alertauni.ui.theme.MyPrimaryColor
import com.erns.alertauni.ui.theme.MyPrimaryForegroundColor
import com.erns.alertauni.ui.theme.MyPrioHighFg
import com.erns.alertauni.ui.theme.MyPrioMedBg
import com.erns.alertauni.ui.theme.MyPrioMedFg
import com.erns.alertauni.ui.theme.MyPrivateFg
import com.erns.alertauni.ui.theme.MySecondaryColor
import com.erns.alertauni.ui.theme.MySurfaceColor
import kotlinx.coroutines.launch

/**
 * Comentarios del anuncio (portado de la Parte 2, mq20), ahora en tiempo real: el anuncio
 * arriba como contexto, burbujas en orden cronológico con el más nuevo abajo y entrada
 * bloqueada con explicación si los comentarios están cerrados.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PostCommentScreen(
    onVolver: () -> Unit,
    viewModel: PostCommentViewModel = hiltViewModel(),
) {
    // collectAsStateWithLifecycle: en segundo plano deja de observar y, con
    // WhileSubscribed(5 s) en el ViewModel, el canal realtime se libera.
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(Unit) { viewModel.mensajes.collect { snackbar.showSnackbar(it) } }

    Scaffold(
        containerColor = MySecondaryColor,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = { Text("Anuncio", style = AuText.Headline) },
                navigationIcon = {
                    IconButton(onClick = onVolver) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Volver") }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MyPrimaryColor,
                    titleContentColor = MyPrimaryForegroundColor,
                    navigationIconContentColor = MyPrimaryForegroundColor
                )
            )
        },
        bottomBar = {
            EntradaComentario(
                texto = viewModel.texto,
                bloqueada = ui.escrituraBloqueada,
                enviando = ui.enviando,
                puedeEnviar = ui.puedeEnviar(viewModel.texto),
                onTexto = viewModel::onTexto,
                onEnviar = viewModel::enviar
            )
        }
    ) { padding ->
        Column(
            Modifier
                .padding(padding)
                .fillMaxSize()
        ) {
            ui.post?.let { post ->
                Column(
                    Modifier
                        .fillMaxWidth()
                        .background(MySurfaceColor)
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        CursoChip(post.courseCode)
                        TipoChip(post.isPrivate)
                        PrioridadChip(post.priority)
                    }
                    Text(post.title, style = AuText.Title, color = MyForegroundColor)
                    if (post.isPrivate) {
                        Text(
                            // Aquí sí se listan todos: comparten este hilo de comentarios.
                            // El estudiante se ve a sí mismo como «ti», igual que en su tarjeta.
                            if (ui.esDocente) {
                                "Para: ${Destinatarios.texto(post.receiverNames, max = 10)}"
                            } else {
                                Destinatarios.paraTiConNombres(post.receiverIds, post.receiverNames, ui.miId)
                            },
                            style = AuText.Label, color = MyPrivateFg
                        )
                    }
                    // Contenido completo: esta pantalla es el destino al tocar una notificación
                    // (que solo trae título y resumen). Largo → 4 líneas + «Ver más».
                    // Expandido, ocupa como máximo ~45 % del alto con desplazamiento propio:
                    // antes un anuncio de 2000 caracteres llenaba la pantalla, se cortaba sin
                    // poder leer el final y tapaba los comentarios.
                    var expandido by rememberSaveable(post.postId) { mutableStateOf(false) }
                    var recortado by remember(post.postId) { mutableStateOf(false) }
                    val altoMax = (LocalConfiguration.current.screenHeightDp * 0.45f).dp
                    if (expandido) {
                        Text(
                            post.content,
                            style = AuText.Body,
                            color = MyForegroundColor,
                            modifier = Modifier
                                .heightIn(max = altoMax)
                                .verticalScroll(rememberScrollState())
                        )
                    } else {
                        Text(
                            post.content,
                            style = AuText.Body,
                            color = MyForegroundColor,
                            maxLines = 4,
                            overflow = TextOverflow.Ellipsis,
                            onTextLayout = { recortado = it.hasVisualOverflow },
                            modifier = Modifier.clickable(enabled = recortado) { expandido = true }
                        )
                    }
                    if (expandido || recortado) {
                        Text(
                            if (expandido) "Ver menos" else "Ver más",
                            style = AuText.LabelLarge,
                            color = MyPrimaryColor,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable { expandido = !expandido }
                                .padding(vertical = 4.dp)
                        )
                    }
                    Text(
                        "${ui.fechaPost} · ${comentariosTexto(post.countComments)}",
                        style = AuText.Caption, color = MyMutedForegroundColor
                    )
                }
                if (!post.allowComments) {
                    AvisoComentariosCerrados(esDocente = ui.esDocente, onHabilitar = viewModel::alternarComentarios)
                }
            }

            when {
                ui.cargando -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = MyPrimaryColor)
                }
                ui.error != null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(ui.error ?: "", style = AuText.Body, color = MyMutedForegroundColor)
                        TextButton(onClick = viewModel::cargar) { Text("Reintentar", color = MyPrimaryColor) }
                    }
                }
                ui.comentarios.isEmpty() -> Box(
                    Modifier
                        .fillMaxSize()
                        .padding(32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        if (ui.escrituraBloqueada) "No hay comentarios y la escritura está cerrada."
                        else "Aún no hay comentarios. Escribe el primero.",
                        style = AuText.Body, color = MyMutedForegroundColor
                    )
                }
                else -> ListaComentarios(ui.comentarios)
            }
        }
    }
}

/**
 * Lista tipo WhatsApp: orden cronológico, el más nuevo abajo.
 *  - Al llegar uno nuevo, se baja hasta él SOLO si el usuario ya estaba abajo o si el
 *    comentario es suyo; si estaba leyendo más arriba no se le mueve y aparece el botón
 *    «N nuevos».
 */
@Composable
private fun ListaComentarios(comentarios: List<ComentarioUi>) {
    val estado = rememberLazyListState()
    val scope = rememberCoroutineScope()
    var vistos by remember { mutableIntStateOf(0) }
    var sinVer by remember { mutableIntStateOf(0) }

    // Key = cantidad de comentarios: corre una vez por cada cambio de tamaño de la lista.
    LaunchedEffect(comentarios.size) {
        val total = comentarios.size
        if (total == 0) return@LaunchedEffect
        val ultimoVisible = estado.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
        val estabaAbajo = vistos == 0 || ultimoVisible >= vistos - 1
        if (estabaAbajo || comentarios.last().comentario.isMine) {
            if (vistos == 0) estado.scrollToItem(total - 1) else estado.animateScrollToItem(total - 1)
            sinVer = 0
        } else if (total > vistos) {
            sinVer += total - vistos
        }
        vistos = total
    }
    // Si el usuario baja por su cuenta hasta el final, ya vio los nuevos.
    LaunchedEffect(estado) {
        snapshotFlow { estaAlFinal(estado) }.collect { if (it) sinVer = 0 }
    }
    // Al abrir el teclado el área de la lista se achica y LazyColumn conserva el
    // primer elemento visible: los últimos comentarios quedarían tapados. Como en
    // WhatsApp, se desplaza la lista lo mismo que se achicó, para que lo que estaba
    // abajo siga a la vista. Al cerrar el teclado no hace falta: la lista crece.
    LaunchedEffect(estado) {
        var altoPrevio = 0
        snapshotFlow { estado.layoutInfo.viewportSize.height }.collect { alto ->
            if (altoPrevio > 0 && alto < altoPrevio) estado.scrollBy((altoPrevio - alto).toFloat())
            altoPrevio = alto
        }
    }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            state = estado,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(comentarios, key = { it.comentario.id }) { c ->
                c.separador?.let { dia ->
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            dia, style = AuText.Caption, color = MyMutedForegroundColor,
                            modifier = Modifier
                                .background(MySurfaceColor, RoundedCornerShape(12.dp))
                                .padding(horizontal = 12.dp, vertical = 4.dp)
                        )
                    }
                }
                Burbuja(c)
            }
        }
        if (sinVer > 0) {
            SmallFloatingActionButton(
                onClick = {
                    scope.launch { estado.animateScrollToItem(comentarios.lastIndex) }
                    sinVer = 0
                },
                containerColor = MyPrimaryColor,
                contentColor = MyPrimaryForegroundColor,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 12.dp)
            ) {
                Row(Modifier.padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.KeyboardArrowDown, null)
                    Text(if (sinVer == 1) "1 nuevo" else "$sinVer nuevos", style = AuText.LabelLarge)
                }
            }
        }
    }
}

private fun estaAlFinal(estado: LazyListState): Boolean {
    val info = estado.layoutInfo
    val ultimo = info.visibleItemsInfo.lastOrNull()?.index ?: return true
    return ultimo >= info.totalItemsCount - 1
}

@Composable
private fun Burbuja(c: ComentarioUi) {
    val mio = c.comentario.isMine
    Box(Modifier.fillMaxWidth(), contentAlignment = if (mio) Alignment.CenterEnd else Alignment.CenterStart) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = if (mio) Color(0xFFDCF8C6) else MySurfaceColor,
            shadowElevation = 1.dp,
            modifier = Modifier.widthIn(max = 300.dp)
        ) {
            Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                if (!mio) {
                    Text(Nombres.formatoTitulo(c.comentario.authorName), style = AuText.Label, color = MyPrimaryColor)
                }
                Text(c.comentario.content, style = AuText.Body, color = MyForegroundColor)
                Text(c.hora, style = AuText.Small, color = MyMutedForegroundColor, modifier = Modifier.align(Alignment.End))
            }
        }
    }
}

@Composable
private fun AvisoComentariosCerrados(esDocente: Boolean, onHabilitar: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .background(MyPrioMedBg)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Outlined.CommentsDisabled, null, tint = MyPrioMedFg)
        Column(
            Modifier
                .weight(1f)
                .padding(start = 12.dp)
        ) {
            Text("Comentarios deshabilitados", style = AuText.LabelLarge, color = MyPrioMedFg)
            Text(
                if (esDocente) "Nadie puede escribir, tampoco tú. Los comentarios anteriores siguen visibles."
                else "El docente cerró los comentarios. Los anteriores siguen visibles.",
                style = AuText.Caption, color = MyPrioMedFg
            )
        }
        if (esDocente) {
            TextButton(onClick = onHabilitar) { Text("Habilitar", style = AuText.LabelLarge, color = MyPrimaryColor) }
        }
    }
}

@Composable
private fun EntradaComentario(
    texto: String,
    bloqueada: Boolean,
    enviando: Boolean,
    puedeEnviar: Boolean,
    onTexto: (String) -> Unit,
    onEnviar: () -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .background(MySecondaryColor)
            .navigationBarsPadding()
            .imePadding()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        TextField(
            value = if (bloqueada) "" else texto,
            onValueChange = onTexto,
            enabled = !bloqueada && !enviando,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(28.dp),
            placeholder = {
                Text(if (bloqueada) "Comentarios cerrados" else "Escribe un comentario", style = AuText.Input)
            },
            leadingIcon = if (bloqueada) {
                { Icon(Icons.Filled.Lock, contentDescription = "Comentarios cerrados") }
            } else null,
            trailingIcon = {
                if (enviando) {
                    CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = MyPrimaryColor)
                } else {
                    IconButton(onClick = onEnviar, enabled = puedeEnviar) {
                        Icon(Icons.AutoMirrored.Outlined.Send, contentDescription = "Enviar comentario")
                    }
                }
            },
            colors = TextFieldDefaults.colors(
                focusedContainerColor = MySurfaceColor,
                unfocusedContainerColor = MySurfaceColor,
                disabledContainerColor = MyMutedColor,
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent,
                disabledIndicatorColor = Color.Transparent,
                focusedTrailingIconColor = MyPrimaryColor,
                unfocusedTrailingIconColor = MyPrimaryColor
            ),
            maxLines = 4,
            textStyle = AuText.Body,
            // Solo cerca del límite, para no recargar la entrada en el uso normal.
            supportingText = if (!bloqueada && texto.length >= MAX_COMENTARIO - 200) {
                {
                    Text(
                        "${texto.length} / $MAX_COMENTARIO",
                        style = AuText.Caption,
                        color = if (texto.length >= MAX_COMENTARIO) MyPrioHighFg else MyMutedForegroundColor,
                        modifier = Modifier.fillMaxWidth(),
                        textAlign = TextAlign.End
                    )
                }
            } else null
        )
    }
}
