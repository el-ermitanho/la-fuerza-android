package io.github.el_ermitanho.lafuerza.monitor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CadenciaTest {
    @Test fun `sin widgets se detiene aunque la pantalla este encendida`() {
        assertEquals(Paso.DETENER, Cadencia.decidir(hayWidgets = false, pantallaEncendida = true))
        assertEquals(Paso.DETENER, Cadencia.decidir(hayWidgets = false, pantallaEncendida = false))
    }

    @Test fun `con la pantalla encendida mide y sigue`() =
        assertEquals(Paso.MEDIR_Y_SEGUIR, Cadencia.decidir(hayWidgets = true, pantallaEncendida = true))

    @Test fun `con la pantalla apagada no mide pero no rompe la cadena`() =
        assertEquals(Paso.SOLO_SEGUIR, Cadencia.decidir(hayWidgets = true, pantallaEncendida = false))

    @Test fun `el siguiente paso es 5 s despues`() = assertEquals(12_000L, Cadencia.siguiente(7_000, fallosSeguidos = 0))

    @Test fun `si el PC no responde varias veces se insiste menos`() {
        assertEquals(5_000L, Cadencia.siguiente(0, fallosSeguidos = 2))
        assertEquals(30_000L, Cadencia.siguiente(0, fallosSeguidos = 3))
    }
}
