package io.github.el_ermitanho.lafuerza.app.red

import android.annotation.SuppressLint
import java.security.MessageDigest
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocketFactory
import javax.net.ssl.X509TrustManager

/**
 * Acepta un solo certificado: el que tiene esta huella SHA-256, que llegó en el código de emparejamiento. Es más
 * estricto que la lista de autoridades del sistema, que además no conoce el certificado propio del PC.
 */
@SuppressLint("CustomX509TrustManager")
internal class CertificadoFijado(private val huella: String) : X509TrustManager {
    override fun checkServerTrusted(cadena: Array<out X509Certificate>?, tipo: String?) {
        val certificado = cadena?.firstOrNull() ?: throw CertificateException("sin certificado")
        if (huellaDe(certificado.encoded) != huella) throw CertificateException("no es el PC emparejado")
    }

    override fun checkClientTrusted(cadena: Array<out X509Certificate>?, tipo: String?) =
        throw CertificateException("la app no es un servidor")

    override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()

    companion object {
        fun fabrica(huella: String): SSLSocketFactory =
            SSLContext.getInstance("TLS").apply { init(null, arrayOf(CertificadoFijado(huella)), null) }.socketFactory

        internal fun huellaDe(certificado: ByteArray): String =
            MessageDigest.getInstance("SHA-256").digest(certificado).joinToString("") { "%02x".format(it) }
    }
}
