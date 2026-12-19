package io.github.el_ermitanho.lafuerza.monitor

import kotlin.math.roundToInt

/** Frecuencias de un núcleo en kHz; null si el sistema no deja leerlas. */
data class Nucleo(val actual: Long?, val maxima: Long?)

/** Convierte lo que entrega Android en porcentajes. null = no se puede medir (nunca un 0 inventado). */
object Medidores {
    /**
     * Carga de frecuencia: suma de frecuencias actuales ÷ suma de máximas. No es el uso real de la CPU:
     * desde Android 8 (nuestro mínimo) `/proc/stat` está bloqueado para las apps.
     */
    fun cpu(nucleos: List<Nucleo>): Int? {
        var actual = 0L
        var maxima = 0L
        for (nucleo in nucleos) {
            val suActual = nucleo.actual?.takeIf { it >= 0 } ?: continue
            val suMaxima = nucleo.maxima?.takeIf { it > 0 } ?: continue
            actual += suActual
            maxima += suMaxima
        }
        return if (maxima == 0L) null else porcentaje(actual, maxima).coerceAtMost(100)
    }

    fun ram(total: Long, disponible: Long): Int? =
        if (total <= 0 || disponible !in 0..total) null else porcentaje(total - disponible, total)

    /** Android devuelve un número fuera de rango cuando no conoce la carga. */
    fun bateria(carga: Int): Int? = carga.takeIf { it in 0..100 }

    private fun porcentaje(parte: Long, total: Long): Int = (parte * 100.0 / total).roundToInt()
}
