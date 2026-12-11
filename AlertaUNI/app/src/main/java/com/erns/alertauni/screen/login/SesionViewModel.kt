package com.erns.alertauni.screen.login

import android.content.Context
import androidx.compose.runtime.compositionLocalOf
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.erns.alertauni.domain.manager.CierreSesion
import com.erns.alertauni.domain.manager.DataStoreHelper
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Menú de la cuenta (cabecera de las pestañas): muestra con qué correo se entró y permite
 * cerrar sesión. Necesario desde que «Recordar cuenta» entra sin pasar por el selector:
 * sin esta salida no habría forma de cambiar de cuenta.
 */
@HiltViewModel
class SesionViewModel @Inject constructor(
    private val dataStoreHelper: DataStoreHelper,
    private val cierreSesion: CierreSesion
) : ViewModel() {

    private val _correo = MutableStateFlow("")
    val correo: StateFlow<String> = _correo.asStateFlow()

    /** true mientras se desregistra el token y se cierra la sesión (puede tardar unos segundos). */
    private val _cerrando = MutableStateFlow(false)
    val cerrando: StateFlow<Boolean> = _cerrando.asStateFlow()

    /**
     * Se llama cada vez que aparece el menú principal: este ViewModel vive en la Activity,
     * y tras cerrar sesión puede entrar otra cuenta con otro correo.
     */
    fun cargarCorreo() {
        viewModelScope.launch { _correo.value = dataStoreHelper.getEmail() }
    }

    fun cerrarSesion(context: Context, onCerrada: () -> Unit) {
        if (_cerrando.value) return
        _cerrando.value = true
        viewModelScope.launch {
            try {
                cierreSesion.cerrar(context)
            } finally {
                _cerrando.value = false
            }
            onCerrada()
        }
    }
}

/** Lo que la cabecera necesita del menú de la cuenta. null = sin menú (p. ej. en previews). */
data class MenuCuenta(
    val correo: String,
    val cerrando: Boolean,
    val onCerrarSesion: () -> Unit
)

val LocalMenuCuenta = compositionLocalOf<MenuCuenta?> { null }
