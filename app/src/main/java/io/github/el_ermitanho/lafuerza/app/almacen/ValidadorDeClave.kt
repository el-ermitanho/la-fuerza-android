package io.github.el_ermitanho.lafuerza.app.almacen

/** Reglas de frontera para lo que se cifra. Nunca registra ni devuelve el secreto en mensajes. */
object ValidadorDeClave {
    /** Caben de sobra los 10 PC que se pueden emparejar. */
    const val LARGO_MAXIMO = 8_192

    /**
     * La clave sin espacios en los bordes, o null si está vacía, es demasiado larga o trae caracteres
     * que no caben en una cabecera HTTP (saltos de línea, espacios internos, letras no ASCII).
     */
    fun limpiar(clave: String): String? =
        clave.trim().takeIf { it.isNotEmpty() && it.length <= LARGO_MAXIMO && it.all(::esVisibleAscii) }

    private fun esVisibleAscii(c: Char) = c in '!'..'~'
}
