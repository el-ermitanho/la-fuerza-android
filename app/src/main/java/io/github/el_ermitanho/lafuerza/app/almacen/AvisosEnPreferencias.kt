package io.github.el_ermitanho.lafuerza.app.almacen

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.Flow

/** Avisos que no vienen de la lectura: hoy, si «Probar» encontró que el repositorio de datos es público. */
class AvisosEnPreferencias(context: Context) {
    private val preferencias: SharedPreferences = context.applicationContext
        .getSharedPreferences(NOMBRE, Context.MODE_PRIVATE)

    fun repoPublico(): Boolean = preferencias.getBoolean(REPO_PUBLICO, false)

    fun guardarRepoPublico(publico: Boolean) {
        preferencias.edit().putBoolean(REPO_PUBLICO, publico).apply()
    }

    fun cambios(): Flow<Unit> = preferencias.cambios()

    private companion object {
        const val NOMBRE = "avisos"
        const val REPO_PUBLICO = "repo_publico"
    }
}
