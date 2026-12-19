package io.github.el_ermitanho.lafuerza.monitor

import io.github.el_ermitanho.lafuerza.monitor.Disposicion.COLUMNAS
import io.github.el_ermitanho.lafuerza.monitor.Disposicion.FILAS
import io.github.el_ermitanho.lafuerza.monitor.Disposicion.UN_DATO
import io.github.el_ermitanho.lafuerza.monitor.Distribucion.AUTOMATICA
import io.github.el_ermitanho.lafuerza.monitor.Distribucion.HORIZONTAL
import io.github.el_ermitanho.lafuerza.monitor.Distribucion.VERTICAL
import org.junit.Assert.assertEquals
import org.junit.Test

class DisposicionTest {
    @Test fun `si es pequeno muestra un solo dato`() {
        assertEquals(UN_DATO, Disposicion.de(70f, 70f, AUTOMATICA))
        assertEquals(UN_DATO, Disposicion.de(219f, 109f, HORIZONTAL))
        assertEquals(UN_DATO, Disposicion.de(109f, 300f, VERTICAL))
    }

    @Test fun `en una tira ancha caben los tres, uno al lado del otro`() {
        assertEquals(COLUMNAS, Disposicion.de(220f, 70f, AUTOMATICA))
        assertEquals(COLUMNAS, Disposicion.de(220f, 70f, HORIZONTAL))
        assertEquals(UN_DATO, Disposicion.de(220f, 70f, VERTICAL))
    }

    @Test fun `la automatica sigue la forma`() {
        assertEquals(COLUMNAS, Disposicion.de(330f, 180f, AUTOMATICA))
        assertEquals(FILAS, Disposicion.de(160f, 180f, AUTOMATICA))
        assertEquals(FILAS, Disposicion.de(110f, 110f, AUTOMATICA))
    }

    @Test fun `la elegida manda sobre la forma`() {
        assertEquals(COLUMNAS, Disposicion.de(110f, 300f, HORIZONTAL))
        assertEquals(FILAS, Disposicion.de(330f, 110f, VERTICAL))
    }
}
