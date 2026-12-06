package io.github.el_ermitanho.lafuerza.app.dominio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class ConsumoTest {

    private val tokens = Tokens(entradaSinCache = 100, escrituraCache = 20, lecturaCache = 300, salida = 50)

    @Test
    fun `por defecto cuenta todo`() {
        assertEquals(470L, tokens.total(QueContar()))
    }

    @Test
    fun `sin lecturas de cache`() {
        assertEquals(170L, tokens.total(QueContar(lecturaCache = false)))
    }

    @Test
    fun `sin escrituras de cache`() {
        assertEquals(450L, tokens.total(QueContar(escrituraCache = false)))
    }

    @Test
    fun `entrada y salida cuentan siempre`() {
        assertEquals(150L, tokens.total(QueContar(escrituraCache = false, lecturaCache = false)))
    }

    @Test
    fun `se suman campo por campo`() {
        assertEquals(Tokens(101, 22, 303, 54), tokens + Tokens(1, 2, 3, 4))
    }

    @Test
    fun `ninguno es neutro`() {
        assertEquals(tokens, tokens + Tokens.NINGUNO)
    }

    @Test
    fun `una suma que no cabe en un Long se rechaza en vez de dar negativo`() {
        assertThrows(ArithmeticException::class.java) { Tokens(salida = Long.MAX_VALUE) + Tokens(salida = 1) }
        assertThrows(ArithmeticException::class.java) { Tokens(entradaSinCache = Long.MAX_VALUE, salida = 1).total(QueContar()) }
    }

    @Test
    fun `no acepta tokens negativos`() {
        assertThrows(IllegalArgumentException::class.java) { Tokens(salida = -1) }
    }

    @Test
    fun `el presupuesto da el porcentaje usado`() {
        assertEquals(25.0, Presupuesto(1_000).usado(250).valor, 1e-9)
    }

    @Test
    fun `el presupuesto se puede exceder`() {
        assertEquals(150, Presupuesto(1_000).usado(1_500).entero)
    }

    @Test
    fun `el presupuesto debe ser positivo`() {
        assertThrows(IllegalArgumentException::class.java) { Presupuesto(0) }
    }
}
