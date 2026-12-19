package io.github.el_ermitanho.lafuerza.monitor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HistoriaTest {
    private val medida = Medida(10, 20, 30f, 40f)

    @Test fun `agrega la medida con su hora`() =
        assertEquals(listOf(Lectura(5_000, medida)), Historia.agregar(emptyList(), medida, 5_000))

    @Test fun `sin conexion se guarda una lectura sin datos`() =
        assertEquals(Lectura(5_000, Medida.NADA), Historia.agregar(emptyList(), Medida.NADA, 5_000).single())

    @Test fun `guarda solo el ultimo minuto`() {
        val viejas = listOf(Lectura(1_999, medida), Lectura(2_000, medida))
        assertEquals(listOf(2_000L, 62_000L), Historia.agregar(viejas, medida, 62_000).map { it.enMs })
    }

    @Test fun `tras un reinicio del celular se borra lo de antes`() {
        assertEquals(listOf(3_000L), Historia.agregar(listOf(Lectura(1, medida), Lectura(90_000, medida)), medida, 3_000).map { it.enMs })
        assertEquals(listOf(3_000L), Historia.agregar(listOf(Lectura(3_000, medida)), medida, 3_000).map { it.enMs })
    }

    @Test fun `cuenta los fallos seguidos del final`() {
        assertEquals(0, Historia.fallosSeguidos(emptyList()))
        val historia = listOf(Medida.NADA, medida, Medida.NADA, Medida.NADA).mapIndexed { i, m -> Lectura(i * 5_000L, m) }
        assertEquals(2, Historia.fallosSeguidos(historia))
        assertEquals(0, Historia.fallosSeguidos(historia.take(2)))
    }

    @Test fun `lo ultimo solo vale si es reciente`() {
        val historia = listOf(Lectura(10_000, medida))
        assertEquals(medida, Historia.vigente(historia, 25_000))
        assertEquals(Medida.NADA, Historia.vigente(historia, 25_001))
        assertEquals(Medida.NADA, Historia.vigente(historia, 9_999))
        assertEquals(Medida.NADA, Historia.vigente(emptyList(), 0))
    }
}
