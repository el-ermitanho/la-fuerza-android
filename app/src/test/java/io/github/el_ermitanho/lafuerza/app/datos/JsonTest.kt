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

    @Test fun laProfundidadMaximaSon32TambienEnObjetos() {
        assertNotNull(Json.parsear("[".repeat(33) + "]".repeat(33))) // 32 niveles por dentro de la raíz
        invalido("[".repeat(34) + "]".repeat(34))
        assertNotNull(Json.parsear("{\"a\":".repeat(32) + "1" + "}".repeat(32)))
        invalido("{\"a\":".repeat(33) + "1" + "}".repeat(33))
    }

    @Test fun elTopeDeCaracteresSonDosMillones() {
        val justo = "\"" + "a".repeat(2_000_000 - 2) + "\""
        assertEquals(2_000_000, justo.length)
        assertEquals(1_999_998, (Json.parsear(justo) as String).length)
        invalido(justo + " ")
    }

    @Test fun elRetornoDeCarroEsBlanco() =
        assertEquals(emptyMap<String, Any?>(), Json.parsear("{\r\n\t }\r\n"))

    @Test fun unicodeConLetrasHexadecimalesAltas() {
        assertEquals("\u00ff", Json.parsear("\"\\u00ff\""))
        assertEquals("\u00ff", Json.parsear("\"\\u00FF\""))
        assertEquals("\u0fef", Json.parsear("\"\\u0fef\""))
    }

    @Test fun rechazaDocumentoGigante() {
        invalido("\"" + "a".repeat(Json.MAX_CARACTERES) + "\"")
    }

    @Test fun cadaEscapeSimple() {
        assertEquals("\"", Json.parsear("\"\\\"\""))
        assertEquals("\\", Json.parsear("\"\\\\\""))
        assertEquals("/", Json.parsear("\"\\/\""))
        assertEquals("\b", Json.parsear("\"\\b\""))
        assertEquals("\u000C", Json.parsear("\"\\f\""))
        assertEquals("\n", Json.parsear("\"\\n\""))
        assertEquals("\r", Json.parsear("\"\\r\""))
        assertEquals("\t", Json.parsear("\"\\t\""))
    }

    @Test fun escapeUnicodeConMayusculasMinusculasYCeros() {
        assertEquals("\u00e9", Json.parsear("\"\\u00e9\""))
        assertEquals("\u00E9", Json.parsear("\"\\u00E9\""))
        assertEquals("\u0000", Json.parsear("\"\\u0000\""))
        assertEquals("\uFFFF", Json.parsear("\"\\uFFFF\""))
        assertEquals("aAb", Json.parsear("\"a\\u0041b\""))
    }

    @Test fun escapesInvalidos() {
        invalido("\"\\a\"")
        invalido("\"\\x\"")
        invalido("\"\\U0041\"")
        invalido("\"\\ \"")
        invalido("\"\\u12G4\"")
        invalido("\"\\uZZZZ\"")
        invalido("\"\\u+123\"")
        invalido("\"\\u-001\"")
        invalido("\"\\u12\"")
        invalido("\"\\u")
        invalido("\"\\")
    }

    @Test fun literalesValidos() {
        assertEquals(true, Json.parsear("true"))
        assertEquals(false, Json.parsear(" false "))
        assertNull(Json.parsear("null"))
    }

    @Test fun literalesRotos() {
        invalido("tru")
        invalido("trux")
        invalido("fals")
        invalido("nul")
        invalido("True")
        invalido("NULL")
        invalido("nan")
    }

    @Test fun numerosValidos() {
        assertEquals(0L, Json.parsear("0"))
        assertEquals(0L, Json.parsear("-0"))
        assertEquals(9223372036854775807L, Json.parsear("9223372036854775807"))
        assertEquals(9.223372036854775808E18, Json.parsear("9223372036854775808"))
        assertEquals(100.0, Json.parsear("1E2"))
        assertEquals(0.015, Json.parsear("1.5e-2"))
        assertEquals(10.0, Json.parsear("1e+1"))
        assertEquals(listOf(1L, 2L), Json.parsear("[1,2]"))
    }

    @Test fun numerosRotos() {
        invalido("-")
        invalido("+1")
        invalido(".5")
        invalido("1e")
        invalido("1e+")
        invalido("0x10")
        invalido("1.2.3")
        invalido("--1")
        invalido("NaN")
        invalido("Infinity")
        invalido("1-2")
    }

    @Test fun soloBlancosEsFinInesperado() {
        invalido("   ")
        invalido("[1,")
        invalido("{\"a\"")
    }
}
