package com.erns.alertauni.screen.login

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel

/**
 * Cuenta de Google que no está precargada como docente ni estudiante.
 *
 * Los roles los define el backend (filas precargadas en professor/student,
 * vinculadas por correo); el usuario NO puede elegir su rol. Esta pantalla
 * reemplaza al antiguo formulario "Docente / Estudiante" de la app base,
 * que permitía autoasignarse un rol.
 */
@Composable
fun ProfileScreen(
    onSignedOut: () -> Unit,
    viewModel: LoginViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val account by viewModel.googleAccountRequest.collectAsState()

    LaunchedEffect(Unit) { viewModel.getUserInfo() }

    UnregisteredAccountLayout(
        email = account?.email.orEmpty(),
        onUseAnotherAccount = { viewModel.signOut(context, onSignedOut) }
    )
}

@Composable
fun UnregisteredAccountLayout(
    email: String,
    onUseAnotherAccount: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = Icons.Filled.Warning,
            contentDescription = null,
            modifier = Modifier.size(64.dp),
            tint = MaterialTheme.colorScheme.error
        )
        Spacer(Modifier.height(16.dp))
        Text(
            text = "Cuenta no registrada",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(12.dp))
        if (email.isNotBlank()) {
            Text(
                text = email,
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(8.dp))
        }
        Text(
            text = "Este correo no figura como docente ni como estudiante en AlertaUNI. " +
                "Ingresa con tu correo institucional registrado o pide a tu docente que te agregue.",
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(24.dp))
        Button(
            onClick = onUseAnotherAccount,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
        ) {
            Text("Usar otra cuenta")
        }
    }
}
