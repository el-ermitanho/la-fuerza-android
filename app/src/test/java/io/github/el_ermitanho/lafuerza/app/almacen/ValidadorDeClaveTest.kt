package io.github.el_ermitanho.lafuerza.app.almacen

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ValidadorDeClaveTest {
    private val maximo = ValidadorDeClave.LARGO_MAXIMO

    @Test fun recortaEspaciosDeLosBordes() = assertEquals("abc def", ValidadorDeClave.limpiar("  abc def \n"))
    @Test fun rechazaVacio() = assertNull(ValidadorDeClave.limpiar(""))
    @Test fun rechazaSoloEspacios() = assertNull(ValidadorDeClave.limpiar("   \t "))
    @Test fun aceptaElLargoMaximo() = assertEquals(maximo, ValidadorDeClave.limpiar("x".repeat(maximo))?.length)
    @Test fun rechazaMasDelLargoMaximo() = assertNull(ValidadorDeClave.limpiar("x".repeat(maximo + 1)))
    @Test fun losEspaciosNoCuentanParaElLargo() =
        assertEquals(maximo, ValidadorDeClave.limpiar(" " + "x".repeat(maximo) + " ")?.length)
}
