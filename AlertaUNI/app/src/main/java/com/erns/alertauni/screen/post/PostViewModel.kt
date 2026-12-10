package com.erns.alertauni.screen.post

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.erns.alertauni.data.local.MuroPostEntity
import com.erns.alertauni.data.local.PendingPostEntity
import com.erns.alertauni.data.model.CatalogCourseEntity
import com.erns.alertauni.data.repository.NuevoAnuncio
import com.erns.alertauni.data.repository.PostRepository
import com.erns.alertauni.domain.manager.DataStoreHelper
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Muro: la lista viene de Room (Flow → StateFlow). La red solo actualiza Room,
 * así que la UI se refresca sola cuando llega una descarga o se confirma un envío.
 * (La interfaz rediseñada de la Parte 2 se porta en la Fase 3.)
 */
@HiltViewModel
class PostViewModel @Inject constructor(
    private val repository: PostRepository,
    private val dataStoreHelper: DataStoreHelper
) : ViewModel() {
    private val TAG = "PostViewModel"

    /** Estado de la descarga (no de la lista: la lista siempre es la de Room). */
    sealed interface SyncState {
        data object Idle : SyncState
        data object Loading : SyncState
        data class Error(val message: String) : SyncState
    }

    // WhileSubscribed(5 s): la consulta a Room sigue viva durante una rotación
    // y se detiene si la pantalla deja de observarla.
    val announcements: StateFlow<List<MuroPostEntity>> = repository.observarMuro()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val pendientes: StateFlow<List<PendingPostEntity>> = repository.observarPendientes()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _syncState = MutableStateFlow<SyncState>(SyncState.Idle)
    val syncState: StateFlow<SyncState> = _syncState.asStateFlow()

    private val _catalogCourses = MutableStateFlow<List<CatalogCourseEntity>>(emptyList())
    val catalogCourses: StateFlow<List<CatalogCourseEntity>> = _catalogCourses

    private val _username = MutableStateFlow("")
    val username: StateFlow<String> = _username

    init {
        loadUserInfo()
        getCourseCatalog()
        refrescar()
        // Si quedaron pendientes de una sesión anterior, vuelven a la cola.
        viewModelScope.launch { repository.reanudarPendientes() }
    }

    private fun loadUserInfo() {
        viewModelScope.launch {
            _username.value = dataStoreHelper.getFirstname() + " " + dataStoreHelper.getSurname()
        }
    }

    /** Descarga tras el login (y al pedir actualizar). Sin red, el muro muestra lo guardado en Room. */
    fun refrescar() {
        viewModelScope.launch {
            _syncState.value = SyncState.Loading
            _syncState.value = repository.refrescar().fold(
                onSuccess = { SyncState.Idle },
                onFailure = {
                    Log.d(TAG, "No se pudo actualizar: ${it.message}")
                    SyncState.Error("Sin conexión: se muestran los anuncios guardados.")
                }
            )
        }
    }

    /**
     * Enviar: el anuncio se guarda como PENDIENTE y WorkManager lo publica
     * cuando haya red. Funciona igual con o sin conexión.
     */
    fun sendPost(
        courseCatalogId: String,
        courseCode: String,
        courseName: String,
        titlePost: String,
        contentPost: String
    ) {
        viewModelScope.launch {
            repository.encolarAnuncio(
                NuevoAnuncio(
                    courseCatalogId = courseCatalogId,
                    courseCode = courseCode,
                    courseName = courseName,
                    title = titlePost,
                    content = contentPost
                )
            )
        }
    }

    fun reintentar(clientUuid: String) {
        viewModelScope.launch { repository.reintentarPendiente(clientUuid) }
    }

    fun descartar(clientUuid: String) {
        viewModelScope.launch { repository.descartarPendiente(clientUuid) }
    }

    private fun getCourseCatalog() {
        viewModelScope.launch {
            repository.getCourseCatalog().onSuccess { courses ->
                _catalogCourses.value = courses
            }.onFailure {
                Log.d(TAG, "Error loading course catalog: ${it.message}")
            }
        }
    }
}
