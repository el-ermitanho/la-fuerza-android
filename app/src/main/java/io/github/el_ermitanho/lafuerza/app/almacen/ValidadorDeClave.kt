package io.github.el_ermitanho.lafuerza.app.almacen

/** Reglas de frontera para la clave de la API. Nunca registra ni devuelve la clave en mensajes. */
object ValidadorDeClave {
    const val LARGO_MAXIMO = 512

    /** La clave sin espacios en los bordes, o null si está vacía o es demasiado larga. */
    fun limpiar(clave: String): String? =
        clave.trim().takeIf { it.isNotEmpty() && it.length <= LARGO_MAXIMO }
}
