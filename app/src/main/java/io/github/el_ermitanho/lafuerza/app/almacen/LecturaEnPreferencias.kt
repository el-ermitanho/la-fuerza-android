package io.github.el_ermitanho.lafuerza.app.almacen

import android.content.Context
import android.content.SharedPreferences

/** Última lectura en las SharedPreferences privadas «lectura» (la 0.1 usaba «ultima»). */
class LecturaEnPreferencias(context: Context) : RepositorioDeLecturas {
    private val preferencias: SharedPreferences = context.applicationContext
        .getSharedPreferences(NOMBRE, Context.MODE_PRIVATE)

    override fun leer(): UltimaLectura? = CodificadorDeLectura.decodificar(preferencias.comoTextos())

    override fun guardar(lectura: UltimaLectura) =
        preferencias.reemplazarCon(CodificadorDeLectura.codificar(lectura))

    fun cambios() = preferencias.cambios()

    private companion object {
        const val NOMBRE = "lectura"
    }
}
