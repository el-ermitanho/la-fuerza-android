package io.github.el_ermitanho.lafuerza.app.almacen

import io.github.el_ermitanho.lafuerza.app.dominio.Presupuesto

/** Qué significa lo que el usuario escribió en el campo de presupuesto. */
sealed interface EntradaDePresupuesto {
    /** Campo vacío: el usuario no quiere presupuesto. */
    data object Ninguno : EntradaDePresupuesto
    data class Valido(val presupuesto: Presupuesto) : EntradaDePresupuesto
    data object Invalido : EntradaDePresupuesto
}

object ValidadorDePresupuesto {
    fun interpretar(texto: String): EntradaDePresupuesto {
        val limpio = texto.trim()
        if (limpio.isEmpty()) return EntradaDePresupuesto.Ninguno
        val tokens = limpio.toLongOrNull()?.takeIf { it > 0 } ?: return EntradaDePresupuesto.Invalido
        return EntradaDePresupuesto.Valido(Presupuesto(tokens))
    }
}
