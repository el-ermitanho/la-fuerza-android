package io.github.el_ermitanho.lafuerza.app.widget

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF

/**
 * Dibuja el velocímetro en un Bitmap (Glance no dibuja arcos): zonas tenues de fondo, tramo recorrido
 * según el ritmo, marcas cada 10 %, marca del tiempo transcurrido y aguja con eje. El número va encima como texto de Glance.
 */
object DibujoDelVelocimetro {

    fun dibujar(modelo: ModeloWidget, lado: Int, escala: Escala, fondo: Fondo): Bitmap {
        val g = Velocimetro.geometria(lado)
        val c = PaletaDelVelocimetro.de(modelo.tono, fondo)
        val bitmap = Bitmap.createBitmap(lado, lado, Bitmap.Config.ARGB_8888)
        val lienzo = Canvas(bitmap)
        val caja = RectF(g.centro - g.radio, g.centro - g.radio, g.centro + g.radio, g.centro + g.radio)
        val arco = trazo(g.grosor, Paint.Cap.BUTT)
        Velocimetro.FRANJAS.forEach { f ->
            arco.color = c.franja(f.franja)
            lienzo.drawArc(caja, f.inicio, f.barrido, false, arco)
        }
        marcas(lienzo, g, c, escala)
        Velocimetro.tramoRecorrido(modelo.usado, g)?.let { tramo ->
            val pincel = trazo(g.grosor, extremo(tramo.extremo)).apply { color = c.recorrido }
            lienzo.drawArc(caja, tramo.inicio, tramo.barrido, false, pincel)
        }
        modelo.tiempo?.let { referencia(lienzo, g, c, Velocimetro.angulo(it)) }
        if (modelo.usado != null) aguja(lienzo, g, c, Velocimetro.angulo(modelo.usado))
        return bitmap
    }

    private fun extremo(e: Extremo): Paint.Cap = when (e) {
        Extremo.REDONDO -> Paint.Cap.ROUND
        Extremo.RECTO -> Paint.Cap.BUTT
    }

    private fun marcas(lienzo: Canvas, g: GeometriaDelVelocimetro, c: ColoresDelVelocimetro, escala: Escala) {
        val pincel = trazo(g.anchoMarca, Paint.Cap.ROUND).apply { color = c.marcas }
        val texto = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = c.marcas
            textSize = g.tamanoEtiqueta
            textAlign = Paint.Align.CENTER
        }
        Velocimetro.marcas(escala).forEach { m ->
            val largo = if (m.mayor) g.largoMarcaMayor else g.largoMarca
            linea(lienzo, g, m.angulo, g.marcaExterior - largo, g.marcaExterior, pincel)
            m.etiqueta?.let {
                val p = Velocimetro.punta(m.angulo, g.centro, g.centro, g.radioEtiqueta)
                lienzo.drawText(it, p.x, p.y + g.tamanoEtiqueta / 3f, texto)
            }
        }
    }

    /** Raya que cruza el arco en el tiempo transcurrido: «donde deberías ir». */
    private fun referencia(lienzo: Canvas, g: GeometriaDelVelocimetro, c: ColoresDelVelocimetro, angulo: Float) {
        val pincel = trazo(g.anchoReferencia, Paint.Cap.ROUND).apply { color = c.referencia }
        linea(lienzo, g, angulo, g.referenciaInterior, g.referenciaExterior - g.anchoReferencia / 2f, pincel)
    }

    private fun aguja(lienzo: Canvas, g: GeometriaDelVelocimetro, c: ColoresDelVelocimetro, angulo: Float) {
        val pincel = trazo(g.anchoAguja, Paint.Cap.ROUND).apply { color = c.aguja }
        linea(lienzo, g, angulo, 0f, g.largoAguja, pincel)
        val eje = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = c.aguja; style = Paint.Style.FILL }
        lienzo.drawCircle(g.centro, g.centro, g.radioEje, eje)
    }

    private fun linea(lienzo: Canvas, g: GeometriaDelVelocimetro, angulo: Float, desde: Float, hasta: Float, pincel: Paint) {
        val a = Velocimetro.punta(angulo, g.centro, g.centro, desde)
        val b = Velocimetro.punta(angulo, g.centro, g.centro, hasta)
        lienzo.drawLine(a.x, a.y, b.x, b.y, pincel)
    }

    private fun trazo(grosor: Float, extremo: Paint.Cap) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = grosor
        strokeCap = extremo
    }
}
