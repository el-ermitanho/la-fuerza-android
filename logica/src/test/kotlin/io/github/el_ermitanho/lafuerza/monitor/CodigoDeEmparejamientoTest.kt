package io.github.el_ermitanho.lafuerza.monitor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

import java.util.Base64

class CodigoDeEmparejamientoTest {
    private val huella = "ab".repeat(32)
    private val clave = "clave-de-prueba-0123456789"
    private val pc = Pc("PC de la sala", listOf("10.0.0.5", "192.168.1.20"), 61_208, huella, clave)

    private fun codigo(json: String) = "LF1." + Base64.getUrlEncoder().withoutPadding().encodeToString(json.toByteArray())
    private fun leer(
        n: String = "\"PC\"", d: String = "[\"10.0.0.5\"]", p: String = "61208", h: String = "\"$huella\"", c: String = "\"$clave\"",
    ) = CodigoDeEmparejamiento.leer(codigo("""{"n":$n,"d":$d,"p":$p,"h":$h,"c":$c}"""))

    @Test fun `ida y vuelta`() = assertEquals(pc, CodigoDeEmparejamiento.leer(CodigoDeEmparejamiento.escribir(pc)))

    @Test fun `el nombre puede llevar comillas, barras y tildes`() {
        val raro = pc.copy(nombre = "Pc \"de\" José \\ ñ")
        assertEquals(raro, CodigoDeEmparejamiento.leer(CodigoDeEmparejamiento.escribir(raro)))
    }

    @Test fun `lee el codigo que genera el PC, con espacios alrededor`() {
        val texto = codigo("""{"n": "PC", "d": ["10.0.0.5"], "p": 61208, "h": "$huella", "c": "$clave"}""")
        assertEquals(Pc("PC", listOf("10.0.0.5"), 61_208, huella, clave), CodigoDeEmparejamiento.leer("  $texto\n"))
    }

    @Test fun `un texto cualquiera no es un codigo`() {
        listOf("", "hola", "LF1.", "LF1.%%%", "LF2." + CodigoDeEmparejamiento.escribir(pc).drop(4), codigo("[]"), codigo("{}"), codigo("{"))
            .forEach { assertNull(it, CodigoDeEmparejamiento.leer(it)) }
        assertNull(CodigoDeEmparejamiento.leer("LF1." + "A".repeat(3_000)))
    }

    @Test fun `solo acepta direcciones de red privada, nunca nombres ni internet`() {
        listOf("10.0.0.1", "172.16.0.1", "172.31.255.1", "192.168.1.1").forEach { assertEquals(it, listOf(it), leer(d = "[\"$it\"]")?.direcciones) }
        listOf("8.8.8.8", "172.15.0.1", "172.32.0.1", "192.169.1.1", "11.0.0.1", "127.0.0.1", "ejemplo.com", "10.0.0", "10.0.0.256", "10.0.0.1.1", "10.0.0.01", "10.0.0.+1", "")
            .forEach { assertNull(it, leer(d = "[\"$it\"]")) }
        assertNull(leer(d = "[]"))
        assertNull(leer(d = "[5]"))
        assertNull(leer(d = "\"10.0.0.5\""))
        assertEquals(8, leer(d = List(8) { "\"10.0.0.$it\"" }.toString())?.direcciones?.size)
        assertNull(leer(d = List(9) { "\"10.0.0.$it\"" }.toString()))
    }

    @Test fun `puerto, huella, clave y nombre tienen que ser validos`() {
        listOf("1023", "65536", "\"61208\"", "61208.5").forEach { assertNull(it, leer(p = it)) }
        listOf("1024", "65535").forEach { assertEquals(it.toInt(), leer(p = it)?.puerto) }
        listOf("\"abc\"", "\"${"AB".repeat(32)}\"", "\"${"zz".repeat(32)}\"", "5").forEach { assertNull(it, leer(h = it)) }
        listOf("\"corta\"", "\"${"a".repeat(19)}\"", "\"${"a".repeat(129)}\"", "\"con espacio en el medio!!\"", "\"dos:puntos-0123456789012\\n\"").forEach { assertNull(it, leer(c = it)) }
        listOf(20, 128).forEach { assertEquals(it, leer(c = "\"${"a".repeat(it)}\"")?.clave?.length) }
        listOf("\"\"", "\"  \"", "\"a\\nb\"", "\"${"a".repeat(41)}\"", "5").forEach { assertNull(it, leer(n = it)) }
        assertEquals(40, leer(n = "\"${"a".repeat(40)}\"")?.nombre?.length)
    }

    @Test fun `la clave no sale al escribir el PC en un registro`() {
        assertFalse(pc.toString().contains(clave))
        assertTrue(pc.toString().contains("PC de la sala"))
    }

    @Test fun `el id sale de la huella`() = assertEquals("abababababababab", pc.id)
}
