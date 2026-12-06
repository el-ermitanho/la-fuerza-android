package io.github.el_ermitanho.lafuerza.app.datos

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.URI
import javax.net.ssl.HttpsURLConnection

/** Lo que devuelve el servidor. [cuerpo] va vacío si el código no es 2xx. */
data class Respuesta(val codigo: Int, val cuerpo: String)

/** Un código de estado 2xx. */
fun esExito(codigo: Int): Boolean = codigo in 200..299

/** Un GET. Lanza [IOException] si no hay red, hay timeout o la respuesta es inaceptable. */
fun interface Transporte {
    fun get(url: String, cabeceras: Map<String, String>): Respuesta
}

/** Transporte real: solo https, sin redirecciones, con timeouts y tope de tamaño. */
class TransporteHttps : Transporte {

    override fun get(url: String, cabeceras: Map<String, String>): Respuesta {
        val direccion = URI(url).toURL()
        if (direccion.protocol != "https") throw IOException("solo se admite https")
        val conexion = direccion.openConnection() as HttpsURLConnection
        try {
            preparar(conexion, cabeceras)
            val codigo = conexion.responseCode
            val cuerpo = if (esExito(codigo)) leerHasta(conexion.inputStream, MAX_CUERPO) else ""
            return Respuesta(codigo, cuerpo)
        } finally {
            conexion.disconnect()
        }
    }

    private fun preparar(conexion: HttpsURLConnection, cabeceras: Map<String, String>) {
        conexion.requestMethod = "GET"
        conexion.instanceFollowRedirects = false
        conexion.connectTimeout = TIMEOUT_MS
        conexion.readTimeout = TIMEOUT_MS
        cabeceras.forEach { (nombre, valor) -> conexion.setRequestProperty(nombre, valor) }
    }

    companion object {
        const val TIMEOUT_MS = 15_000
        const val MAX_CUERPO = 2 * 1024 * 1024
    }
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
