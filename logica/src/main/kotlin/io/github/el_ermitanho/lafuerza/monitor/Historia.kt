package io.github.el_ermitanho.lafuerza.monitor

/** Lo medido en el PC. null = no se pudo medir (nunca un 0 inventado). [bajada] y [subida], en bytes por segundo. */
data class Medida(val cpu: Int?, val ram: Int?, val bajada: Float?, val subida: Float?) {
    companion object {
        /** El PC no respondió. */
        val NADA = Medida(null, null, null, null)
    }
}

/** Una medida y cuándo llegó, en el reloj de arranque del celular. */
data class Lectura(val enMs: Long, val medida: Medida)

/** El último minuto de un PC, de la lectura más vieja a la más nueva. */
object Historia {
    const val VENTANA_MS = 60_000L
    private const val VIGENCIA_MS = 15_000L

    fun agregar(lecturas: List<Lectura>, medida: Medida, ahoraMs: Long): List<Lectura> {
        // Si la última no es anterior a ahora, el reloj volvió a cero: todas son de antes de reiniciar el celular.
        val previas = if (lecturas.isNotEmpty() && lecturas.last().enMs >= ahoraMs) emptyList() else lecturas
        return previas.filter { it.enMs >= ahoraMs - VENTANA_MS } + Lectura(ahoraMs, medida)
    }

    fun fallosSeguidos(lecturas: List<Lectura>): Int = lecturas.takeLastWhile { it.medida == Medida.NADA }.size

    /** La última medida, o [Medida.NADA] si ya es vieja para mostrarla como actual. */
    fun vigente(lecturas: List<Lectura>, ahoraMs: Long): Medida =
        lecturas.lastOrNull()?.takeIf { ahoraMs - it.enMs in 0..VIGENCIA_MS }?.medida ?: Medida.NADA
}
