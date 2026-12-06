package io.github.el_ermitanho.lafuerza.app.dominio

import java.time.DayOfWeek
import java.time.Duration
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.temporal.TemporalAdjusters

/** Cuándo empieza cada semana: día, hora y zona horaria. Lo elige el usuario. */
data class Reinicio(val dia: DayOfWeek, val hora: LocalTime, val zona: ZoneId)

/**
 * La semana que va de un reinicio al siguiente.
 *
 * El tiempo marca 0 % justo en el reinicio y 100 % un minuto antes del siguiente
 * (con reinicio el miércoles a las 21:00: miércoles 21:00 = 0 %, miércoles 20:59 = 100 %).
 * Se calcula con fechas de calendario, así que respeta los cambios de horario.
 */
class VentanaSemanal(private val reinicio: Reinicio) {

    fun inicio(ahora: Instant): Instant {
        val local = ahora.atZone(reinicio.zona)
        val candidato = reinicioDeLaSemanaDe(local)
        val inicio = if (candidato.toInstant().isAfter(ahora)) candidato.minusWeeks(1) else candidato
        return inicio.toInstant()
    }

    fun fin(ahora: Instant): Instant = inicio(ahora).atZone(reinicio.zona).plusWeeks(1).toInstant()

    fun porcentajeTiempo(ahora: Instant): Porcentaje {
        val inicio = inicio(ahora)
        val transcurrido = Duration.between(inicio, ahora)
        val hastaElCien = Duration.between(inicio, fin(ahora)).minus(ULTIMO_MINUTO)
        val porcentaje = Porcentaje.de(transcurrido.toMillis().toDouble(), hastaElCien.toMillis().toDouble())
        return if (porcentaje.valor > Porcentaje.COMPLETO.valor) Porcentaje.COMPLETO else porcentaje
    }

    private fun reinicioDeLaSemanaDe(local: ZonedDateTime): ZonedDateTime =
        local.with(TemporalAdjusters.previousOrSame(reinicio.dia))
            .toLocalDate()
            .atTime(reinicio.hora)
            .atZone(reinicio.zona)

    private companion object {
        /** El último minuto de la semana ya cuenta como 100 %. */
        val ULTIMO_MINUTO: Duration = Duration.ofMinutes(1)
    }
}
