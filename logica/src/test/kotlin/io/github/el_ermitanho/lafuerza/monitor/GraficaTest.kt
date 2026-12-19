package io.github.el_ermitanho.lafuerza.monitor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GraficaTest {
    private fun lectura(enMs: Long, cpu: Int?) = Lectura(enMs, Medida(cpu, null, null, null))
    private fun cpu(vararg lecturas: Lectura) = Grafica.tramos(lecturas.toList(), escala = 100f) { it.medida.cpu?.toFloat() }

    @Test fun `sin lecturas no hay tramos`() = assertEquals(emptyList<List<Punto>>(), cpu())

    @Test fun `la ultima lectura va a la derecha y la de hace un minuto a la izquierda`() {
        val tramos = cpu(lectura(50_000, 10), lectura(60_000, 20), lectura(65_000, 30))
        assertEquals(listOf(listOf(Punto(0.75f, 0.1f), Punto(55f / 60f, 0.2f), Punto(1f, 0.3f))), tramos)
        assertEquals(Punto(0f, 0.5f), cpu(lectura(0, 50), lectura(60_000, 50)).first().first())
    }

    @Test fun `un valor no medido corta la linea`() =
        assertEquals(
            listOf(2, 1),
            cpu(lectura(0, 1), lectura(5_000, 1), lectura(10_000, null), lectura(15_000, 1)).map { it.size },
        )

    @Test fun `un hueco de mas de 15 s corta la linea`() {
        assertEquals(listOf(2), cpu(lectura(0, 1), lectura(15_000, 1)).map { it.size })
        assertEquals(listOf(1, 1), cpu(lectura(0, 1), lectura(15_001, 1)).map { it.size })
    }

    @Test fun `la altura no se sale de la grafica`() =
        assertEquals(listOf(1f, 0f), cpu(lectura(0, 250), lectura(5_000, -5)).single().map { it.y })

    @Test fun `el tiempo avanza de izquierda a derecha`() =
        assertEquals(listOf(0.75f, 1f), cpu(lectura(0, 1), lectura(15_000, 1)).single().map { it.x })
}
