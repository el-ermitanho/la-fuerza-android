package io.github.el_ermitanho.lafuerza.app.red

import android.os.SystemClock
import android.util.Base64
import io.github.el_ermitanho.lafuerza.monitor.LectorDeGlances
import io.github.el_ermitanho.lafuerza.monitor.Medida
import io.github.el_ermitanho.lafuerza.monitor.Pc
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.Proxy
import java.net.URL
import java.util.concurrent.ConcurrentHashMap
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLSocketFactory

sealed interface Respuesta {
    data class Medido(val medida: Medida, val direccion: String) : Respuesta

    /** Es el PC, pero la clave ya no vale: se emparejó otra vez con otro código. */
    data object ClaveRechazada : Respuesta
    data object SinRespuesta : Respuesta
}

/** Pregunta a un PC emparejado. Solo GET, solo HTTPS y solo a quien tenga el certificado del emparejamiento. */
object ClienteDelPc {
    private const val RUTA = "/api/5/all"
    private const val USUARIO = "glances"
    private const val MAX_CUERPO = 64 * 1024
    private const val ESPERA_PARA_CONECTAR_MS = 1_000
    private const val ESPERA_PARA_LEER_MS = 2_000
    private const val LIMITE_MS = 4_000L

    /** Una por certificado, para reutilizar la sesión TLS entre consultas. */
    private val fabricas = ConcurrentHashMap<String, SSLSocketFactory>()

    /** Prueba sus direcciones en orden, hasta que una responda o se acabe el tiempo. */
    fun preguntar(pc: Pc): Respuesta {
        val limite = SystemClock.elapsedRealtime() + LIMITE_MS
        for (direccion in pc.direcciones) {
            if (SystemClock.elapsedRealtime() >= limite) break
            val respuesta = preguntar(pc, direccion)
            if (respuesta != Respuesta.SinRespuesta) return respuesta
        }
        return Respuesta.SinRespuesta
    }

    fun preguntar(pc: Pc, direccion: String): Respuesta =
        try {
            consultar(pc, direccion)
        } catch (e: IOException) {
            Respuesta.SinRespuesta // Apagado, en otra red, o no es nuestro PC (otro certificado).
        }

    private fun consultar(pc: Pc, direccion: String): Respuesta {
        // Sin proxy: el PC está en la misma red, y un proxy del wifi no tiene por qué ver la conexión.
        val conexion = URL("https", direccion, pc.puerto, RUTA).openConnection(Proxy.NO_PROXY) as HttpsURLConnection
        try {
            conexion.sslSocketFactory = fabricas.getOrPut(pc.huella) { CertificadoFijado.fabrica(pc.huella) }
            // El nombre no importa (la dirección cambia): la identidad ya la comprueba CertificadoFijado.
            conexion.setHostnameVerifier { _, _ -> true }
            conexion.instanceFollowRedirects = false
            conexion.connectTimeout = ESPERA_PARA_CONECTAR_MS
            conexion.readTimeout = ESPERA_PARA_LEER_MS
            conexion.setRequestProperty("Authorization", autorizacion(pc))
            return when (conexion.responseCode) {
                HttpURLConnection.HTTP_OK -> LectorDeGlances.leer(leerHasta(conexion.inputStream, MAX_CUERPO))
                    ?.let { Respuesta.Medido(it, direccion) } ?: Respuesta.SinRespuesta
                HttpURLConnection.HTTP_UNAUTHORIZED -> Respuesta.ClaveRechazada
                else -> Respuesta.SinRespuesta
            }
        } finally {
            conexion.disconnect()
        }
    }

    private fun autorizacion(pc: Pc) =
        "Basic " + Base64.encodeToString("$USUARIO:${pc.clave}".toByteArray(), Base64.NO_WRAP)
}

/** Todo [entrada] como UTF-8. Lanza [IOException] si pasa de [maximo] bytes. */
internal fun leerHasta(entrada: InputStream, maximo: Int): String = entrada.use { flujo ->
    val salida = ByteArrayOutputStream()
    val bloque = ByteArray(8_192)
    while (true) {
        val leidos = flujo.read(bloque)
        if (leidos < 0) break
        salida.write(bloque, 0, leidos)
        if (salida.size() > maximo) throw IOException("respuesta demasiado grande")
    }
    salida.toString(Charsets.UTF_8.name())
}
