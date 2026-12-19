package io.github.el_ermitanho.lafuerza.monitor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ListaDePcsTest {
    private fun pc(n: Int, vararg direcciones: String = arrayOf("10.0.0.$n")) =
        Pc("PC $n", direcciones.toList(), 61_208, "%02x".format(n).repeat(32), "clave-de-prueba-0123456789")

    @Test fun `ida y vuelta de varios PC`() {
        val lista = listOf(pc(1), pc(2))
        assertEquals(lista, ListaDePcs.leer(ListaDePcs.escribir(lista)))
        assertEquals(emptyList<Pc>(), ListaDePcs.leer(null))
        assertEquals(emptyList<Pc>(), ListaDePcs.leer(""))
    }

    @Test fun `un PC danado no se lleva a los demas`() =
        assertEquals(listOf(pc(2)), ListaDePcs.leer("LF1.roto," + CodigoDeEmparejamiento.escribir(pc(2))))

    @Test fun `emparejar agrega al final y volver a emparejar reemplaza en su sitio`() {
        val lista = ListaDePcs.emparejar(listOf(pc(1)), pc(2))
        assertEquals(listOf(pc(1), pc(2)), lista)
        val nuevo = pc(1, "10.9.9.9")
        assertEquals(listOf(nuevo, pc(2)), ListaDePcs.emparejar(lista!!, nuevo))
    }

    @Test fun `hay un tope de PC pero siempre se puede volver a emparejar`() {
        val llena = (1..10).map { pc(it) }
        assertNull(ListaDePcs.emparejar(llena, pc(11)))
        assertEquals(llena, ListaDePcs.emparejar(llena, pc(3)))
        assertEquals(10, ListaDePcs.emparejar(llena.take(9), pc(11))?.size)
    }

    @Test fun `quitar`() = assertEquals(listOf(pc(2)), ListaDePcs.quitar(listOf(pc(1), pc(2)), pc(1).id))

    @Test fun `la direccion que respondio pasa al frente sin repetirse`() {
        assertEquals(listOf("10.0.0.2", "10.0.0.1"), pc(1, "10.0.0.1", "10.0.0.2").conDireccion("10.0.0.2").direcciones)
        assertEquals(listOf("10.0.0.9", "10.0.0.1"), pc(1, "10.0.0.1").conDireccion("10.0.0.9").direcciones)
        val llena = pc(1, *Array(8) { "10.0.0.$it" }).conDireccion("10.0.0.9").direcciones
        assertEquals(8, llena.size)
        assertEquals("10.0.0.9", llena.first())
    }
}
