package io.github.el_ermitanho.lafuerza.app.dominio

/** Tokens de un periodo, separados como los entrega el informe de uso. */
data class Tokens(
    val entradaSinCache: Long = 0,
    val escrituraCache: Long = 0,
    val lecturaCache: Long = 0,
    val salida: Long = 0,
) {
    init {
        require(entradaSinCache >= 0 && escrituraCache >= 0 && lecturaCache >= 0 && salida >= 0) {
            "Los tokens no pueden ser negativos"
        }
    }

    operator fun plus(otro: Tokens) = Tokens(
        entradaSinCache + otro.entradaSinCache,
        escrituraCache + otro.escrituraCache,
        lecturaCache + otro.lecturaCache,
        salida + otro.salida,
    )

    fun total(queContar: QueContar): Long {
        var suma = entradaSinCache + salida
        if (queContar.escrituraCache) suma += escrituraCache
        if (queContar.lecturaCache) suma += lecturaCache
        return suma
    }

    companion object {
        val NINGUNO = Tokens()
    }
}

/** Qué tokens cuentan para el presupuesto. Entrada y salida cuentan siempre. */
data class QueContar(val escrituraCache: Boolean = true, val lecturaCache: Boolean = true)

/** Cuántos tokens por semana se propone usar el usuario. */
@JvmInline
value class Presupuesto(val tokensPorSemana: Long) {
    init {
        require(tokensPorSemana > 0) { "El presupuesto debe ser mayor que cero" }
    }

    fun usado(tokens: Long): Porcentaje = Porcentaje.de(tokens.toDouble(), tokensPorSemana.toDouble())
}
