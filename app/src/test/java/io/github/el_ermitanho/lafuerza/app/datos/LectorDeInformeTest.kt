package io.github.el_ermitanho.lafuerza.app.datos

import io.github.el_ermitanho.lafuerza.app.dominio.Tokens
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class LectorDeInformeTest {
    private fun invalido(cuerpo: String) {
        try { LectorDeInforme.leer(cuerpo); fail("debía fallar: $cuerpo") } catch (e: InformeInvalido) { }
    }

    private fun resultado(campos: String) =
        """{"data":[{"starting_at":"2026-12-01T00:00:00Z","ending_at":"2026-12-01T01:00:00Z","results":[{$campos}]}],"has_more":false,"next_page":null}"""

    @Test fun paginaCompletaSumaTodo() {
        val cuerpo = """{"data":[
          {"starting_at":"2026-12-01T00:00:00Z","ending_at":"2026-12-01T01:00:00Z","results":[
            {"uncached_input_tokens":100,"cache_creation":{"ephemeral_5m_input_tokens":10,"ephemeral_1h_input_tokens":5},
             "cache_read_input_tokens":40,"output_tokens":7,"server_tool_use":{"web_search_requests":0},"model":"m","api_key_id":null},
            {"uncached_input_tokens":1,"cache_creation":{"ephemeral_5m_input_tokens":1,"ephemeral_1h_input_tokens":1},
             "cache_read_input_tokens":1,"output_tokens":1}]},
          {"starting_at":"2026-12-01T01:00:00Z","ending_at":"2026-12-01T02:00:00Z","results":[{"output_tokens":3}]}],
          "has_more":false,"next_page":null}"""
        val p = LectorDeInforme.leer(cuerpo)
        assertEquals(Tokens(entradaSinCache = 101, escrituraCache = 17, lecturaCache = 41, salida = 11), p.tokens)
        assertNull(p.siguiente)
    }

    @Test fun camposAusentesValenCero() {
        assertEquals(Tokens(), LectorDeInforme.leer(resultado("")).tokens)
        assertEquals(Tokens(salida = 4), LectorDeInforme.leer(resultado(""""output_tokens":4,"cache_creation":null""")).tokens)
    }

    @Test fun sinCubetasEsCero() {
        assertEquals(Tokens(), LectorDeInforme.leer("""{"data":[],"has_more":false}""").tokens)
    }

    @Test fun conMasPaginasDevuelveLaSiguiente() {
        val p = LectorDeInforme.leer("""{"data":[],"has_more":true,"next_page":"pag_2/x"}""")
        assertEquals("pag_2/x", p.siguiente)
    }

    @Test fun hayMasSinSiguienteEsInvalido() {
        invalido("""{"data":[],"has_more":true,"next_page":null}""")
        invalido("""{"data":[],"has_more":true,"next_page":""}""")
        invalido("""{"data":[],"has_more":true,"next_page":5}""")
    }

    @Test fun hasMoreNoBooleanoEsInvalido() {
        invalido("""{"data":[],"has_more":"si"}""")
    }

    @Test fun negativosSonInvalidos() {
        invalido(resultado(""""output_tokens":-1"""))
        invalido(resultado(""""cache_creation":{"ephemeral_1h_input_tokens":-5}"""))
    }

    @Test fun noNumericosSonInvalidos() {
        invalido(resultado(""""output_tokens":"12""""))
        invalido(resultado(""""output_tokens":1.5"""))
        invalido(resultado(""""uncached_input_tokens":true"""))
        invalido(resultado(""""output_tokens":99999999999999999999"""))
    }

    @Test fun formaIncorrectaEsInvalida() {
        invalido("[]")
        invalido("""{"has_more":false}""")
        invalido("""{"data":{}}""")
        invalido("""{"data":[1]}""")
        invalido("""{"data":[{"results":{}}]}""")
        invalido("""{"data":[{"results":[3]}]}""")
        invalido(resultado(""""cache_creation":7"""))
    }

    @Test fun jsonRotoEsInvalido() {
        invalido("")
        invalido("""{"data":[""")
        invalido("<html>502</html>")
    }

    @Test fun anidamientoProfundoEsInvalido() {
        invalido("[".repeat(500) + "]".repeat(500))
    }

    @Test fun elMensajeNoFiltraElCuerpo() {
        try { LectorDeInforme.leer("secreto-visible"); fail("debía fallar") } catch (e: InformeInvalido) {
            assertFalse(e.message!!.contains("secreto-visible"))
        }
    }

    @Test fun elTopeExactoEsValidoYUnoMasNo() {
        assertEquals(Tokens(salida = 1_000_000_000_000_000L), LectorDeInforme.leer(resultado(""""output_tokens":1000000000000000""")).tokens)
        invalido(resultado(""""output_tokens":1000000000000001"""))
        invalido(resultado(""""uncached_input_tokens":1000000000000001"""))
    }

    @Test fun ceroExplicitoSeAcepta() {
        assertEquals(Tokens(), LectorDeInforme.leer(resultado(""""output_tokens":0,"uncached_input_tokens":0""")).tokens)
        assertEquals(Tokens(), LectorDeInforme.leer(resultado(""""cache_creation":{"ephemeral_5m_input_tokens":0}""")).tokens)
    }
}
