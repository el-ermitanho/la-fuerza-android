package io.github.el_ermitanho.lafuerza.monitor

import java.util.Locale
import kotlin.math.roundToInt

object Formatos {
    const val NO_MEDIBLE = "--"
    private const val KB = 1024f
    private const val MB = KB * KB

    fun porcentaje(valor: Int?): String = if (valor == null) NO_MEDIBLE else "$valor%"

    /** Cambia de unidad según el número ya redondeado, para no mostrar «1024 B/s». */
    fun velocidad(bytesPorSegundo: Float?, idioma: Locale): String {
        if (bytesPorSegundo == null) return NO_MEDIBLE
        val bytes = bytesPorSegundo.roundToInt()
        if (bytes < KB) return "$bytes B/s"
        val kb = (bytesPorSegundo / KB).roundToInt()
        if (kb < KB) return "$kb KB/s"
        return String.format(idioma, "%.1f MB/s", bytesPorSegundo / MB)
    }

    /** El número y su unidad por separado, para dibujar el número más grande. Sin unidad si no se pudo medir. */
    fun partes(texto: String): Pair<String, String> {
        val corte = texto.indexOfFirst { it == '%' || it == ' ' }
        return if (corte < 0) texto to "" else texto.take(corte) to texto.drop(corte).trim()
    }
}
