package io.github.el_ermitanho.lafuerza.app.almacen

import io.github.el_ermitanho.lafuerza.app.dominio.Presupuesto
import org.junit.Assert.assertEquals
import org.junit.Test

class ValidadorDePresupuestoTest {
    private fun interpretar(t: String) = ValidadorDePresupuesto.interpretar(t)

    @Test fun vacioSignificaSinPresupuesto() = assertEquals(EntradaDePresupuesto.Ninguno, interpretar("  "))
    @Test fun numeroPositivoEsValido() =
        assertEquals(EntradaDePresupuesto.Valido(Presupuesto(5_000_000)), interpretar(" 5000000 "))
    @Test fun ceroEsInvalido() = assertEquals(EntradaDePresupuesto.Invalido, interpretar("0"))
    @Test fun negativoEsInvalido() = assertEquals(EntradaDePresupuesto.Invalido, interpretar("-5"))
    @Test fun textoEsInvalido() = assertEquals(EntradaDePresupuesto.Invalido, interpretar("mucho"))
    @Test fun decimalEsInvalido() = assertEquals(EntradaDePresupuesto.Invalido, interpretar("1.5"))
}
