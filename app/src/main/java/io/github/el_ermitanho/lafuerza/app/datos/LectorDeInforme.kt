package io.github.el_ermitanho.lafuerza.app.datos

import io.github.el_ermitanho.lafuerza.app.dominio.Tokens

/** Una página del informe: sus tokens y, si hay más, la clave de la siguiente. */
data class Pagina(val tokens: Tokens, val siguiente: String?)

/** El informe no tiene la forma esperada. El mensaje nunca incluye el cuerpo recibido. */
class InformeInvalido(motivo: String) : Exception(motivo)

/** Lee UNA página de /v1/organizations/usage_report/messages. Puro, sin red ni Android. */
object LectorDeInforme {
    private const val TOPE_POR_CAMPO = 1_000_000_000_000_000L

    fun leer(cuerpo: String): Pagina {
        val raiz = try {
            Json.parsear(cuerpo)
        } catch (e: JsonInvalido) {
            throw InformeInvalido("JSON roto")
        }
        val mapa = comoMapa(raiz, "raíz")
        val tokens = comoLista(mapa["data"], "data").fold(Tokens.NINGUNO) { suma, cubeta -> suma + deCubeta(cubeta) }
        return Pagina(tokens, siguiente(mapa))
    }

    private fun deCubeta(cubeta: Any?): Tokens {
        val resultados = comoLista(comoMapa(cubeta, "cubeta")["results"], "results")
        return resultados.fold(Tokens.NINGUNO) { suma, r -> suma + deResultado(comoMapa(r, "resultado")) }
    }

    private fun deResultado(r: Map<String, Any?>): Tokens {
        val cache = r["cache_creation"]?.let { comoMapa(it, "cache_creation") } ?: emptyMap()
        return Tokens(
            entradaSinCache = contar(r, "uncached_input_tokens"),
            escrituraCache = contar(cache, "ephemeral_5m_input_tokens") + contar(cache, "ephemeral_1h_input_tokens"),
            lecturaCache = contar(r, "cache_read_input_tokens"),
            salida = contar(r, "output_tokens"),
        )
    }

    private fun siguiente(raiz: Map<String, Any?>): String? {
        val hayMas = when (val v = raiz["has_more"]) {
            null -> false
            is Boolean -> v
            else -> throw InformeInvalido("has_more no es booleano")
        }
        if (!hayMas) return null
        val pagina = raiz["next_page"] as? String
        if (pagina.isNullOrEmpty()) throw InformeInvalido("falta next_page")
        return pagina
    }

    /** Ausente o null = 0. Solo enteros entre 0 y el tope. */
    private fun contar(mapa: Map<String, Any?>, campo: String): Long {
        val v = mapa[campo] ?: return 0
        if (v !is Long || v < 0 || v > TOPE_POR_CAMPO) throw InformeInvalido("$campo inválido")
        return v
    }

    private fun comoMapa(v: Any?, donde: String): Map<String, Any?> {
        @Suppress("UNCHECKED_CAST")
        return (v as? Map<String, Any?>) ?: throw InformeInvalido("$donde no es objeto")
    }

    private fun comoLista(v: Any?, donde: String): List<Any?> =
        (v as? List<Any?>) ?: throw InformeInvalido("$donde no es arreglo")
}
