package io.github.el_ermitanho.lafuerza.monitor

/** Qué hacer cuando llega un aviso de la alarma o del lanzador. */
enum class Paso { DETENER, SOLO_SEGUIR, MEDIR_Y_SEGUIR }

object Cadencia {
    /** El mínimo que Android concede a las alarmas de una app normal (MIN_FUTURITY). */
    const val INTERVALO_MS = 5_000L

    /** Con el PC apagado no vale la pena gastar batería preguntando cada 5 s. */
    private const val INTERVALO_SIN_RESPUESTA_MS = 30_000L
    private const val FALLOS_PARA_ESPERAR = 3

    /** Con la pantalla apagada no se mide, pero la alarma se vuelve a poner: si no, la cadena moriría. */
    fun decidir(hayWidgets: Boolean, pantallaEncendida: Boolean): Paso = when {
        !hayWidgets -> Paso.DETENER
        pantallaEncendida -> Paso.MEDIR_Y_SEGUIR
        else -> Paso.SOLO_SEGUIR
    }

    fun siguiente(ahoraMs: Long, fallosSeguidos: Int): Long =
        ahoraMs + if (fallosSeguidos < FALLOS_PARA_ESPERAR) INTERVALO_MS else INTERVALO_SIN_RESPUESTA_MS
}
