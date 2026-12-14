package io.github.el_ermitanho.lafuerza.app.widget

import io.github.el_ermitanho.lafuerza.app.casos.Falla
import io.github.el_ermitanho.lafuerza.app.dominio.Porcentaje
import io.github.el_ermitanho.lafuerza.app.dominio.Ritmo
import io.github.el_ermitanho.lafuerza.app.dominio.VentanaDeUso
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.Duration
import java.time.Instant
import java.time.ZoneId

class TextosTest {
    private val bogota = ZoneId.of("America/Bogota")
    // Miércoles 9 dic 2026, 21:00 en Bogotá.
    private val reinicia = Instant.parse("2026-12-10T02:00:00Z")
    private val sesion = VentanaDeUso(Porcentaje.acotado(23.5), Instant.parse("2026-12-04T19:30:00Z"))

    private fun modelo(
        usado: Double? = 41.0,
        tiempo: Double? = 55.0,
        ritmo: Ritmo? = Ritmo.HOLGADO,
        motivo: Motivo? = null,
        hace: Duration? = Duration.ofMinutes(5),
        viejo: Boolean = false,
        fechaFutura: Boolean = false,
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
        fechaFutura = fechaFutura,
        reiniciada = reiniciada,
        sesion = sesion,
    )

    private val todosLosMotivos: List<Motivo> =
        listOf(Motivo.SinDatos, Motivo.SinSemana, Motivo.RepoPublico) + Falla.values().map { Motivo.PorFalla(it) }

    @Test fun `centro con porcentaje o guion`() {
        assertEquals("41 %", Textos.centro(modelo()))
        assertEquals("—", Textos.centro(modelo(usado = null)))
    }

    @Test fun `con textos al lado o debajo, bajo el numero dice semana o dato viejo`() {
        for (d in listOf(Disposicion.TEXTOS_DEBAJO, Disposicion.TEXTOS_AL_LADO)) {
            assertEquals("semana", Textos.debajoDelNumero(modelo(), d))
            assertEquals("dato viejo", Textos.debajoDelNumero(modelo(viejo = true), d))
        }
    }

    @Test fun `sin numero, bajo el numero va el motivo corto`() {
        val sinToken = Motivo.PorFalla(Falla.SIN_TOKEN)
        for (d in Disposicion.values()) {
            assertEquals("Sin token", Textos.debajoDelNumero(modelo(usado = null, motivo = sinToken), d))
            assertEquals("Sin datos", Textos.debajoDelNumero(modelo(usado = null, motivo = null), d))
        }
    }

    @Test fun `solo el medidor, bajo el numero va si el dato esta vivo`() {
        val solo = Disposicion.SOLO_MEDIDOR
        assertEquals("hace 5 min", Textos.debajoDelNumero(modelo(), solo))
        assertEquals("dato viejo", Textos.debajoDelNumero(modelo(viejo = true, hace = Duration.ofHours(7)), solo))
        assertEquals("fecha futura", Textos.debajoDelNumero(modelo(viejo = true, fechaFutura = true, hace = null), solo))
        assertEquals("Sin conexión", Textos.debajoDelNumero(modelo(motivo = Motivo.PorFalla(Falla.SIN_CONEXION)), solo))
        assertEquals("Reiniciada", Textos.debajoDelNumero(modelo(reiniciada = true), solo))
        assertEquals("semana", Textos.debajoDelNumero(modelo(hace = null), solo))
    }

    @Test fun `cada motivo tiene un texto corto distinto que cabe en el widget`() {
        val textos = todosLosMotivos.map { Textos.motivo(it) }
        textos.forEach { assertTrue("«$it»", it.isNotBlank() && it.length <= Textos.MAX_CARACTERES_LINEA) }
        assertEquals(textos.size, textos.toSet().size)
    }

    @Test fun `los textos cortos de cada falla`() {
        assertEquals("Token clásico", Textos.corto(Falla.TOKEN_CLASICO))
        assertEquals("Dato inválido", Textos.corto(Falla.RESPUESTA_INVALIDA))
        assertEquals("Repo público", Textos.motivo(Motivo.RepoPublico))
        assertEquals("Sin semana", Textos.motivo(Motivo.SinSemana))
    }

    @Test fun `cada falla tiene una explicacion distinta`() {
        val textos = Falla.values().map { Textos.explicacion(it) }
        assertEquals(textos.size, textos.toSet().size)
        assertEquals("el token es clásico (ghp_…) y alcanza a todos tus repositorios: crea uno fine-grained de solo lectura", Textos.explicacion(Falla.TOKEN_CLASICO))
    }

    @Test fun `cada ritmo tiene su texto`() {
        assertEquals("Te sobra", Textos.ritmo(Ritmo.HOLGADO))
        assertEquals("Parejo", Textos.ritmo(Ritmo.PAREJO))
        assertEquals("Vas adelantado", Textos.ritmo(Ritmo.ADELANTADO))
        assertEquals("Límite agotado", Textos.ritmo(Ritmo.AGOTADO))
    }

    @Test fun `linea de estado prioriza motivo, luego reinicio, luego ritmo`() {
        assertEquals("Sin conexión", Textos.estado(modelo(motivo = Motivo.PorFalla(Falla.SIN_CONEXION))))
        assertEquals("Reiniciada, esperando dato nuevo", Textos.estado(modelo(reiniciada = true)))
        assertEquals("Te sobra", Textos.estado(modelo()))
        assertNull(Textos.estado(modelo(usado = null, ritmo = null)))
    }

    @Test fun `el repo publico se avisa en grande en la pantalla`() =
        assertEquals("El repo es público: hazlo privado", Textos.estado(modelo(motivo = Motivo.RepoPublico)))

