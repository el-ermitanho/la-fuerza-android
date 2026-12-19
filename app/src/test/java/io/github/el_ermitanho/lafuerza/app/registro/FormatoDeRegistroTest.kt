package io.github.el_ermitanho.lafuerza.app.registro

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FormatoDeRegistroTest {
    @Test fun `linea legible y sin secretos`() {
        val l = FormatoDeRegistro.linea(0L, "GEMINI", "consulta", listOf(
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
        val l = FormatoDeRegistro.linea(0L, "X", "y", listOf("t" to "a".repeat(1000)))
        assertTrue(l.contains("…(1000)")); assertTrue(l.length < 400)
    }

    @Test fun `oculta tokens aunque la clave no lo diga`() {
        val pat = "abcdefghijklmnopqrstuvwxyz234567abcdefghijklmnopqrst" // 52, base32
        val l = FormatoDeRegistro.linea(0L, "AZURE", "error", listOf(
            "mensaje" to "fallo con $pat", "url" to "Authorization: Basic OnBhdHNlY3JldG8xMjM0NTY3OA==",
        ))
        assertTrue(!l.contains(pat)); assertTrue(!l.contains("OnBhdHNl"))
        assertTrue(l.contains("mensaje=fallo con ***"))
        assertEquals("proyecto Banco_de_Occidente #75779", FormatoDeRegistro.ocultarSecretos("proyecto Banco_de_Occidente #75779"))
    }

    @Test fun `tapa la clave de Anthropic`() {
        // Armada por partes: un literal con forma de clave real dispara el Secret scanning de GitHub.
        val clave = "sk-" + "ant-" + "admin01-" + "x".repeat(24)
        val tapado = FormatoDeRegistro.ocultarSecretos("HTTP 401 con $clave en la cabecera")
        assertTrue(!tapado.contains("x".repeat(24)))
        assertEquals("HTTP 401 con *** en la cabecera", tapado)
    }

    @Test fun `el logcat de Enviar registro tambien se tapa`() {
        val pat = "abcdefghijklmnopqrstuvwxyz234567abcdefghijklmnopqrst" // 52, base32
        val logcat = "12-06 10:00:01.000 D/Red(123): intento con $pat y Authorization: Bearer abcdefghijklmnop12345678"
        val tapado = FormatoDeRegistro.ocultarSecretos(logcat)
        assertTrue(!tapado.contains(pat)); assertTrue(!tapado.contains("abcdefghijklmnop12345678"))
        assertTrue(tapado.contains("intento con ***"))
        assertEquals("12-06 10:00:01.000 D/Red(123): conectado", FormatoDeRegistro.ocultarSecretos("12-06 10:00:01.000 D/Red(123): conectado"))
    }

    @Test fun `tapa los tokens de GitHub`() {
        // Armados por partes: un literal con forma de token real dispara el Secret scanning de GitHub.
        val finoGrano = "github_" + "pat_" + "11ABCDEFG0" + "a".repeat(12) + "_" + "b".repeat(59)
        for (prefijo in listOf("ghp", "gho", "ghs", "ghu", "ghr")) {
            val clasico = prefijo + "_" + "Z9".repeat(18)
            assertEquals("token=*** listo", FormatoDeRegistro.ocultarSecretos("token=$clasico listo"))
        }
        assertEquals("HTTP 401 con *** en la cabecera", FormatoDeRegistro.ocultarSecretos("HTTP 401 con $finoGrano en la cabecera"))
        assertEquals("Authorization: ***", FormatoDeRegistro.ocultarSecretos("Authorization: $finoGrano"))
    }

    @Test fun `no tapa palabras comunes parecidas`() {
        assertEquals("ghp_corto y github_pat_ sin cuerpo", FormatoDeRegistro.ocultarSecretos("ghp_corto y github_pat_ sin cuerpo"))
    }

    @Test fun `tapa los tokens aunque vengan pegados a otra palabra`() {
        val finoGrano = "github_" + "pat_" + "11ABCDEFG0" + "a".repeat(30)
        val clasico = "gh" + "p_" + "Z9".repeat(18)
        val anthropic = "sk-" + "ant-" + "x".repeat(24)
        assertEquals("x_*** y a=*** y b***", FormatoDeRegistro.ocultarSecretos("x_$finoGrano y a=$clasico y b$anthropic"))
        assertEquals("token***", FormatoDeRegistro.ocultarSecretos("token$finoGrano"))
    }

    @Test fun `corta en 300 y anota el largo`() {
        assertEquals("a".repeat(300), FormatoDeRegistro.cortar("a".repeat(300)))
        assertEquals("a".repeat(300) + "…(301)", FormatoDeRegistro.cortar("a".repeat(301)))
    }

    @Test fun `numeros con coma, dos decimales y sin infinitos`() {
        assertEquals("12,35", FormatoDeRegistro.numero(12.345))
        assertEquals("3,0", FormatoDeRegistro.numero(3.0))
        assertEquals("?", FormatoDeRegistro.numero(Double.NaN))
        assertEquals("?", FormatoDeRegistro.numero(Double.POSITIVE_INFINITY))
        assertEquals("?", FormatoDeRegistro.numero(Double.NEGATIVE_INFINITY))
    }

    @Test fun `limpiar quita retornos, saltos y el separador`() =
        assertEquals("a b ⏎ c / d", FormatoDeRegistro.limpiar("a\rb\nc | d"))

    @Test fun `texto de cada tipo de valor`() {
        assertEquals("***", FormatoDeRegistro.textoDe("Authorization", "Bearer x"))
        assertEquals("***", FormatoDeRegistro.textoDe("github_pat", "x"))
        assertEquals("1,5", FormatoDeRegistro.textoDe("f", 1.5f))
        assertEquals("a b ***", FormatoDeRegistro.textoDe("lista", listOf("a", "b", "gh" + "p_" + "Q".repeat(30))))
        assertEquals("7", FormatoDeRegistro.textoDe("n", 7))
        assertEquals("patio", FormatoDeRegistro.textoDe("patio", "patio"))
    }

    @Test fun `los valores vacios no salen en la linea`() {
        val l = FormatoDeRegistro.linea(0L, "X", "y", listOf("vacio" to "", "nada" to null, "si" to "1"))
        assertTrue(l.endsWith(" | X | y | si=1"))
    }

    @Test fun `un valor de solo espacios si sale`() =
        assertTrue(FormatoDeRegistro.linea(0L, "X", "y", listOf("espacio" to " ")).endsWith(" | espacio= "))

    @Test fun `el espacio minimo son exactamente 5000 caracteres`() {
        val lineas = listOf("") + List(2500) { "x" } // la vacía ocupa 1 (su salto); cada «x», 2
        val texto = FormatoDeRegistro.textoParaEnviar("", sequenceOf(lineas), "", 0)
        assertEquals(2500, texto.split("\n").size)
    }

    @Test fun `cabecera con y sin carpeta`() {
        assertEquals(
            "Registro de La Fuerza\nCelular: moto g · Android 16 (API 36)\nArchivos: /datos/registros\n\n",
            FormatoDeRegistro.cabecera("La Fuerza", "moto g", "Android 16 (API 36)", "/datos/registros"),
        )
        assertTrue(FormatoDeRegistro.cabecera("X", "c", "a", null).contains("Archivos: (sin carpeta)"))
    }

    @Test fun `ultimas lineas en orden cronologico y del archivo mas reciente primero`() {
        val hoy = listOf("h1", "h2", "h3")
        val ayer = listOf("a1", "a2")
        assertEquals(listOf("a1", "a2", "h1", "h2", "h3"), FormatoDeRegistro.ultimasLineas(sequenceOf(hoy, ayer), 100))
        // Cada línea de 2 caracteres ocupa 3 con su salto: en 9 caben las tres de hoy, en 8 solo dos.
        assertEquals(listOf("h1", "h2", "h3"), FormatoDeRegistro.ultimasLineas(sequenceOf(hoy, ayer), 9))
        assertEquals(listOf("h2", "h3"), FormatoDeRegistro.ultimasLineas(sequenceOf(hoy, ayer), 8))
        assertEquals(emptyList<String>(), FormatoDeRegistro.ultimasLineas(emptySequence(), 100))
    }

    @Test fun `no lee mas archivos de los que caben`() {
        var leidos = 0
        val archivos = sequenceOf(listOf("x".repeat(10)), listOf("y"), listOf("z")).onEach { leidos++ }
        FormatoDeRegistro.ultimasLineas(archivos, 12)
        assertEquals(2, leidos)
    }

    @Test fun `texto para enviar sin logcat no lleva pie`() =
        assertEquals("CAB\nl1\nl2", FormatoDeRegistro.textoParaEnviar("CAB\n", sequenceOf(listOf("l1", "l2")), "  ", 60_000))

    @Test fun `texto para enviar tapa el logcat y solo lleva su final`() {
        val pat = "abcdefghijklmnopqrstuvwxyz234567abcdefghijklmnopqrst"
        val texto = FormatoDeRegistro.textoParaEnviar("C\n", emptySequence(), "x".repeat(20_000) + " $pat", 60_000)
        assertTrue(texto.endsWith(" ***"))
        assertTrue(!texto.contains(pat))
        val pie = texto.substringAfter("--- logcat de la app (últimas líneas) ---\n")
        assertEquals(12_000, pie.length)
    }

    @Test fun `el registro siempre tiene al menos cinco mil caracteres`() {
        val lineas = List(1000) { "linea %04d".format(it) } // 10 caracteres + salto = 11
        val texto = FormatoDeRegistro.textoParaEnviar("C\n", sequenceOf(lineas), "x".repeat(20_000), 100)
        val registro = texto.substringAfter("C\n").substringBefore("\n--- logcat")
        assertEquals(5_000 / 11, registro.split("\n").size)
        assertTrue(registro.endsWith("linea 0999"))
    }
}

class RegistroTest {
    @Test fun `donde fallo apunta a la app`() {
        val e = RuntimeException("x")
        assertTrue(Registro.dondeFallo(e)!!.contains("RegistroTest.kt"))
    }

    @Test fun `tapa los codigos de emparejamiento`() =
        org.junit.Assert.assertEquals("codigo ***", FormatoDeRegistro.ocultarSecretos("codigo LF1.eyJuIjoiUEMi-_x"))
}
