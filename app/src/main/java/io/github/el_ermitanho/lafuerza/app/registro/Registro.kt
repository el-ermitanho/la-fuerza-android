package io.github.el_ermitanho.lafuerza.app.registro

import android.content.Context
import android.os.Build
import android.os.Process
import java.io.File
import java.io.IOException
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

/**
 * Registro de la app: una línea por evento, un archivo por día, 14 días. Mismo formato en todas las apps
 * de los Arcanos, pensado para que lo lea una persona o Claude (claves en español, sin JSON):
 *
 *   2026-11-15 14:40:12.345 | APP | inicio | version=0.2.0 | celular=motorola edge 50 fusion | android=16 (API 36)
 *   2026-11-15 14:41:03.002 | GEMINI | error | tipo=IOException | mensaje=Se acabó el cupo | donde=Gemini.kt:88
 *   2026-11-15 14:41:09.871 | CIERRE | inesperado | tipo=IllegalStateException | mensaje=…   (y debajo la pila)
 *
 * Dónde queda: almacenamiento privado de la app (files/registros/registro-AAAA-MM-DD.txt), no el externo:
 * así ninguna otra app lo lee en Android 8-10 (pendiente de seguridad del 6 dic 2026).
 * Desde el celular: mantener presionado el ícono de la app → «Enviar registro».
 *
 * Nunca guarda claves, contraseñas ni tokens (se reemplazan por ***) y corta los textos largos.
 * Lo inicia solo [RegistroInicio] al abrir la app (también desde servicios), así que nunca falta.
 * La parte pura (líneas, secretos, texto para enviar) vive en [FormatoDeRegistro]; aquí solo archivos y Android.
 */
object Registro {
    const val DIAS = 14
    private const val MAX_DIA_BYTES = 2_000_000L
    private const val LINEAS_DE_PILA = 60
    private const val LINEAS_DE_LOGCAT_AL_CERRAR = 150
    private const val LINEAS_DE_LOGCAT_AL_ENVIAR = 200
    private const val MILIS_POR_DIA = 86_400_000L

    private val hilo = Executors.newSingleThreadExecutor { r -> Thread(r, "registro").apply { isDaemon = true } }
    private val formatoDia = ThreadLocal.withInitial { SimpleDateFormat("yyyy-MM-dd", Locale.US) }

    @Volatile private var carpeta: File? = null
    @Volatile var nombreApp: String = "app"
        private set

    /** Se llama una vez al arrancar el proceso. Instala el aviso de cierres inesperados. */
    @Synchronized
    fun iniciar(context: Context, nombre: String) {
        if (carpeta != null) return
        val c = context.applicationContext ?: context
        nombreApp = nombre
        carpeta = File(c.filesDir, "registros").apply { mkdirs() }
        hilo.execute { limpiarViejos() }

        val anterior = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { hiloFallo, e ->
            try {
                cierreInesperado(hiloFallo, e)
            } catch (fallo: Exception) {
                // El proceso ya está cayendo: anotar el cierre es lo de menos; que siga el manejador anterior.
            }
            anterior?.uncaughtException(hiloFallo, e)
        }

        val info = runCatching { c.packageManager.getPackageInfo(c.packageName, 0) }.getOrNull()
        evento(
            "APP", "inicio",
            "version" to info?.versionName,
            "celular" to "${Build.MANUFACTURER} ${Build.MODEL}",
            "android" to "${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
            "proceso" to Process.myPid(),
        )
    }

    /** Una acción o algo que pasó: `Registro.evento("RUTA", "calculada", "km" to 12.3, "paradas" to 4)`. */
    fun evento(accion: String, fase: String, vararg datos: Pair<String, Any?>) {
        escribir(FormatoDeRegistro.linea(System.currentTimeMillis(), accion, fase, datos.toList()))
    }

    /** Un error atrapado (la app siguió funcionando). */
    fun error(accion: String, e: Throwable?, vararg datos: Pair<String, Any?>) {
        val extra = if (e == null) emptyList() else listOf(
            "tipo" to e.javaClass.simpleName,
            "mensaje" to (e.message ?: e.cause?.message),
            "donde" to dondeFallo(e),
        )
        escribir(FormatoDeRegistro.linea(System.currentTimeMillis(), accion, "error", datos.toList() + extra))
    }

