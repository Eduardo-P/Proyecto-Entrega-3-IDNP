package com.erns.alertauni.screen.course

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.erns.alertauni.data.model.StudentEnrollment
import com.erns.alertauni.ui.theme.AuText
import com.erns.alertauni.ui.theme.MyForegroundColor
import com.erns.alertauni.ui.theme.MyMutedColor
import com.erns.alertauni.ui.theme.MyMutedForegroundColor
import com.erns.alertauni.ui.theme.MyPrimaryColor
import com.erns.alertauni.ui.theme.MyPrioLow
import com.erns.alertauni.ui.theme.MySurfaceColor

/**
 * Código de clase del docente: grande y legible para dictarlo o escribirlo en la pizarra,
 * con copiar y compartir. En gris si la matrícula está cerrada (el código no funciona).
 */
@Composable
fun CodigoClaseBox(
    codigo: String?,
    habilitado: Boolean,
    mensajeCompartir: String,
    onCopiado: () -> Unit
) {
    val context = LocalContext.current
    Row(
        Modifier
            .fillMaxWidth()
            .background(MyMutedColor, RoundedCornerShape(10.dp))
            .padding(start = 14.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text("CÓDIGO DE CLASE", style = AuText.Small, color = MyMutedForegroundColor)
            Text(
                codigo ?: "—",
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                fontSize = 22.sp,
                letterSpacing = 2.sp,
                color = if (habilitado) MyPrimaryColor else MyMutedForegroundColor
            )
        }
        if (codigo != null) {
            IconButton(onClick = { copiarCodigo(context, codigo); onCopiado() }) {
                Icon(Icons.Outlined.ContentCopy, contentDescription = "Copiar código", tint = MyPrimaryColor)
            }
            IconButton(onClick = { compartirTexto(context, mensajeCompartir) }) {
                Icon(Icons.Outlined.Share, contentDescription = "Compartir código", tint = MyPrimaryColor)
            }
        }
    }
}

/** Texto para compartir el código por WhatsApp, correo o el aula virtual. */
fun mensajeInvitacion(curso: StudentEnrollment, codigo: String): String =
    "Únete a ${curso.courseCode} · Grupo ${curso.groupType} (${curso.semester}) en AlertaUNI: " +
        "pestaña Cursos → «Unirme a un curso» y escribe el código $codigo"

fun copiarCodigo(context: Context, codigo: String) {
    val clipboard = context.getSystemService(ClipboardManager::class.java)
    clipboard.setPrimaryClip(ClipData.newPlainText("Código de clase", codigo))
}

fun compartirTexto(context: Context, texto: String) {
    val envio = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, texto)
    }
    context.startActivity(Intent.createChooser(envio, "Compartir código de clase"))
}

/**
 * Confirmación con ícono verde (EnrollSuccessDialog de la Parte 1): un Toast desaparece
 * rápido y se puede pasar por alto; el diálogo deja claro el resultado y espera «Continuar».
 */
@Composable
fun ExitoDialog(
    titulo: String,
    detalle: String,
    textoBoton: String,
    onContinuar: () -> Unit,
    contenidoExtra: @Composable () -> Unit = {}
) {
    AlertDialog(
        onDismissRequest = onContinuar,
        containerColor = MySurfaceColor,
        icon = { Icon(Icons.Filled.CheckCircle, null, tint = MyPrioLow, modifier = Modifier.size(48.dp)) },
        title = { Text(titulo, style = AuText.Headline, color = MyForegroundColor, textAlign = TextAlign.Center) },
        text = {
            Column(
                Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(detalle, style = AuText.Body, color = MyMutedForegroundColor, textAlign = TextAlign.Center)
                contenidoExtra()
            }
        },
        confirmButton = {
            Button(
                onClick = onContinuar,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = MyPrimaryColor)
            ) { Text(textoBoton, style = AuText.LabelLarge) }
        }
    )
}
