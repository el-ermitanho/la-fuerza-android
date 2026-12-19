package io.github.el_ermitanho.lafuerza.monitor

/** Qué hacer cuando llega un aviso de la alarma o del lanzador. */
enum class Paso { DETENER, SOLO_SEGUIR, MEDIR_Y_SEGUIR }

object Cadencia {
    /** El mínimo que Android concede a las alarmas de una app normal (MIN_FUTURITY). */
    const val INTERVALO_MS = 5_000L

    /** Con la pantalla apagada no se mide, pero la alarma se vuelve a poner: si no, la cadena moriría. */
    fun decidir(hayWidgets: Boolean, pantallaEncendida: Boolean): Paso = when {
        !hayWidgets -> Paso.DETENER
        pantallaEncendida -> Paso.MEDIR_Y_SEGUIR
        else -> Paso.SOLO_SEGUIR
    }

    fun siguiente(ahoraMs: Long): Long = ahoraMs + INTERVALO_MS
}
