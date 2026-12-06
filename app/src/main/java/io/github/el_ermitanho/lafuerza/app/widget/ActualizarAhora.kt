package io.github.el_ermitanho.lafuerza.app.widget

import android.content.Context
import androidx.glance.GlanceId
import androidx.glance.action.ActionParameters
import androidx.glance.appwidget.action.ActionCallback
import io.github.el_ermitanho.lafuerza.app.trabajo.Programador

/** Toque en el widget: pide una actualización inmediata. */
class ActualizarAhora : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        Programador.actualizarYa(context)
    }
}
