package io.github.el_ermitanho.lafuerza.app.ui

import io.github.el_ermitanho.lafuerza.app.casos.Falla
import io.github.el_ermitanho.lafuerza.app.casos.Uso
import io.github.el_ermitanho.lafuerza.app.datos.Visibilidad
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
            ResultadoDePrueba.texto(Uso.Leido(dato), Visibilidad.NO_PUBLICO, ahora, bogota),
        )
    }

    @Test fun `lectura correcta sin semana lo dice`() {
        val dato = DatoDeUso(null, null, ahora)
        assertEquals(
            "Lectura correcta, pero uso.json no trae la semana todavía (hace un momento).",
            ResultadoDePrueba.texto(Uso.Leido(dato), Visibilidad.NO_PUBLICO, ahora, bogota),
        )
    }

    @Test fun `cada falla tiene su explicacion`() {
        val textos = Falla.values().map { ResultadoDePrueba.texto(Uso.NoLeido(it), Visibilidad.NO_PUBLICO, ahora, bogota) }
        assertEquals(textos.size, textos.toSet().size)
        textos.forEach { assertTrue(it, it.startsWith("No se pudo leer: ")) }
    }

    @Test fun `el 404 explica que puede ser falta de acceso`() =
        assertEquals(
            "No se pudo leer: no existe ese repositorio, rama o archivo, o el token no tiene acceso a él.",
            ResultadoDePrueba.texto(Uso.NoLeido(Falla.NO_ENCONTRADO), Visibilidad.NO_PUBLICO, ahora, bogota),
        )

    @Test fun `el repo publico se avisa primero`() {
        val texto = ResultadoDePrueba.texto(Uso.NoLeido(Falla.SIN_CONEXION), Visibilidad.PUBLICO, ahora, bogota)
        assertEquals(
            "El repo es público: hazlo privado (GitHub → Settings → General → Danger Zone → Change visibility). " +
                "No se pudo leer: sin conexión con api.github.com.",
            texto,
        )
    }

    @Test fun `si no se pudo comprobar la visibilidad se dice`() {
        val dato = DatoDeUso(null, null, ahora)
        assertEquals(
            "Lectura correcta, pero uso.json no trae la semana todavía (hace un momento). No se pudo comprobar si el repo es privado.",
            ResultadoDePrueba.texto(Uso.Leido(dato), Visibilidad.DESCONOCIDA, ahora, bogota),
        )
    }

    @Test fun `el token clasico explica que hay que cambiarlo`() =
        assertEquals(
            "No se pudo leer: el token es clásico (ghp_…) y alcanza a todos tus repositorios: crea uno fine-grained de solo lectura.",
            ResultadoDePrueba.texto(Uso.NoLeido(Falla.TOKEN_CLASICO), Visibilidad.NO_PUBLICO, ahora, bogota),
        )
}
