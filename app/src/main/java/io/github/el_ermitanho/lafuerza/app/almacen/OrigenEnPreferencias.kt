package io.github.el_ermitanho.lafuerza.app.almacen

import android.content.Context
import android.content.SharedPreferences
import io.github.el_ermitanho.lafuerza.app.dominio.OrigenDeDatos

/** Dueño, repositorio, rama y ruta de `uso.json`, en SharedPreferences privadas. No son secretos. */
class OrigenEnPreferencias(context: Context) : RepositorioDeOrigen {
    private val preferencias: SharedPreferences = context.applicationContext
        .getSharedPreferences(NOMBRE, Context.MODE_PRIVATE)

    override fun leer(): OrigenDeDatos = CodificadorDeOrigen.decodificar(preferencias.comoTextos())

    override fun guardar(origen: OrigenDeDatos) = preferencias.reemplazarCon(CodificadorDeOrigen.codificar(origen))

    fun cambios() = preferencias.cambios()

    private companion object {
        const val NOMBRE = "origen"
    }
}
