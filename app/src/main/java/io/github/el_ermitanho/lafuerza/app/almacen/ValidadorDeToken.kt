package io.github.el_ermitanho.lafuerza.app.almacen

/** Qué tiene de malo el token escrito. Nunca lleva el token. */
enum class ProblemaDeToken { VACIO, CLASICO, PREFIJO, CARACTERES, LARGO }

sealed interface TokenEscrito {
    data class Valido(val token: String) : TokenEscrito {
        override fun toString() = "Valido(***)"
    }
    data class Invalido(val problema: ProblemaDeToken) : TokenEscrito
}

/**
 * Reglas de frontera para el token de GitHub del celular: solo fine-grained (`github_pat_…`), que se puede
 * limitar a un repositorio y a solo lectura. Un clásico (`ghp_…`) alcanza a todos los repos y se rechaza.
 * Nunca se registra ni se muestra.
 */
object ValidadorDeToken {
    /** Un fine-grained mide 93; menos de 40 no es un token. */
    const val LARGO_MINIMO = 40
    const val LARGO_MAXIMO = 255
    private const val PREFIJO = "github_pat_"
    private const val PREFIJO_CLASICO = "ghp_"

    fun validar(texto: String): TokenEscrito {
        val limpio = texto.trim()
        val problema = when {
            limpio.isEmpty() -> ProblemaDeToken.VACIO
            limpio.startsWith(PREFIJO_CLASICO) -> ProblemaDeToken.CLASICO
            !limpio.startsWith(PREFIJO) -> ProblemaDeToken.PREFIJO
            !limpio.all(::esPermitido) -> ProblemaDeToken.CARACTERES
            limpio.length !in LARGO_MINIMO..LARGO_MAXIMO -> ProblemaDeToken.LARGO
            else -> return TokenEscrito.Valido(limpio)
        }
        return TokenEscrito.Invalido(problema)
    }

    private fun esPermitido(c: Char) = c in 'a'..'z' || c in 'A'..'Z' || c in '0'..'9' || c == '_'
}
