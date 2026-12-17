package io.github.el_ermitanho.lafuerza.app.dominio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant

class VentanaSemanalTest {
    // Miércoles 9 dic 2026, 21:00 en Bogotá (UTC-5).
    private val reinicia = Instant.parse("2026-12-10T02:00:00Z")
    private val inicio = reinicia.minus(Duration.ofDays(7))

    private fun en(desdeElInicio: Duration) = VentanaSemanal.en(reinicia, inicio.plus(desdeElInicio))

    @Test fun `el inicio es siete dias antes del reinicio`() =
        assertEquals(Instant.parse("2026-12-03T02:00:00Z"), VentanaSemanal.inicio(reinicia))

    @Test fun `en el inicio el tiempo marca cero`() {
        val p = en(Duration.ZERO)
        assertEquals(0.0, p.tiempo.valor, 0.0)
        assertFalse(p.reiniciada)
        assertEquals(reinicia, p.proximoReinicio)
    }

    @Test fun `a mitad de semana marca cincuenta`() =
        assertEquals(50.0, en(Duration.ofHours(84)).tiempo.valor, 1e-9)

    @Test fun `un segundo antes del reinicio sigue en curso y casi en cien`() {
        val p = VentanaSemanal.en(reinicia, reinicia.minusSeconds(1))
        assertFalse(p.reiniciada)
        assertEquals(99, p.tiempo.entero)
    }

    @Test fun `justo en el reinicio la ventana ya se reinicio y vuelve a cero`() {
        val p = VentanaSemanal.en(reinicia, reinicia)
        assertTrue(p.reiniciada)
        assertEquals(0.0, p.tiempo.valor, 0.0)
        assertEquals(reinicia.plus(Duration.ofDays(7)), p.proximoReinicio)
    }

    @Test fun `un dia despues del reinicio la ventana nueva lleva un septimo`() {
        val p = VentanaSemanal.en(reinicia, reinicia.plus(Duration.ofDays(1)))
        assertTrue(p.reiniciada)
        assertEquals(100.0 / 7, p.tiempo.valor, 1e-9)
    }

    @Test fun `si pasaron varias semanas el proximo reinicio salta las que faltan`() {
        val p = VentanaSemanal.en(reinicia, reinicia.plus(Duration.ofDays(15)))
        assertTrue(p.reiniciada)
        assertEquals(reinicia.plus(Duration.ofDays(21)), p.proximoReinicio)
        assertEquals(100.0 / 7, p.tiempo.valor, 1e-9)
    }

    @Test fun `a catorce dias exactos del reinicio el proximo es a los veintiuno`() {
        val p = VentanaSemanal.en(reinicia, reinicia.plus(Duration.ofDays(14)))
        assertTrue(p.reiniciada)
        assertEquals(reinicia.plus(Duration.ofDays(21)), p.proximoReinicio)
        assertEquals(0.0, p.tiempo.valor, 0.0)
    }

    @Test fun `un milisegundo antes de los catorce dias sigue en la semana anterior`() {
        val p = VentanaSemanal.en(reinicia, reinicia.plus(Duration.ofDays(14)).minusMillis(1))
        assertEquals(reinicia.plus(Duration.ofDays(14)), p.proximoReinicio)
    }

    @Test fun `si el reinicio esta a mas de una semana el tiempo se queda en cero`() {
        val p = VentanaSemanal.en(reinicia, inicio.minus(Duration.ofDays(2)))
        assertFalse(p.reiniciada)
        assertEquals(0.0, p.tiempo.valor, 0.0)
    }
}
