package io.github.el_ermitanho.lafuerza.app.registro

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * La parte pura del [Registro]: arma las líneas, tapa los secretos y compone el texto de «Enviar registro».
 * Sin Android ni archivos, para probarla en la JVM.
 */
object FormatoDeRegistro {
    const val MAX_VALOR = 300

    /** Del logcat solo va el final; el resto del espacio es para el registro. */
    const val MAX_LOGCAT = 12_000

    /** Aunque el logcat y la cabecera sean enormes, siempre van al menos estos caracteres del registro. */
    const val ESPACIO_MINIMO = 5_000

    private val formatoHora = ThreadLocal.withInitial { SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US) }
    private val clavesSecretas = Regex("clave|key|token|pass|contrase|secret|pat\\b|authorization", RegexOption.IGNORE_CASE)

    /**
     * Valores que parecen secretos aunque la clave no lo diga (auditoría del 3 dic 2026): PAT de Azure
     * (52 caracteres base32 o 84 alfanuméricos), encabezados Basic/Bearer, llaves de Google (AIza…),
     * códigos de emparejamiento (LF1.…), claves de Anthropic (sk-ant-…) y tokens de GitHub (github_pat_…, ghp_/gho_/ghs_/ghu_/ghr_…).
     * Los que tienen prefijo propio se tapan estén donde estén (sin `\b`): `x_github_pat_…` también.
     */
    private val valoresSecretos = Regex(
        "\\b[a-z2-7]{52}\\b|\\b[A-Za-z0-9]{84}\\b|(?i:\\b(?:basic|bearer)\\s+)[A-Za-z0-9+/=._~-]{16,}" +
            "|AIza[0-9A-Za-z_-]{20,}|LF1\\.[0-9A-Za-z_-]{8,}|sk-ant-[0-9A-Za-z_-]{8,}|github_pat_[0-9A-Za-z_]{20,}|gh[pousr]_[0-9A-Za-z]{20,}",
    )

    /** Reemplaza por *** lo que parezca un token dentro de un texto. */
    fun ocultarSecretos(texto: String): String = valoresSecretos.replace(texto, "***")

    /** `2026-11-15 14:40:12.345 | ACCION | fase | clave=valor | …`, sin secretos y con los valores largos cortados. */
    fun linea(momento: Long, accion: String, fase: String, datos: List<Pair<String, Any?>>): String {
        val sb = StringBuilder()
        sb.append(formatoHora.get()!!.format(Date(momento))).append(" | ").append(limpiar(accion)).append(" | ").append(limpiar(fase))
        for ((clave, valor) in datos) {
            val texto = valor?.let { textoDe(clave, it) }
            if (texto.isNullOrEmpty()) continue
            sb.append(" | ").append(limpiar(clave)).append('=').append(limpiar(cortar(texto)))
        }
        return sb.toString()
    }

    /** El valor como texto: *** si la clave suena a secreto, números con coma y dos decimales, y nada que parezca un token. */
    fun textoDe(clave: String, valor: Any): String = when {
        clavesSecretas.containsMatchIn(clave) -> "***"
        valor is Double -> numero(valor)
        valor is Float -> numero(valor.toDouble())
        valor is Collection<*> -> ocultarSecretos(valor.joinToString(" "))
        else -> ocultarSecretos(valor.toString())
    }

    /** Más de [MAX_VALOR] caracteres: se corta y se anota el largo original. */
    fun cortar(texto: String): String =
        if (texto.length > MAX_VALOR) texto.take(MAX_VALOR) + "…(${texto.length})" else texto

    /** Una línea no puede tener saltos ni el separador « | ». */
    fun limpiar(texto: String): String = texto.replace("\r", " ").replace("\n", " ⏎ ").replace(" | ", " / ")

    fun numero(valor: Double): String =
        if (valor.isNaN() || valor.isInfinite()) "?" else (Math.round(valor * 100) / 100.0).toString().replace('.', ',')

    fun cabecera(nombreApp: String, celular: String, android: String, carpeta: String?): String =
        "Registro de $nombreApp\nCelular: $celular · $android\nArchivos: ${carpeta ?: "(sin carpeta)"}\n\n"

    /**
     * Texto para compartir: la [cabecera], las líneas más recientes que quepan en [maxCaracteres] y el final del
     * [logcat] (ya tapado). [archivos] va del más reciente al más viejo; se leen solo los que hacen falta.
     */
    fun textoParaEnviar(cabecera: String, archivos: Sequence<List<String>>, logcat: String, maxCaracteres: Int): String {
        val log = ocultarSecretos(logcat)
        val pie = if (log.isBlank()) "" else "\n--- logcat de la app (últimas líneas) ---\n" + log.takeLast(MAX_LOGCAT)
        val espacio = (maxCaracteres - cabecera.length - pie.length).coerceAtLeast(ESPACIO_MINIMO)
        return cabecera + ultimasLineas(archivos, espacio).joinToString("\n") + pie
    }

    /** Las últimas líneas (en orden cronológico) que caben en [espacio] contando un salto por línea. */
    fun ultimasLineas(archivos: Sequence<List<String>>, espacio: Int): List<String> {
        val elegidas = ArrayDeque<String>()
        var total = 0
        for (lineas in archivos) {
            for (linea in lineas.asReversed()) {
                if (total + linea.length + 1 > espacio) return elegidas.toList()
                elegidas.addFirst(linea)
                total += linea.length + 1
            }
        }
        return elegidas.toList()
    }
}
