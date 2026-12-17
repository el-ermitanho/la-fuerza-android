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

/** Por qué no hay número, o qué advertencia lleva. */
sealed interface Motivo {
    /** Todavía no hay ninguna lectura. */
    data object SinDatos : Motivo

    /** `uso.json` no trae la ventana semanal. */
    data object SinSemana : Motivo

    /** «Probar» comprobó que el repositorio de datos se puede leer sin token. */
    data object RepoPublico : Motivo

    /** La última consulta falló. */
    data class PorFalla(val falla: Falla) : Motivo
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
    /** Edad del dato; null si no hay dato o si su fecha es futura (no se puede saber). */
    val actualizadoHace: Duration?,
    val viejo: Boolean,
    /** La fecha del dato está en el futuro (reloj del PC adelantado o dato alterado): cuenta como viejo. */
    val fechaFutura: Boolean,
    val reiniciada: Boolean,
    val sesion: VentanaDeUso?,
)

/** Convierte la última lectura en lo que se ve en [ahora]. Pura. */
object PresentadorWidget {
    private val VACIO = ModeloWidget(
        usado = null, tiempo = null, ritmo = null, tono = Tono.ATENUADO, motivo = Motivo.SinDatos, reinicia = null,
        actualizadoHace = null, viejo = false, fechaFutura = false, reiniciada = false, sesion = null,
    )

    /** [repoPublico]: lo que guardó la última comprobación de «Probar»; si es true, el aviso manda. */
    fun presentar(lectura: UltimaLectura?, ahora: Instant, repoPublico: Boolean = false): ModeloWidget {
        val modelo = modeloDe(lectura, ahora)
        return if (repoPublico) modelo.copy(motivo = Motivo.RepoPublico) else modelo
    }

    fun tonoDe(ritmo: Ritmo): Tono = when (ritmo) {
        Ritmo.HOLGADO -> Tono.HOLGADO
        Ritmo.PAREJO -> Tono.PAREJO
        Ritmo.ADELANTADO -> Tono.ADELANTADO
        Ritmo.AGOTADO -> Tono.AGOTADO
    }

    private fun modeloDe(lectura: UltimaLectura?, ahora: Instant): ModeloWidget {
        val falla = lectura?.falla?.let { Motivo.PorFalla(it) }
        val dato = lectura?.dato ?: return VACIO.copy(motivo = falla ?: Motivo.SinDatos)
        val medicion = MedirUso.medir(dato, ahora)
        val semana = medicion.semana
        return ModeloWidget(
            usado = semana?.usado,
            tiempo = semana?.tiempo,
            ritmo = semana?.ritmo,
            tono = tonoDe(medicion),
            motivo = falla ?: Motivo.SinSemana.takeIf { semana == null },
            reinicia = semana?.reinicia,
            actualizadoHace = Duration.between(medicion.actualizado, ahora).takeUnless { medicion.futuro },
            viejo = medicion.viejo,
            fechaFutura = medicion.futuro,
            reiniciada = semana?.reiniciada == true,
            sesion = medicion.sesion,
        )
    }

    private fun tonoDe(medicion: Medicion): Tono {
        val ritmo = medicion.semana?.ritmo
        if (ritmo == null || medicion.viejo) return Tono.ATENUADO
        return tonoDe(ritmo)
    }
}
