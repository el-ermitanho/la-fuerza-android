package io.github.el_ermitanho.lafuerza.app.almacen

import android.content.Context
import android.content.SharedPreferences
import io.github.el_ermitanho.lafuerza.app.casos.Ajustes

/** Ajustes en SharedPreferences privadas. */
class AjustesEnPreferencias(context: Context) : RepositorioDeAjustes {
    private val preferencias: SharedPreferences = context.applicationContext
        .getSharedPreferences(NOMBRE, Context.MODE_PRIVATE)

    override fun leer(): Ajustes = CodificadorDeAjustes.decodificar(preferencias.comoTextos())

    override fun guardar(a: Ajustes) = preferencias.reemplazarCon(CodificadorDeAjustes.codificar(a))

    fun cambios() = preferencias.cambios()

    private companion object {
        const val NOMBRE = "ajustes"
    }
}
