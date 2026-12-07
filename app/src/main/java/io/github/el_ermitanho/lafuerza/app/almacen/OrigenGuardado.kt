package io.github.el_ermitanho.lafuerza.app.almacen

import io.github.el_ermitanho.lafuerza.app.dominio.OrigenDeDatos

interface RepositorioDeOrigen {
    fun leer(): OrigenDeDatos
    fun guardar(origen: OrigenDeDatos)
}

/** Pasa [OrigenDeDatos] a texto clave-valor y de vuelta. Pura. Dato faltante o que ya no es válido → por defecto. */
object CodificadorDeOrigen {
    const val DUENO = "dueno"
    const val REPO = "repo"
    const val RAMA = "rama"
    const val RUTA = "ruta"

    fun codificar(o: OrigenDeDatos): Map<String, String> =
        mapOf(DUENO to o.dueno, REPO to o.repo, RAMA to o.rama, RUTA to o.ruta)

    fun decodificar(datos: Map<String, String>): OrigenDeDatos {
        val defecto = OrigenDeDatos.POR_DEFECTO
        val dueno = datos[DUENO] ?: return defecto
        val leido = ValidadorDeOrigen.validar(
            dueno,
            datos[REPO] ?: defecto.repo,
            datos[RAMA] ?: defecto.rama,
            datos[RUTA] ?: defecto.ruta,
        )
        return (leido as? OrigenEscrito.Valido)?.origen ?: defecto
    }
}
