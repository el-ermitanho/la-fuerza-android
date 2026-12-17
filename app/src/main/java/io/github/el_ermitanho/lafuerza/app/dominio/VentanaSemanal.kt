package io.github.el_ermitanho.lafuerza.app.dominio

import java.time.Duration
import java.time.Instant

/** Dónde está [ahora] dentro de la semana de la suscripción. */
data class PosicionEnLaSemana(
    /** Cuánto de la semana ya pasó (0 % justo en el reinicio). */
    val tiempo: Porcentaje,
    /** El siguiente reinicio después de [ahora]. */
    val proximoReinicio: Instant,
    /** true si el reinicio que trajo el dato ya pasó: el consumo de esa semana ya no cuenta. */
    val reiniciada: Boolean,
)

/**
 * La ventana semanal de la suscripción. Claude la reinicia cada 7 días: el dato solo trae
 * cuándo reinicia, y el inicio se deduce restando una semana.
 */
object VentanaSemanal {
    val DURACION: Duration = Duration.ofDays(7)

    fun inicio(reinicia: Instant): Instant = reinicia.minus(DURACION)

    fun en(reinicia: Instant, ahora: Instant): PosicionEnLaSemana {
        val reiniciada = !ahora.isBefore(reinicia)
        val proximo = if (reiniciada) siguienteDespuesDe(reinicia, ahora) else reinicia
        return PosicionEnLaSemana(tiempoDesde(inicio(proximo), ahora), proximo, reiniciada)
    }

    /** El primer reinicio estrictamente posterior a [ahora], avanzando de semana en semana. */
    private fun siguienteDespuesDe(reinicia: Instant, ahora: Instant): Instant {
        val semanasPasadas = Duration.between(reinicia, ahora).toMillis() / DURACION.toMillis()
        return reinicia.plus(DURACION.multipliedBy(semanasPasadas + 1))
    }

    private fun tiempoDesde(inicio: Instant, ahora: Instant): Porcentaje {
        // Nunca pasa de una semana: [inicio] es siempre el del próximo reinicio, posterior a [ahora].
        val transcurrido = Duration.between(inicio, ahora).toMillis().coerceAtLeast(0)
        return Porcentaje.de(transcurrido.toDouble(), DURACION.toMillis().toDouble())
    }
}
