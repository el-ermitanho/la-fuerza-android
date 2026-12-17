package io.github.el_ermitanho.lafuerza.app.widget

import io.github.el_ermitanho.lafuerza.app.almacen.UltimaLectura
import io.github.el_ermitanho.lafuerza.app.casos.Falla
import io.github.el_ermitanho.lafuerza.app.dominio.DatoDeUso
import io.github.el_ermitanho.lafuerza.app.dominio.Porcentaje
import io.github.el_ermitanho.lafuerza.app.dominio.Ritmo
import io.github.el_ermitanho.lafuerza.app.dominio.VentanaDeUso
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant

class PresentadorWidgetTest {
    private val reinicia = Instant.parse("2026-12-10T02:00:00Z")
    private val mitad = reinicia.minus(Duration.ofHours(84))

    private fun dato(usado: Double? = 80.0, sesion: VentanaDeUso? = null, actualizado: Instant = mitad) =
        DatoDeUso(usado?.let { VentanaDeUso(Porcentaje.acotado(it), reinicia) }, sesion, actualizado)

    private fun lectura(d: DatoDeUso?, falla: Falla? = null) = UltimaLectura(d, falla, mitad)

    private fun presentar(l: UltimaLectura?, ahora: Instant = mitad, repoPublico: Boolean = false) =
        PresentadorWidget.presentar(l, ahora, repoPublico)

    @Test fun `sin lectura no hay valores y el motivo es sin datos`() {
        val m = presentar(null)
        assertNull(m.usado)
        assertNull(m.tiempo)
        assertEquals(Motivo.SinDatos, m.motivo)
        assertEquals(Tono.ATENUADO, m.tono)
        assertFalse(m.viejo)
        assertFalse(m.reiniciada)
        assertFalse(m.fechaFutura)
        assertNull(m.actualizadoHace)
    }

    @Test fun `falla sin dato no es dato viejo ni reiniciada`() {
        val m = presentar(lectura(null, Falla.SIN_TOKEN))
        assertFalse(m.viejo)
        assertFalse(m.reiniciada)
    }

    @Test fun `lectura buena da uso, tiempo, ritmo y tono`() {
        val m = presentar(lectura(dato(80.0)))
        assertEquals(80, m.usado!!.entero)
        assertEquals(50, m.tiempo!!.entero)
        assertEquals(Ritmo.ADELANTADO, m.ritmo)
        assertEquals(Tono.ADELANTADO, m.tono)
        assertNull(m.motivo)
        assertEquals(reinicia, m.reinicia)
        assertEquals(Duration.ZERO, m.actualizadoHace)
    }

    @Test fun `el tono sigue al ritmo`() {
        assertEquals(Tono.HOLGADO, presentar(lectura(dato(10.0))).tono)
        assertEquals(Tono.PAREJO, presentar(lectura(dato(50.0))).tono)
        assertEquals(Tono.AGOTADO, presentar(lectura(dato(100.0))).tono)
    }

    @Test fun `el dato viejo se atenua pero conserva los numeros`() {
        val m = presentar(lectura(dato(80.0)), mitad.plus(Duration.ofHours(7)))
        assertTrue(m.viejo)
        assertEquals(Tono.ATENUADO, m.tono)
        assertEquals(80, m.usado!!.entero)
        assertEquals(Duration.ofHours(7), m.actualizadoHace)
    }

    @Test fun `falla sin dato atenua y da su motivo`() {
        for (falla in Falla.values()) {
            val m = presentar(lectura(null, falla))
            assertEquals(Motivo.PorFalla(falla), m.motivo)
            assertNull(m.usado)
            assertEquals(Tono.ATENUADO, m.tono)
        }
    }

    @Test fun `falla pasajera con dato conserva el numero y avisa`() {
        val m = presentar(lectura(dato(30.0), Falla.SIN_CONEXION))
        assertEquals(30, m.usado!!.entero)
        assertEquals(Motivo.PorFalla(Falla.SIN_CONEXION), m.motivo)
        assertEquals(Tono.HOLGADO, m.tono)
    }

    @Test fun `dato sin ventana semanal tiene su motivo`() {
        val m = presentar(lectura(dato(usado = null)))
        assertNull(m.usado)
        assertEquals(Motivo.SinSemana, m.motivo)
        assertEquals(Tono.ATENUADO, m.tono)
        assertFalse(m.reiniciada)
    }

    @Test fun `fecha de actualizacion en el futuro es dudosa, atenuada y sin hace`() {
        val m = presentar(lectura(dato(80.0, actualizado = mitad.plus(Duration.ofHours(3)))))
        assertTrue(m.viejo)
        assertTrue(m.fechaFutura)
        assertNull(m.actualizadoHace)
        assertEquals(Tono.ATENUADO, m.tono)
    }

    @Test fun `el repo publico manda sobre cualquier otro motivo y conserva el numero`() {
        val m = presentar(lectura(dato(30.0), Falla.SIN_CONEXION), repoPublico = true)
        assertEquals(Motivo.RepoPublico, m.motivo)
        assertEquals(30, m.usado!!.entero)
        assertEquals(Motivo.RepoPublico, presentar(null, repoPublico = true).motivo)
    }

    @Test fun `el tono de cada ritmo`() {
        assertEquals(Tono.HOLGADO, PresentadorWidget.tonoDe(Ritmo.HOLGADO))
        assertEquals(Tono.PAREJO, PresentadorWidget.tonoDe(Ritmo.PAREJO))
        assertEquals(Tono.ADELANTADO, PresentadorWidget.tonoDe(Ritmo.ADELANTADO))
        assertEquals(Tono.AGOTADO, PresentadorWidget.tonoDe(Ritmo.AGOTADO))
    }

    @Test fun `ventana ya reiniciada marca cero y reiniciada`() {
        val m = presentar(lectura(dato(90.0)), reinicia.plus(Duration.ofHours(1)))
        assertTrue(m.reiniciada)
        assertEquals(0, m.usado!!.entero)
        assertEquals(reinicia.plus(Duration.ofDays(7)), m.reinicia)
    }

    @Test fun `la sesion vigente pasa al modelo`() {
        val sesion = VentanaDeUso(Porcentaje.acotado(23.5), mitad.plus(Duration.ofHours(2)))
        assertEquals(sesion, presentar(lectura(dato(sesion = sesion))).sesion)
        assertFalse(presentar(lectura(dato())).sesion != null)
    }
}
