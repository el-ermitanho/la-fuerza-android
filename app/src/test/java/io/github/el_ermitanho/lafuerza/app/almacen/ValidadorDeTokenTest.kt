package io.github.el_ermitanho.lafuerza.app.almacen

import org.junit.Assert.assertEquals
import org.junit.Test

class ValidadorDeTokenTest {
    // Armados por partes: un literal con forma de token real dispara el Secret scanning de GitHub.
    private val finoGrano = "github_" + "pat_" + "11ABCDEFG0" + "a".repeat(12) + "_" + "b".repeat(59)
    private val clasico = "gh" + "p_" + "c".repeat(36)

    private fun validar(t: String) = ValidadorDeToken.validar(t)

    @Test fun `acepta un token fine-grained`() = assertEquals(TokenEscrito.Valido(finoGrano), validar(finoGrano))

    @Test fun `acepta un token clasico`() = assertEquals(TokenEscrito.Valido(clasico), validar(clasico))

    @Test fun `recorta espacios de los bordes`() = assertEquals(TokenEscrito.Valido(clasico), validar("  $clasico\n"))

    @Test fun `vacio es vacio`() {
        assertEquals(TokenEscrito.Invalido(ProblemaDeToken.VACIO), validar(""))
        assertEquals(TokenEscrito.Invalido(ProblemaDeToken.VACIO), validar("   "))
    }

    @Test fun `otro prefijo se rechaza`() {
        assertEquals(TokenEscrito.Invalido(ProblemaDeToken.PREFIJO), validar("sk-" + "ant-" + "x".repeat(40)))
        assertEquals(TokenEscrito.Invalido(ProblemaDeToken.PREFIJO), validar("gh" + "o_" + "x".repeat(36)))
        assertEquals(TokenEscrito.Invalido(ProblemaDeToken.PREFIJO), validar("GITHUB_" + "PAT_" + "x".repeat(40)))
    }

    @Test fun `espacios internos se rechazan`() =
        assertEquals(TokenEscrito.Invalido(ProblemaDeToken.CARACTERES), validar("gh" + "p_" + "c".repeat(18) + " " + "c".repeat(18)))

    @Test fun `caracteres raros se rechazan`() {
        assertEquals(TokenEscrito.Invalido(ProblemaDeToken.CARACTERES), validar("gh" + "p_" + "c".repeat(35) + "-"))
        assertEquals(TokenEscrito.Invalido(ProblemaDeToken.CARACTERES), validar("gh" + "p_" + "c".repeat(35) + "ñ"))
    }

    @Test fun `demasiado corto se rechaza`() =
        assertEquals(TokenEscrito.Invalido(ProblemaDeToken.LARGO), validar("gh" + "p_" + "c".repeat(ValidadorDeToken.LARGO_MINIMO - 5)))

    @Test fun `en el largo minimo pasa`() {
        val t = "gh" + "p_" + "c".repeat(ValidadorDeToken.LARGO_MINIMO - 4)
        assertEquals(TokenEscrito.Valido(t), validar(t))
    }

    @Test fun `en el largo maximo pasa y uno mas no`() {
        val justo = "github_" + "pat_" + "x".repeat(ValidadorDeToken.LARGO_MAXIMO - 11)
        assertEquals(TokenEscrito.Valido(justo), validar(justo))
        assertEquals(TokenEscrito.Invalido(ProblemaDeToken.LARGO), validar(justo + "x"))
    }
}
