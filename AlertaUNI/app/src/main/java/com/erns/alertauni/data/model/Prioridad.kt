package com.erns.alertauni.data.model

/** Prioridad de un anuncio (columna post.priority del backend). Portado de la Parte 2. */
object Prioridad {
    const val ALTA = 1
    const val MEDIA = 2
    const val BAJA = 3
    val todas = listOf(ALTA, MEDIA, BAJA)

    fun etiqueta(p: Int): String = when (p) {
        ALTA -> "Alta"
        BAJA -> "Baja"
        else -> "Media"
    }
}
