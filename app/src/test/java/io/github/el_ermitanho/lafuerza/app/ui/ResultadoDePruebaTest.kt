package io.github.el_ermitanho.lafuerza.app.ui

import io.github.el_ermitanho.lafuerza.app.casos.Falla
import io.github.el_ermitanho.lafuerza.app.casos.Uso
import io.github.el_ermitanho.lafuerza.app.dominio.DatoDeUso
import io.github.el_ermitanho.lafuerza.app.dominio.Porcentaje
import io.github.el_ermitanho.lafuerza.app.dominio.VentanaDeUso
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.time.ZoneId

class ResultadoDePruebaTest {
    private val bogota = ZoneId.of("America/Bogota")
    private val reinicia = Instant.parse("2026-12-10T02:00:00Z")
    private val ahora = reinicia.minus(Duration.ofDays(2))

    @Test fun `lectura correcta resume semana, reinicio y antiguedad`() {
        val dato = DatoDeUso(VentanaDeUso(Porcentaje.acotado(41.2), reinicia), null, ahora.minus(Duration.ofMinutes(5)))
        assertEquals(
            "Lectura correcta: semana 41 %, reinicia mié 21:00, hace 5 min.",
            ResultadoDePrueba.texto(Uso.Leido(dato), ahora, bogota),
        )
    }

    @Test fun `lectura correcta sin semana lo dice`() {
        val dato = DatoDeUso(null, null, ahora)
        assertEquals(
            "Lectura correcta, pero uso.json no trae la semana todavía (hace un momento).",
            ResultadoDePrueba.texto(Uso.Leido(dato), ahora, bogota),
        )
    }

    @Test fun `cada falla tiene su explicacion`() {
        val textos = Falla.values().map { ResultadoDePrueba.texto(Uso.NoLeido(it), ahora, bogota) }
        assertEquals(textos.size, textos.toSet().size)
        textos.forEach { assertTrue(it, it.startsWith("No se pudo leer: ")) }
    }

    @Test fun `el 404 explica que puede ser falta de acceso`() =
        assertEquals(
            "No se pudo leer: no existe ese repositorio, rama o archivo, o el token no tiene acceso a él.",
            ResultadoDePrueba.texto(Uso.NoLeido(Falla.NO_ENCONTRADO), ahora, bogota),
        )
}
