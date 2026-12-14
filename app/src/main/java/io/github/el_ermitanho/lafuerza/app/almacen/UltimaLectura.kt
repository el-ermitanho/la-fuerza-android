package io.github.el_ermitanho.lafuerza.app.almacen

import io.github.el_ermitanho.lafuerza.app.casos.Falla
import io.github.el_ermitanho.lafuerza.app.casos.Uso
import io.github.el_ermitanho.lafuerza.app.dominio.DatoDeUso
import io.github.el_ermitanho.lafuerza.app.dominio.Porcentaje
import io.github.el_ermitanho.lafuerza.app.dominio.VentanaDeUso
import java.time.Instant

/**
 * El último `uso.json` leído (si hay uno que mostrar), la falla de la última consulta (si falló)
 * y cuándo se consultó. Lo que se ve se calcula al pintar, con la hora de ese momento.
 */
data class UltimaLectura(val dato: DatoDeUso?, val falla: Falla?, val consultadoEn: Instant)

interface RepositorioDeLecturas {
    fun leer(): UltimaLectura?
    fun guardar(lectura: UltimaLectura)
}

/**
 * Decide qué guardar. Si la consulta falló por algo pasajero, o porque `uso.json` vino malo (una fecha fuera
 * de rango o una versión nueva), se deja el dato anterior, marcado con la falla; con el tiempo pasa a «dato viejo».
 * Si falló el acceso (token, permisos, repositorio), se descarta: ya no se puede confiar en que sea de quien lo pidió.
 */
object CombinadorDeLecturas {
    private val FALLAS_QUE_CONSERVAN_EL_DATO = setOf(
        Falla.LIMITE_DE_PETICIONES, Falla.SIN_CONEXION, Falla.SERVIDOR,
        Falla.RESPUESTA_INVALIDA, Falla.FORMATO_NO_SOPORTADO,
    )

    fun combinar(anterior: UltimaLectura?, uso: Uso, ahora: Instant): UltimaLectura = when (uso) {
        is Uso.Leido -> UltimaLectura(uso.dato, null, ahora)
        is Uso.NoLeido -> {
            val conservado = anterior?.dato?.takeIf { uso.falla in FALLAS_QUE_CONSERVAN_EL_DATO }
            UltimaLectura(conservado, uso.falla, ahora)
        }
    }
}

/** Texto clave-valor de una lectura. Pura. Sin datos sensibles. Dato corrupto o del formato 0.1 → null. */
object CodificadorDeLectura {
    const val SEMANA_PORCENTAJE = "semana_porcentaje"
    const val SEMANA_REINICIA = "semana_reinicia"
    const val SESION_PORCENTAJE = "sesion_porcentaje"
    const val SESION_REINICIA = "sesion_reinicia"
    const val ACTUALIZADO = "actualizado"
    const val FALLA = "falla"
    const val CONSULTADO_EN = "consultado_en"

    fun codificar(l: UltimaLectura): Map<String, String> = buildMap {
        put(CONSULTADO_EN, l.consultadoEn.toEpochMilli().toString())
        l.falla?.let { put(FALLA, it.name) }
        l.dato?.let { dato ->
            put(ACTUALIZADO, dato.actualizado.toEpochMilli().toString())
            dato.semana?.let { putAll(ventana(it, SEMANA_PORCENTAJE, SEMANA_REINICIA)) }
            dato.sesion?.let { putAll(ventana(it, SESION_PORCENTAJE, SESION_REINICIA)) }
        }
    }

    fun decodificar(datos: Map<String, String>): UltimaLectura? = nullSiCorrupto {
        UltimaLectura(
            dato = datos[ACTUALIZADO]?.let { dato(it, datos) },
            falla = datos[FALLA]?.let { Falla.valueOf(it) },
            consultadoEn = instante(datos.getValue(CONSULTADO_EN)),
        )
    }

    private fun ventana(v: VentanaDeUso, porcentaje: String, reinicia: String) =
        mapOf(porcentaje to v.usado.valor.toString(), reinicia to v.reinicia.toEpochMilli().toString())

    private fun dato(actualizado: String, datos: Map<String, String>) = DatoDeUso(
        semana = ventana(datos, SEMANA_PORCENTAJE, SEMANA_REINICIA),
        sesion = ventana(datos, SESION_PORCENTAJE, SESION_REINICIA),
        actualizado = instante(actualizado),
    )

    /** Las dos claves o ninguna; una sola es dato corrupto. */
    private fun ventana(datos: Map<String, String>, porcentaje: String, reinicia: String): VentanaDeUso? {
        val p = datos[porcentaje]
        val r = datos[reinicia]
        if (p == null && r == null) return null
        return VentanaDeUso(Porcentaje.acotado(requireNotNull(p).toDouble()), instante(requireNotNull(r)))
    }

    private fun instante(texto: String): Instant = Instant.ofEpochMilli(texto.toLong())
}
