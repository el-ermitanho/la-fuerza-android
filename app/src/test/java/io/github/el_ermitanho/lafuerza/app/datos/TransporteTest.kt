package io.github.el_ermitanho.lafuerza.app.datos

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.IOException

class TransporteTest {
    private fun bytes(n: Int) = ByteArrayInputStream(ByteArray(n) { 'a'.code.toByte() })

    @Test fun justoEnElMaximoPasa() {
        assertEquals(100, leerHasta(bytes(100), 100).length)
    }

    @Test fun unoMasQueElMaximoLanzaIOException() {
        try { leerHasta(bytes(101), 100); fail("debía fallar") } catch (e: IOException) { }
    }

    @Test fun elTopeSeAplicaAunqueLleguePorBloques() {
        try { leerHasta(bytes(20_000), 8_193); fail("debía fallar") } catch (e: IOException) { }
        assertEquals(8_193, leerHasta(bytes(8_193), 8_193).length)
    }

    @Test fun entradaVaciaDaTextoVacio() {
        assertEquals("", leerHasta(bytes(0), 0))
    }

    @Test fun decodificaUtf8() {
        assertEquals("añ€", leerHasta(ByteArrayInputStream("añ€".toByteArray(Charsets.UTF_8)), 100))
    }

    @Test fun cierraLaEntrada() {
        var cerrada = false
        val entrada = object : java.io.InputStream() {
            override fun read(): Int = -1
            override fun close() { cerrada = true }
        }
        leerHasta(entrada, 10)
        assertTrue(cerrada)
    }

    @Test fun soloLos2xxSonExito() {
        assertFalse(esExito(199))
        assertTrue(esExito(200))
        assertTrue(esExito(299))
        assertFalse(esExito(300))
    }
}

class UrlPermitidaTest {
    @Test fun aceptaHttpsAlHostPermitido() {
        assertEquals("api.github.com", exigirUrlPermitida("https://api.github.com/repos/a/b/contents/c", "api.github.com").host)
    }

    @Test fun rechazaHttp() {
        try { exigirUrlPermitida("http://api.github.com/x", "api.github.com"); fail("debía fallar") } catch (e: IOException) { }
    }

    @Test fun rechazaOtroHost() {
        try { exigirUrlPermitida("https://api.github.com.evil.example/x", "api.github.com"); fail("debía fallar") } catch (e: IOException) { }
        try { exigirUrlPermitida("https://github.com/x", "api.github.com"); fail("debía fallar") } catch (e: IOException) { }
    }

    @Test fun rechazaCredencialesEnLaUrl() {
        try { exigirUrlPermitida("https://yo@api.github.com/x", "api.github.com"); fail("debía fallar") } catch (e: IOException) { }
    }

    @Test fun rechazaOtroPuerto() {
        try { exigirUrlPermitida("https://api.github.com:8443/x", "api.github.com"); fail("debía fallar") } catch (e: IOException) { }
    }

    @Test fun laRespuestaSinCabecerasDaMapaVacio() = assertEquals(emptyMap<String, String>(), Respuesta(200, "").cabeceras)
}