    /** Primera línea de la pila que es de la app (archivo:línea), para saber dónde pasó. */
    fun dondeFallo(e: Throwable): String? {
        val paquete = Registro::class.java.name.substringBeforeLast(".registro")
        val pila = generateSequence(e) { it.cause }.flatMap { it.stackTrace.asSequence() }
        val propio = pila.firstOrNull { it.className.startsWith(paquete) && !it.className.contains(".registro.") }
            ?: e.stackTrace.firstOrNull()
        return propio?.let { "${it.fileName}:${it.lineNumber} (${it.methodName})" }
    }

    private fun cierreInesperado(hiloFallo: Thread, e: Throwable) {
        val ahora = System.currentTimeMillis()
        val pila = StringWriter().also { e.printStackTrace(PrintWriter(it)) }.toString()
            .lines().take(LINEAS_DE_PILA).joinToString("\n") { "    $it" }
        val texto = buildString {
            append(FormatoDeRegistro.linea(ahora, "CIERRE", "inesperado", listOf(
                "hilo" to hiloFallo.name, "tipo" to e.javaClass.name, "mensaje" to e.message, "donde" to dondeFallo(e),
            ))).append('\n')
            append(pila).append('\n')
            val log = logcat(LINEAS_DE_LOGCAT_AL_CERRAR)
            if (log.isNotBlank()) append("    --- logcat de la app antes del cierre ---\n").append(log.lines().joinToString("\n") { "    $it" }).append('\n')
        }
        // Síncrono: el proceso está por morir.
        anotar { archivoDe(ahora)?.appendText(FormatoDeRegistro.ocultarSecretos(texto)) }
    }

    private fun escribir(linea: String) {
        val ahora = System.currentTimeMillis()
        hilo.execute {
            anotar {
                val f = archivoDe(ahora)
                if (f != null && f.length() < MAX_DIA_BYTES) f.appendText(linea + "\n")
            }
        }
    }

    /** El registro nunca tumba la app: si no se puede escribir (disco lleno, sin carpeta), se pierde la línea. */
    private inline fun anotar(escritura: () -> Unit) {
        try {
            escritura()
        } catch (e: IOException) {
            // Sin espacio o sin permiso: no hay dónde avisar.
        } catch (e: SecurityException) {
            // Igual.
        }
    }

    /** Últimas líneas del log de Android de esta app (Android solo deja leer las propias). */
    fun logcat(lineas: Int): String = runCatching {
        val p = ProcessBuilder("logcat", "-d", "-v", "time", "-t", lineas.toString()).redirectErrorStream(true).start()
        val salida = p.inputStream.bufferedReader().use { it.readText() }
        p.waitFor()
        salida.trim()
    }.getOrDefault("")

    /** Texto para compartir: el registro de los últimos días (lo más reciente) y el logcat de la app. */
    fun textoParaEnviar(maxCaracteres: Int = 60_000): String = FormatoDeRegistro.textoParaEnviar(
        cabecera = FormatoDeRegistro.cabecera(
            nombreApp,
            celular = "${Build.MANUFACTURER} ${Build.MODEL}",
            android = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
            carpeta = carpeta?.absolutePath,
        ),
        archivos = archivos().asSequence().map(::lineasDe), // del más reciente al más viejo
        logcat = logcat(LINEAS_DE_LOGCAT_AL_ENVIAR),
        maxCaracteres = maxCaracteres,
    )

    private fun lineasDe(archivo: File): List<String> =
        try {
            archivo.readLines()
        } catch (e: IOException) {
            emptyList()
        }

    fun archivos(): List<File> =
        carpeta?.listFiles { f -> f.name.startsWith("registro-") && f.name.endsWith(".txt") }
            ?.sortedByDescending { it.name } ?: emptyList()

    private fun archivoDe(momento: Long): File? {
        val dir = carpeta ?: return null
        return File(dir, "registro-" + formatoDia.get()!!.format(Date(momento)) + ".txt")
    }

    private fun limpiarViejos() {
        val limite = System.currentTimeMillis() - DIAS * MILIS_POR_DIA
        archivos().filter { it.lastModified() < limite }.forEach { it.delete() }
    }
}
