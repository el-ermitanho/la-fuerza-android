package io.github.el_ermitanho.lafuerza.app.widget

import io.github.el_ermitanho.lafuerza.app.dominio.Porcentaje
import io.github.el_ermitanho.lafuerza.app.ui.Paleta
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/** Un punto en coordenadas de Canvas (y crece hacia abajo). */
data class Punto(val x: Float, val y: Float)

/** Una marca de la escala. [etiqueta] es null si no lleva número. */
data class Marca(val porcentaje: Int, val angulo: Float, val mayor: Boolean, val etiqueta: String?)

enum class Zona { VERDE, AMBAR, ROJO }

/** Tramo de fondo del arco, de [desde] a [hasta] por ciento, ya en grados de Canvas. */
data class ZonaDelArco(val zona: Zona, val desde: Int, val hasta: Int, val inicio: Float, val barrido: Float)

/** Medidas del velocímetro en píxeles para un bitmap cuadrado de [lado]. */
data class GeometriaDelVelocimetro(
    val lado: Int,
    val centro: Float,
    val radio: Float,
    val grosor: Float,
    val largoAguja: Float,
    val anchoAguja: Float,
    val radioEje: Float,
    val referenciaInterior: Float,
    val referenciaExterior: Float,
    val anchoReferencia: Float,
    val marcaExterior: Float,
    val largoMarca: Float,
    val largoMarcaMayor: Float,
    val anchoMarca: Float,
    val tamanoEtiqueta: Float,
    val radioEtiqueta: Float,
)

/**
 * Cálculos puros del velocímetro (el dibujo con Canvas vive en [DibujoDelVelocimetro]).
 * Arco de 240° abierto abajo: de −210° (0 %) a +30° (100 %), en grados de Canvas (0° = derecha, sentido horario).
 */
object Velocimetro {
    const val INICIO = -210f
    const val BARRIDO_TOTAL = 240f

    /** RemoteViews tiene un tope de memoria para imágenes: 400 × 400 ARGB ≈ 640 KB. */
    const val LADO_MAXIMO_PX = 400
    const val LADO_MINIMO_PX = 16
    const val NUMERO_MINIMO_SP = 10f
    private const val NUMERO_POR_DP = 0.16f

    /** Por debajo de este diámetro solo 0 y 100 llevan número. */
    private const val DIAMETRO_PEQUENO_DP = 100f
    private const val PASO_MARCAS = 10
    private val MAYORES = setOf(0, 50, 100)
    private val CON_NUMERO_SI_ES_PEQUENO = setOf(0, 100)

    val ZONAS: List<ZonaDelArco> = listOf(
        zona(Zona.VERDE, 0, 70),
        zona(Zona.AMBAR, 70, 90),
        zona(Zona.ROJO, 90, 100),
    )

    /** Ángulo de Canvas para [p]; sin dato, el 0 %. Fuera de 0–100 se acota. */
    fun angulo(p: Porcentaje?): Float = INICIO + barrido(p)

    /** Grados del tramo recorrido (0 → [p]). */
    fun barrido(p: Porcentaje?): Float = (p?.fraccionVisible ?: 0f) * BARRIDO_TOTAL

    /** El punto a [radio] del centro en la dirección [anguloGrados]. */
    fun punta(anguloGrados: Float, centroX: Float, centroY: Float, radio: Float): Punto {
        val rad = Math.toRadians(anguloGrados.toDouble())
        return Punto(centroX + radio * cos(rad).toFloat(), centroY + radio * sin(rad).toFloat())
    }

    fun marcas(pequeno: Boolean): List<Marca> = (0..100 step PASO_MARCAS).map { p ->
        val conNumero = if (pequeno) p in CON_NUMERO_SI_ES_PEQUENO else p in MAYORES
        Marca(p, anguloDe(p), p in MAYORES, if (conNumero) p.toString() else null)
    }

    fun esPequeno(diametroDp: Float): Boolean = diametroDp < DIAMETRO_PEQUENO_DP

    fun ladoEnPixeles(diametroDp: Float, densidad: Float): Int =
        (diametroDp * densidad).roundToInt().coerceIn(LADO_MINIMO_PX, LADO_MAXIMO_PX)

    fun geometria(lado: Int): GeometriaDelVelocimetro {
        val mitad = lado / 2f
        val grosor = lado * 0.09f
        val radio = mitad - grosor / 2f - lado * 0.04f
        val bordeInterior = radio - grosor / 2f
        val marcaExterior = bordeInterior - lado * 0.02f
        val largoMayor = lado * 0.06f
        val etiqueta = lado * 0.07f
        return GeometriaDelVelocimetro(
            lado = lado,
            centro = mitad,
            radio = radio,
            grosor = grosor,
            largoAguja = bordeInterior - lado * 0.08f,
            anchoAguja = lado * 0.025f,
            radioEje = lado * 0.045f,
            referenciaInterior = bordeInterior - lado * 0.03f,
            referenciaExterior = mitad - 1f,
            anchoReferencia = lado * 0.022f,
            marcaExterior = marcaExterior,
            largoMarca = lado * 0.03f,
            largoMarcaMayor = largoMayor,
            anchoMarca = lado * 0.012f,
            tamanoEtiqueta = etiqueta,
            radioEtiqueta = marcaExterior - largoMayor - etiqueta * 0.7f,
        )
    }

