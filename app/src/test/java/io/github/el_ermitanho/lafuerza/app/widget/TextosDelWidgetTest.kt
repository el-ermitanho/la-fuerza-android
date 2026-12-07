package io.github.el_ermitanho.lafuerza.app.widget

import io.github.el_ermitanho.lafuerza.app.dominio.Porcentaje
import io.github.el_ermitanho.lafuerza.app.dominio.Ritmo
import io.github.el_ermitanho.lafuerza.app.dominio.VentanaDeUso
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.time.ZoneId

class TextosDelWidgetTest {
    private val bogota = ZoneId.of("America/Bogota")
    // Miércoles 9 dic 2026, 21:00 en Bogotá.
    private val reinicia = Instant.parse("2026-12-10T02:00:00Z")

    private fun modelo(
        usado: Double? = 41.0,
        tiempo: Double? = 55.0,
        ritmo: Ritmo? = Ritmo.HOLGADO,
        motivo: Motivo? = null,
        hace: Duration? = Duration.ofMinutes(5),
        viejo: Boolean = false,
        reiniciada: Boolean = false,
        sesion: VentanaDeUso? = null,
    ) = ModeloWidget(
        usado = usado?.let { Porcentaje.acotado(it) },
        tiempo = tiempo?.let { Porcentaje.acotado(it) },
        ritmo = ritmo,
        tono = Tono.HOLGADO,
        motivo = motivo,
        reinicia = if (usado == null) null else reinicia,
        actualizadoHace = hace,
        viejo = viejo,
        reiniciada = reiniciada,
        sesion = sesion,
    )

    @Test fun `centro con porcentaje o guion`() {
        assertEquals("41 %", TextosDelWidget.centro(modelo()))
        assertEquals("—", TextosDelWidget.centro(modelo(usado = null)))
    }

    @Test fun `debajo del numero dice semana o el motivo corto`() {
        assertEquals("semana", TextosDelWidget.debajoDelNumero(modelo()))
        assertEquals("Sin token", TextosDelWidget.debajoDelNumero(modelo(usado = null, motivo = Motivo.SIN_TOKEN)))
        assertEquals("Sin datos", TextosDelWidget.debajoDelNumero(modelo(usado = null, motivo = null)))
        assertEquals("dato viejo", TextosDelWidget.debajoDelNumero(modelo(viejo = true)))
    }

    @Test fun `cada motivo tiene un texto corto`() {
        for (m in Motivo.values()) {
            val t = TextosDelWidget.motivo(m)
            assertTrue("$m: «$t»", t.isNotBlank() && t.length <= 16)
        }
    }

    @Test fun `cada ritmo tiene su texto`() {
        assertEquals("Te sobra", TextosDelWidget.ritmo(Ritmo.HOLGADO))
        assertEquals("Parejo", TextosDelWidget.ritmo(Ritmo.PAREJO))
        assertEquals("Vas adelantado", TextosDelWidget.ritmo(Ritmo.ADELANTADO))
        assertEquals("Límite agotado", TextosDelWidget.ritmo(Ritmo.AGOTADO))
    }

    @Test fun `linea de estado prioriza motivo, luego reinicio, luego ritmo`() {
        assertEquals("Sin conexión", TextosDelWidget.estado(modelo(motivo = Motivo.SIN_CONEXION)))
        assertEquals("Reiniciada, esperando dato nuevo", TextosDelWidget.estado(modelo(reiniciada = true)))
        assertEquals("Te sobra", TextosDelWidget.estado(modelo()))
        assertNull(TextosDelWidget.estado(modelo(usado = null, ritmo = null)))
    }

    @Test fun `reinicia en zona local con dia corto`() {
        assertEquals("reinicia mié 21:00", TextosDelWidget.reinicio(modelo(), bogota))
        assertEquals("reinicia jue 02:00", TextosDelWidget.reinicio(modelo(), ZoneId.of("UTC")))
        assertNull(TextosDelWidget.reinicio(modelo(usado = null), bogota))
    }

