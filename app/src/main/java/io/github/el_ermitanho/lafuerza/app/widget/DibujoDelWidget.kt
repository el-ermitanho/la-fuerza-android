package io.github.el_ermitanho.lafuerza.app.widget

import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import io.github.el_ermitanho.lafuerza.app.almacen.Dato
import io.github.el_ermitanho.lafuerza.app.R
import io.github.el_ermitanho.lafuerza.app.ui.tema.Paleta
import io.github.el_ermitanho.lafuerza.monitor.Disposicion
import io.github.el_ermitanho.lafuerza.monitor.Formatos
import io.github.el_ermitanho.lafuerza.monitor.Grafica
import io.github.el_ermitanho.lafuerza.monitor.Lectura
import io.github.el_ermitanho.lafuerza.monitor.Red
import java.util.Locale

/**
 * Dibuja el PC para leerlo desde lejos: el número llena su panel, con una barra de nivel debajo y el último minuto
 * detrás. Lo usan el widget y la pantalla completa. Las medidas van en dp y en proporción al panel.
 */
internal class DibujoDelWidget(private val densidad: Float, context: Context) {
    // Siempre con la paleta oscura de Arcanos UI: los paneles van en azul noche y las series
    // (Paleta) son claras, así que el texto tiene que ser claro también en modo claro.
    private val oscuro = enOscuro(context)

    /** El fondo del dibujo; la pantalla completa lo usa alrededor del lienzo. */
    val superficie = oscuro.getColor(R.color.arcanos_superficie)
    private val noche = oscuro.getColor(R.color.arcanos_noche)
    private val tinta = oscuro.getColor(R.color.arcanos_tinta)
    private val tintaTenue = oscuro.getColor(R.color.arcanos_tinta_tenue)
    private val primario = oscuro.getColor(R.color.arcanos_primario)
    private val error = oscuro.getColor(R.color.arcanos_error)
    private val relleno = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val letra = Paint(Paint.ANTI_ALIAS_FLAG)

    private class Serie(val color: Int, val escala: Float, val valor: (Lectura) -> Float?)

    /** Un número grande. [signo]: la flecha de la red. */
    private class Valor(signo: String, texto: String, val color: Int) {
        private val partes = Formatos.partes(texto)
        val numero = signo + partes.first
        val unidad = partes.second

        /** Ocupa lo mismo aunque cambien las cifras, para que el tamaño no salte en cada lectura. */
        val molde = signo + partes.first.replace(Regex("[0-9-]"), "8").padStart(2, '8')
    }

    /** [nivel] de 0 a 1 para la barra; null si no se pudo medir. */
    private class Panel(
        val etiqueta: String, val color: Int, val valores: List<Valor>, val series: List<Serie>,
        val conBarra: Boolean, val nivel: Float?,
    )

    /** Un Bitmap nuevo cada vez: no se comparte nada entre widgets. */
    fun enImagen(modelo: ModeloDelWidget, ancho: Float, alto: Float): Bitmap {
        val bitmap = Bitmap.createBitmap(
            (ancho * densidad).toInt().coerceAtLeast(1), (alto * densidad).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888,
        )
        dibujar(Canvas(bitmap), modelo, ancho, alto, ESQUINA)
        return bitmap
    }

    fun dibujar(lienzo: Canvas, modelo: ModeloDelWidget, ancho: Float, alto: Float, esquina: Float) {
        lienzo.save()
        lienzo.scale(densidad, densidad)
        relleno.color = superficie
        lienzo.drawRoundRect(RectF(0f, 0f, ancho, alto), esquina, esquina, relleno)
        val interior = RectF(MARGEN, MARGEN, ancho - MARGEN, alto - MARGEN)
        when (Disposicion.de(ancho, alto, modelo.distribucion)) {
            Disposicion.UN_DATO -> panel(lienzo, panelDe(modelo.dato, modelo), modelo, interior)
            Disposicion.COLUMNAS -> todos(lienzo, modelo, interior, enColumnas = true)
            Disposicion.FILAS -> todos(lienzo, modelo, interior, enColumnas = false)
        }
        lienzo.restore()
    }

