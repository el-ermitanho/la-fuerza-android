package io.github.el_ermitanho.lafuerza.monitor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SubredTest {
    @Test fun `los vecinos de una red de casa sin el propio celular`() {
        val vecinos = Subred.vecinos("192.168.1.50", 24)
        assertEquals(253, vecinos.size)
        assertEquals("192.168.1.1", vecinos.first())
        assertEquals("192.168.1.254", vecinos.last())
        assertFalse("192.168.1.50" in vecinos)
    }

    @Test fun `una red mas grande se limita a los 254 cercanos`() =
        assertEquals(Subred.vecinos("10.1.2.3", 24), Subred.vecinos("10.1.2.3", 16))

    @Test fun `una red mas pequena solo tiene los suyos`() {
        assertEquals(listOf("10.0.0.5"), Subred.vecinos("10.0.0.6", 30))
        assertEquals(listOf("10.0.0.9", "10.0.0.11", "10.0.0.12", "10.0.0.13", "10.0.0.14"), Subred.vecinos("10.0.0.10", 29))
    }

    @Test fun `fuera de redes privadas o sin vecinos no se busca nada`() {
        assertTrue(Subred.vecinos("8.8.8.8", 24).isEmpty())
        assertTrue(Subred.vecinos("10.0.0.1", 32).isEmpty())
        assertTrue(Subred.vecinos("10.0.0.1", 31).isEmpty())
        assertTrue(Subred.vecinos("hola", 24).isEmpty())
    }
}
