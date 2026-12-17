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
        val marcas = Velocimetro.marcas(Escala.NORMAL)
        assertEquals((0..100 step 10).toList(), marcas.map { it.porcentaje })
        assertEquals(listOf(0, 50, 100), marcas.filter { it.mayor }.map { it.porcentaje })
        assertEquals(listOf("0", "50", "100"), marcas.mapNotNull { it.etiqueta })
    }

    @Test fun `en tamano chico solo 0 y 100 llevan numero`() {
        val marcas = Velocimetro.marcas(Escala.PEQUENA)
        assertEquals(listOf("0", "100"), marcas.mapNotNull { it.etiqueta })
        assertNull(marcas.single { it.porcentaje == 50 }.etiqueta)
    }

    @Test fun `angulo de cada marca`() =
        assertEquals(-210f + 24f, Velocimetro.marcas(Escala.NORMAL)[1].angulo, 0.001f)

    @Test fun `franjas verde ambar y rojo cubren todo el arco`() {
        val zonas = Velocimetro.FRANJAS
        assertEquals(listOf(Franja.VERDE, Franja.AMBAR, Franja.ROJO), zonas.map { it.franja })
        assertEquals(listOf(0 to 70, 70 to 90, 90 to 100), zonas.map { it.desde to it.hasta })
        assertEquals(-210f, zonas.first().inicio, 0.001f)
        assertEquals(240f, zonas.sumOf { it.barrido.toDouble() }.toFloat(), 0.001f)
        assertEquals(168f, zonas.first().barrido, 0.001f)
    }

    @Test fun `es chico por debajo de cien dp`() {
        assertEquals(Escala.PEQUENA, Velocimetro.escala(99.9f))
        assertEquals(Escala.NORMAL, Velocimetro.escala(100f))
    }

    @Test fun `lado en pixeles segun densidad y con tope`() {
        assertEquals(220, Velocimetro.ladoEnPixeles(110f, 2f))
        assertEquals(101, Velocimetro.ladoEnPixeles(100.6f, 1f))
        assertEquals(100, Velocimetro.ladoEnPixeles(100.4f, 1f))
    }

    // SizeMode.Exact manda dos bitmaps (vertical y apaisado): 300 × 300 ARGB = 352 KiB cada uno.
    @Test fun `el lado maximo son 300 px y el minimo 16`() {
        assertEquals(300, Velocimetro.ladoEnPixeles(10_000f, 1f))
        assertEquals(300, Velocimetro.ladoEnPixeles(150f, 2f))
        assertEquals(299, Velocimetro.ladoEnPixeles(299f, 1f))
        assertEquals(16, Velocimetro.ladoEnPixeles(0f, 1f))
        assertEquals(17, Velocimetro.ladoEnPixeles(17f, 1f))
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

    @Test fun `geometria con valores exactos para cien px`() {
        val g = Velocimetro.geometria(100)
        assertEquals(100, g.lado)
        assertEquals(50f, g.centro, 1e-4f)
        assertEquals(9f, g.grosor, 1e-4f)
        assertEquals(41.5f, g.radio, 1e-4f)
        assertEquals(29f, g.largoAguja, 1e-4f)
        assertEquals(2.5f, g.anchoAguja, 1e-4f)
        assertEquals(4.5f, g.radioEje, 1e-4f)
        assertEquals(34f, g.referenciaInterior, 1e-4f)
        assertEquals(49f, g.referenciaExterior, 1e-4f)
        assertEquals(2.2f, g.anchoReferencia, 1e-4f)
        assertEquals(35f, g.marcaExterior, 1e-4f)
        assertEquals(3f, g.largoMarca, 1e-4f)
        assertEquals(6f, g.largoMarcaMayor, 1e-4f)
        assertEquals(1.2f, g.anchoMarca, 1e-4f)
        assertEquals(7f, g.tamanoEtiqueta, 1e-4f)
        assertEquals(24.1f, g.radioEtiqueta, 1e-4f)
    }

    @Test fun `con setenta dp o mas el numero lleva segunda linea`() {
        fun centro(d: Float, numero: Float, segunda: Float) {
            val c = Velocimetro.centro(d)
            assertEquals(numero, c.numeroSp, 1e-4f)
            assertEquals(segunda, c.segundaLineaSp!!, 1e-4f)
        }
        centro(100f, 16f, 9f)
        centro(70f, 11.2f, 9f)
        centro(200f, 32f, 16f)
    }

    @Test fun `por debajo de setenta dp solo el numero, escalado al diametro`() {
        val c = Velocimetro.centro(69.9f)
        assertNull(c.segundaLineaSp)
        assertEquals(69.9f * 0.22f, c.numeroSp, 1e-4f)
        assertEquals(54f * 0.22f, Velocimetro.centro(54f).numeroSp, 1e-4f)
    }

    /**
     * El bloque de texto va abajo, en la abertura del arco. Con la aguja en 0 % o en 100 % (30° bajo la
     * horizontal), el texto no la tapa si su borde de arriba queda por debajo de donde pasa la aguja a la
     * altura del borde del número. «100 %» mide unas 3 veces su tamaño de ancho; cada línea, 1,2 de alto.
     */
    @Test fun `el numero y la segunda linea nunca tapan la aguja`() {
        for (decimas in 300..4000) {
            val d = decimas / 10f
            val c = Velocimetro.centro(d)
            val alto = 1.2f * (c.numeroSp + (c.segundaLineaSp ?: 0f))
            val bajadaDeLaAguja = 0.577f * 1.5f * c.numeroSp
            assertTrue("d=$d $c", d / 2 - alto >= bajadaDeLaAguja)
        }
    }

    @Test fun `el tramo recorrido redondeado no se sale del cero ni del cien`() {
        val g = Velocimetro.geometria(100)
        val compensacion = Math.toDegrees(4.5 / 41.5).toFloat()
        val lleno = Velocimetro.tramoRecorrido(Porcentaje.COMPLETO, g)!!
        assertEquals(Extremo.REDONDO, lleno.extremo)
        assertEquals(-210f + compensacion, lleno.inicio, 1e-3f)
        assertEquals(240f - 2 * compensacion, lleno.barrido, 1e-3f)
        assertEquals(30f, lleno.inicio + lleno.barrido + compensacion, 1e-3f)
        val mitad = Velocimetro.tramoRecorrido(p(50.0), g)!!
        assertEquals(-90f, mitad.inicio + mitad.barrido + compensacion, 1e-3f)
    }

    @Test fun `un tramo mas corto que los dos extremos redondos va recto y exacto`() {
        val g = Velocimetro.geometria(100)
        val corto = Velocimetro.tramoRecorrido(p(2.0), g)!!
        assertEquals(Extremo.RECTO, corto.extremo)
        assertEquals(-210f, corto.inicio, 0f)
        assertEquals(4.8f, corto.barrido, 1e-4f)
    }

    @Test fun `entre una y dos compensaciones todavia va recto`() {
        val tramo = Velocimetro.tramoRecorrido(p(4.0), Velocimetro.geometria(100))!! // 9,6°: entre 6,2° y 12,4°
        assertEquals(Extremo.RECTO, tramo.extremo)
        assertEquals(Extremo.REDONDO, Velocimetro.tramoRecorrido(p(6.0), Velocimetro.geometria(100))!!.extremo)
    }

    @Test fun `sin uso no hay tramo`() {
        assertNull(Velocimetro.tramoRecorrido(Porcentaje.CERO, Velocimetro.geometria(100)))
        assertNull(Velocimetro.tramoRecorrido(null, Velocimetro.geometria(100)))
    }
}

