package io.github.el_ermitanho.lafuerza.app.casos

import io.github.el_ermitanho.lafuerza.app.dominio.Porcentaje
import io.github.el_ermitanho.lafuerza.app.dominio.Presupuesto
import io.github.el_ermitanho.lafuerza.app.dominio.QueContar
import io.github.el_ermitanho.lafuerza.app.dominio.Reinicio
import io.github.el_ermitanho.lafuerza.app.dominio.Ritmo
import io.github.el_ermitanho.lafuerza.app.dominio.Tokens
import io.github.el_ermitanho.lafuerza.app.dominio.VentanaSemanal
import java.time.Instant

/** Lo que el usuario configura en la app. Nada de esto vive en el código. */
data class Ajustes(
    val reinicio: Reinicio,
    val presupuesto: Presupuesto?,
    val queContar: QueContar = QueContar(),
)

/** Por qué no se pudo leer el uso. Nunca lleva la clave ni la respuesta cruda. */
enum class Falla { SIN_CLAVE, CLAVE_RECHAZADA, SIN_PERMISO, LIMITE_DE_PETICIONES, SIN_CONEXION, RESPUESTA_INVALIDA, SERVIDOR }

/** Respuesta de la fuente de uso. */
sealed interface Uso {
    data class Leido(val tokens: Tokens) : Uso
    data class NoLeido(val falla: Falla) : Uso
}

/** De dónde salen los tokens. La implementación real consulta la API de Anthropic. */
fun interface FuenteDeUso {
    /** Bloquea: llamar fuera del hilo principal. */
    fun tokensEntre(desde: Instant, hasta: Instant): Uso
}

/** Lo que muestra el widget. */
data class Medicion(
    val tiempo: Porcentaje,
    val consumo: Consumo,
    val reinicio: Instant,
    val medidoEn: Instant,
)

sealed interface Consumo {
    /** [porcentaje] y [ritmo] son null si el usuario no definió presupuesto. */
    data class Medido(val tokens: Long, val porcentaje: Porcentaje?, val ritmo: Ritmo?) : Consumo
    data class NoDisponible(val falla: Falla) : Consumo
}

/** Caso de uso: cuánto de la semana pasó y cuánto del presupuesto se gastó. */
class MedirSemana(private val fuente: FuenteDeUso) {

    fun medir(ajustes: Ajustes, ahora: Instant): Medicion {
        val ventana = VentanaSemanal(ajustes.reinicio)
        val tiempo = ventana.porcentajeTiempo(ahora)
        val consumo = when (val uso = fuente.tokensEntre(ventana.inicio(ahora), ahora)) {
            is Uso.Leido -> medido(uso.tokens, ajustes, tiempo)
            is Uso.NoLeido -> Consumo.NoDisponible(uso.falla)
        }
        return Medicion(tiempo, consumo, reinicio = ventana.fin(ahora), medidoEn = ahora)
    }

    private fun medido(tokens: Tokens, ajustes: Ajustes, tiempo: Porcentaje): Consumo.Medido {
        val total = tokens.total(ajustes.queContar)
        val porcentaje = ajustes.presupuesto?.usado(total)
        return Consumo.Medido(total, porcentaje, porcentaje?.let { Ritmo.de(it, tiempo) })
    }
}