    fun tamanoNumeroSp(diametroDp: Float): Float = maxOf(NUMERO_MINIMO_SP, diametroDp * NUMERO_POR_DP)

    private fun anguloDe(porcentaje: Int): Float = INICIO + BARRIDO_TOTAL * porcentaje / 100f

    private fun zona(zona: Zona, desde: Int, hasta: Int) =
        ZonaDelArco(zona, desde, hasta, anguloDe(desde), BARRIDO_TOTAL * (hasta - desde) / 100f)
}

/** Cómo se acomoda el widget según su tamaño. En el mínimo, solo el medidor y el número. */
enum class Disposicion {
    SOLO_MEDIDOR, TEXTOS_DEBAJO, TEXTOS_AL_LADO;

    fun diametroDp(anchoDp: Float, altoDp: Float): Float = when (this) {
        SOLO_MEDIDOR -> minOf(anchoDp, altoDp) - 2 * RELLENO_DP
        TEXTOS_AL_LADO -> minOf(altoDp, anchoDp / 2) - 2 * RELLENO_DP
        TEXTOS_DEBAJO -> minOf(anchoDp - 2 * RELLENO_DP, altoDp - 2 * RELLENO_DP - ALTO_TEXTOS_DP)
    }.coerceAtLeast(0f)

    companion object {
        const val RELLENO_DP = 8f

        /** Hasta tres líneas pequeñas bajo el medidor. */
        const val ALTO_TEXTOS_DP = 48f
        private const val ALTO_PARA_TEXTOS_DEBAJO = 150f
        private const val ANCHO_MINIMO_TEXTOS_DEBAJO = 100f
        private const val ANCHO_PARA_TEXTOS_AL_LADO = 200f
        private const val PROPORCION_APAISADA = 1.5f

        fun de(anchoDp: Float, altoDp: Float): Disposicion = when {
            anchoDp >= ANCHO_PARA_TEXTOS_AL_LADO && anchoDp >= altoDp * PROPORCION_APAISADA -> TEXTOS_AL_LADO
            altoDp >= ALTO_PARA_TEXTOS_DEBAJO && anchoDp >= ANCHO_MINIMO_TEXTOS_DEBAJO -> TEXTOS_DEBAJO
            else -> SOLO_MEDIDOR
        }
    }
}

/** Colores ARGB del velocímetro. */
data class ColoresDelVelocimetro(
    /** Tramo recorrido (0 → consumo), según el ritmo. */
    val recorrido: Int,
    val verde: Int,
    val ambar: Int,
    val rojo: Int,
    val aguja: Int,
    val marcas: Int,
    /** Marca del tiempo transcurrido: «donde deberías ir». */
    val referencia: Int,
) {
    fun zona(z: Zona): Int = when (z) {
        Zona.VERDE -> verde
        Zona.AMBAR -> ambar
        Zona.ROJO -> rojo
    }
}

/** Paleta del velocímetro por tono, en claro y oscuro, a partir del duotono de los Arcanos. */
object PaletaDelVelocimetro {
    private val RECORRIDO_OSCURO = mapOf(
        Tono.HOLGADO to 0xFFF9D3BE.toInt(),
        Tono.PAREJO to Paleta.DURAZNO,
        Tono.ADELANTADO to 0xFFEE7B5E.toInt(),
        Tono.AGOTADO to 0xFFE0475B.toInt(),
        Tono.ATENUADO to 0xFF7D83A3.toInt(),
    )
    private val RECORRIDO_CLARO = mapOf(
        Tono.HOLGADO to 0xFF5A6699.toInt(),
        Tono.PAREJO to Paleta.AZUL_NOCHE,
        Tono.ADELANTADO to 0xFFD9694A.toInt(),
        Tono.AGOTADO to 0xFFC0344A.toInt(),
        Tono.ATENUADO to 0xFFA3A7BA.toInt(),
    )

    fun de(tono: Tono, oscuro: Boolean): ColoresDelVelocimetro {
        val atenuado = tono == Tono.ATENUADO
        return if (oscuro) {
            val gris = 0x407D83A3
            ColoresDelVelocimetro(
                recorrido = RECORRIDO_OSCURO.getValue(tono),
                verde = if (atenuado) gris else 0x5566BB6A,
                ambar = if (atenuado) gris else 0x55FFB74D,
                rojo = if (atenuado) gris else 0x55E57373,
                aguja = if (atenuado) 0xFF7D83A3.toInt() else 0xFFFBE9DF.toInt(),
                marcas = 0x99FBE9DF.toInt(),
                referencia = 0xFFFFFFFF.toInt(),
            )
        } else {
            val gris = 0x40A3A7BA
            ColoresDelVelocimetro(
                recorrido = RECORRIDO_CLARO.getValue(tono),
                verde = if (atenuado) gris else 0x4D2E7D32,
                ambar = if (atenuado) gris else 0x4DEF8F00,
                rojo = if (atenuado) gris else 0x4DC62828,
                aguja = if (atenuado) 0xFFA3A7BA.toInt() else Paleta.AZUL_NOCHE,
                marcas = 0x991F2A5C.toInt(),
                referencia = 0xFFD98A66.toInt(),
            )
        }
    }
}
