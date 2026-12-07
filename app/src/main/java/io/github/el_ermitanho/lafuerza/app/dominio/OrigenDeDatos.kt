package io.github.el_ermitanho.lafuerza.app.dominio

/** Dónde publica el PC `uso.json`: repositorio privado de GitHub, rama y ruta. */
data class OrigenDeDatos(
    val dueno: String,
    val repo: String = REPO_POR_DEFECTO,
    val rama: String = RAMA_POR_DEFECTO,
    val ruta: String = RUTA_POR_DEFECTO,
) {
    companion object {
        const val REPO_POR_DEFECTO = "la-fuerza-datos"
        const val RAMA_POR_DEFECTO = "main"
        const val RUTA_POR_DEFECTO = "uso.json"

        /** Lo que trae la app recién instalada: falta el dueño. */
        val POR_DEFECTO = OrigenDeDatos(dueno = "")
    }
}