class DisposicionTest {
    @Test fun `disposicion segun tamano`() {
        assertEquals(Disposicion.SOLO_MEDIDOR, Disposicion.de(110f, 110f))
        assertEquals(Disposicion.SOLO_MEDIDOR, Disposicion.de(60f, 60f))
        assertEquals(Disposicion.TEXTOS_DEBAJO, Disposicion.de(140f, 200f))
        assertEquals(Disposicion.TEXTOS_AL_LADO, Disposicion.de(250f, 110f))
    }

    @Test fun `al lado desde 200 dp de ancho y una vez y media el alto`() {
        assertEquals(Disposicion.TEXTOS_AL_LADO, Disposicion.de(200f, 100f))
        assertEquals(Disposicion.SOLO_MEDIDOR, Disposicion.de(199.9f, 100f))
        assertEquals(Disposicion.TEXTOS_AL_LADO, Disposicion.de(300f, 200f))
        assertEquals(Disposicion.TEXTOS_DEBAJO, Disposicion.de(300f, 200.1f))
    }

    @Test fun `debajo desde 150 dp de alto y 100 de ancho`() {
        assertEquals(Disposicion.TEXTOS_DEBAJO, Disposicion.de(100f, 150f))
        assertEquals(Disposicion.SOLO_MEDIDOR, Disposicion.de(100f, 149.9f))
        assertEquals(Disposicion.SOLO_MEDIDOR, Disposicion.de(99.9f, 150f))
    }

