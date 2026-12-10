package com.erns.alertauni.domain.muro

import com.erns.alertauni.data.local.MuroPostEntity

/**
 * Estado de búsqueda y filtros del muro. Los criterios se combinan con AND.
 * Portado de la Parte 2; ahora filtra las filas de Room (MuroPostEntity).
 */
data class FiltroMuro(
    val texto: String = "",
    val curso: String? = null,        // código del curso (p. ej. "IDNP")
    val privado: Boolean? = null,     // null = todos; true = privados; false = públicos
    val prioridad: Int? = null,
    val archivados: Boolean = false   // false = muro principal; true = solo archivados
) {
    /** Hay algún criterio aparte de la vista de archivados. */
    val tieneCriterios: Boolean
        get() = texto.isNotBlank() || curso != null || privado != null || prioridad != null

    fun limpio(): FiltroMuro = FiltroMuro(archivados = archivados)
}

val MuroPostEntity.isArchived: Boolean get() = archivedAt != null

/**
 * Filtra en el cliente (el muro de un docente tiene decenas o cientos de anuncios).
 * Cálculo puro de CPU: el ViewModel lo ejecuta en Dispatchers.Default.
 */
fun List<MuroPostEntity>.filtrar(f: FiltroMuro): List<MuroPostEntity> = filter { a ->
    a.isArchived == f.archivados &&
        (f.curso == null || a.courseCode == f.curso) &&
        (f.privado == null || a.isPrivate == f.privado) &&
        (f.prioridad == null || a.priority == f.prioridad) &&
        (TextoBusqueda.contiene(a.title, f.texto) || TextoBusqueda.contiene(a.content, f.texto))
}
