package io.github.el_ermitanho.lafuerza.app.datos

import io.github.el_ermitanho.lafuerza.app.dominio.Porcentaje
import io.github.el_ermitanho.lafuerza.app.dominio.VentanaDeUso
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test
import java.time.Instant

class LectorDeUsoTest {
    private val ejemplo = """
        {
          "version": 1,
          "semana": { "porcentaje": 41.2, "reinicia": 1738857600 },
          "sesion": { "porcentaje": 23.5, "reinicia": 1738425600 },
          "actualizado": 1738420000
        }
    """.trimIndent()

    private fun invalido(texto: String) {
        assertThrows(UsoInvalido::class.java) { LectorDeUso.leer(texto) }
    }

    private fun noSoportado(texto: String) {
        assertThrows(FormatoNoSoportado::class.java) { LectorDeUso.leer(texto) }
    }

    private fun conSemana(semana: String) = """{"version":1,"semana":$semana,"sesion":null,"actualizado":1}"""

    @Test fun `lee el ejemplo del contrato`() {
        val d = LectorDeUso.leer(ejemplo)
        assertEquals(VentanaDeUso(Porcentaje.acotado(41.2), Instant.ofEpochSecond(1738857600)), d.semana)
        assertEquals(VentanaDeUso(Porcentaje.acotado(23.5), Instant.ofEpochSecond(1738425600)), d.sesion)
        assertEquals(Instant.ofEpochSecond(1738420000), d.actualizado)
    }

    @Test fun `semana y sesion pueden ser null`() {
        val d = LectorDeUso.leer("""{"version":1,"semana":null,"sesion":null,"actualizado":5}""")
        assertNull(d.semana)
        assertNull(d.sesion)
    }

    @Test fun `semana y sesion pueden faltar`() {
        val d = LectorDeUso.leer("""{"version":1,"actualizado":5}""")
        assertNull(d.semana)
        assertNull(d.sesion)
    }

    @Test fun `el porcentaje entero tambien vale`() =
        assertEquals(41.0, LectorDeUso.leer(conSemana("""{"porcentaje":41,"reinicia":10}""")).semana!!.usado.valor, 0.0)

    @Test fun `el porcentaje se acota a cero y cien`() {
        assertEquals(100.0, LectorDeUso.leer(conSemana("""{"porcentaje":180.5,"reinicia":10}""")).semana!!.usado.valor, 0.0)
        assertEquals(0.0, LectorDeUso.leer(conSemana("""{"porcentaje":-3,"reinicia":10}""")).semana!!.usado.valor, 0.0)
    }

    @Test fun `los campos desconocidos se ignoran`() {
        val d = LectorDeUso.leer(
            """{"version":1,"otro":[1,2],"semana":{"porcentaje":1,"reinicia":2,"extra":"x"},"actualizado":3,"maquina":"pc"}""",
        )
        assertEquals(Instant.ofEpochSecond(2), d.semana!!.reinicia)
    }

    @Test fun `otra version es formato no soportado`() {
        noSoportado("""{"version":2,"actualizado":1}""")
        noSoportado("""{"version":0,"actualizado":1}""")
        noSoportado("""{"version":"1","actualizado":1}""")
        noSoportado("""{"version":1.5,"actualizado":1}""")
        noSoportado("""{"actualizado":1}""")
    }

    @Test fun `json roto o que no es objeto es invalido`() {
        invalido("")
        invalido("{")
        invalido("[]")
        invalido("\"hola\"")
        invalido("null")
    }

    @Test fun `actualizado es obligatorio y entero`() {
        invalido("""{"version":1}""")
        invalido("""{"version":1,"actualizado":null}""")
        invalido("""{"version":1,"actualizado":1.5}""")
        invalido("""{"version":1,"actualizado":"1"}""")
        invalido("""{"version":1,"actualizado":-1}""")
    }

    @Test fun `reinicia es obligatorio, entero y en rango`() {
        invalido(conSemana("""{"porcentaje":1}"""))
        invalido(conSemana("""{"porcentaje":1,"reinicia":1.5}"""))
        invalido(conSemana("""{"porcentaje":1,"reinicia":-5}"""))
        invalido(conSemana("""{"porcentaje":1,"reinicia":99999999999999}"""))
    }

    @Test fun `el tope de fechas es el fin del anio 9999`() =
        assertEquals(
            Instant.ofEpochSecond(LectorDeUso.MAX_SEGUNDOS),
            LectorDeUso.leer(conSemana("""{"porcentaje":1,"reinicia":${LectorDeUso.MAX_SEGUNDOS}}""")).semana!!.reinicia,
        )

    @Test fun `porcentaje obligatorio y numerico`() {
        invalido(conSemana("""{"reinicia":1}"""))
        invalido(conSemana("""{"porcentaje":"41","reinicia":1}"""))
        invalido(conSemana("""{"porcentaje":null,"reinicia":1}"""))
        invalido(conSemana("""{"porcentaje":1e999,"reinicia":1}"""))
    }

    @Test fun `semana que no es objeto es invalida`() {
        invalido(conSemana("41"))
        invalido(conSemana("[]"))
        invalido("""{"version":1,"sesion":"x","actualizado":1}""")
    }

    @Test fun `mas de 4 KiB es invalido aunque el json este bien`() {
        val relleno = " ".repeat(LectorDeUso.MAX_BYTES)
        invalido("""{"version":1,"actualizado":1}$relleno""")
    }

    @Test fun `justo en 4 KiB se acepta`() {
        val base = """{"version":1,"actualizado":1}"""
        val texto = base + " ".repeat(LectorDeUso.MAX_BYTES - base.length)
        assertEquals(Instant.ofEpochSecond(1), LectorDeUso.leer(texto).actualizado)
    }

    @Test fun `el tope son 4096 bytes y 4097 no`() {
        val base = """{"version":1,"actualizado":1}"""
        val justo = base + " ".repeat(4096 - base.length)
        assertEquals(Instant.ofEpochSecond(1), LectorDeUso.leer(justo).actualizado)
        invalido("$justo ")
    }

    @Test fun `la fecha maxima es 253402300799 y un segundo mas no`() {
        assertEquals(Instant.parse("9999-12-31T23:59:59Z"), LectorDeUso.leer("""{"version":1,"actualizado":253402300799}""").actualizado)
        invalido("""{"version":1,"actualizado":253402300800}""")
    }

    @Test fun `el cero de unix es una fecha valida`() =
        assertEquals(Instant.EPOCH, LectorDeUso.leer("""{"version":1,"actualizado":0}""").actualizado)

    @Test fun `el tope cuenta bytes utf8 y no caracteres`() {
        val base = """{"version":1,"actualizado":1,"nota":""}"""
        val texto = base.replace("\"\"", "\"" + "ñ".repeat(LectorDeUso.MAX_BYTES / 2) + "\"")
        invalido(texto)
    }

    @Test fun `el mensaje del error nunca trae el contenido`() {
        val e = assertThrows(UsoInvalido::class.java) { LectorDeUso.leer("""{"version":1,"actualizado":"secreto"}""") }
        assertEquals(false, e.message.orEmpty().contains("secreto"))
    }
}
