package io.github.el_ermitanho.lafuerza.app.dominio

/**
 * Cómo va el gasto frente al tiempo: si ya pasó el 40 % de la semana y se usó
 * el 60 % del presupuesto, se va 20 puntos adelantado.
 */
enum class Ritmo {
    /** Se gasta más despacio que el tiempo. */
    HOLGADO,

    /** Gasto y tiempo van parejos. */
    PAREJO,

    /** Se gasta más rápido que el tiempo. */
    ADELANTADO,

    /** Ya se usó todo el presupuesto. */
    AGOTADO;

    companion object {
        /** Puntos de diferencia que todavía cuentan como «parejo». */
        const val TOLERANCIA_PUNTOS = 5.0

        fun de(tokens: Porcentaje, tiempo: Porcentaje): Ritmo {
            if (tokens.valor >= Porcentaje.COMPLETO.valor) return AGOTADO
            val diferencia = tokens.valor - tiempo.valor
            return when {
                diferencia > TOLERANCIA_PUNTOS -> ADELANTADO
                diferencia < -TOLERANCIA_PUNTOS -> HOLGADO
                else -> PAREJO
            }
        }
    }
}
