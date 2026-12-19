package io.github.el_ermitanho.lafuerza.monitor

object Red {
    /** Para que el tráfico de fondo no llene la gráfica. */
    const val PISO_DE_ESCALA = 64f * 1024f

    /** El máximo de lo que se ve en la gráfica, con piso. */
    fun escala(visibles: List<Float?>): Float = visibles.filterNotNull().fold(PISO_DE_ESCALA, ::maxOf)
}
