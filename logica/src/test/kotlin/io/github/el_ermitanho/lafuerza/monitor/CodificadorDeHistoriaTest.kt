package io.github.el_ermitanho.lafuerza.monitor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

import org.junit.Assert.assertArrayEquals

class CodificadorDeHistoriaTest {
    private val historia = listOf(Lectura(5_000, Medida(0, 100, null, 0f)), Lectura(10_000, Medida(null, null, 1.5f, null)))

    private fun ida(h: List<Lectura>) = CodificadorDeHistoria.codificar(h)
    private fun vuelta(bytes: ByteArray?) = CodificadorDeHistoria.decodificar(bytes)

    @Test fun `ida y vuelta conserva todo, tambien lo no medido`() {
        assertEquals(historia, vuelta(ida(historia)))
        assertEquals(emptyList<Lectura>(), vuelta(ida(emptyList())))
    }

    @Test fun `la version 1 no cambia de forma`() = assertArrayEquals(
        byteArrayOf(1, 1) + byteArrayOf(0, 0, 0, 0, 0, 0, 0, 9) + byteArrayOf(10, -1) + byteArrayOf(63, -128, 0, 0) + byteArrayOf(-65, -128, 0, 0),
        ida(listOf(Lectura(9, Medida(10, null, 1f, null)))),
    )

    @Test fun `nada guardado, otra version, cortado o con sobras es una historia vacia`() {
        val bytes = ida(historia)
        assertEquals(emptyList<Lectura>(), vuelta(null))
        assertEquals(emptyList<Lectura>(), vuelta(bytes.copyOf().also { it[0] = 2 }))
        for (largo in bytes.indices) assertEquals(emptyList<Lectura>(), vuelta(bytes.copyOf(largo)))
        assertEquals(emptyList<Lectura>(), vuelta(bytes + 0))
    }

    @Test fun `valores imposibles son una historia vacia`() {
        fun una(cpu: Int? = null, ram: Int? = null, bajada: Float? = null, subida: Float? = null) =
            listOf(Lectura(1, Medida(cpu, ram, bajada, subida)))
        listOf(
            una(cpu = 101), una(ram = -2), una(bajada = Float.NaN), una(subida = Float.POSITIVE_INFINITY), una(subida = -2f),
            una() + una(), listOf(Lectura(2, Medida.NADA), Lectura(1, Medida.NADA)),
        ).forEach { assertEquals(emptyList<Lectura>(), vuelta(ida(it))) }
    }
}
