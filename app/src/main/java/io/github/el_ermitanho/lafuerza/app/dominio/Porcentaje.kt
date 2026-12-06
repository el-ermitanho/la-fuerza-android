package io.github.el_ermitanho.lafuerza.app.dominio

import kotlin.math.floor

/**
 * Un porcentaje que nunca es negativo. Puede pasar de 100 (presupuesto excedido).
 */
@JvmInline
value class Porcentaje private constructor(val valor: Double) {

    /** Lo que se muestra: hacia abajo, para no anunciar el 100 % antes de tiempo. */
    val entero: Int get() = floor(valor).toInt()

    /** Para dibujar una barra: entre 0 y 1. */
    val fraccionVisible: Float get() = (valor / CIEN).coerceIn(0.0, 1.0).toFloat()

    companion object {
        private const val CIEN = 100.0

        val CERO = Porcentaje(0.0)
        val COMPLETO = Porcentaje(CIEN)

        fun de(parte: Double, total: Double): Porcentaje {
            require(total > 0) { "El total debe ser positivo" }
            require(parte >= 0) { "La parte no puede ser negativa" }
            return Porcentaje(parte / total * CIEN)
        }
    }
}
