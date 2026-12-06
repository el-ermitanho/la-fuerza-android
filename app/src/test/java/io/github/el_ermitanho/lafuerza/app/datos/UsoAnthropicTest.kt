package io.github.el_ermitanho.lafuerza.app.datos

import io.github.el_ermitanho.lafuerza.app.casos.Falla
import io.github.el_ermitanho.lafuerza.app.casos.Uso
import io.github.el_ermitanho.lafuerza.app.dominio.Tokens
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.IOException
import java.net.SocketTimeoutException
import java.time.Instant

private class TransporteFalso(private val respuestas: List<() -> Respuesta>) : Transporte {
    val urls = mutableListOf<String>()
    val cabeceras = mutableListOf<Map<String, String>>()
    override fun get(url: String, cabeceras: Map<String, String>): Respuesta {
        urls += url
        this.cabeceras += cabeceras
        return respuestas[minOf(urls.size, respuestas.size) - 1]()
    }
}

class UsoAnthropicTest {
    private val clavePrueba = "prueba-" + "x".repeat(8)
    private val desde = Instant.parse("2026-11-30T13:47:21Z")
    private val hasta = Instant.parse("2026-12-03T09:15:30.789Z")

    private fun pagina(salida: Int, siguiente: String? = null): String {
        val mas = if (siguiente == null) """"has_more":false,"next_page":null""" else """"has_more":true,"next_page":"$siguiente""""
        return """{"data":[{"starting_at":"a","ending_at":"b","results":[{"output_tokens":$salida}]}],$mas}"""
    }

    private fun uso(transporte: Transporte, clave: String? = clavePrueba) =
        UsoAnthropic({ clave }, transporte, "1.2.3").tokensEntre(desde, hasta)

    private fun codigo(c: Int, cuerpo: String = "") = TransporteFalso(listOf({ Respuesta(c, cuerpo) }))

    @Test fun unaPaginaEntregaLosTokens() {
        val t = TransporteFalso(listOf({ Respuesta(200, pagina(9)) }))
        assertEquals(Uso.Leido(Tokens(salida = 9)), uso(t))
        assertEquals(1, t.urls.size)
    }

    @Test fun urlConFechasUtcRedondeadasALaHora() {
        val t = TransporteFalso(listOf({ Respuesta(200, pagina(1)) }))
        uso(t)
        assertEquals(
            "https://api.anthropic.com/v1/organizations/usage_report/messages" +
                "?starting_at=2026-11-30T13%3A00%3A00Z&ending_at=2026-12-03T09%3A15%3A30Z&bucket_width=1h&limit=168",
            t.urls[0],
        )
    }

    @Test fun totalesQueNoCabenEnUnLongSonRespuestaInvalida() {
        val enorme = 900_000_000_000_000L // bajo el tope por campo, pero muchas filas desbordan la suma
        val filas = (1..20_000).joinToString(",") { """{"output_tokens":$enorme}""" }
        val cuerpo = """{"data":[{"starting_at":"a","ending_at":"b","results":[$filas]}],"has_more":false,"next_page":null}"""
        assertEquals(Uso.NoLeido(Falla.RESPUESTA_INVALIDA), uso(TransporteFalso(listOf({ Respuesta(200, cuerpo) }))))
    }

    @Test fun cabecerasCorrectas() {
        val t = TransporteFalso(listOf({ Respuesta(200, pagina(1)) }))
        uso(t)
        assertEquals(
            mapOf(
                "x-api-key" to clavePrueba,
                "anthropic-version" to "2026-10-21",
                "User-Agent" to "LaFuerza/1.2.3",
                "Accept" to "application/json",
            ),
            t.cabeceras[0],
        )
    }

    @Test fun recorrePaginasYSuma() {
        val t = TransporteFalso(listOf(
            { Respuesta(200, pagina(1, "p/2=")) },
            { Respuesta(200, pagina(2, "p3")) },
            { Respuesta(200, pagina(4)) },
        ))
        assertEquals(Uso.Leido(Tokens(salida = 7)), uso(t))
        assertEquals(3, t.urls.size)
        assertFalse(t.urls[0].contains("page="))
        assertTrue(t.urls[1].endsWith("&page=p%2F2%3D"))
        assertTrue(t.urls[2].endsWith("&page=p3"))
    }

