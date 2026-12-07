package io.github.el_ermitanho.lafuerza.app.widget

import io.github.el_ermitanho.lafuerza.app.almacen.UltimaLectura
import io.github.el_ermitanho.lafuerza.app.casos.Falla
import io.github.el_ermitanho.lafuerza.app.casos.Medicion
import io.github.el_ermitanho.lafuerza.app.casos.MedirUso
import io.github.el_ermitanho.lafuerza.app.dominio.Porcentaje
import io.github.el_ermitanho.lafuerza.app.dominio.Ritmo
import io.github.el_ermitanho.lafuerza.app.dominio.VentanaDeUso
import java.time.Duration
import java.time.Instant

/** Por qué no hay número, o qué advertencia lleva. Incluye una entrada por cada [Falla], con el mismo nombre. */
enum class Motivo {
    SIN_DATOS, SIN_SEMANA,
    SIN_TOKEN, SIN_REPOSITORIO, TOKEN_RECHAZADO, SIN_PERMISO, NO_ENCONTRADO,
    LIMITE_DE_PETICIONES, SIN_CONEXION, RESPUESTA_INVALIDA, FORMATO_NO_SOPORTADO, SERVIDOR,
}

/** Color del velocímetro: el ritmo, o atenuado si el dato es viejo o no hay dato. */
enum class Tono { HOLGADO, PAREJO, ADELANTADO, AGOTADO, ATENUADO }

/** Todo lo que el widget dibuja, ya decidido y sin depender de Android. */
data class ModeloWidget(
    /** Semana usada; null → «—». */
    val usado: Porcentaje?,
    /** Tiempo transcurrido de la semana. */
    val tiempo: Porcentaje?,
    val ritmo: Ritmo?,
    val tono: Tono,
    val motivo: Motivo?,
    val reinicia: Instant?,
    val actualizadoHace: Duration?,
    val viejo: Boolean,
    val reiniciada: Boolean,
    val sesion: VentanaDeUso?,
)

/** Convierte la última lectura en lo que se ve en [ahora]. Pura. */
object PresentadorWidget {
    private val VACIO = ModeloWidget(null, null, null, Tono.ATENUADO, Motivo.SIN_DATOS, null, null, false, false, null)

    fun presentar(lectura: UltimaLectura?, ahora: Instant): ModeloWidget {
        val dato = lectura?.dato
            ?: return VACIO.copy(motivo = lectura?.falla?.let(::motivoDe) ?: Motivo.SIN_DATOS)
        val m = MedirUso.medir(dato, ahora)
        val semana = m.semana
        return ModeloWidget(
            usado = semana?.usado,
            tiempo = semana?.tiempo,
            ritmo = semana?.ritmo,
            tono = tonoDe(m),
            motivo = lectura.falla?.let(::motivoDe) ?: Motivo.SIN_SEMANA.takeIf { semana == null },
            reinicia = semana?.reinicia,
            actualizadoHace = Duration.between(m.actualizado, ahora),
            viejo = m.viejo,
            reiniciada = semana?.reiniciada ?: false,
            sesion = m.sesion,
        )
    }

    private fun tonoDe(m: Medicion): Tono {
        val ritmo = m.semana?.ritmo
        if (ritmo == null || m.viejo) return Tono.ATENUADO
        return Tono.valueOf(ritmo.name)
    }

    private fun motivoDe(falla: Falla): Motivo = Motivo.valueOf(falla.name)
}