    private fun todos(lienzo: Canvas, modelo: ModeloDelWidget, zona: RectF, enColumnas: Boolean) {
        val paneles = RectF(zona)
        if (zona.height() >= ALTO_PARA_ENCABEZADO) {
            val alto = (zona.height() * 0.09f).coerceIn(14f, 30f)
            encabezado(lienzo, modelo, RectF(zona.left + 4, zona.top, zona.right - 4, zona.top + alto))
            paneles.top += alto + SEPARACION
        }
        val cuantos = Dato.entries.size
        val ancho = if (enColumnas) (paneles.width() - SEPARACION * (cuantos - 1)) / cuantos else paneles.width()
        val alto = if (enColumnas) paneles.height() else (paneles.height() - SEPARACION * (cuantos - 1)) / cuantos
        Dato.entries.forEachIndexed { i, dato ->
            val x = if (enColumnas) paneles.left + i * (ancho + SEPARACION) else paneles.left
            val y = if (enColumnas) paneles.top else paneles.top + i * (alto + SEPARACION)
            panel(lienzo, panelDe(dato, modelo), modelo, RectF(x, y, x + ancho, y + alto))
        }
    }

    private fun encabezado(lienzo: Canvas, modelo: ModeloDelWidget, zona: RectF) {
        val corte = zona.left + zona.width() * PARTE_DEL_NOMBRE
        texto(lienzo, modelo.pc ?: "La Fuerza", RectF(zona.left, zona.top, corte, zona.bottom), tinta)
        texto(lienzo, modelo.estado, RectF(corte + SEPARACION, zona.top, zona.right, zona.bottom), tintaTenue, derecha = true)
    }

    private fun panel(lienzo: Canvas, panel: Panel, modelo: ModeloDelWidget, zona: RectF) {
        val lado = minOf(zona.width(), zona.height())
        val esquina = minOf(ESQUINA, lado * 0.2f)
        lienzo.save()
        lienzo.clipPath(Path().apply { addRoundRect(zona, esquina, esquina, Path.Direction.CW) })
        relleno.color = noche
        lienzo.drawRect(zona, relleno)
        for (serie in panel.series) historia(lienzo, serie, modelo, zona)
        lienzo.restore()

        val borde = (lado * 0.08f).coerceIn(4f, 16f)
        val libre = RectF(zona.left + borde, zona.top + borde, zona.right - borde, zona.bottom - borde)
        if (panel.conBarra) {
            val grosor = (zona.height() * 0.09f).coerceIn(4f, 22f)
            barra(lienzo, panel, RectF(libre.left, libre.bottom - grosor, libre.right, libre.bottom))
            libre.bottom -= grosor + borde / 2
        }
        // En un panel apaisado la etiqueta va al lado, para no quitarle alto al número.
        if (zona.width() > zona.height() * APAISADO) {
            val corte = libre.left + libre.width() * PARTE_DE_LA_ETIQUETA
            texto(lienzo, panel.etiqueta, RectF(libre.left, libre.top, corte - borde, libre.bottom), panel.color)
            libre.left = corte
        } else {
            val alto = (zona.height() * 0.17f).coerceIn(10f, 44f)
            texto(lienzo, panel.etiqueta, RectF(libre.left, libre.top, libre.right, libre.top + alto), panel.color)
            libre.top += alto
        }
        numeros(lienzo, panel.valores, libre)
    }

    private fun barra(lienzo: Canvas, panel: Panel, zona: RectF) {
        val radio = zona.height() / 2
        relleno.color = superficie
        lienzo.drawRoundRect(zona, radio, radio, relleno)
        val nivel = panel.nivel ?: return
        val hasta = zona.left + maxOf(zona.height(), zona.width() * nivel)
        relleno.color = panel.color
        lienzo.drawRoundRect(RectF(zona.left, zona.top, hasta, zona.bottom), radio, radio, relleno)
    }

    /** El último minuto, tenue: se ve la tendencia sin estorbar al número. */
    private fun historia(lienzo: Canvas, serie: Serie, modelo: ModeloDelWidget, zona: RectF) {
        relleno.color = serie.color and SIN_ALFA or ALFA_DEL_AREA
        for (tramo in Grafica.tramos(modelo.lecturas, serie.escala, serie.valor)) {
            val camino = Path()
            camino.moveTo(zona.left + tramo.first().x * zona.width(), zona.bottom)
            tramo.forEach { camino.lineTo(zona.left + it.x * zona.width(), zona.bottom - it.y * zona.height()) }
            camino.lineTo(zona.left + tramo.last().x * zona.width(), zona.bottom)
            camino.close()
            lienzo.drawPath(camino, relleno)
        }
    }