    @Test fun `cuantas lineas cortas caben`() {
        assertEquals(0, Disposicion.SOLO_MEDIDOR.lineasQueCaben(140f))
        assertEquals(4, Disposicion.TEXTOS_DEBAJO.lineasQueCaben(400f))
        assertEquals(10, Disposicion.TEXTOS_AL_LADO.lineasQueCaben(140f))
        assertEquals(4, Disposicion.TEXTOS_AL_LADO.lineasQueCaben(70f))
    }

    @Test fun `las lineas debajo caben en su franja`() =
        assertTrue(4 * Disposicion.ALTO_LINEA_DP <= Disposicion.ALTO_TEXTOS_DP)

    @Test fun `ancho de la columna de textos`() {
        assertEquals(142f, Disposicion.TEXTOS_AL_LADO.anchoDeTextosDp(300f), 0f)
        assertEquals(114f, Disposicion.TEXTOS_DEBAJO.anchoDeTextosDp(130f), 0f)
        assertEquals(0f, Disposicion.SOLO_MEDIDOR.anchoDeTextosDp(130f), 0f)
    }

    /** Roboto mide ~0,4 em por carácter en promedio; con 0,5 em de margen, 16 caracteres a 10 sp son 80 dp. */
    @Test fun `la linea mas larga cabe en la columna mas angosta`() {
        val masAngosta = minOf(Disposicion.TEXTOS_DEBAJO.anchoDeTextosDp(100f), Disposicion.TEXTOS_AL_LADO.anchoDeTextosDp(200f))
        assertTrue("$masAngosta", Textos.MAX_CARACTERES_LINEA * 0.5f * Disposicion.TEXTO_SP <= masAngosta)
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
        for (oscuro in Fondo.values()) {
            val colores = Tono.values().map { PaletaDelVelocimetro.de(it, oscuro).recorrido }
            assertEquals(colores.size, colores.toSet().size)
        }
    }

    @Test fun `parejo usa el durazno de los arcanos en oscuro`() =
        assertEquals(Paleta.DURAZNO, PaletaDelVelocimetro.de(Tono.PAREJO, Fondo.OSCURO).recorrido)

    @Test fun `las zonas son tenues y distintas`() {
        val c = PaletaDelVelocimetro.de(Tono.PAREJO, Fondo.CLARO)
        val zonas = Franja.values().map { c.franja(it) }
        assertEquals(3, zonas.toSet().size)
        zonas.forEach { assertTrue(Integer.toHexString(it), (it ushr 24) < 0x80) }
    }

    @Test fun `atenuado apaga las zonas`() {
        val c = PaletaDelVelocimetro.de(Tono.ATENUADO, Fondo.OSCURO)
        assertEquals(1, Franja.values().map { c.franja(it) }.toSet().size)
    }

    @Test fun `la referencia contrasta en claro y oscuro`() =
        assertNotEquals(PaletaDelVelocimetro.de(Tono.PAREJO, Fondo.CLARO).referencia, PaletaDelVelocimetro.de(Tono.PAREJO, Fondo.OSCURO).referencia)
}
