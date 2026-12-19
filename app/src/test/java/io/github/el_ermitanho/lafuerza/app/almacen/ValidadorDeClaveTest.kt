package io.github.el_ermitanho.lafuerza.app.almacen

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ValidadorDeClaveTest {
    private val maximo = ValidadorDeClave.LARGO_MAXIMO

    @Test fun recortaEspaciosDeLosBordes() = assertEquals("abc-def", ValidadorDeClave.limpiar("  abc-def \n"))
    // Una cabecera HTTP no admite estos caracteres: la pila de red lanzaría y el widget quedaría congelado.
    @Test fun rechazaEspaciosInternos() = assertNull(ValidadorDeClave.limpiar("abc def"))
    @Test fun rechazaSaltosDeLineaInternos() = assertNull(ValidadorDeClave.limpiar("abc\ndef"))
    @Test fun rechazaLetrasNoAscii() = assertNull(ValidadorDeClave.limpiar("clavé"))
    @Test fun rechazaVacio() = assertNull(ValidadorDeClave.limpiar(""))
    @Test fun rechazaSoloEspacios() = assertNull(ValidadorDeClave.limpiar("   \t "))
    @Test fun aceptaElLargoMaximo() = assertEquals(maximo, ValidadorDeClave.limpiar("x".repeat(maximo))?.length)
    @Test fun rechazaMasDelLargoMaximo() = assertNull(ValidadorDeClave.limpiar("x".repeat(maximo + 1)))
    @Test fun losEspaciosNoCuentanParaElLargo() =
        assertEquals(maximo, ValidadorDeClave.limpiar(" " + "x".repeat(maximo) + " ")?.length)

    @Test fun losBordesDelAsciiVisibleSonValidos() {
        assertEquals("!clave~", ValidadorDeClave.limpiar("!clave~"))
        assertNull(ValidadorDeClave.limpiar("clave\u007F"))
    }

    @Test fun elLargoMaximoSon8192() {
        assertEquals(8192, ValidadorDeClave.limpiar("a".repeat(8192))?.length)
        assertNull(ValidadorDeClave.limpiar("a".repeat(8193)))
    }
}
