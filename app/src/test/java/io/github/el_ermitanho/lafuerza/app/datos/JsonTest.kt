package io.github.el_ermitanho.lafuerza.app.datos

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class JsonTest {
    private fun invalido(texto: String) {
        try { Json.parsear(texto); fail("debía fallar: $texto") } catch (e: JsonInvalido) { }
    }

    @Test fun objetoConTodosLosTipos() {
        val v = Json.parsear(""" {"a": 1, "b": [true, false, null], "c": "x", "d": 1.5, "e": {} } """) as Map<*, *>
        assertEquals(1L, v["a"])
        assertEquals(listOf(true, false, null), v["b"])
        assertEquals("x", v["c"])
        assertEquals(1.5, v["d"])
        assertEquals(emptyMap<String, Any?>(), v["e"])
    }

    @Test fun escapesYUnicode() {
        assertEquals("a\"b\\c/\n\tA", Json.parsear("\"a\\\"b\\\\c\\/\\n\\t\\u0041\""))
    }

    @Test fun numerosNegativosYExponente() {
        assertEquals(-3L, Json.parsear("-3"))
        assertEquals(1000.0, Json.parsear("1e3"))
    }

    @Test fun enteroDemasiadoGrandeEsDouble() {
        assertTrue(Json.parsear("99999999999999999999") is Double)
    }

    @Test fun arreglosVaciosYBlancos() {
        assertEquals(emptyList<Any?>(), Json.parsear("  [ ]  "))
    }

    @Test fun rechazaJsonRoto() {
        invalido("")
        invalido("{")
        invalido("{\"a\":}")
        invalido("[1,]")
        invalido("{\"a\":1,}")
        invalido("[1 2]")
        invalido("\"sin cierre")
        invalido("tru")
        invalido("01")
        invalido("1.")
        invalido("{} basura")
        invalido("\"\\x\"")
        invalido("\"\\u12\"")
        invalido("\"a\nb\"")
        invalido("{a:1}")
    }

    @Test fun rechazaAnidamientoProfundo() {
        val n = Json.MAX_PROFUNDIDAD + 5
        invalido("[".repeat(n) + "]".repeat(n))
    }

    @Test fun aceptaAnidamientoEnElTope() {
        val n = Json.MAX_PROFUNDIDAD
        assertNotNull(Json.parsear("[".repeat(n) + "]".repeat(n)))
    }

    @Test fun rechazaDocumentoGigante() {
        invalido("\"" + "a".repeat(Json.MAX_CARACTERES) + "\"")
    }
}
