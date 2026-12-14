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

/** Franjas de color del fondo del arco (no confundir con el huso horario). */
enum class Franja { VERDE, AMBAR, ROJO }

/** Tramo de fondo del arco, de [desde] a [hasta] por ciento, ya en grados de Canvas. */
data class FranjaDelArco(val franja: Franja, val desde: Int, val hasta: Int, val inicio: Float, val barrido: Float)

/** Por debajo de 100 dp de diámetro las etiquetas de la escala se reducen a 0 y 100. */
enum class Escala { NORMAL, PEQUENA }

/** El fondo sobre el que se dibuja (tema claro u oscuro del sistema). */
enum class Fondo { CLARO, OSCURO }

/** Cómo terminan los extremos del tramo recorrido. */
enum class Extremo { REDONDO, RECTO }

/** El tramo recorrido (0 → consumo) en grados de Canvas, ya compensado para que los extremos redondos no se salgan. */
data class TramoDelArco(val inicio: Float, val barrido: Float, val extremo: Extremo)

/** Tamaños del número y de la línea de debajo; [segundaLineaSp] es null si no cabe sin tapar la aguja. */
data class TextosDelCentro(val numeroSp: Float, val segundaLineaSp: Float?)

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

    /**
     * RemoteViews tiene un tope por transacción (≈ 1 MB) y SizeMode.Exact manda dos bitmaps (vertical y
     * apaisado): 300 × 300 ARGB ≈ 352 KiB cada uno, lejos de TransactionTooLargeException.
     */
    const val LADO_MAXIMO_PX = 300
    const val LADO_MINIMO_PX = 16
    private const val NUMERO_POR_DP = 0.16f

    /** Por debajo de este diámetro el número va solo, más grande en proporción, y sin segunda línea. */
    const val DIAMETRO_CON_SEGUNDA_LINEA_DP = 70f
    private const val NUMERO_SOLO_POR_DP = 0.22f
    private const val SEGUNDA_LINEA_POR_NUMERO = 0.5f
    private const val SEGUNDA_LINEA_MINIMA_SP = 9f

    /** Por debajo de este diámetro solo 0 y 100 llevan número. */
    private const val DIAMETRO_PEQUENO_DP = 100f
    private const val PASO_MARCAS = 10
    private val MAYORES = setOf(0, 50, 100)
    private val CON_NUMERO_SI_ES_PEQUENO = setOf(0, 100)

    val FRANJAS: List<FranjaDelArco> = listOf(
        franja(Franja.VERDE, 0, 70),
        franja(Franja.AMBAR, 70, 90),
        franja(Franja.ROJO, 90, 100),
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

    fun marcas(escala: Escala): List<Marca> = (0..100 step PASO_MARCAS).map { p ->
        val conNumero = p in (if (escala == Escala.PEQUENA) CON_NUMERO_SI_ES_PEQUENO else MAYORES)
        Marca(p, anguloDe(p), p in MAYORES, if (conNumero) p.toString() else null)
    }

    fun escala(diametroDp: Float): Escala = if (diametroDp < DIAMETRO_PEQUENO_DP) Escala.PEQUENA else Escala.NORMAL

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

    /**
     * El número va en la abertura de abajo del arco. Con menos de [DIAMETRO_CON_SEGUNDA_LINEA_DP] no cabe una
     * segunda línea sin tapar la aguja: el número va solo y se escala al diámetro.
     */
    fun centro(diametroDp: Float): TextosDelCentro {
        if (diametroDp < DIAMETRO_CON_SEGUNDA_LINEA_DP) return TextosDelCentro(diametroDp * NUMERO_SOLO_POR_DP, null)
        val numero = diametroDp * NUMERO_POR_DP
        return TextosDelCentro(numero, maxOf(numero * SEGUNDA_LINEA_POR_NUMERO, SEGUNDA_LINEA_MINIMA_SP))
    }

    /**
     * Con extremos redondos, el trazo se pasa media anchura (grosor/2) por cada lado: se recorta ese ángulo
     * en los dos extremos para que no se salga del 0 % ni del 100 %. Si el tramo es más corto que eso, va recto.
     */
    fun tramoRecorrido(p: Porcentaje?, g: GeometriaDelVelocimetro): TramoDelArco? {
        val barrido = barrido(p)
        if (barrido <= 0f) return null
        val compensacion = Math.toDegrees((g.grosor / 2f / g.radio).toDouble()).toFloat()
        if (barrido < 2 * compensacion) return TramoDelArco(INICIO, barrido, Extremo.RECTO)
        return TramoDelArco(INICIO + compensacion, barrido - 2 * compensacion, Extremo.REDONDO)
    }

    private fun anguloDe(porcentaje: Int): Float = INICIO + BARRIDO_TOTAL * porcentaje / 100f

    private fun franja(franja: Franja, desde: Int, hasta: Int) =
        FranjaDelArco(franja, desde, hasta, anguloDe(desde), BARRIDO_TOTAL * (hasta - desde) / 100f)
}

/** Cómo se acomoda el widget según su tamaño. En el mínimo, solo el medidor y el número. */
enum class Disposicion {
    SOLO_MEDIDOR, TEXTOS_DEBAJO, TEXTOS_AL_LADO;

    fun diametroDp(anchoDp: Float, altoDp: Float): Float = when (this) {
        SOLO_MEDIDOR -> minOf(anchoDp, altoDp) - 2 * RELLENO_DP
        TEXTOS_AL_LADO -> minOf(altoDp, anchoDp * PARTE_DEL_MEDIDOR_AL_LADO) - 2 * RELLENO_DP
        TEXTOS_DEBAJO -> minOf(anchoDp - 2 * RELLENO_DP, altoDp - 2 * RELLENO_DP - ALTO_TEXTOS_DP)
    }.coerceAtLeast(0f)

    /** Cuántas líneas cortas de [TEXTO_SP] caben en la columna de textos. */
    fun lineasQueCaben(altoDp: Float): Int = when (this) {
        SOLO_MEDIDOR -> 0
        TEXTOS_DEBAJO -> (ALTO_TEXTOS_DP / ALTO_LINEA_DP).toInt()
        TEXTOS_AL_LADO -> ((altoDp - 2 * RELLENO_DP) / ALTO_LINEA_DP).toInt()
    }

    /** Ancho de la columna de textos: al lado, la otra mitad menos su margen; debajo, todo el ancho útil. */
    fun anchoDeTextosDp(anchoDp: Float): Float = when (this) {
        SOLO_MEDIDOR -> 0f
        TEXTOS_DEBAJO -> anchoDp - 2 * RELLENO_DP
        TEXTOS_AL_LADO -> anchoDp * (1 - PARTE_DEL_MEDIDOR_AL_LADO) - MARGEN_TEXTOS_AL_LADO_DP
    }

    companion object {
        const val RELLENO_DP = 8f
        const val MARGEN_TEXTOS_AL_LADO_DP = 8f
        const val PARTE_DEL_MEDIDOR_AL_LADO = 0.5f

        /** Tamaño de las líneas cortas (≤ [Textos.MAX_CARACTERES_LINEA] caracteres) y alto de cada una. */
        const val TEXTO_SP = 10f
        const val ALTO_LINEA_DP = 12f

        /** Hasta cuatro líneas cortas bajo el medidor. */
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
    fun franja(f: Franja): Int = when (f) {
        Franja.VERDE -> verde
        Franja.AMBAR -> ambar
        Franja.ROJO -> rojo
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

    fun de(tono: Tono, fondo: Fondo): ColoresDelVelocimetro {
        val atenuado = tono == Tono.ATENUADO
        return if (fondo == Fondo.OSCURO) {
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
