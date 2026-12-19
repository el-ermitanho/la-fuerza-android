package io.github.el_ermitanho.lafuerza.monitor

/** Bytes acumulados desde el arranque del celular, con el momento (reloj de arranque) en que se leyeron. */
data class ReferenciaDeRed(val bytes: Long, val enMs: Long)

object Red {
    /** Una referencia más vieja daría un promedio largo (p. ej. tras tener la pantalla apagada). */
    const val ANTIGUEDAD_MAXIMA_MS = 15_000L

    /** Para que el tráfico de fondo no llene la gráfica. */
    const val PISO_DE_ESCALA = 64f * 1024f

    /** Suma de bajada y subida; null si el celular no lleva la cuenta (Android devuelve -1). */
    fun contador(bajada: Long, subida: Long): Long? = if (bajada < 0 || subida < 0) null else bajada + subida

    /** Bytes por segundo, o null sin una referencia reciente o si el celular se reinició entre las dos. */
    fun velocidad(anterior: ReferenciaDeRed?, actual: ReferenciaDeRed): Float? {
        if (anterior == null) return null
        val transcurrido = actual.enMs - anterior.enMs
        val bytes = actual.bytes - anterior.bytes
        if (transcurrido !in 1..ANTIGUEDAD_MAXIMA_MS || bytes < 0) return null
        return (bytes * 1000.0 / transcurrido).toFloat()
    }

    /** El máximo de lo que se ve en la gráfica, con piso. */
    fun escala(visibles: List<Float?>): Float = visibles.filterNotNull().fold(PISO_DE_ESCALA, ::maxOf)
}
