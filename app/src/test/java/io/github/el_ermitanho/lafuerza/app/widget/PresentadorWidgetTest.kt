package io.github.el_ermitanho.lafuerza.app.widget

import io.github.el_ermitanho.lafuerza.app.almacen.UltimaLectura
import io.github.el_ermitanho.lafuerza.app.casos.Consumo
import io.github.el_ermitanho.lafuerza.app.casos.Falla
import io.github.el_ermitanho.lafuerza.app.casos.Medicion
import io.github.el_ermitanho.lafuerza.app.dominio.Porcentaje
import io.github.el_ermitanho.lafuerza.app.dominio.Reinicio
import io.github.el_ermitanho.lafuerza.app.dominio.Ritmo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneOffset

class PresentadorWidgetTest {
    private val reinicio = Reinicio(DayOfWeek.WEDNESDAY, LocalTime.of(21, 0), ZoneOffset.UTC)
    private val instante = Instant.parse("2026-12-04T10:00:00Z")

    private fun pct(valor: Double) = Porcentaje.de(valor, 100.0)

    private fun lectura(consumo: Consumo, tiempo: Double = 40.0, fallaReciente: Falla? = null) =
        UltimaLectura(Medicion(pct(tiempo), consumo, instante, instante), fallaReciente)

    private fun medido(porcentaje: Double?, ritmo: Ritmo?) =
        Consumo.Medido(100, porcentaje?.let { pct(it) }, ritmo)

    private fun presentar(l: UltimaLectura?) = PresentadorWidget.presentar(l, reinicio)

    @Test fun sinLecturaMuestraSinDatos() {
        val m = presentar(null)
        assertEquals(Motivo.SIN_DATOS, m.motivo)
        assertEquals(BarraVista.SIN_VALOR, m.tokens)
        assertEquals(BarraVista.SIN_VALOR, m.semana)
        assertNull(m.ritmo)
    }

    @Test fun medicionCompletaMuestraPorcentajesRitmoYSinMotivo() {
        val m = presentar(lectura(medido(62.9, Ritmo.ADELANTADO)))
        assertEquals("62%", m.tokens.porcentaje)
        assertEquals(0.629, m.tokens.fraccion.toDouble(), 0.0001)
        assertEquals("40%", m.semana.porcentaje)
        assertEquals(Ritmo.ADELANTADO, m.ritmo)
        assertNull(m.motivo)
    }

    @Test fun elReinicioSaleDeLosAjustes() {
        val m = presentar(null)
        assertEquals(DayOfWeek.WEDNESDAY, m.diaDeReinicio)
        assertEquals("21:00", m.horaDeReinicio)
    }

    @Test fun sinPresupuestoMuestraGuionYMotivo() {
        val m = presentar(lectura(medido(null, null)))
        assertNull(m.tokens.porcentaje)
        assertEquals(Motivo.SIN_PRESUPUESTO, m.motivo)
        assertEquals("40%", m.semana.porcentaje)
    }

    @Test fun sinClaveMuestraGuionYMotivoPeroLaSemanaSigueViva() {
        val m = presentar(lectura(Consumo.NoDisponible(Falla.SIN_CLAVE), tiempo = 73.0))
        assertNull(m.tokens.porcentaje)
        assertEquals(Motivo.SIN_CLAVE, m.motivo)
        assertEquals("73%", m.semana.porcentaje)
    }

    @Test fun cadaFallaTieneSuMotivo() {
        for (falla in Falla.values()) {
            assertEquals(Motivo.valueOf(falla.name), presentar(lectura(Consumo.NoDisponible(falla))).motivo)
        }
    }

    @Test fun fallaRecienteConservaElPorcentajeAnteriorYAvisa() {
        val m = presentar(lectura(medido(30.0, Ritmo.HOLGADO), fallaReciente = Falla.SIN_CONEXION))
        assertEquals("30%", m.tokens.porcentaje)
        assertEquals(Motivo.SIN_CONEXION, m.motivo)
        assertEquals(Ritmo.HOLGADO, m.ritmo)
    }

    @Test fun presupuestoAgotadoLlenaLaBarraYMuestraElRitmo() {
        val m = presentar(lectura(medido(130.0, Ritmo.AGOTADO)))
        assertEquals("130%", m.tokens.porcentaje)
        assertEquals(1.0, m.tokens.fraccion.toDouble(), 0.0001)
        assertEquals(Ritmo.AGOTADO, m.ritmo)
    }
}
