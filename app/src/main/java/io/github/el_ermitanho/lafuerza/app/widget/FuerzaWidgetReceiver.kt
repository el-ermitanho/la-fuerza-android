package io.github.el_ermitanho.lafuerza.app.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.os.Bundle
import io.github.el_ermitanho.lafuerza.app.almacen.AjustesDeWidgets

/** El widget. Conserva el nombre de la 0.2 para que no desaparezcan los que ya están puestos. */
class FuerzaWidgetReceiver : AppWidgetProvider() {
    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == Refresco.ACCION) Refresco.ahora(context, goAsync())
    }

    /** También llega al encender el celular: aquí vuelve a empezar la cadena de alarmas. */
    override fun onUpdate(context: Context, gestor: AppWidgetManager, widgets: IntArray) =
        Refresco.ahora(context, goAsync())

    /** Cambió de tamaño: basta con volver a dibujar lo que ya se sabe. */
    override fun onAppWidgetOptionsChanged(context: Context, gestor: AppWidgetManager, widget: Int, opciones: Bundle) =
        Refresco.soloPintar(context, goAsync())

    override fun onDeleted(context: Context, widgets: IntArray) = AjustesDeWidgets(context).olvidar(widgets)

    override fun onDisabled(context: Context) = Refresco.detener(context)
}
