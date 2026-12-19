package io.github.el_ermitanho.lafuerza.app.red

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.security.cert.CertificateException
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.util.Base64

class CertificadoFijadoTest {
    /** Creado con pc/preparar.py para esta prueba; su llave ya no existe. */
    private val certificado = CertificateFactory.getInstance("X.509")
        .generateCertificate(Base64.getDecoder().decode(CERTIFICADO).inputStream()) as X509Certificate

    @Test fun `la huella es la misma que calcula el PC`() = assertEquals(HUELLA, CertificadoFijado.huellaDe(certificado.encoded))

    @Test fun `acepta solo el certificado emparejado`() {
        CertificadoFijado(HUELLA).checkServerTrusted(arrayOf(certificado), "ECDHE_ECDSA")
        assertThrows(CertificateException::class.java) {
            CertificadoFijado("00".repeat(32)).checkServerTrusted(arrayOf(certificado), "ECDHE_ECDSA")
        }
    }

    @Test fun `sin certificado no acepta a nadie`() {
        assertThrows(CertificateException::class.java) { CertificadoFijado(HUELLA).checkServerTrusted(emptyArray(), "x") }
        assertThrows(CertificateException::class.java) { CertificadoFijado(HUELLA).checkServerTrusted(null, "x") }
        assertThrows(CertificateException::class.java) { CertificadoFijado(HUELLA).checkClientTrusted(arrayOf(certificado), "x") }
    }

    private companion object {
        const val HUELLA = "54066746e1b4c058166c50a60bbd933dfef6a63582e347a561e189cf0b5694cc"
        const val CERTIFICADO = "MIIBKDCBzqADAgECAhQgFHZS1l/Pn+uGIQBJadPjbEsBIjAKBggqhkjOPQQDAjAUMRIwEAYDVQQDDAlMYSBGdWVyemEwHhcNMjYxMjE4MTgxMzUxWhcNMzYxMjE2MTgxMzUxWjAUMRIwEAYDVQQDDAlMYSBGdWVyemEwWTATBgcqhkjOPQIBBggqhkjOPQMBBwNCAAT2YZOjoMCD1aa1hV/7lS+/t0yvwNslbHp8jC07kxI72Kows/WiQtYYeN0uqH4Anb9tD9hEVHqNrIuN8HljHMf/MAoGCCqGSM49BAMCA0kAMEYCIQD4ixZrFwx1/AaEL2MYPxqqnlwuD+NzhoGKrEWU+UsNUQIhAMGggWoq86xY12VKcxH+IOcYKCHSmZwWFljGf0hojdNt"
    }
}
