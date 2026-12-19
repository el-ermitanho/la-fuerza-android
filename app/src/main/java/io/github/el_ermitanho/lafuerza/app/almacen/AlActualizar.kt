package io.github.el_ermitanho.lafuerza.app.almacen

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import io.github.el_ermitanho.lafuerza.app.widget.Refresco

/** Migra apenas se instala la actualización, aunque nadie abra la app ni haya un widget puesto. */
class AlActualizar : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        Migracion.aplicar(context)
        MigracionAlMonitor.aplicar(context)
        LimpiezaDeLaVersionVieja.aplicar(context)
        Refresco.ahora(context, goAsync())
    }
}
