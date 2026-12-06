package io.github.el_ermitanho.lafuerza.app.dominio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

class VentanaSemanalTest {

    private val bogota = ZoneId.of("America/Bogota")
    private val ventana = VentanaSemanal(Reinicio(DayOfWeek.WEDNESDAY, LocalTime.of(21, 0), bogota))

    private fun en(texto: String, zona: ZoneId = bogota): Instant = LocalDateTime.parse(texto).atZone(zona).toInstant()

    @Test
    fun `el reinicio exacto marca cero`() {
        assertEquals(0, ventana.porcentajeTiempo(en("2026-12-09T21:00:00")).entero)
    }

    @Test
    fun `las 20 59 del miercoles siguiente marcan cien`() {
        assertEquals(100, ventana.porcentajeTiempo(en("2026-12-16T20:59:00")).entero)
    }

    @Test
    fun `el ultimo minuto se queda en cien`() {
        assertEquals(Porcentaje.COMPLETO, ventana.porcentajeTiempo(en("2026-12-16T20:59:59")))
    }

    @Test
    fun `un segundo antes de las 20 59 todavia no es cien`() {
        assertEquals(99, ventana.porcentajeTiempo(en("2026-12-16T20:58:59")).entero)
    }

    @Test
    fun `a las 21 00 vuelve a cero`() {
        assertEquals(0, ventana.porcentajeTiempo(en("2026-12-16T21:00:00")).entero)
    }

    @Test
    fun `la mitad de la semana es cincuenta`() {
        // 21:00 mié + (7 días − 1 min) / 2 = domingo 08:59:30
        assertEquals(50.0, ventana.porcentajeTiempo(en("2026-12-13T08:59:30")).valor, 1e-9)
    }

    @Test
    fun `el miercoles antes de las 21 pertenece a la semana anterior`() {
        assertEquals(en("2026-12-02T21:00:00"), ventana.inicio(en("2026-12-09T20:00:00")))
    }

    @Test
    fun `el miercoles despues de las 21 empieza semana nueva`() {
        assertEquals(en("2026-12-09T21:00:00"), ventana.inicio(en("2026-12-09T21:30:00")))
    }

    @Test
    fun `un jueves pertenece a la semana que empezo el miercoles anterior`() {
        assertEquals(en("2026-12-09T21:00:00"), ventana.inicio(en("2026-12-10T02:00:00")))
    }

    @Test
    fun `el fin es el siguiente reinicio`() {
        assertEquals(en("2026-12-16T21:00:00"), ventana.fin(en("2026-12-10T02:00:00")))
    }

    @Test
    fun `respeta la zona aunque el instante caiga en otro dia en UTC`() {
        // Jueves 01:30 UTC = miércoles 20:30 en Bogotá: aún es la semana anterior.
        val ahora = Instant.parse("2026-12-10T01:30:00Z")
        assertEquals(en("2026-12-02T21:00:00"), ventana.inicio(ahora))
    }

    @Test
    fun `con cambio de horario la semana sigue terminando en el reinicio local`() {
        val madrid = ZoneId.of("Europe/Madrid")
        val ventanaMadrid = VentanaSemanal(Reinicio(DayOfWeek.WEDNESDAY, LocalTime.of(21, 0), madrid))
        // El 29 mar 2026 se adelanta la hora en Madrid: esa semana dura 167 h.
        val ahora = en("2026-03-30T12:00:00", madrid)
        assertEquals(en("2026-04-01T21:00:00", madrid), ventanaMadrid.fin(ahora))
        assertEquals(100, ventanaMadrid.porcentajeTiempo(en("2026-04-01T20:59:00", madrid)).entero)
    }

    @Test
    fun `el porcentaje crece con el tiempo`() {
        val antes = ventana.porcentajeTiempo(en("2026-12-10T10:00:00"))
        val despues = ventana.porcentajeTiempo(en("2026-12-11T10:00:00"))
        assertTrue(despues.valor > antes.valor)
    }

    @Test
    fun `funciona con cualquier dia y hora de reinicio`() {
        val lunes = VentanaSemanal(Reinicio(DayOfWeek.MONDAY, LocalTime.MIDNIGHT, bogota))
        assertEquals(en("2026-12-07T00:00:00"), lunes.inicio(en("2026-12-07T00:00:00")))
        assertEquals(en("2026-11-30T00:00:00"), lunes.inicio(en("2026-12-06T23:59:59")))
    }

    @Test
    fun `con reinicio en hora inexistente la semana anterior conserva su hora`() {
        val madrid = ZoneId.of("Europe/Madrid")
        // 29 mar 2026 02:30 no existe en Madrid (salta de 02:00 a 03:00): ese domingo el reinicio cae a las 03:30.
        val ventanaMadrid = VentanaSemanal(Reinicio(DayOfWeek.SUNDAY, LocalTime.of(2, 30), madrid))
        assertEquals(en("2026-03-22T02:30:00", madrid), ventanaMadrid.inicio(en("2026-03-23T12:00:00", madrid)))
        assertEquals(en("2026-03-29T03:30:00", madrid), ventanaMadrid.fin(en("2026-03-23T12:00:00", madrid)))
    }
}