    @Test fun topeDePaginas() {
        val t = TransporteFalso(listOf({ Respuesta(200, pagina(1, "sigue")) }))
        assertEquals(Uso.NoLeido(Falla.RESPUESTA_INVALIDA), uso(t))
        assertEquals(10, t.urls.size)
    }

    @Test fun falloEnPaginaPosteriorDescartaTodo() {
        val t = TransporteFalso(listOf({ Respuesta(200, pagina(1, "x")) }, { Respuesta(429, "") }))
        assertEquals(Uso.NoLeido(Falla.LIMITE_DE_PETICIONES), uso(t))
    }

    @Test fun sinClaveNoLlamaLaRed() {
        val t = codigo(200, pagina(1))
        assertEquals(Uso.NoLeido(Falla.SIN_CLAVE), uso(t, null))
        assertEquals(Uso.NoLeido(Falla.SIN_CLAVE), uso(t, "   "))
        assertTrue(t.urls.isEmpty())
    }

    @Test fun codigosDeError() {
        assertEquals(Uso.NoLeido(Falla.CLAVE_RECHAZADA), uso(codigo(401)))
        assertEquals(Uso.NoLeido(Falla.SIN_PERMISO), uso(codigo(403)))
        assertEquals(Uso.NoLeido(Falla.LIMITE_DE_PETICIONES), uso(codigo(429)))
        assertEquals(Uso.NoLeido(Falla.SERVIDOR), uso(codigo(500)))
        assertEquals(Uso.NoLeido(Falla.SERVIDOR), uso(codigo(529)))
        assertEquals(Uso.NoLeido(Falla.RESPUESTA_INVALIDA), uso(codigo(302)))
        assertEquals(Uso.NoLeido(Falla.RESPUESTA_INVALIDA), uso(codigo(404)))
    }

    @Test fun erroresDeRed() {
        assertEquals(Uso.NoLeido(Falla.SIN_CONEXION), uso(TransporteFalso(listOf({ throw IOException("x") }))))
        assertEquals(Uso.NoLeido(Falla.SIN_CONEXION), uso(TransporteFalso(listOf({ throw SocketTimeoutException() }))))
    }

    @Test fun jsonMaloEsRespuestaInvalida() {
        assertEquals(Uso.NoLeido(Falla.RESPUESTA_INVALIDA), uso(codigo(200, "no es json")))
        assertEquals(Uso.NoLeido(Falla.RESPUESTA_INVALIDA), uso(codigo(200, pagina(-1))))
    }

    @Test fun laClaveNoApareceEnElResultado() {
        val t = codigo(401)
        assertFalse(uso(t).toString().contains(clavePrueba))
    }

    @Test fun bordesDeLosCodigosDeEstado() {
        assertEquals(Falla.RESPUESTA_INVALIDA, UsoAnthropic.falla(199))
        assertNull(UsoAnthropic.falla(200))
        assertNull(UsoAnthropic.falla(299))
        assertEquals(Falla.RESPUESTA_INVALIDA, UsoAnthropic.falla(300))
        assertEquals(Falla.RESPUESTA_INVALIDA, UsoAnthropic.falla(499))
        assertEquals(Falla.SERVIDOR, UsoAnthropic.falla(500))
        assertEquals(Falla.SERVIDOR, UsoAnthropic.falla(599))
        assertEquals(Falla.RESPUESTA_INVALIDA, UsoAnthropic.falla(600))
    }

    @Test fun unaRespuesta299SeLeeComoExito() {
        assertEquals(Uso.Leido(Tokens(salida = 5)), uso(codigo(299, pagina(5))))
    }

    @Test fun lasRespuestas599y600SeClasifican() {
        assertEquals(Uso.NoLeido(Falla.SERVIDOR), uso(codigo(599)))
        assertEquals(Uso.NoLeido(Falla.RESPUESTA_INVALIDA), uso(codigo(600)))
        assertEquals(Uso.NoLeido(Falla.RESPUESTA_INVALIDA), uso(codigo(300)))
    }
}
