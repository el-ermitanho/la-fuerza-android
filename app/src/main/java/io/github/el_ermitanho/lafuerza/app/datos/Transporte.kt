package io.github.el_ermitanho.lafuerza.app.datos

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.URI
import java.net.URISyntaxException
import java.net.URL
import javax.net.ssl.HttpsURLConnection

/**
 * Lo que devuelve el servidor. [cuerpo] va vacío si el código no es 2xx.
 * [cabeceras]: solo las que pidió quien creó el transporte, con el nombre en minúsculas.
 */
data class Respuesta(val codigo: Int, val cuerpo: String, val cabeceras: Map<String, String> = emptyMap())

/** Un código de estado 2xx. */
fun esExito(codigo: Int): Boolean = codigo in 200..299

/** Un GET. Lanza [IOException] si no hay red, hay timeout o la respuesta es inaceptable. */
fun interface Transporte {
    fun get(url: String, cabeceras: Map<String, String>): Respuesta
}

/**
 * Transporte real: solo https a [host], sin redirecciones, con timeouts y tope de tamaño.
 * Conserva de la respuesta solo las [cabecerasDeInteres].
 */
class TransporteHttps(
    private val host: String,
    private val maxCuerpo: Int,
    private val cabecerasDeInteres: List<String> = emptyList(),
) : Transporte {

    override fun get(url: String, cabeceras: Map<String, String>): Respuesta {
        val conexion = exigirUrlPermitida(url, host).openConnection() as HttpsURLConnection
        try {
            preparar(conexion, cabeceras)
            val codigo = conexion.responseCode
            val cuerpo = if (esExito(codigo)) leerHasta(conexion.inputStream, maxCuerpo) else ""
            return Respuesta(codigo, cuerpo, cabecerasDe(conexion))
        } finally {
            conexion.disconnect()
        }
    }

    private fun cabecerasDe(conexion: HttpsURLConnection): Map<String, String> =
        cabecerasDeInteres.mapNotNull { nombre -> conexion.getHeaderField(nombre)?.let { nombre.lowercase() to it } }.toMap()

    private fun preparar(conexion: HttpsURLConnection, cabeceras: Map<String, String>) {
        conexion.requestMethod = "GET"
        conexion.instanceFollowRedirects = false
        conexion.connectTimeout = TIMEOUT_MS
        conexion.readTimeout = TIMEOUT_MS
        cabeceras.forEach { (nombre, valor) -> conexion.setRequestProperty(nombre, valor) }
    }

    companion object {
        const val TIMEOUT_MS = 15_000
    }
}

/**
 * La URL como [URL] si es https a exactamente [host] (puerto por defecto, sin usuario).
 * Lanza [IOException] en cualquier otro caso: así ninguna petición sale a otro sitio.
 */
internal fun exigirUrlPermitida(url: String, host: String): URL {
    val uri = try {
        URI(url)
    } catch (e: URISyntaxException) {
        throw IOException("URL inválida")
    }
    val permitida = uri.scheme == "https" && uri.host == host && uri.port == -1 && uri.rawUserInfo == null
    if (!permitida) throw IOException("solo se admite https a $host")
    return uri.toURL()
}

/** Lee todo [entrada] como UTF-8. Lanza [IOException] si pasa de [maximo] bytes (justo en [maximo] aún pasa). */
internal fun leerHasta(entrada: InputStream, maximo: Int): String = entrada.use { flujo ->
    val salida = ByteArrayOutputStream()
    val bloque = ByteArray(8192)
    while (true) {
        val n = flujo.read(bloque)
        if (n < 0) break
        salida.write(bloque, 0, n)
        if (salida.size() > maximo) throw IOException("respuesta demasiado grande")
    }
    salida.toString(Charsets.UTF_8.name())
}
