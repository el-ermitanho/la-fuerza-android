package io.github.el_ermitanho.lafuerza.monitor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MedidoresTest {
    @Test fun `cpu es la suma de frecuencias actuales sobre la suma de maximas`() =
        assertEquals(40, Medidores.cpu(listOf(Nucleo(1_000, 2_000), Nucleo(1_000, 3_000))))

    @Test fun `cpu ignora los nucleos que no se pueden leer`() =
        assertEquals(
            50,
            Medidores.cpu(listOf(Nucleo(1_000, 2_000), Nucleo(null, 3_000), Nucleo(900, null), Nucleo(900, 0), Nucleo(-1, 900))),
        )

    @Test fun `cpu sin nucleos legibles no se puede medir`() {
        assertNull(Medidores.cpu(emptyList()))
        assertNull(Medidores.cpu(listOf(Nucleo(null, null))))
    }

    @Test fun `cpu con todo en reposo es cero medido`() = assertEquals(0, Medidores.cpu(listOf(Nucleo(0, 2_000))))

    @Test fun `cpu no pasa de 100`() = assertEquals(100, Medidores.cpu(listOf(Nucleo(3_000, 2_000))))

    @Test fun `ram es lo no disponible sobre el total, redondeado`() {
        assertEquals(75, Medidores.ram(total = 8_000, disponible = 2_000))
        assertEquals(67, Medidores.ram(total = 3, disponible = 1))
        assertEquals(0, Medidores.ram(total = 8, disponible = 8))
        assertEquals(100, Medidores.ram(total = 8, disponible = 0))
    }

    @Test fun `ram con datos imposibles no se puede medir`() {
        assertNull(Medidores.ram(total = 0, disponible = 0))
        assertNull(Medidores.ram(total = 8, disponible = 9))
        assertNull(Medidores.ram(total = 8, disponible = -1))
    }

    @Test fun `bateria solo acepta de 0 a 100`() {
        assertEquals(0, Medidores.bateria(0))
        assertEquals(100, Medidores.bateria(100))
        assertNull(Medidores.bateria(101))
        assertNull(Medidores.bateria(-1))
        assertNull(Medidores.bateria(Int.MIN_VALUE)) // lo que devuelve Android si no lo sabe
    }
}
