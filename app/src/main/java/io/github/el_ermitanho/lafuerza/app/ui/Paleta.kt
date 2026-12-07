package io.github.el_ermitanho.lafuerza.app.ui

/** Colores ARGB de los Arcanos sin depender de Compose: los usan el widget (Bitmap) y la pantalla. */
object Paleta {
    const val AZUL_NOCHE = 0xFF1F2A5C.toInt()
    const val DURAZNO = 0xFFF4A582.toInt()

    /** Durazno apagado, para fondos tenues sobre azul noche. */
    const val DURAZNO_TENUE = 0x59F4A582

    /** Fondo del widget en modo claro. */
    const val CREMA = 0xFFFFF4EE.toInt()
}
