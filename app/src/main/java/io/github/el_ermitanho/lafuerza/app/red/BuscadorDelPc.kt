package io.github.el_ermitanho.lafuerza.app.red

import io.github.el_ermitanho.lafuerza.monitor.Pc
import io.github.el_ermitanho.lafuerza.monitor.Subred
import java.io.IOException
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.Socket
import java.net.SocketException
import java.util.concurrent.Callable
import java.util.concurrent.Executors

/**
 * Encuentra un PC que cambió de dirección (pasa al reconectar el cable USB). Mira quién tiene abierto su puerto en la
 * red del wifi o del cable, y solo se queda con el que presente el certificado del emparejamiento.
 */
object BuscadorDelPc {
    private const val ESPERA_MS = 500
    private const val HILOS = 48

    /** Wifi, zona wifi, cable USB, Ethernet y Bluetooth. Nunca los datos móviles: ahí los vecinos son desconocidos. */
    private val REDES_LOCALES = Regex("(wlan|swlan|ap|softap|rndis|usb|ncm|eth|bt-pan)\\d*")

    fun buscar(pc: Pc): Respuesta {
        val abiertas = conPuertoAbierto(vecinos(), pc.puerto)
        return abiertas.asSequence().map { ClienteDelPc.preguntar(pc, it) }
            .firstOrNull { it != Respuesta.SinRespuesta } ?: Respuesta.SinRespuesta
    }

    private fun vecinos(): List<String> =
        try {
            NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
                .filter { it.isUp && REDES_LOCALES.matches(it.name) }
                .flatMap { it.interfaceAddresses }
                .filter { it.address is Inet4Address }
                .flatMap { Subred.vecinos(it.address.hostAddress.orEmpty(), it.networkPrefixLength.toInt()) }
                .distinct()
        } catch (e: SocketException) {
            emptyList()
        }

    private fun conPuertoAbierto(direcciones: List<String>, puerto: Int): List<String> {
        val hilos = Executors.newFixedThreadPool(HILOS)
        try {
            return hilos.invokeAll(direcciones.map { Callable { it.takeIf { responde(it, puerto) } } }).mapNotNull { it.get() }
        } finally {
            hilos.shutdown()
        }
    }

    private fun responde(direccion: String, puerto: Int): Boolean =
        try {
            Socket(java.net.Proxy.NO_PROXY).use { it.connect(InetSocketAddress(direccion, puerto), ESPERA_MS) }
            true
        } catch (e: IOException) {
            false
        }
}
