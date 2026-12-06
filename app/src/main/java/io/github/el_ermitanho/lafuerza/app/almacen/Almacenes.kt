package io.github.el_ermitanho.lafuerza.app.almacen

import android.content.Context

/** Los tres almacenes de la app, creados de una vez. */
class Almacenes(context: Context) {
    val boveda: BovedaDeClave = BovedaKeystore(context)
    val ajustes = AjustesEnPreferencias(context)
    val lecturas = LecturaEnPreferencias(context)
}
