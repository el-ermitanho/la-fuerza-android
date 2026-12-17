package io.github.el_ermitanho.lafuerza.app.dominio

/**
 * Cómo va el uso de la suscripción frente al tiempo: si ya pasó el 40 % de la semana y se usó
 * el 60 % del límite semanal, se va 20 puntos adelantado.
 */
enum class Ritmo {
    /** Se usa más despacio que el tiempo. */
    HOLGADO,

    /** Uso y tiempo van parejos. */
    PAREJO,

    /** Se usa más rápido que el tiempo. */
    ADELANTADO,

    /** Ya se usó todo el límite de la semana. */
    AGOTADO;

    companion object {
        /** Puntos de diferencia que todavía cuentan como «parejo». */
        const val TOLERANCIA_PUNTOS = 5.0

        fun de(usado: Porcentaje, tiempo: Porcentaje): Ritmo {
            if (usado.valor >= Porcentaje.COMPLETO.valor) return AGOTADO
            val diferencia = usado.valor - tiempo.valor
            return when {
                diferencia > TOLERANCIA_PUNTOS -> ADELANTADO
                diferencia < -TOLERANCIA_PUNTOS -> HOLGADO
                else -> PAREJO
            }
        }
    }
}
