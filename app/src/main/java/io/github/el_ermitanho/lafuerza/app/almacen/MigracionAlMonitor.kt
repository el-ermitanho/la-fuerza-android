package io.github.el_ermitanho.lafuerza.app.almacen

import android.content.Context

/**
 * De la 0.2 (velocímetro) a la 0.3 (monitor): borra el token de GitHub de su bóveda, su llave del Keystore y las
 * preferencias del velocímetro. Idempotente, y no depende de que la de la 0.1 ([Migracion]) haya terminado.
 *
 * TODAVÍA NO LA LLAMA NADIE: cada fusión a main llega al celular por OTA y, sin el token, el velocímetro dejaría
 * de funcionar. Se conecta en el mismo cambio que lo reemplaza por el monitor.
 */
object MigracionAlMonitor {
    private const val PREFERENCIAS = "migracion_monitor"

    /** Última lectura, repositorio de datos y aviso de repositorio público. */
    private val PREFERENCIAS_OBSOLETAS = listOf("lectura", "origen", "avisos")

    @Synchronized
    fun aplicar(context: Context) {
        val app = context.applicationContext
        Migrador.migrar(Rastro(app), marca(app), Migrador.VERSION_DEL_MONITOR)
    }

    /** true una sola vez tras migrar desde una 0.2 con token: la pantalla pide revocar los de GitHub (celular y PC). */
    @Synchronized
    fun tomarAvisoDeRevocar(context: Context): Boolean =
        Migrador.tomarAvisoDeRevocar(marca(context.applicationContext))

    private fun marca(app: Context) = MarcaEnPreferencias(app, PREFERENCIAS)

    private class Rastro(private val app: Context) : RastroDeLaVersionVieja {
        private val boveda = BovedaKeystore.delToken(app)

        override fun hayClave(): Boolean = boveda.hayClave() || boveda.tieneLlave() == true

        override fun borrar() {
            boveda.borrar()
            PREFERENCIAS_OBSOLETAS.forEach { app.deleteSharedPreferences(it) }
        }

        override fun quedoBorrado(): Boolean = boveda.quedoBorrada()
    }
}
