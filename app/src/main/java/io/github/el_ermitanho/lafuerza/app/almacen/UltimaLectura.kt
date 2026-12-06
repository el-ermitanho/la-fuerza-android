package io.github.el_ermitanho.lafuerza.app.almacen

import io.github.el_ermitanho.lafuerza.app.casos.Consumo
import io.github.el_ermitanho.lafuerza.app.casos.Falla
import io.github.el_ermitanho.lafuerza.app.casos.Medicion
import io.github.el_ermitanho.lafuerza.app.dominio.Porcentaje
import io.github.el_ermitanho.lafuerza.app.dominio.Ritmo
import java.time.Instant

/** La última medición guardada y, si la última consulta falló pero se conservó el consumo anterior, por qué. */
data class UltimaLectura(val medicion: Medicion, val fallaReciente: Falla? = null)

interface RepositorioDeLecturas {
    fun leer(): UltimaLectura?
    fun guardar(lectura: UltimaLectura)
}

/** Decide qué guardar: si la consulta falló por algo pasajero, se deja el consumo anterior de la misma semana. */
object CombinadorDeLecturas {
    private val FALLAS_PASAJERAS = setOf(Falla.LIMITE_DE_PETICIONES, Falla.SIN_CONEXION, Falla.SERVIDOR)

    fun combinar(anterior: UltimaLectura?, nueva: Medicion): UltimaLectura {
        val consumo = nueva.consumo
        val previo = anterior?.medicion
        val sePuedeConservar = consumo is Consumo.NoDisponible &&
            consumo.falla in FALLAS_PASAJERAS &&
            previo?.consumo is Consumo.Medido &&
            previo.reinicio == nueva.reinicio
        return if (sePuedeConservar) {
            UltimaLectura(nueva.copy(consumo = previo!!.consumo), (consumo as Consumo.NoDisponible).falla)
        } else {
            UltimaLectura(nueva)
        }
    }
}

/** Texto clave-valor de una lectura. Pura. Sin datos sensibles. Dato corrupto → null. */
object CodificadorDeLectura {
    const val TIEMPO = "tiempo"
    const val REINICIO = "reinicio"
    const val MEDIDO_EN = "medido_en"
    const val TOKENS = "tokens"
    const val PORCENTAJE = "porcentaje"
    const val RITMO = "ritmo"
    const val FALLA = "falla"
    const val FALLA_RECIENTE = "falla_reciente"
    private const val BASE_PORCENTAJE = 100.0

    fun codificar(lectura: UltimaLectura): Map<String, String> = buildMap {
        val m = lectura.medicion
        put(TIEMPO, m.tiempo.valor.toString())
        put(REINICIO, m.reinicio.toEpochMilli().toString())
        put(MEDIDO_EN, m.medidoEn.toEpochMilli().toString())
        putAll(codificarConsumo(m.consumo))
        lectura.fallaReciente?.let { put(FALLA_RECIENTE, it.name) }
    }

    fun decodificar(datos: Map<String, String>): UltimaLectura? = siEsValido {
        val medicion = Medicion(
            tiempo = porcentaje(datos.getValue(TIEMPO)),
            consumo = decodificarConsumo(datos),
            reinicio = Instant.ofEpochMilli(datos.getValue(REINICIO).toLong()),
            medidoEn = Instant.ofEpochMilli(datos.getValue(MEDIDO_EN).toLong()),
        )
        UltimaLectura(medicion, datos[FALLA_RECIENTE]?.let { Falla.valueOf(it) })
    }

    private fun codificarConsumo(consumo: Consumo): Map<String, String> = when (consumo) {
        is Consumo.NoDisponible -> mapOf(FALLA to consumo.falla.name)
        is Consumo.Medido -> buildMap {
            put(TOKENS, consumo.tokens.toString())
            consumo.porcentaje?.let { put(PORCENTAJE, it.valor.toString()) }
            consumo.ritmo?.let { put(RITMO, it.name) }
        }
    }

    private fun decodificarConsumo(datos: Map<String, String>): Consumo {
        datos[FALLA]?.let { return Consumo.NoDisponible(Falla.valueOf(it)) }
        return Consumo.Medido(
            tokens = datos.getValue(TOKENS).toLong().also { require(it >= 0) },
            porcentaje = datos[PORCENTAJE]?.let { porcentaje(it) },
            ritmo = datos[RITMO]?.let { Ritmo.valueOf(it) },
        )
    }

    private fun porcentaje(texto: String): Porcentaje = Porcentaje.de(texto.toDouble(), BASE_PORCENTAJE)
}
