package io.github.el_ermitanho.lafuerza.app.dominio

import kotlin.math.floor

/**
 * Un porcentaje que nunca es negativo. Con [de] puede pasar de 100; con [acotado] queda entre 0 y 100.
 */
@JvmInline
value class Porcentaje private constructor(val valor: Double) {

    /** Lo que se muestra: hacia abajo, para no anunciar el 100 % antes de tiempo. */
    val entero: Int get() = floor(valor).toInt()

    /** Para dibujar (fracción del arco o de una barra): entre 0 y 1 (nunca es negativo). */
    val fraccionVisible: Float get() = (valor / CIEN).coerceAtMost(1.0).toFloat()

    companion object {
        private const val CIEN = 100.0

        val CERO = Porcentaje(0.0)
        val COMPLETO = Porcentaje(CIEN)

        fun de(parte: Double, total: Double): Porcentaje {
            require(total > 0) { "El total debe ser positivo" }
            require(parte >= 0) { "La parte no puede ser negativa" }
            return Porcentaje(parte / total * CIEN)
        }

        /** Un valor ya en puntos (0–100), llevado a ese rango. @throws IllegalArgumentException si no es finito. */
        fun acotado(valor: Double): Porcentaje {
            require(valor.isFinite()) { "El porcentaje debe ser un número finito" }
            return Porcentaje(valor.coerceIn(0.0, CIEN))
        }
    }
}
