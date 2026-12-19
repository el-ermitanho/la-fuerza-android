package io.github.el_ermitanho.lafuerza.app.almacen

import android.content.Context
import io.github.el_ermitanho.lafuerza.monitor.Distribucion
import io.github.el_ermitanho.lafuerza.monitor.Pc

/** El dato que muestra un widget pequeño. */
enum class Dato { CPU, RAM, RED }

/** Qué muestra cada widget y cómo. */
class AjustesDeWidgets(context: Context) {
    private val preferencias = context.applicationContext.getSharedPreferences("widgets", Context.MODE_PRIVATE)

    fun guardar(widget: Int, idDelPc: String?, dato: Dato, distribucion: Distribucion) =
        preferencias.edit().putString("pc_$widget", idDelPc).putString("dato_$widget", dato.name)
            .putString("distribucion_$widget", distribucion.name).apply()

    /** El elegido; si no se eligió o ya se quitó, el primero. null si no hay ninguno emparejado. */
    fun pcDe(widget: Int, pcs: List<Pc>): Pc? {
        val elegido = preferencias.getString("pc_$widget", null)
        return pcs.firstOrNull { it.id == elegido } ?: pcs.firstOrNull()
    }

    fun datoDe(widget: Int): Dato {
        val nombre = preferencias.getString("dato_$widget", null)
        return Dato.entries.firstOrNull { it.name == nombre } ?: Dato.CPU
    }

    fun distribucionDe(widget: Int): Distribucion {
        val nombre = preferencias.getString("distribucion_$widget", null)
        return Distribucion.entries.firstOrNull { it.name == nombre } ?: Distribucion.AUTOMATICA
    }

    /** La orientación de la pantalla completa. */
    var pantallaHorizontal: Boolean
        get() = preferencias.getBoolean("pantalla_horizontal", true)
        set(valor) = preferencias.edit().putBoolean("pantalla_horizontal", valor).apply()

    fun olvidar(widgets: IntArray) {
        val edicion = preferencias.edit()
        widgets.forEach { edicion.remove("pc_$it").remove("dato_$it").remove("distribucion_$it") }
        edicion.apply()
    }
}
