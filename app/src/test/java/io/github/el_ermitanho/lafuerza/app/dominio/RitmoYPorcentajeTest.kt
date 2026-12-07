package io.github.el_ermitanho.lafuerza.app.dominio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class RitmoYPorcentajeTest {

    private fun p(valor: Double) = Porcentaje.de(valor, 100.0)

    @Test
    fun `uso igual al tiempo es parejo`() {
        assertEquals(Ritmo.PAREJO, Ritmo.de(usado = p(40.0), tiempo = p(40.0)))
    }

    @Test
    fun `dentro de la tolerancia sigue parejo`() {
        assertEquals(Ritmo.PAREJO, Ritmo.de(usado = p(45.0), tiempo = p(40.0)))
        assertEquals(Ritmo.PAREJO, Ritmo.de(usado = p(35.0), tiempo = p(40.0)))
    }

    @Test
    fun `usar mas rapido que el tiempo es ir adelantado`() {
        assertEquals(Ritmo.ADELANTADO, Ritmo.de(usado = p(45.1), tiempo = p(40.0)))
    }

    @Test
    fun `usar mas despacio es ir holgado`() {
        assertEquals(Ritmo.HOLGADO, Ritmo.de(usado = p(34.9), tiempo = p(40.0)))
    }

    @Test
    fun `llegar al cien es agotado aunque el tiempo tambien vaya en cien`() {
        assertEquals(Ritmo.AGOTADO, Ritmo.de(usado = p(100.0), tiempo = p(100.0)))
    }

    @Test
    fun `el entero redondea hacia abajo`() {
        assertEquals(99, p(99.999).entero)
    }

    @Test
    fun `la fraccion visible se queda entre cero y uno`() {
        assertEquals(1.0f, p(180.0).fraccionVisible)
        assertEquals(0.25f, p(25.0).fraccionVisible)
    }

    @Test
    fun `el total del porcentaje debe ser positivo`() {
        assertThrows(IllegalArgumentException::class.java) { Porcentaje.de(1.0, 0.0) }
    }

    @Test
    fun `la parte no puede ser negativa`() {
        assertThrows(IllegalArgumentException::class.java) { Porcentaje.de(-1.0, 10.0) }
    }

    @Test
    fun `cero es cero`() {
        assertEquals(0.0, Porcentaje.CERO.valor, 0.0)
    }

    @Test
    fun `acotado deja el valor entre cero y cien`() {
        assertEquals(0.0, Porcentaje.acotado(-3.0).valor, 0.0)
        assertEquals(41.2, Porcentaje.acotado(41.2).valor, 0.0)
        assertEquals(100.0, Porcentaje.acotado(250.0).valor, 0.0)
    }

    @Test
    fun `acotado rechaza lo que no es un numero finito`() {
        assertThrows(IllegalArgumentException::class.java) { Porcentaje.acotado(Double.NaN) }
        assertThrows(IllegalArgumentException::class.java) { Porcentaje.acotado(Double.POSITIVE_INFINITY) }
    }
}
