package io.github.el_ermitanho.lafuerza.app.widget

import io.github.el_ermitanho.lafuerza.app.almacen.Dato
import io.github.el_ermitanho.lafuerza.monitor.Distribucion
import io.github.el_ermitanho.lafuerza.monitor.Formatos
import io.github.el_ermitanho.lafuerza.monitor.Historia
import io.github.el_ermitanho.lafuerza.monitor.Lectura
import io.github.el_ermitanho.lafuerza.monitor.Medida
import java.util.Locale

/** Lo que se dibuja en un widget. [pc] null: no hay ninguno emparejado. */
data class ModeloDelWidget(
    val pc: String?,
    val lecturas: List<Lectura>,
    val ahoraMs: Long,
    val dato: Dato = Dato.CPU,
    val distribucion: Distribucion = Distribucion.AUTOMATICA,
) {
    val medida: Medida get() = Historia.vigente(lecturas, ahoraMs)

    val estado: String
        get() = when {
            pc == null -> "Toca para emparejar"
            medida == Medida.NADA -> "Sin conexión"
            else -> "En línea"
        }

    /** Para los lectores de pantalla: el dibujo no se puede leer. */
    fun descripcion(idioma: Locale): String = "${pc ?: "La Fuerza"}. $estado. CPU ${Formatos.porcentaje(medida.cpu)}, " +
        "RAM ${Formatos.porcentaje(medida.ram)}, bajada ${Formatos.velocidad(medida.bajada, idioma)}, " +
        "subida ${Formatos.velocidad(medida.subida, idioma)}"
}