    @Test fun `reinicia en zona local con dia corto`() {
        assertEquals("reinicia mié 21:00", Textos.reinicio(modelo(), bogota))
        assertEquals("reinicia jue 02:00", Textos.reinicio(modelo(), ZoneId.of("UTC")))
        assertNull(Textos.reinicio(modelo(usado = null), bogota))
    }

    @Test fun `tabla propia de dias de la semana`() {
        assertEquals(
            listOf("lun", "mar", "mié", "jue", "vie", "sáb", "dom"),
            DayOfWeek.values().map { Textos.dia(it) },
        )
    }

    @Test fun `hace cuanto`() {
        assertEquals("hace un momento", Textos.hace(Duration.ofSeconds(59)))
        assertEquals("hace un momento", Textos.hace(Duration.ofMinutes(-3)))
        assertEquals("hace 1 min", Textos.hace(Duration.ofSeconds(60)))
        assertEquals("hace 59 min", Textos.hace(Duration.ofMinutes(59)))
        assertEquals("hace 1 h", Textos.hace(Duration.ofMinutes(60)))
        assertEquals("hace 47 h", Textos.hace(Duration.ofHours(47)))
        assertEquals("hace 2 d", Textos.hace(Duration.ofHours(48)))
    }

    @Test fun `actualizado con aviso de dato viejo o fecha futura`() {
        assertEquals("hace 5 min", Textos.actualizado(modelo()))
        assertEquals("hace 7 h · dato viejo", Textos.actualizado(modelo(hace = Duration.ofHours(7), viejo = true)))
        assertEquals("fecha en el futuro: revisa el reloj del PC", Textos.actualizado(modelo(hace = null, viejo = true, fechaFutura = true)))
        assertNull(Textos.actualizado(modelo(hace = null)))
    }

    @Test fun `sesion de cinco horas`() {
        assertEquals("sesión 5 h: 23 % · reinicia 14:30", Textos.sesion(modelo(sesion = sesion), bogota))
        assertNull(Textos.sesion(modelo(), bogota))
    }

    @Test fun `descripcion para lectores de pantalla`() {
        assertEquals(
            "41 % de la semana usado; vas adelantado, el tiempo va en 35 %",
            Textos.descripcion(modelo(tiempo = 35.0, ritmo = Ritmo.ADELANTADO)),
        )
        assertEquals("41 % de la semana usado; te sobra, el tiempo va en 55 %", Textos.descripcion(modelo()))
        assertEquals("41 % de la semana usado", Textos.descripcion(modelo(tiempo = null, ritmo = null)))
        assertEquals("41 % de la semana usado (dato viejo); te sobra, el tiempo va en 55 %", Textos.descripcion(modelo(viejo = true)))
        assertEquals("Sin dato de uso: Sin token", Textos.descripcion(modelo(usado = null, motivo = Motivo.PorFalla(Falla.SIN_TOKEN))))
    }

    @Test fun `ritmo en frase para la descripcion`() {
        assertEquals("te sobra", Textos.ritmoEnFrase(Ritmo.HOLGADO))
        assertEquals("vas parejo", Textos.ritmoEnFrase(Ritmo.PAREJO))
        assertEquals("vas adelantado", Textos.ritmoEnFrase(Ritmo.ADELANTADO))
        assertEquals("límite agotado", Textos.ritmoEnFrase(Ritmo.AGOTADO))
    }

    @Test fun `aviso de pantalla solo con motivo o reinicio, nunca el ritmo`() {
        assertEquals("Sin conexión", Textos.aviso(modelo(motivo = Motivo.PorFalla(Falla.SIN_CONEXION))))
        assertEquals("Reiniciada, esperando dato nuevo", Textos.aviso(modelo(reiniciada = true)))
        assertNull(Textos.aviso(modelo()))
    }

    // Líneas cortas del widget: lo que dice si el dato está vivo va primero, para que sea lo último en perderse.

    @Test fun `lineas cortas en orden de importancia`() {
        assertEquals(
            listOf("hace 5 min", "↻ mié 21:00", "sesión 23 %"),
            Textos.lineas(modelo(sesion = sesion), bogota),
        )
        assertEquals(
            listOf("dato viejo", "hace 7 h", "Sin conexión", "↻ mié 21:00", "sesión 23 %"),
            Textos.lineas(modelo(viejo = true, hace = Duration.ofHours(7), motivo = Motivo.PorFalla(Falla.SIN_CONEXION), sesion = sesion), bogota),
        )
        assertEquals(
            listOf("fecha futura", "Reiniciada", "↻ mié 21:00"),
            Textos.lineas(modelo(viejo = true, fechaFutura = true, hace = null, reiniciada = true), bogota),
        )
    }

    @Test fun `sin numero el motivo no se repite en las lineas`() =
        assertEquals(listOf("hace 3 h"), Textos.lineas(modelo(usado = null, motivo = Motivo.SinSemana, hace = Duration.ofHours(3)), bogota))

    @Test fun `ninguna linea corta pasa del maximo de caracteres`() {
        val peor = modelo(
            usado = 100.0, viejo = true, hace = Duration.ofMinutes(59), motivo = Motivo.PorFalla(Falla.LIMITE_DE_PETICIONES),
            sesion = VentanaDeUso(Porcentaje.COMPLETO, reinicia),
        )
        val lineas = Textos.lineas(peor, bogota) + Textos.lineas(modelo(hace = Duration.ofSeconds(1)), bogota)
        lineas.forEach { assertTrue("«$it»", it.length <= Textos.MAX_CARACTERES_LINEA) }
        assertEquals(16, Textos.MAX_CARACTERES_LINEA)
    }
}
