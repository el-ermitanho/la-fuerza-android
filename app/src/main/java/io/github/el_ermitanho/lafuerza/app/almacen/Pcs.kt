package io.github.el_ermitanho.lafuerza.app.almacen

import android.content.Context
import io.github.el_ermitanho.lafuerza.monitor.ListaDePcs
import io.github.el_ermitanho.lafuerza.monitor.Pc

enum class Emparejamiento { HECHO, NO_CABEN_MAS, ALMACEN_OCUPADO }

/**
 * Los PC emparejados. La lista va cifrada porque lleva las claves; la última dirección que respondió, aparte y sin
 * cifrar, porque cambia a menudo y no es secreta.
 */
class Pcs(context: Context) {
    private val boveda = BovedaKeystore.deLosPcs(context)
    private val direcciones = context.applicationContext.getSharedPreferences("direcciones", Context.MODE_PRIVATE)

    fun todos(): List<Pc> = leidos().orEmpty()

    @Synchronized
    fun emparejar(pc: Pc): Emparejamiento {
        val actuales = leidos() ?: return Emparejamiento.ALMACEN_OCUPADO
        val nuevos = ListaDePcs.emparejar(actuales, pc) ?: return Emparejamiento.NO_CABEN_MAS
        olvidarDireccion(pc.id)
        return if (guardar(nuevos)) Emparejamiento.HECHO else Emparejamiento.ALMACEN_OCUPADO
    }

    /** false si el almacén no respondió: no se tocó nada. */
    @Synchronized
    fun quitar(id: String): Boolean {
        val quedan = ListaDePcs.quitar(leidos() ?: return false, id)
        if (quedan.isEmpty()) boveda.borrar() else if (!guardar(quedan)) return false
        olvidarDireccion(id)
        return true
    }

    fun recordarDireccion(id: String, direccion: String) {
        if (direcciones.getString(id, null) != direccion) direcciones.edit().putString(id, direccion).apply()
    }

    private fun guardar(pcs: List<Pc>): Boolean =
        try {
            boveda.guardar(ListaDePcs.escribir(pcs))
            true
        } catch (e: IllegalStateException) {
            false // No se pudo cifrar.
        }

    private fun olvidarDireccion(id: String) = direcciones.edit().remove(id).apply()

    /** null si hay una lista guardada pero el Keystore no respondió: guardar encima la perdería. */
    private fun leidos(): List<Pc>? {
        val texto = boveda.leer() ?: return if (boveda.hayClave()) null else emptyList()
        return ListaDePcs.leer(texto).map { pc -> direcciones.getString(pc.id, null)?.let(pc::conDireccion) ?: pc }
    }
}
