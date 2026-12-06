package io.github.el_ermitanho.lafuerza.app.widget

import android.content.Context
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import io.github.el_ermitanho.lafuerza.app.trabajo.Programador

class FuerzaWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = FuerzaWidget()

    /** Al poner el primer widget arranca la actualización periódica y trae datos ya. */
    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        Programador.asegurarPeriodico(context)
        Programador.actualizarYa(context)
    }
}
