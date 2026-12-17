package io.github.el_ermitanho.lafuerza.app.almacen

import org.junit.Assert.assertEquals
import org.junit.Test

class ValidadorDeTokenTest {
    // Armados por partes: un literal con forma de token real dispara el Secret scanning de GitHub.
    private val finoGrano = "github_" + "pat_" + "11ABCDEFG0" + "a".repeat(12) + "_" + "b".repeat(59)
    private val clasico = "gh" + "p_" + "c".repeat(36)
    private fun fino(cuerpo: String) = "github_" + "pat_" + cuerpo

    private fun validar(t: String) = ValidadorDeToken.validar(t)

    @Test fun `acepta un token fine-grained`() = assertEquals(TokenEscrito.Valido(finoGrano), validar(finoGrano))

    @Test fun `rechaza un token clasico, que da acceso a todos los repos`() =
        assertEquals(TokenEscrito.Invalido(ProblemaDeToken.CLASICO), validar(clasico))

    @Test fun `recorta espacios de los bordes`() = assertEquals(TokenEscrito.Valido(finoGrano), validar("  $finoGrano\n"))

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
        assertEquals(TokenEscrito.Invalido(ProblemaDeToken.CARACTERES), validar(fino("c".repeat(18) + " " + "c".repeat(18))))

    @Test fun `caracteres raros se rechazan`() {
        assertEquals(TokenEscrito.Invalido(ProblemaDeToken.CARACTERES), validar(fino("c".repeat(35) + "-")))
        assertEquals(TokenEscrito.Invalido(ProblemaDeToken.CARACTERES), validar(fino("c".repeat(35) + "ñ")))
    }

    @Test fun `letras de la a a la z, mayusculas, cifras y guion bajo`() {
        val t = fino("abcdefghijklmnopqrstuvwxyz_ABCDEFGHIJKLMNOPQRSTUVWXYZ_0123456789")
        assertEquals(TokenEscrito.Valido(t), validar(t))
        assertEquals(TokenEscrito.Valido(fino("z".repeat(40))), validar(fino("z".repeat(40))))
        assertEquals(TokenEscrito.Valido(fino("Z".repeat(40))), validar(fino("Z".repeat(40))))
        assertEquals(TokenEscrito.Valido(fino("9".repeat(40))), validar(fino("9".repeat(40))))
    }

    @Test fun `demasiado corto se rechaza`() =
        assertEquals(TokenEscrito.Invalido(ProblemaDeToken.LARGO), validar(fino("c".repeat(28))))

    @Test fun `el largo minimo son 40`() {
        assertEquals(TokenEscrito.Valido(fino("c".repeat(29))), validar(fino("c".repeat(29))))
        assertEquals(TokenEscrito.Invalido(ProblemaDeToken.LARGO), validar(fino("c".repeat(28))))
    }

    @Test fun `el largo maximo son 255 y 256 no`() {
        val justo = fino("x".repeat(255 - 11))
        assertEquals(255, justo.length)
        assertEquals(TokenEscrito.Valido(justo), validar(justo))
        assertEquals(TokenEscrito.Invalido(ProblemaDeToken.LARGO), validar(justo + "x"))
    }
}
