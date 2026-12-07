package io.github.el_ermitanho.lafuerza.app.widget

import io.github.el_ermitanho.lafuerza.app.dominio.Porcentaje
import io.github.el_ermitanho.lafuerza.app.ui.Paleta
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VelocimetroTest {
    private fun p(v: Double) = Porcentaje.acotado(v)

    @Test fun `el arco va de menos 210 a mas 30 grados`() {
        assertEquals(-210f, Velocimetro.INICIO, 0f)
        assertEquals(240f, Velocimetro.BARRIDO_TOTAL, 0f)
    }

    @Test fun `porcentaje a angulo`() {
        assertEquals(-210f, Velocimetro.angulo(Porcentaje.CERO), 0f)
        assertEquals(-90f, Velocimetro.angulo(p(50.0)), 0.001f)
        assertEquals(30f, Velocimetro.angulo(Porcentaje.COMPLETO), 0f)
    }

    @Test fun `angulo acotado fuera de rango y sin dato`() {
        assertEquals(30f, Velocimetro.angulo(Porcentaje.de(250.0, 100.0)), 0f)
        assertEquals(-210f, Velocimetro.angulo(null), 0f)
    }

    @Test fun `barrido del tramo recorrido`() {
        assertEquals(0f, Velocimetro.barrido(null), 0f)
        assertEquals(96f, Velocimetro.barrido(p(40.0)), 0.001f)
        assertEquals(240f, Velocimetro.barrido(Porcentaje.COMPLETO), 0f)
    }

    @Test fun `punta de la aguja con coseno y seno en coordenadas de Canvas`() {
        val arriba = Velocimetro.punta(-90f, 100f, 100f, 50f)
        assertEquals(100f, arriba.x, 0.001f)
        assertEquals(50f, arriba.y, 0.001f)
        val inicio = Velocimetro.punta(-210f, 0f, 0f, 10f)
        assertEquals(-8.660f, inicio.x, 0.001f)
        assertEquals(5f, inicio.y, 0.001f) // abajo a la izquierda: y crece hacia abajo
        val fin = Velocimetro.punta(30f, 0f, 0f, 10f)
        assertEquals(8.660f, fin.x, 0.001f)
        assertEquals(5f, fin.y, 0.001f)
    }

    @Test fun `marcas cada diez por ciento con mayores en 0, 50 y 100`() {
        val marcas = Velocimetro.marcas(pequeno = false)
        assertEquals((0..100 step 10).toList(), marcas.map { it.porcentaje })
        assertEquals(listOf(0, 50, 100), marcas.filter { it.mayor }.map { it.porcentaje })
        assertEquals(listOf("0", "50", "100"), marcas.mapNotNull { it.etiqueta })
    }

    @Test fun `en tamano chico solo 0 y 100 llevan numero`() {
        val marcas = Velocimetro.marcas(pequeno = true)
        assertEquals(listOf("0", "100"), marcas.mapNotNull { it.etiqueta })
        assertNull(marcas.single { it.porcentaje == 50 }.etiqueta)
    }

    @Test fun `angulo de cada marca`() =
        assertEquals(-210f + 24f, Velocimetro.marcas(false)[1].angulo, 0.001f)

    @Test fun `zonas verde ambar y rojo cubren todo el arco`() {
        val zonas = Velocimetro.ZONAS
        assertEquals(listOf(Zona.VERDE, Zona.AMBAR, Zona.ROJO), zonas.map { it.zona })
        assertEquals(listOf(0 to 70, 70 to 90, 90 to 100), zonas.map { it.desde to it.hasta })
        assertEquals(-210f, zonas.first().inicio, 0.001f)
        assertEquals(240f, zonas.sumOf { it.barrido.toDouble() }.toFloat(), 0.001f)
        assertEquals(168f, zonas.first().barrido, 0.001f)
    }

    @Test fun `es chico por debajo de cien dp`() {
        assertTrue(Velocimetro.esPequeno(99f))
        assertEquals(false, Velocimetro.esPequeno(100f))
    }

    @Test fun `lado en pixeles segun densidad y con tope`() {
        assertEquals(220, Velocimetro.ladoEnPixeles(110f, 2f))
        assertEquals(Velocimetro.LADO_MAXIMO_PX, Velocimetro.ladoEnPixeles(300f, 3f))
        assertEquals(Velocimetro.LADO_MINIMO_PX, Velocimetro.ladoEnPixeles(0f, 2f))
    }

    @Test fun `geometria cabe en el bitmap`() {
        val g = Velocimetro.geometria(200)
        assertEquals(100f, g.centro, 0f)
        assertTrue(g.radio + g.grosor / 2 < 100f)
        assertTrue(g.largoAguja < g.radio - g.grosor / 2)
        assertTrue(g.radioEje > 0f && g.radioEje < g.largoAguja)
        assertTrue(g.referenciaExterior <= 100f)
        assertTrue(g.referenciaInterior < g.radio - g.grosor / 2)
    }

    @Test fun `tamano del numero proporcional`() {
        assertEquals(16f, Velocimetro.tamanoNumeroSp(100f), 0.01f)
        assertEquals(Velocimetro.NUMERO_MINIMO_SP, Velocimetro.tamanoNumeroSp(20f), 0.01f)
    }
}

