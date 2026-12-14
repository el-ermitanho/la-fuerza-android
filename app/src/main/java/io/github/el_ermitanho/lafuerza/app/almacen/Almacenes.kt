package io.github.el_ermitanho.lafuerza.app.almacen

import android.content.Context

/** Los almacenes de la app, creados de una vez. Antes de abrirlos aplica la [Migracion] (una sola vez). */
class Almacenes(context: Context) {
    init {
        Migracion.aplicar(context)
    }

    val boveda: BovedaDeClave = BovedaKeystore.delToken(context)
    val origen = OrigenEnPreferencias(context)
    val lecturas = LecturaEnPreferencias(context)
    val avisos = AvisosEnPreferencias(context)
}
