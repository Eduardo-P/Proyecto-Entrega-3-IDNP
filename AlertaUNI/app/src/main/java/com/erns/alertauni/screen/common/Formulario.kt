package com.erns.alertauni.screen.common

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.erns.alertauni.ui.theme.AuText
import com.erns.alertauni.ui.theme.MyBorderColor
import com.erns.alertauni.ui.theme.MyForegroundColor
import com.erns.alertauni.ui.theme.MyMutedForegroundColor
import com.erns.alertauni.ui.theme.MyPrimaryColor
import com.erns.alertauni.ui.theme.MyPrioHighFg
import com.erns.alertauni.ui.theme.MyPublicBg
import com.erns.alertauni.ui.theme.MyPublicFg
import com.erns.alertauni.ui.theme.MySurfaceColor

/** Componentes comunes de los formularios (nuevo anuncio, nuevo curso). */

@Composable
fun Etiqueta(texto: String, error: Boolean = false) {
    Text(texto, style = AuText.Caption, color = if (error) MyPrioHighFg else MyMutedForegroundColor)
}

@Composable
fun Espacio() = Spacer(Modifier.height(8.dp))

@Composable
fun coloresCampo() = OutlinedTextFieldDefaults.colors(
    focusedContainerColor = MySurfaceColor,
    unfocusedContainerColor = MySurfaceColor,
    errorContainerColor = MySurfaceColor,
    unfocusedBorderColor = MyBorderColor,
    focusedBorderColor = MyPrimaryColor
)

/** Opciones excluyentes siempre visibles (grupo, tipo, semestre…): un toque, sin desplegables. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun <T> SelectorOpciones(
    opciones: List<Pair<T, String>>,
    seleccionada: T?,
    onElegir: (T) -> Unit,
    modifier: Modifier = Modifier.fillMaxWidth()
) {
    SingleChoiceSegmentedButtonRow(modifier) {
        opciones.forEachIndexed { i, (valor, texto) ->
            val activo = valor == seleccionada
            SegmentedButton(
                selected = activo,
                onClick = { onElegir(valor) },
                shape = SegmentedButtonDefaults.itemShape(i, opciones.size),
                icon = { if (activo) Icon(Icons.Filled.Check, null, modifier = Modifier.size(16.dp)) },
                colors = SegmentedButtonDefaults.colors(
                    activeContainerColor = MyPublicBg,
                    activeContentColor = MyPublicFg,
                    inactiveContainerColor = MySurfaceColor,
                    inactiveContentColor = MyForegroundColor,
                    activeBorderColor = MyBorderColor,
                    inactiveBorderColor = MyBorderColor
                )
            ) { Text(texto, style = AuText.LabelLarge, maxLines = 1) }
        }
    }
}