class DisposicionTest {
    @Test fun `disposicion segun tamano`() {
        assertEquals(Disposicion.SOLO_MEDIDOR, Disposicion.de(110f, 110f))
        assertEquals(Disposicion.SOLO_MEDIDOR, Disposicion.de(60f, 60f))
        assertEquals(Disposicion.TEXTOS_DEBAJO, Disposicion.de(140f, 200f))
        assertEquals(Disposicion.TEXTOS_AL_LADO, Disposicion.de(250f, 110f))
    }

    @Test fun `diametro cabe en el espacio`() {
        assertEquals(94f, Disposicion.SOLO_MEDIDOR.diametroDp(110f, 130f), 0f)
        assertEquals(94f, Disposicion.TEXTOS_AL_LADO.diametroDp(250f, 110f), 0f)
        assertEquals(124f, Disposicion.TEXTOS_DEBAJO.diametroDp(140f, 300f), 0f)
        assertTrue(Disposicion.TEXTOS_DEBAJO.diametroDp(200f, 160f) <= 160f - Disposicion.ALTO_TEXTOS_DP)
        assertEquals(0f, Disposicion.SOLO_MEDIDOR.diametroDp(5f, 5f), 0f)
    }
}

class PaletaDelVelocimetroTest {
    @Test fun `cada tono tiene color de recorrido distinto en claro y en oscuro`() {
        for (oscuro in listOf(false, true)) {
            val colores = Tono.values().map { PaletaDelVelocimetro.de(it, oscuro).recorrido }
            assertEquals(colores.size, colores.toSet().size)
        }
    }

    @Test fun `parejo usa el durazno de los arcanos en oscuro`() =
        assertEquals(Paleta.DURAZNO, PaletaDelVelocimetro.de(Tono.PAREJO, true).recorrido)

    @Test fun `las zonas son tenues y distintas`() {
        val c = PaletaDelVelocimetro.de(Tono.PAREJO, false)
        val zonas = Zona.values().map { c.zona(it) }
        assertEquals(3, zonas.toSet().size)
        zonas.forEach { assertTrue(Integer.toHexString(it), (it ushr 24) < 0x80) }
    }

    @Test fun `atenuado apaga las zonas`() {
        val c = PaletaDelVelocimetro.de(Tono.ATENUADO, true)
        assertEquals(1, Zona.values().map { c.zona(it) }.toSet().size)
    }

    @Test fun `la referencia contrasta en claro y oscuro`() =
        assertNotEquals(PaletaDelVelocimetro.de(Tono.PAREJO, false).referencia, PaletaDelVelocimetro.de(Tono.PAREJO, true).referencia)
}