    @Test fun `hace cuanto`() {
        assertEquals("hace un momento", TextosDelWidget.hace(Duration.ofSeconds(59)))
        assertEquals("hace un momento", TextosDelWidget.hace(Duration.ofMinutes(-3)))
        assertEquals("hace 1 min", TextosDelWidget.hace(Duration.ofSeconds(60)))
        assertEquals("hace 59 min", TextosDelWidget.hace(Duration.ofMinutes(59)))
        assertEquals("hace 1 h", TextosDelWidget.hace(Duration.ofMinutes(60)))
        assertEquals("hace 47 h", TextosDelWidget.hace(Duration.ofHours(47)))
        assertEquals("hace 2 d", TextosDelWidget.hace(Duration.ofHours(48)))
    }

    @Test fun `actualizado con aviso de dato viejo`() {
        assertEquals("hace 5 min", TextosDelWidget.actualizado(modelo()))
        assertEquals("hace 7 h · dato viejo", TextosDelWidget.actualizado(modelo(hace = Duration.ofHours(7), viejo = true)))
        assertNull(TextosDelWidget.actualizado(modelo(hace = null)))
    }

    @Test fun `sesion de cinco horas`() {
        val sesion = VentanaDeUso(Porcentaje.acotado(23.5), Instant.parse("2026-12-04T19:30:00Z"))
        assertEquals("sesión 5 h: 23 % · reinicia 14:30", TextosDelWidget.sesion(modelo(sesion = sesion), bogota))
        assertNull(TextosDelWidget.sesion(modelo(), bogota))
    }

    @Test fun `descripcion para lectores de pantalla`() {
        assertEquals(
            "41 % de la semana usado; vas adelantado, el tiempo va en 35 %",
            TextosDelWidget.descripcion(modelo(tiempo = 35.0, ritmo = Ritmo.ADELANTADO)),
        )
        assertEquals("41 % de la semana usado; te sobra, el tiempo va en 55 %", TextosDelWidget.descripcion(modelo()))
        assertEquals("41 % de la semana usado", TextosDelWidget.descripcion(modelo(tiempo = null, ritmo = null)))
        assertEquals("41 % de la semana usado (dato viejo); te sobra, el tiempo va en 55 %", TextosDelWidget.descripcion(modelo(viejo = true)))
        assertEquals("Sin dato de uso: Sin token", TextosDelWidget.descripcion(modelo(usado = null, motivo = Motivo.SIN_TOKEN)))
    }

    @Test fun `ritmo en frase para la descripcion`() {
        assertEquals("te sobra", TextosDelWidget.ritmoEnFrase(Ritmo.HOLGADO))
        assertEquals("vas parejo", TextosDelWidget.ritmoEnFrase(Ritmo.PAREJO))
        assertEquals("vas adelantado", TextosDelWidget.ritmoEnFrase(Ritmo.ADELANTADO))
        assertEquals("límite agotado", TextosDelWidget.ritmoEnFrase(Ritmo.AGOTADO))
    }

    @Test fun `reinicio y antiguedad en una linea`() {
        assertEquals("reinicia mié 21:00 · hace 5 min", TextosDelWidget.reinicioYHace(modelo(), bogota))
        assertEquals("hace 3 h", TextosDelWidget.reinicioYHace(modelo(usado = null, hace = Duration.ofHours(3)), bogota))
        assertNull(TextosDelWidget.reinicioYHace(modelo(usado = null, hace = null), bogota))
    }

    @Test fun `aviso solo con motivo o reinicio, nunca el ritmo`() {
        assertEquals("Sin conexión", TextosDelWidget.aviso(modelo(motivo = Motivo.SIN_CONEXION)))
        assertEquals("Reiniciada, esperando dato nuevo", TextosDelWidget.aviso(modelo(reiniciada = true)))
        assertNull(TextosDelWidget.aviso(modelo()))
    }
}
