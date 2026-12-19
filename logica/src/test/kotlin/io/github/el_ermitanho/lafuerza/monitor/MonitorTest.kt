package io.github.el_ermitanho.lafuerza.monitor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MonitorTest {
    private fun crudas(bytes: Long? = 0) = Crudas(cpu = 10, ram = 20, bateria = 30, bytesDeRed = bytes)

    @Test fun `la primera muestra no tiene velocidad pero deja la referencia`() {
        val estado = Monitor.tomar(EstadoDelMonitor.VACIO, crudas(500), ahoraMs = 5_000)
        assertEquals(listOf(Lectura(5_000, 10, 20, 30, null)), estado.lecturas)
        assertEquals(ReferenciaDeRed(500, 5_000), estado.referencia)
    }

    @Test fun `la segunda muestra mide la red contra la primera`() {
        val uno = Monitor.tomar(EstadoDelMonitor.VACIO, crudas(500), 5_000)
        val dos = Monitor.tomar(uno, crudas(1_500), 10_000)
        assertEquals(200f, dos.ultima?.red)
        assertEquals(2, dos.lecturas.size)
        assertEquals(ReferenciaDeRed(1_500, 10_000), dos.referencia)
    }

    @Test fun `sin contador de red se olvida la referencia`() {
        val uno = Monitor.tomar(EstadoDelMonitor.VACIO, crudas(500), 5_000)
        val dos = Monitor.tomar(uno, crudas(null), 10_000)
        assertNull(dos.referencia)
        assertNull(dos.ultima?.red)
    }

    @Test fun `dos avisos casi juntos no duplican la muestra`() {
        val uno = Monitor.tomar(EstadoDelMonitor.VACIO, crudas(500), 5_000)
        assertEquals(uno, Monitor.tomar(uno, crudas(900), 5_000))
        assertEquals(uno, Monitor.tomar(uno, crudas(900), 5_999))
        assertEquals(2, Monitor.tomar(uno, crudas(900), 6_000).lecturas.size)
    }

    @Test fun `la historia guarda solo el ultimo minuto`() {
        val viejas = EstadoDelMonitor(null, listOf(Lectura(1_000, 1, 1, 1, null), Lectura(2_000, 2, 2, 2, null)))
        assertEquals(listOf(2_000L, 62_000L), Monitor.tomar(viejas, crudas(), 62_000).lecturas.map { it.enMs })
    }

    @Test fun `tras un reinicio se borra la historia de antes`() {
        val antes = EstadoDelMonitor(ReferenciaDeRed(9, 90_000), listOf(Lectura(90_000, 1, 1, 1, null)))
        val despues = Monitor.tomar(antes, crudas(100), 3_000)
        assertEquals(listOf(Lectura(3_000, 10, 20, 30, null)), despues.lecturas)
    }

    @Test fun `la ultima lectura del estado vacio no existe`() = assertNull(EstadoDelMonitor.VACIO.ultima)
}
