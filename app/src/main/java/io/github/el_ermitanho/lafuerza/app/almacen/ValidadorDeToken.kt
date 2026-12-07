package io.github.el_ermitanho.lafuerza.app.almacen

/** Qué tiene de malo el token escrito. Nunca lleva el token. */
enum class ProblemaDeToken { VACIO, PREFIJO, CARACTERES, LARGO }

sealed interface TokenEscrito {
    data class Valido(val token: String) : TokenEscrito {
        override fun toString() = "Valido(***)"
    }
    data class Invalido(val problema: ProblemaDeToken) : TokenEscrito
}

/**
 * Reglas de frontera para el token de GitHub del celular (fine-grained, solo lectura).
 * Se aceptan `github_pat_…` (fine-grained) y `ghp_…` (clásico); nunca se registra ni se muestra.
 */
object ValidadorDeToken {
    /** `ghp_` + 36. Un fine-grained mide 93. */
    const val LARGO_MINIMO = 40
    const val LARGO_MAXIMO = 255
    private val PREFIJOS = listOf("github_pat_", "ghp_")

    fun validar(texto: String): TokenEscrito {
        val limpio = texto.trim()
        val problema = when {
            limpio.isEmpty() -> ProblemaDeToken.VACIO
            PREFIJOS.none { limpio.startsWith(it) } -> ProblemaDeToken.PREFIJO
            !limpio.all(::esPermitido) -> ProblemaDeToken.CARACTERES
            limpio.length !in LARGO_MINIMO..LARGO_MAXIMO -> ProblemaDeToken.LARGO
            else -> return TokenEscrito.Valido(limpio)
        }
        return TokenEscrito.Invalido(problema)
    }

    private fun esPermitido(c: Char) = c in 'a'..'z' || c in 'A'..'Z' || c in '0'..'9' || c == '_'
}
