package io.github.el_ermitanho.lafuerza.monitor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RedTest {
    @Test fun `la escala es el maximo visible con piso de 64 KB por segundo`() {
        assertEquals(65_536f, Red.escala(emptyList()))
        assertEquals(65_536f, Red.escala(listOf(null, 10f)))
        assertEquals(90_000f, Red.escala(listOf(70_000f, null, 90_000f, 5f)))
    }
}
