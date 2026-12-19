package io.github.el_ermitanho.lafuerza.monitor

/** Cómo quiere ver los tres datos quien usa la app. AUTOMATICA: uno al lado del otro si hay más ancho que alto. */
enum class Distribucion { AUTOMATICA, HORIZONTAL, VERTICAL }

enum class Disposicion {
    UN_DATO, COLUMNAS, FILAS;

    companion object {
        /** El ancho y el alto de un widget de 2x2. */
        private const val MINIMO_PARA_TODOS_DP = 110f

        /** Una tira de 4x1: los tres datos caben, pero solo uno al lado del otro. */
        private const val ANCHO_DE_TIRA_DP = 220f

        fun de(anchoDp: Float, altoDp: Float, elegida: Distribucion): Disposicion {
            if (minOf(anchoDp, altoDp) < MINIMO_PARA_TODOS_DP) {
                return if (anchoDp >= ANCHO_DE_TIRA_DP && elegida != Distribucion.VERTICAL) COLUMNAS else UN_DATO
            }
            return when (elegida) {
                Distribucion.AUTOMATICA -> if (anchoDp > altoDp) COLUMNAS else FILAS
                Distribucion.HORIZONTAL -> COLUMNAS
                Distribucion.VERTICAL -> FILAS
            }
        }
    }
}
