package io.github.el_ermitanho.lafuerza.app.almacen

import android.content.Context
import android.content.SharedPreferences

/**
 * Lado Android de [Migrador]: borra la clave de administrador de la 0.1 de su bóveda (y su llave del Keystore)
 * y las preferencias que ya no se usan. Idempotente: la marca solo se pone si se comprobó que la llave ya no está.
 */
object Migracion {
    private const val PREFERENCIAS = "migracion"

    /** «ajustes»: reinicio, presupuesto y caché. «ultima»: lecturas en tokens. */
    private val PREFERENCIAS_OBSOLETAS = listOf("ajustes", "ultima")

    @Synchronized
    fun aplicar(context: Context) {
        val app = context.applicationContext
        Migrador.migrar(Rastro(app), Marca(preferencias(app)))
    }

    /** true una sola vez tras migrar desde una 0.1 con clave: la pantalla pide revocarla en Anthropic. */
    @Synchronized
    fun tomarAvisoDeRevocar(context: Context): Boolean =
        Migrador.tomarAvisoDeRevocar(Marca(preferencias(context.applicationContext)))

    private fun preferencias(app: Context) = app.getSharedPreferences(PREFERENCIAS, Context.MODE_PRIVATE)

    private class Rastro(private val app: Context) : RastroDeLaVersionVieja {
        private val boveda = BovedaKeystore.deLaClaveVieja(app)

        override fun hayClave(): Boolean = boveda.hayClave() || boveda.tieneLlave() == true

        override fun borrar() {
            boveda.borrar()
            PREFERENCIAS_OBSOLETAS.forEach { app.deleteSharedPreferences(it) }
        }

        override fun quedoBorrado(): Boolean = boveda.quedoBorrada()
    }

    /** Escrituras con commit(): la marca tiene que estar en disco antes de seguir. */
    private class Marca(private val preferencias: SharedPreferences) : MarcaDeMigracion {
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
}
