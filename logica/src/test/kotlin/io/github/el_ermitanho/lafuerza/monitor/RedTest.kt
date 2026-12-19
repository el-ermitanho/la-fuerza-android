package io.github.el_ermitanho.lafuerza.monitor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RedTest {
    @Test fun `el contador suma bajada y subida`() = assertEquals(30L, Red.contador(bajada = 10, subida = 20))

    @Test fun `el contador en cero es valido`() = assertEquals(0L, Red.contador(bajada = 0, subida = 0))

    @Test fun `sin soporte no hay contador`() {
        assertNull(Red.contador(bajada = -1, subida = 20))
        assertNull(Red.contador(bajada = 10, subida = -1))
    }

    @Test fun `la velocidad son bytes por segundo`() =
        assertEquals(200f, Red.velocidad(ReferenciaDeRed(1_000, 5_000), ReferenciaDeRed(2_000, 10_000)))

    @Test fun `sin trafico la velocidad es cero medido`() =
        assertEquals(0f, Red.velocidad(ReferenciaDeRed(1_000, 5_000), ReferenciaDeRed(1_000, 10_000)))

    @Test fun `sin referencia no hay velocidad`() = assertNull(Red.velocidad(null, ReferenciaDeRed(2_000, 10_000)))

    @Test fun `una referencia de 15 s vale y una mas vieja no`() {
        assertEquals(100f, Red.velocidad(ReferenciaDeRed(0, 1_000), ReferenciaDeRed(1_500, 16_000)))
        assertNull(Red.velocidad(ReferenciaDeRed(0, 1_000), ReferenciaDeRed(1_500, 16_001)))
    }

    @Test fun `un milisegundo ya es tiempo transcurrido`() =
        assertEquals(5_000f, Red.velocidad(ReferenciaDeRed(5, 5_999), ReferenciaDeRed(10, 6_000)))

    @Test fun `un reinicio descarta la muestra`() {
        assertNull(Red.velocidad(ReferenciaDeRed(5_000, 1_000), ReferenciaDeRed(10, 6_000))) // contador hacia atrás
        assertNull(Red.velocidad(ReferenciaDeRed(5, 9_000), ReferenciaDeRed(10, 6_000))) // reloj hacia atrás
        assertNull(Red.velocidad(ReferenciaDeRed(5, 6_000), ReferenciaDeRed(10, 6_000))) // sin tiempo transcurrido
    }

    @Test fun `la escala es el maximo visible con piso de 64 KB por segundo`() {
        assertEquals(65_536f, Red.escala(emptyList()))
        assertEquals(65_536f, Red.escala(listOf(null, 10f)))
        assertEquals(90_000f, Red.escala(listOf(70_000f, null, 90_000f, 5f)))
    }
}
