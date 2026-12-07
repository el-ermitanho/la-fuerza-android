package io.github.el_ermitanho.lafuerza.app.datos

import io.github.el_ermitanho.lafuerza.app.dominio.DatoDeUso
import io.github.el_ermitanho.lafuerza.app.dominio.Porcentaje
import io.github.el_ermitanho.lafuerza.app.dominio.VentanaDeUso
import java.time.Instant

/** `uso.json` no tiene la forma del contrato. El mensaje nunca incluye el contenido recibido. */
class UsoInvalido(motivo: String) : Exception(motivo)

/** `uso.json` trae una `version` distinta de la que entiende la app. */
class FormatoNoSoportado : Exception("versión no soportada")

/** Lee `uso.json` según docs/contrato-uso.md (versión 1). Puro, sin red ni Android. */
object LectorDeUso {
    const val VERSION = 1L
    const val MAX_BYTES = 4 * 1024

    /** 9999-12-31T23:59:59Z: más allá no es una fecha razonable. */
    const val MAX_SEGUNDOS = 253_402_300_799L

    /** @throws UsoInvalido o [FormatoNoSoportado]. */
    fun leer(cuerpo: String): DatoDeUso {
        if (cuerpo.toByteArray(Charsets.UTF_8).size > MAX_BYTES) throw UsoInvalido("demasiado grande")
        val raiz = comoMapa(parsear(cuerpo), "raíz")
        if (raiz["version"] != VERSION) throw FormatoNoSoportado()
        return DatoDeUso(
            semana = ventana(raiz["semana"], "semana"),
            sesion = ventana(raiz["sesion"], "sesion"),
            actualizado = instante(raiz["actualizado"], "actualizado"),
        )
    }

    private fun parsear(cuerpo: String): Any? =
        try {
            Json.parsear(cuerpo)
        } catch (e: JsonInvalido) {
            throw UsoInvalido("JSON roto")
        }

    /** Ausente o null: la ventana no vino. */
    private fun ventana(valor: Any?, donde: String): VentanaDeUso? {
        val mapa = valor?.let { comoMapa(it, donde) } ?: return null
        return VentanaDeUso(porcentaje(mapa["porcentaje"], donde), instante(mapa["reinicia"], "$donde.reinicia"))
    }

    private fun porcentaje(valor: Any?, donde: String): Porcentaje {
        val numero = (valor as? Number)?.toDouble() ?: throw UsoInvalido("$donde.porcentaje no es número")
        if (!numero.isFinite()) throw UsoInvalido("$donde.porcentaje no es finito")
        return Porcentaje.acotado(numero)
    }

    /** Segundos Unix enteros entre 0 y [MAX_SEGUNDOS]. */
    private fun instante(valor: Any?, donde: String): Instant {
        if (valor !is Long || valor < 0 || valor > MAX_SEGUNDOS) throw UsoInvalido("$donde inválido")
        return Instant.ofEpochSecond(valor)
    }

    private fun comoMapa(valor: Any?, donde: String): Map<String, Any?> {
        @Suppress("UNCHECKED_CAST")
        return (valor as? Map<String, Any?>) ?: throw UsoInvalido("$donde no es objeto")
    }
}
