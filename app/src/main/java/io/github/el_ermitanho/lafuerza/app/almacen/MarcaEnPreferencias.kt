package io.github.el_ermitanho.lafuerza.app.almacen

import android.content.Context
import android.content.SharedPreferences

/** Una marca por migración, cada una en sus preferencias. Escribe con commit(): tiene que estar en disco antes de seguir. */
internal class MarcaEnPreferencias(app: Context, nombre: String) : MarcaDeMigracion {
    private val preferencias: SharedPreferences = app.getSharedPreferences(nombre, Context.MODE_PRIVATE)

    override var version: Int
        get() = preferencias.getInt(CAMPO_VERSION, 1)
        set(valor) {
            preferencias.edit().putInt(CAMPO_VERSION, valor).commit()
        }

    override var avisarRevocar: Boolean
        get() = preferencias.getBoolean(CAMPO_AVISAR_REVOCAR, false)
        set(valor) {
            preferencias.edit().putBoolean(CAMPO_AVISAR_REVOCAR, valor).commit()
        }

    private companion object {
        const val CAMPO_VERSION = "version"
        const val CAMPO_AVISAR_REVOCAR = "avisar_revocar"
    }
}
