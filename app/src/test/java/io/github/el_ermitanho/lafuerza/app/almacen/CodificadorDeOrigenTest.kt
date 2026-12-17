package io.github.el_ermitanho.lafuerza.app.almacen

import io.github.el_ermitanho.lafuerza.app.dominio.OrigenDeDatos
import org.junit.Assert.assertEquals
import org.junit.Test

class CodificadorDeOrigenTest {
    private val origen = OrigenDeDatos("yo", "datos", "rama/x", "carpeta/uso.json")

    @Test fun `sobrevive el viaje`() =
        assertEquals(origen, CodificadorDeOrigen.decodificar(CodificadorDeOrigen.codificar(origen)))

    @Test fun `sin datos da el origen por defecto`() =
        assertEquals(OrigenDeDatos.POR_DEFECTO, CodificadorDeOrigen.decodificar(emptyMap()))

    @Test fun `un campo faltante toma su valor por defecto`() =
        assertEquals(OrigenDeDatos("yo"), CodificadorDeOrigen.decodificar(mapOf(CodificadorDeOrigen.DUENO to "yo")))

    @Test fun `un dato guardado que ya no es valido vuelve al defecto`() {
        val datos = CodificadorDeOrigen.codificar(origen) + (CodificadorDeOrigen.RUTA to "../secreto")
        assertEquals(OrigenDeDatos.POR_DEFECTO, CodificadorDeOrigen.decodificar(datos))
    }
}
