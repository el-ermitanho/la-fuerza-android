package io.github.el_ermitanho.lafuerza.app.dominio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class RitmoYPorcentajeTest {

    private fun p(valor: Double) = Porcentaje.de(valor, 100.0)

    @Test
    fun `gasto igual al tiempo es parejo`() {
        assertEquals(Ritmo.PAREJO, Ritmo.de(tokens = p(40.0), tiempo = p(40.0)))
    }

    @Test
    fun `dentro de la tolerancia sigue parejo`() {
        assertEquals(Ritmo.PAREJO, Ritmo.de(tokens = p(45.0), tiempo = p(40.0)))
        assertEquals(Ritmo.PAREJO, Ritmo.de(tokens = p(35.0), tiempo = p(40.0)))
    }

    @Test
    fun `gastar mas rapido que el tiempo es ir adelantado`() {
        assertEquals(Ritmo.ADELANTADO, Ritmo.de(tokens = p(45.1), tiempo = p(40.0)))
    }

    @Test
    fun `gastar mas despacio es ir holgado`() {
        assertEquals(Ritmo.HOLGADO, Ritmo.de(tokens = p(34.9), tiempo = p(40.0)))
    }

    @Test
    fun `llegar al cien es agotado aunque el tiempo tambien vaya en cien`() {
        assertEquals(Ritmo.AGOTADO, Ritmo.de(tokens = p(100.0), tiempo = p(100.0)))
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
}
