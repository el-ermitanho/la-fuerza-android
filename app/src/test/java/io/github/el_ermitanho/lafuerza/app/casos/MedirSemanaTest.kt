package io.github.el_ermitanho.lafuerza.app.casos

import io.github.el_ermitanho.lafuerza.app.dominio.Presupuesto
import io.github.el_ermitanho.lafuerza.app.dominio.QueContar
import io.github.el_ermitanho.lafuerza.app.dominio.Reinicio
import io.github.el_ermitanho.lafuerza.app.dominio.Ritmo
import io.github.el_ermitanho.lafuerza.app.dominio.Tokens
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

class MedirSemanaTest {

    private val bogota = ZoneId.of("America/Bogota")
    private val reinicio = Reinicio(DayOfWeek.WEDNESDAY, LocalTime.of(21, 0), bogota)
    private fun en(texto: String): Instant = LocalDateTime.parse(texto).atZone(bogota).toInstant()

    private class FuenteFija(private val uso: Uso) : FuenteDeUso {
        var desde: Instant? = null
        var hasta: Instant? = null
        override fun tokensEntre(desde: Instant, hasta: Instant): Uso {
            this.desde = desde
            this.hasta = hasta
            return uso
        }
    }

    @Test
    fun `pide los tokens desde el ultimo reinicio hasta ahora`() {
        val fuente = FuenteFija(Uso.Leido(Tokens.NINGUNO))
        val ahora = en("2026-12-10T10:00:00")
        MedirSemana(fuente).medir(Ajustes(reinicio, null), ahora)
        assertEquals(en("2026-12-09T21:00:00"), fuente.desde)
        assertEquals(ahora, fuente.hasta)
    }

    @Test
    fun `con presupuesto calcula porcentaje y ritmo`() {
        val fuente = FuenteFija(Uso.Leido(Tokens(entradaSinCache = 600, salida = 200)))
        // Domingo 08:59:30 = 50 % del tiempo; 800 de 1.000 = 80 % → adelantado.
        val medicion = MedirSemana(fuente).medir(Ajustes(reinicio, Presupuesto(1_000)), en("2026-12-13T08:59:30"))
        val consumo = medicion.consumo as Consumo.Medido
        assertEquals(800L, consumo.tokens)
        assertEquals(80, consumo.porcentaje?.entero)
        assertEquals(Ritmo.ADELANTADO, consumo.ritmo)
        assertEquals(50, medicion.tiempo.entero)
    }

    @Test
    fun `sin presupuesto solo informa los tokens`() {
        val fuente = FuenteFija(Uso.Leido(Tokens(salida = 42)))
        val consumo = MedirSemana(fuente).medir(Ajustes(reinicio, null), en("2026-12-10T10:00:00")).consumo as Consumo.Medido
        assertEquals(42L, consumo.tokens)
        assertNull(consumo.porcentaje)
        assertNull(consumo.ritmo)
    }

    @Test
    fun `respeta que tokens contar`() {
        val fuente = FuenteFija(Uso.Leido(Tokens(entradaSinCache = 10, lecturaCache = 90)))
        val ajustes = Ajustes(reinicio, Presupuesto(100), QueContar(lecturaCache = false))
        val consumo = MedirSemana(fuente).medir(ajustes, en("2026-12-10T10:00:00")).consumo as Consumo.Medido
        assertEquals(10L, consumo.tokens)
    }

    @Test
    fun `si la fuente falla el tiempo se calcula igual`() {
        val fuente = FuenteFija(Uso.NoLeido(Falla.SIN_CONEXION))
        val medicion = MedirSemana(fuente).medir(Ajustes(reinicio, Presupuesto(1_000)), en("2026-12-13T08:59:30"))
        assertEquals(Consumo.NoDisponible(Falla.SIN_CONEXION), medicion.consumo)
        assertEquals(50, medicion.tiempo.entero)
    }

    @Test
    fun `informa cuando es el proximo reinicio`() {
        val fuente = FuenteFija(Uso.Leido(Tokens.NINGUNO))
        val medicion = MedirSemana(fuente).medir(Ajustes(reinicio, null), en("2026-12-10T10:00:00"))
        assertEquals(en("2026-12-16T21:00:00"), medicion.reinicio)
    }

    @Test
    fun `medidoEn es el instante de la medicion`() {
        val ahora = en("2026-12-10T10:00:00")
        val medicion = MedirSemana(FuenteFija(Uso.Leido(Tokens.NINGUNO))).medir(Ajustes(reinicio, null), ahora)
        assertEquals(ahora, medicion.medidoEn)
    }
}
