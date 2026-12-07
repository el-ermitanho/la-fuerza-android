package io.github.el_ermitanho.lafuerza.app.registro

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RegistroTest {
    @Test fun `linea legible y sin secretos`() {
        val l = Registro.linea(0L, "GEMINI", "consulta", listOf(
            "modelo" to "gemini-3.5-flash", "clave" to "AIzaSECRETA", "apiKey" to "x", "km" to 12.345, "vacio" to null, "texto" to "a | b\nc",
        ))
        val partes = l.split(" | ")
        assertEquals("GEMINI", partes[1]); assertEquals("consulta", partes[2])
        assertTrue(l.contains("modelo=gemini-3.5-flash"))
        assertTrue(l.contains("clave=***")); assertTrue(l.contains("apiKey=***"))
        assertTrue(!l.contains("AIza"))
        assertTrue(l.contains("km=12,35"))
        assertTrue(!l.contains("vacio"))
        assertTrue(l.contains("texto=a / b ⏎ c"))
    }

    @Test fun `corta valores largos`() {
        val l = Registro.linea(0L, "X", "y", listOf("t" to "a".repeat(1000)))
        assertTrue(l.contains("…(1000)")); assertTrue(l.length < 400)
    }

    @Test fun `donde fallo apunta a la app`() {
        val e = RuntimeException("x")
        assertTrue(Registro.dondeFallo(e)!!.contains("RegistroTest.kt"))
    }

    @Test fun `oculta tokens aunque la clave no lo diga`() {
        val pat = "abcdefghijklmnopqrstuvwxyz234567abcdefghijklmnopqrst" // 52, base32
        val l = Registro.linea(0L, "AZURE", "error", listOf(
            "mensaje" to "fallo con $pat", "url" to "Authorization: Basic OnBhdHNlY3JldG8xMjM0NTY3OA==",
        ))
        assertTrue(!l.contains(pat)); assertTrue(!l.contains("OnBhdHNl"))
        assertTrue(l.contains("mensaje=fallo con ***"))
        assertEquals("proyecto Banco_de_Occidente #75779", Registro.ocultarSecretos("proyecto Banco_de_Occidente #75779"))
    }

    @Test fun `tapa la clave de Anthropic`() {
        // Armada por partes: un literal con forma de clave real dispara el Secret scanning de GitHub.
        val clave = "sk-" + "ant-" + "admin01-" + "x".repeat(24)
        val tapado = Registro.ocultarSecretos("HTTP 401 con $clave en la cabecera")
        assertTrue(!tapado.contains("x".repeat(24)))
        assertEquals("HTTP 401 con *** en la cabecera", tapado)
    }

    @Test fun `el logcat de Enviar registro tambien se tapa`() {
        val pat = "abcdefghijklmnopqrstuvwxyz234567abcdefghijklmnopqrst" // 52, base32
        val logcat = "12-06 10:00:01.000 D/Red(123): intento con $pat y Authorization: Bearer abcdefghijklmnop12345678"
        val tapado = Registro.ocultarSecretos(logcat)
        assertTrue(!tapado.contains(pat)); assertTrue(!tapado.contains("abcdefghijklmnop12345678"))
        assertTrue(tapado.contains("intento con ***"))
        assertEquals("12-06 10:00:01.000 D/Red(123): conectado", Registro.ocultarSecretos("12-06 10:00:01.000 D/Red(123): conectado"))
    }

    @Test fun `tapa los tokens de GitHub`() {
        // Armados por partes: un literal con forma de token real dispara el Secret scanning de GitHub.
        val finoGrano = "github_" + "pat_" + "11ABCDEFG0" + "a".repeat(12) + "_" + "b".repeat(59)
        for (prefijo in listOf("ghp", "gho", "ghs", "ghu", "ghr")) {
            val clasico = prefijo + "_" + "Z9".repeat(18)
            assertEquals("token=*** listo", Registro.ocultarSecretos("token=$clasico listo"))
        }
        assertEquals("HTTP 401 con *** en la cabecera", Registro.ocultarSecretos("HTTP 401 con $finoGrano en la cabecera"))
        assertEquals("Authorization: ***", Registro.ocultarSecretos("Authorization: $finoGrano"))
    }

    @Test fun `no tapa palabras comunes parecidas`() {
        assertEquals("ghp_corto y github_pat_ sin cuerpo", Registro.ocultarSecretos("ghp_corto y github_pat_ sin cuerpo"))
    }
}
