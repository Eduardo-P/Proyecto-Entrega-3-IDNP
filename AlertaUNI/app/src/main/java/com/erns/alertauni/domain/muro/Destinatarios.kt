package com.erns.alertauni.domain.muro

/**
 * Texto de los destinatarios de un anuncio privado (uno o varios estudiantes), igual en
 * la tarjeta, la pantalla de comentarios, los pendientes y los borradores.
 */
object Destinatarios {

    /**
     * «Ana Pérez» · «Ana Pérez y Luis Gómez» · «Ana Pérez, Luis Gómez y 3 más».
     * `max` = cuántos nombres se muestran antes de resumir el resto.
     */
    fun texto(nombres: List<String>, max: Int = 2, sinNombre: String = "estudiante"): String {
        val limpios = nombres.map { Nombres.formatoTitulo(it) }.filter { it.isNotEmpty() }
        return when {
            limpios.isEmpty() -> sinNombre
            limpios.size == 1 -> limpios[0]
            limpios.size <= max -> limpios.dropLast(1).joinToString(", ") + " y " + limpios.last()
            else -> limpios.take(max).joinToString(", ") + " y ${limpios.size - max} más"
        }
    }

    /** Lo que ve un estudiante destinatario: «Solo para ti» o «Para ti y 2 más». */
    fun paraEstudiante(totalDestinatarios: Int): String =
        if (totalDestinatarios <= 1) "Solo para ti" else "Para ti y ${totalDestinatarios - 1} más"

    /**
     * Detalle de un privado visto por uno de sus destinatarios: se nombra a los demás
     * (comparten el hilo) y a él mismo como «ti», igual que su tarjeta («Para ti y 1 más»).
     * «Solo para ti» · «Para ti y Ana Pérez» · «Para ti, Ana Pérez y Luis Gómez».
     */
    fun paraTiConNombres(ids: List<String>, nombres: List<String>, miId: String, max: Int = 10): String {
        val otros = ids.zip(nombres).filter { (id, _) -> id != miId }.map { it.second }
            .filter { it.isNotBlank() }
        return when (otros.size) {
            0 -> "Solo para ti"
            1 -> "Para ti y ${Nombres.formatoTitulo(otros[0])}"
            else -> "Para ti, " + texto(otros, max)
        }
    }

    fun estudiantes(n: Int) = if (n == 1) "1 estudiante" else "$n estudiantes"
}
