package io.github.el_ermitanho.lafuerza.monitor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

import org.junit.Assert.assertArrayEquals

class CodificadorDelEstadoTest {
    private val estado = EstadoDelMonitor(
        ReferenciaDeRed(123_456_789_012, 10_000),
        listOf(Lectura(5_000, 0, 50, 100, null), Lectura(10_000, null, null, null, 1.5f)),
    )

    private fun leer(bytes: ByteArray?) = CodificadorDelEstado.decodificar(bytes)

    @Test fun `ida y vuelta conserva todo, tambien lo no medido`() {
        assertEquals(estado, leer(CodificadorDelEstado.codificar(estado)))
        assertEquals(EstadoDelMonitor.VACIO, leer(CodificadorDelEstado.codificar(EstadoDelMonitor.VACIO)))
    }

    @Test fun `el primer byte es la version`() = assertEquals(1, CodificadorDelEstado.codificar(estado)[0].toInt())

    @Test fun `la version 1 no cambia de forma`() = assertArrayEquals(
        byteArrayOf(1, 1, 0, 0, 0, 0, 0, 0, 0, 7, 0, 0, 0, 0, 0, 0, 0, 9, 1, 0, 0, 0, 0, 0, 0, 0, 9, 10, 20, -1, -65, -128, 0, 0),
        CodificadorDelEstado.codificar(EstadoDelMonitor(ReferenciaDeRed(7, 9), listOf(Lectura(9, 10, 20, null, null)))),
    )

    @Test fun `nada guardado, otra version o datos cortados dan el estado vacio`() {
        val bytes = CodificadorDelEstado.codificar(estado)
        assertEquals(EstadoDelMonitor.VACIO, leer(null))
        assertEquals(EstadoDelMonitor.VACIO, leer(byteArrayOf()))
        assertEquals(EstadoDelMonitor.VACIO, leer(bytes.copyOf().also { it[0] = 2 }))
        for (largo in bytes.indices) assertEquals(EstadoDelMonitor.VACIO, leer(bytes.copyOf(largo)))
    }

    @Test fun `si sobran bytes el dato no es de fiar`() =
        assertEquals(EstadoDelMonitor.VACIO, leer(CodificadorDelEstado.codificar(estado) + 0))

    @Test fun `valores imposibles dan el estado vacio`() {
        listOf(
            EstadoDelMonitor(null, listOf(Lectura(1, 101, null, null, null))),
            EstadoDelMonitor(null, listOf(Lectura(1, null, null, null, Float.NaN))),
            EstadoDelMonitor(null, listOf(Lectura(1, null, null, null, Float.POSITIVE_INFINITY))),
            EstadoDelMonitor(null, listOf(Lectura(2, 1, 1, 1, null), Lectura(1, 1, 1, 1, null))),
            EstadoDelMonitor(null, listOf(Lectura(2, 1, 1, 1, null), Lectura(2, 1, 1, 1, null))),
            EstadoDelMonitor(null, listOf(Lectura(1, null, -2, null, null))),
            EstadoDelMonitor(null, listOf(Lectura(1, null, null, null, -2f))),
            EstadoDelMonitor(ReferenciaDeRed(-1, 1), emptyList()),
        ).forEach { assertEquals(EstadoDelMonitor.VACIO, leer(CodificadorDelEstado.codificar(it))) }
    }

    @Test fun `sin referencia de red la historia se conserva`() {
        val sinRed = EstadoDelMonitor(null, estado.lecturas)
        assertEquals(sinRed, leer(CodificadorDelEstado.codificar(sinRed)))
    }

    @Test fun `los ceros medidos son validos`() {
        val ceros = EstadoDelMonitor(ReferenciaDeRed(0, 1), listOf(Lectura(1, 0, 0, 0, 0f)))
        assertEquals(ceros, leer(CodificadorDelEstado.codificar(ceros)))
    }

    @Test fun `una historia llena cabe y vuelve igual`() {
        val llena = (1..70).fold(EstadoDelMonitor.VACIO) { e, i -> Monitor.tomar(e, Crudas(i, i, i, i * 10L), i * 1_000L) }
        assertEquals(61, llena.lecturas.size)
        assertEquals(llena, leer(CodificadorDelEstado.codificar(llena)))
    }
}
