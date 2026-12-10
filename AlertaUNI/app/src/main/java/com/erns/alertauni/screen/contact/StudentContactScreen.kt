package com.erns.alertauni.screen.contact

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.PersonSearch
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.erns.alertauni.screen.common.escribirCorreo
import com.erns.alertauni.screen.post.components.CabeceraPantalla
import com.erns.alertauni.screen.post.components.CargandoMuro
import com.erns.alertauni.screen.post.components.CursoChip
import com.erns.alertauni.screen.post.components.EstadoMuro
import com.erns.alertauni.screen.post.components.IconosEstado
import com.erns.alertauni.ui.theme.AuText
import com.erns.alertauni.ui.theme.MyBorderColor
import com.erns.alertauni.ui.theme.MyForegroundColor
import com.erns.alertauni.ui.theme.MyPrimaryColor
import com.erns.alertauni.ui.theme.MyPrimaryForegroundColor
import com.erns.alertauni.ui.theme.MySecondaryColor
import com.erns.alertauni.ui.theme.MySurfaceColor

/**
 * Contactos del estudiante: sus docentes, con los cursos que le dictan y su correo.
 * En el proyecto base esta pantalla estaba vacía.
 */
@Composable
fun StudentContactScreen(
    viewModel: ContactViewModel = hiltViewModel(),
) {
    val usuario by viewModel.username.collectAsStateWithLifecycle()
    val cargados by viewModel.cursosCargados.collectAsStateWithLifecycle()
    val docentes by viewModel.docentes.collectAsStateWithLifecycle()

    Column(Modifier.fillMaxSize().background(MySecondaryColor)) {
        CabeceraPantalla(usuario, "Mis docentes")
        when {
            cargados == null -> CargandoMuro()
            cargados == false -> EstadoMuro(
                icono = IconosEstado.error,
                titulo = "No se pudieron cargar tus docentes",
                detalle = "Revisa tu conexión e inténtalo de nuevo.",
                accionPrincipal = "Reintentar" to viewModel::getCourses
            )
            docentes.isEmpty() -> EstadoMuro(
                icono = Icons.Outlined.PersonSearch,
                titulo = "Aún no tienes docentes",
                detalle = "Cuando te unas a un curso desde «Cursos», su docente aparecerá aquí."
            )
            else -> LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(docentes, key = { it.email }) { DocenteCard(it) }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DocenteCard(docente: DocenteContacto) {
    val context = LocalContext.current
    Card(
        Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MySurfaceColor),
        border = BorderStroke(1.dp, MyBorderColor),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.Top) {
            Box(
                Modifier.size(40.dp).background(MyPrimaryColor, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text(iniciales(docente.nombre), style = AuText.LabelLarge, color = MyPrimaryForegroundColor)
            }
            Column(Modifier.weight(1f).padding(start = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(docente.nombre, style = AuText.Title, color = MyForegroundColor)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    docente.cursos.forEach { CursoChip(it) }
                }
                Row(
                    Modifier.clickable { escribirCorreo(context, docente.email) }.padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Outlined.Email, contentDescription = "Escribir correo", tint = MyPrimaryColor, modifier = Modifier.size(16.dp))
                    Text(docente.email, style = AuText.Label, color = MyPrimaryColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

private fun iniciales(nombre: String): String =
    nombre.split(" ").filter { p -> p.firstOrNull()?.isLetter() == true }.take(2)
        .joinToString("") { it.first().uppercase() }
