package io.github.el_ermitanho.lafuerza.app.almacen

import android.content.Context

/**
 * De la 0.1 (Usage API de Anthropic) a la 0.2 (uso.json en GitHub): borra la clave de administrador
 * vieja de su bóveda (y su llave del Keystore) y las preferencias que ya no se usan.
 * Idempotente: deja una marca y, aunque se repita, borrar lo que no existe no hace nada.
 */
object Migracion {
    private const val PREFERENCIAS = "migracion"
    private const val CAMPO_VERSION = "version"
    private const val VERSION_ACTUAL = 2

    /** «ajustes»: reinicio, presupuesto y caché. «ultima»: lecturas en tokens. */
    private val PREFERENCIAS_OBSOLETAS = listOf("ajustes", "ultima")

    @Synchronized
    fun aplicar(context: Context) {
        val app = context.applicationContext
        val marca = app.getSharedPreferences(PREFERENCIAS, Context.MODE_PRIVATE)
        if (marca.getInt(CAMPO_VERSION, 1) >= VERSION_ACTUAL) return
        BovedaKeystore.deLaClaveVieja(app).borrar()
        PREFERENCIAS_OBSOLETAS.forEach { app.deleteSharedPreferences(it) }
        marca.edit().putInt(CAMPO_VERSION, VERSION_ACTUAL).commit()
    }
}
