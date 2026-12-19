package io.github.el_ermitanho.lafuerza.app.ui

/** Colores ARGB de los Arcanos (arcanos-theme, carta «Arcanos») sin depender de Compose: los usan el widget y la pantalla. */
object Paleta {
    const val AZUL_NOCHE = 0xFF1F2A5C.toInt()
    const val DURAZNO = 0xFFF4A582.toInt()

    /** Durazno apagado, para fondos tenues sobre azul noche. */
    const val DURAZNO_TENUE = 0x59F4A582

    /** Fondo del widget, algo más oscuro que sus filas. */
    const val FONDO = 0xFF18214A.toInt()
    const val TEXTO = 0xFFECE6F2.toInt()
    const val TENUE = 0xFFA3ABD6.toInt()
    const val VERDE = 0xFFB6E3C6.toInt()
    const val CELESTE = 0xFF93C9FF.toInt()
    const val DORADO = 0xFFFFD38F.toInt()
}
