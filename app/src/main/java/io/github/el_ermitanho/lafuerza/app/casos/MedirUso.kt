package io.github.el_ermitanho.lafuerza.app.casos

import io.github.el_ermitanho.lafuerza.app.dominio.DatoDeUso
import io.github.el_ermitanho.lafuerza.app.dominio.Porcentaje
import io.github.el_ermitanho.lafuerza.app.dominio.Ritmo
import io.github.el_ermitanho.lafuerza.app.dominio.VentanaDeUso
import io.github.el_ermitanho.lafuerza.app.dominio.VentanaSemanal
import java.time.Duration
import java.time.Instant

/** La semana de la suscripción en un instante dado. */
data class Semana(
    /** Porcentaje del límite semanal consumido (0 % si la ventana ya se reinició). */
    val usado: Porcentaje,
    /** Porcentaje de la semana transcurrido. */
    val tiempo: Porcentaje,
    val ritmo: Ritmo,
    /** Próximo reinicio. */
    val reinicia: Instant,
    /** true si el reinicio del dato ya pasó y se espera un dato nuevo del PC. */
    val reiniciada: Boolean,
)

/** Lo que muestra el widget. */
data class Medicion(
    /** null si el dato no trae la ventana semanal. */
    val semana: Semana?,
    /** Sesión de 5 h vigente; null si no vino o ya reinició. */
    val sesion: VentanaDeUso?,
    /** Cuándo publicó el PC el dato. */
    val actualizado: Instant,
    /** true si el dato tiene más de [MedirUso.VIEJO_DESPUES_DE] o si es [futuro]. */
    val viejo: Boolean,
    /** true si [actualizado] está más de [MedirUso.TOLERANCIA_FUTURO] por delante de ahora (reloj mal o dato alterado). */
    val futuro: Boolean,
)

/** Caso de uso: convierte el último `uso.json` en lo que se ve en [ahora]. Puro. */
object MedirUso {
    val VIEJO_DESPUES_DE: Duration = Duration.ofHours(6)

    /** Desfase de relojes que todavía se acepta: más allá, la fecha es dudosa y el dato no se da por fresco. */
    val TOLERANCIA_FUTURO: Duration = Duration.ofMinutes(10)

    fun medir(dato: DatoDeUso, ahora: Instant): Medicion {
        val edad = Duration.between(dato.actualizado, ahora)
        val futuro = edad.negated() > TOLERANCIA_FUTURO
        return Medicion(
            semana = dato.semana?.let { semana(it, ahora) },
            sesion = dato.sesion?.takeIf { ahora.isBefore(it.reinicia) },
            actualizado = dato.actualizado,
            viejo = futuro || edad > VIEJO_DESPUES_DE,
            futuro = futuro,
        )
    }

    private fun semana(ventana: VentanaDeUso, ahora: Instant): Semana {
        val posicion = VentanaSemanal.en(ventana.reinicia, ahora)
        val usado = if (posicion.reiniciada) Porcentaje.CERO else ventana.usado
        return Semana(usado, posicion.tiempo, Ritmo.de(usado, posicion.tiempo), posicion.proximoReinicio, posicion.reiniciada)
    }
}
