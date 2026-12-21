package io.github.el_ermitanho.lafuerza.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.Bundle
import android.widget.RemoteViews
import io.github.el_ermitanho.lafuerza.app.R
import io.github.el_ermitanho.lafuerza.app.ui.MainActivity

/** Arma la vista: una sola imagen del tamaño del widget, con su descripción. Al tocarla se abre la app. */
internal object VistaDelWidget {
    private const val LADO_POR_DEFECTO_DP = 150
    private const val LADO_MAXIMO_PX = 1_400

    fun crear(context: Context, modelo: ModeloDelWidget, opciones: Bundle): RemoteViews {
        val (ancho, alto) = tamanoDp(context, opciones)
        val densidad = context.resources.displayMetrics.density.coerceAtMost(LADO_MAXIMO_PX / maxOf(ancho, alto))
        val abrir = PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return RemoteViews(context.packageName, R.layout.widget).apply {
            setImageViewBitmap(R.id.dibujo, DibujoDelWidget(densidad, context).enImagen(modelo, ancho, alto))
            setContentDescription(R.id.dibujo, modelo.descripcion(context.resources.configuration.locales[0]))
            setOnClickPendingIntent(R.id.dibujo, abrir)
        }
    }

    /** Android da el rango: en vertical el widget mide el ancho mínimo por el alto máximo; en horizontal, al revés. */
    private fun tamanoDp(context: Context, opciones: Bundle): Pair<Float, Float> {
        val vertical = context.resources.configuration.orientation != Configuration.ORIENTATION_LANDSCAPE
        fun lado(clave: String) = (opciones.getInt(clave).takeIf { it > 0 } ?: LADO_POR_DEFECTO_DP).toFloat()
        return if (vertical) {
            lado(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH) to lado(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT)
        } else {
            lado(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH) to lado(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT)
        }
    }
}
