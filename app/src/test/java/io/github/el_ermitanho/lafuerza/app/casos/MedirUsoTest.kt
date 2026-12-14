package io.github.el_ermitanho.lafuerza.app.casos

import io.github.el_ermitanho.lafuerza.app.dominio.DatoDeUso
import io.github.el_ermitanho.lafuerza.app.dominio.Porcentaje
import io.github.el_ermitanho.lafuerza.app.dominio.Ritmo
import io.github.el_ermitanho.lafuerza.app.dominio.VentanaDeUso
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant

class MedirUsoTest {
    private val reinicia = Instant.parse("2026-12-10T02:00:00Z")
    private val mitad = reinicia.minus(Duration.ofHours(84)) // 50 % de la semana

    private fun pct(v: Double) = Porcentaje.acotado(v)

    private fun dato(
        semana: Double? = 80.0,
        sesion: VentanaDeUso? = null,
        actualizado: Instant = mitad,
    ) = DatoDeUso(semana?.let { VentanaDeUso(pct(it), reinicia) }, sesion, actualizado)

    @Test fun `calcula uso, tiempo y ritmo de la semana`() {
        val s = MedirUso.medir(dato(80.0), mitad).semana!!
        assertEquals(80, s.usado.entero)
        assertEquals(50, s.tiempo.entero)
        assertEquals(Ritmo.ADELANTADO, s.ritmo)
        assertEquals(reinicia, s.reinicia)
        assertFalse(s.reiniciada)
    }

    @Test fun `usar poco frente al tiempo es holgado`() =
        assertEquals(Ritmo.HOLGADO, MedirUso.medir(dato(20.0), mitad).semana!!.ritmo)

    @Test fun `dentro de cinco puntos es parejo`() =
        assertEquals(Ritmo.PAREJO, MedirUso.medir(dato(54.0), mitad).semana!!.ritmo)

    @Test fun `cien por ciento es agotado`() =
        assertEquals(Ritmo.AGOTADO, MedirUso.medir(dato(100.0), mitad).semana!!.ritmo)

    @Test fun `si el reinicio ya paso el uso vuelve a cero y se marca reiniciada`() {
        val ahora = reinicia.plus(Duration.ofHours(1))
        val s = MedirUso.medir(dato(97.0), ahora).semana!!
        assertTrue(s.reiniciada)
        assertEquals(Porcentaje.CERO, s.usado)
        assertEquals(0, s.tiempo.entero)
        assertEquals(reinicia.plus(Duration.ofDays(7)), s.reinicia)
        assertEquals(Ritmo.PAREJO, s.ritmo)
    }

    @Test fun `sin semana en el dato no hay medicion semanal`() =
        assertNull(MedirUso.medir(dato(semana = null), mitad).semana)

    @Test fun `la sesion vigente se informa`() {
        val sesion = VentanaDeUso(pct(23.5), mitad.plus(Duration.ofHours(2)))
        assertEquals(sesion, MedirUso.medir(dato(sesion = sesion), mitad).sesion)
    }

    @Test fun `la sesion que ya reinicio no se muestra`() {
        val sesion = VentanaDeUso(pct(23.5), mitad)
        assertNull(MedirUso.medir(dato(sesion = sesion), mitad).sesion)
    }

    @Test fun `sin sesion no hay sesion`() = assertNull(MedirUso.medir(dato(), mitad).sesion)

    @Test fun `el dato de hace seis horas justas todavia no es viejo`() {
        val m = MedirUso.medir(dato(actualizado = mitad), mitad.plus(Duration.ofHours(6)))
        assertFalse(m.viejo)
        assertEquals(mitad, m.actualizado)
    }

    @Test fun `el dato de mas de seis horas es viejo`() =
        assertTrue(MedirUso.medir(dato(actualizado = mitad), mitad.plus(Duration.ofHours(6)).plusSeconds(1)).viejo)

    @Test fun `un dato hasta diez minutos en el futuro no es viejo ni dudoso`() {
        val m = MedirUso.medir(dato(actualizado = mitad.plusSeconds(600)), mitad)
        assertFalse(m.viejo)
        assertFalse(m.futuro)
    }

    @Test fun `un dato a mas de diez minutos en el futuro es dudoso y cuenta como viejo`() {
        val m = MedirUso.medir(dato(actualizado = mitad.plusSeconds(601)), mitad)
        assertTrue(m.futuro)
        assertTrue(m.viejo)
    }

    @Test fun `una fecha del anio 9999 no anula el dato viejo`() =
        assertTrue(MedirUso.medir(dato(actualizado = Instant.parse("9999-12-31T23:59:59Z")), mitad).viejo)

    @Test fun `la semana se mide aunque el dato sea viejo`() =
        assertNotNull(MedirUso.medir(dato(actualizado = mitad.minus(Duration.ofDays(2))), mitad).semana)
}
