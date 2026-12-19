package io.github.el_ermitanho.lafuerza.monitor

/** De 0 a 1: [x] de izquierda (hace un minuto) a derecha (ahora); [y] de abajo a arriba. */
data class Punto(val x: Float, val y: Float)

object Grafica {
    /** Con un hueco mayor (pantalla apagada o PC sin responder) unir los puntos inventaría datos. */
    private const val HUECO_MAXIMO_MS = 15_000L

    /**
     * Líneas que hay que dibujar. Se ubican por la hora de cada lectura, no por su posición, así la gráfica cubre
     * siempre un minuto aunque el ritmo varíe. Lo no medido y los huecos largos cortan la línea.
     */
    fun tramos(lecturas: List<Lectura>, escala: Float, valor: (Lectura) -> Float?): List<List<Punto>> {
        val tramos = mutableListOf<MutableList<Punto>>()
        var anteriorMs: Long? = null
        for (lectura in lecturas) {
            val medido = valor(lectura)
            if (medido == null) {
                anteriorMs = null
                continue
            }
            if (anteriorMs == null || lectura.enMs - anteriorMs > HUECO_MAXIMO_MS) tramos += mutableListOf<Punto>()
            tramos.last() += Punto(x(lectura.enMs, lecturas.last().enMs), (medido / escala).coerceIn(0f, 1f))
            anteriorMs = lectura.enMs
        }
        return tramos
    }

    private fun x(enMs: Long, ahoraMs: Long): Float = 1f - (ahoraMs - enMs).toFloat() / Historia.VENTANA_MS
}
