package io.github.el_ermitanho.lafuerza.app.widget

import android.content.Context
import androidx.annotation.StringRes
import io.github.el_ermitanho.lafuerza.app.R
import io.github.el_ermitanho.lafuerza.app.dominio.Ritmo
import java.time.DayOfWeek
import java.time.format.TextStyle
import java.util.Locale

/** Pasa los estados puros a los textos de strings.xml. Lo usan el widget y la pantalla. */
object TextosDelWidget {
    private val ESPANOL: Locale = Locale.forLanguageTag("es")

    @StringRes
    fun recurso(motivo: Motivo): Int = when (motivo) {
        Motivo.SIN_DATOS -> R.string.motivo_sin_datos
        Motivo.SIN_PRESUPUESTO -> R.string.motivo_sin_presupuesto
        Motivo.SIN_CLAVE -> R.string.motivo_sin_clave
        Motivo.CLAVE_RECHAZADA -> R.string.motivo_clave_rechazada
        Motivo.SIN_PERMISO -> R.string.motivo_sin_permiso
        Motivo.LIMITE_DE_PETICIONES -> R.string.motivo_limite
        Motivo.SIN_CONEXION -> R.string.motivo_sin_conexion
        Motivo.RESPUESTA_INVALIDA -> R.string.motivo_respuesta_invalida
        Motivo.SERVIDOR -> R.string.motivo_servidor
    }

    @StringRes
    fun recurso(ritmo: Ritmo): Int = when (ritmo) {
        Ritmo.PAREJO -> R.string.ritmo_parejo
        Ritmo.ADELANTADO -> R.string.ritmo_adelantado
        Ritmo.HOLGADO -> R.string.ritmo_holgado
        Ritmo.AGOTADO -> R.string.ritmo_agotado
    }

    /** «Reinicia mié 21:00». */
    fun reinicio(context: Context, modelo: ModeloWidget): String =
        context.getString(R.string.reinicia, nombreCorto(modelo.diaDeReinicio), modelo.horaDeReinicio)

    fun nombreCorto(dia: DayOfWeek): String = dia.getDisplayName(TextStyle.SHORT, ESPANOL)

    fun nombreLargo(dia: DayOfWeek): String = dia.getDisplayName(TextStyle.FULL, ESPANOL)

    /** Lo que va bajo las barras: el motivo si lo hay, si no el ritmo. */
    fun linea(context: Context, modelo: ModeloWidget): String? =
        (modelo.motivo?.let { recurso(it) } ?: modelo.ritmo?.let { recurso(it) })?.let { context.getString(it) }
}
