package io.github.el_ermitanho.lafuerza.app.widget

import io.github.el_ermitanho.lafuerza.app.almacen.UltimaLectura
import io.github.el_ermitanho.lafuerza.app.casos.Consumo
import io.github.el_ermitanho.lafuerza.app.casos.Falla
import io.github.el_ermitanho.lafuerza.app.dominio.Porcentaje
import io.github.el_ermitanho.lafuerza.app.dominio.Reinicio
import io.github.el_ermitanho.lafuerza.app.dominio.Ritmo
import java.time.DayOfWeek
import java.time.format.DateTimeFormatter

/** Por qué una barra no muestra valor, o qué advertencia lleva. */
enum class Motivo {
    SIN_DATOS, SIN_PRESUPUESTO, SIN_CLAVE, CLAVE_RECHAZADA, SIN_PERMISO,
    LIMITE_DE_PETICIONES, SIN_CONEXION, RESPUESTA_INVALIDA, SERVIDOR,
}

/** [porcentaje] es null cuando no hay valor que mostrar (se dibuja «—»). */
data class BarraVista(val fraccion: Float, val porcentaje: String?) {
    companion object {
        val SIN_VALOR = BarraVista(0f, null)
    }
}

/** Todo lo que el widget dibuja, ya decidido y sin depender de Android. */
data class ModeloWidget(
    val tokens: BarraVista,
    val semana: BarraVista,
    val ritmo: Ritmo?,
    val motivo: Motivo?,
    val diaDeReinicio: DayOfWeek,
    val horaDeReinicio: String,
)

/** Convierte la última lectura en lo que se ve. Pura. */
object PresentadorWidget {
    private val FORMATO_HORA = DateTimeFormatter.ofPattern("HH:mm")

    fun presentar(lectura: UltimaLectura?, reinicio: Reinicio): ModeloWidget {
        val medicion = lectura?.medicion
        val consumo = medicion?.consumo
        return ModeloWidget(
            tokens = barraDeTokens(consumo),
            semana = medicion?.let { barra(it.tiempo) } ?: BarraVista.SIN_VALOR,
            ritmo = (consumo as? Consumo.Medido)?.ritmo,
            motivo = motivoDe(lectura),
            diaDeReinicio = reinicio.dia,
            horaDeReinicio = reinicio.hora.format(FORMATO_HORA),
        )
    }

    private fun barraDeTokens(consumo: Consumo?): BarraVista =
        (consumo as? Consumo.Medido)?.porcentaje?.let { barra(it) } ?: BarraVista.SIN_VALOR

    private fun barra(porcentaje: Porcentaje) = BarraVista(porcentaje.fraccionVisible, "${porcentaje.entero}%")

    private fun motivoDe(lectura: UltimaLectura?): Motivo? {
        if (lectura == null) return Motivo.SIN_DATOS
        lectura.fallaReciente?.let { return motivoDe(it) }
        return when (val consumo = lectura.medicion.consumo) {
            is Consumo.NoDisponible -> motivoDe(consumo.falla)
            is Consumo.Medido -> if (consumo.porcentaje == null) Motivo.SIN_PRESUPUESTO else null
        }
    }

    private fun motivoDe(falla: Falla): Motivo = when (falla) {
        Falla.SIN_CLAVE -> Motivo.SIN_CLAVE
        Falla.CLAVE_RECHAZADA -> Motivo.CLAVE_RECHAZADA
        Falla.SIN_PERMISO -> Motivo.SIN_PERMISO
        Falla.LIMITE_DE_PETICIONES -> Motivo.LIMITE_DE_PETICIONES
        Falla.SIN_CONEXION -> Motivo.SIN_CONEXION
        Falla.RESPUESTA_INVALIDA -> Motivo.RESPUESTA_INVALIDA
        Falla.SERVIDOR -> Motivo.SERVIDOR
    }
}