    /** Todos al mismo tamaño: el mayor con el que caben. */
    private fun numeros(lienzo: Canvas, valores: List<Valor>, zona: RectF) {
        letra.typeface = LETRA_DE_NUMEROS
        val alto = zona.height() / valores.size
        val anchoDeUno = valores.maxOf { medir(it.molde, 100f) + anchoDeUnidad(it, 100f) } / 100f
        val tamano = minOf(alto * ALTO_DE_CIFRA, zona.width() / anchoDeUno)
        valores.forEachIndexed { i, valor ->
            val ancho = medir(valor.numero, tamano)
            val x = zona.centerX() - (ancho + anchoDeUnidad(valor, tamano)) / 2
            val base = zona.top + alto * (i + 0.5f) + tamano * MEDIA_CIFRA
            letra.color = valor.color
            letra.textSize = tamano
            lienzo.drawText(valor.numero, x, base, letra)
            letra.textSize = tamano * UNIDAD
            lienzo.drawText(valor.unidad, x + ancho + tamano * HUECO, base, letra)
        }
    }

    private fun anchoDeUnidad(valor: Valor, tamano: Float): Float =
        if (valor.unidad.isEmpty()) 0f else medir(valor.unidad, tamano * UNIDAD) + tamano * HUECO

    private fun medir(texto: String, tamano: Float): Float {
        letra.textSize = tamano
        return letra.measureText(texto)
    }

    private fun panelDe(dato: Dato, modelo: ModeloDelWidget): Panel {
        val medida = modelo.medida
        return when (dato) {
            Dato.CPU -> porcentaje("CPU", primario, medida.cpu) { it.medida.cpu }
            Dato.RAM -> porcentaje("RAM", Paleta.VERDE, medida.ram) { it.medida.ram }
            Dato.RED -> {
                val escala = Red.escala(modelo.lecturas.flatMap { listOf(it.medida.bajada, it.medida.subida) })
                val idioma = Locale.getDefault()
                Panel(
                    "RED", Paleta.CELESTE,
                    listOf(
                        Valor("↓", Formatos.velocidad(medida.bajada, idioma), Paleta.CELESTE),
                        Valor("↑", Formatos.velocidad(medida.subida, idioma), Paleta.DORADO),
                    ),
                    listOf(Serie(Paleta.CELESTE, escala) { it.medida.bajada }, Serie(Paleta.DORADO, escala) { it.medida.subida }),
                    conBarra = false, nivel = null,
                )
            }
        }
    }

    private fun porcentaje(etiqueta: String, color: Int, valor: Int?, de: (Lectura) -> Int?): Panel {
        val colorUmbral = if ((valor ?: 0) >= 90) error else color
        return Panel(
            etiqueta, colorUmbral, listOf(Valor("", Formatos.porcentaje(valor), tinta)),
            listOf(Serie(colorUmbral, 100f) { de(it)?.toFloat() }),
            conBarra = true,
            nivel = valor?.let { it.coerceIn(0, 100) / 100f },
        )
    }

    /** Lo más grande que quepa en [zona], centrado en vertical. */
    private fun texto(lienzo: Canvas, texto: String, zona: RectF, color: Int, derecha: Boolean = false) {
        letra.typeface = Typeface.DEFAULT_BOLD
        letra.color = color
        val alto = zona.height() * 0.9f
        letra.textSize = minOf(alto, alto * zona.width() / medir(texto, alto))
        val x = if (derecha) zona.right - letra.measureText(texto) else zona.left
        lienzo.drawText(texto, x, zona.centerY() - (letra.ascent() + letra.descent()) / 2, letra)
    }

    private companion object {
        fun enOscuro(context: Context): Context {
            val config = Configuration(context.resources.configuration)
            config.uiMode = (config.uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or Configuration.UI_MODE_NIGHT_YES
            return context.createConfigurationContext(config)
        }

        const val ESQUINA = 18f
        const val MARGEN = 6f
        const val SEPARACION = 6f
        const val ALTO_PARA_ENCABEZADO = 98f
        const val APAISADO = 1.8f
        const val PARTE_DEL_NOMBRE = 0.6f
        const val PARTE_DE_LA_ETIQUETA = 0.24f

        /** Una cifra mide unas 0,71 veces el tamaño de la letra: así llena el alto y queda centrada. */
        const val ALTO_DE_CIFRA = 1.15f
        const val MEDIA_CIFRA = 0.355f
        const val UNIDAD = 0.42f
        const val HUECO = 0.05f
        const val SIN_ALFA = 0x00FFFFFF
        const val ALFA_DEL_AREA = 0x38000000

        /** Gruesa y estrecha: la que deja las cifras más grandes en el mismo ancho. */
        val LETRA_DE_NUMEROS: Typeface = Typeface.create("sans-serif-condensed", Typeface.BOLD)
    }
}
