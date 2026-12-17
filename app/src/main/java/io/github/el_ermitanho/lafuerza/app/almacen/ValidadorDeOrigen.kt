package io.github.el_ermitanho.lafuerza.app.almacen

import io.github.el_ermitanho.lafuerza.app.dominio.OrigenDeDatos

enum class CampoDeOrigen { DUENO, REPO, RAMA, RUTA }

sealed interface OrigenEscrito {
    data class Valido(val origen: OrigenDeDatos) : OrigenEscrito
    /** [campo]: el primero con problema, en el orden de la pantalla. */
    data class Invalido(val campo: CampoDeOrigen) : OrigenEscrito
}

/**
 * Reglas de frontera para dueño, repositorio, rama y ruta, las mismas que usa el PC (`pc/`):
 * - dueño: letras, cifras y guiones, sin guion inicial, hasta 39 (sin `.` ni `_`, como en GitHub);
 * - repositorio: letras, cifras, `-`, `_` y `.`, hasta 100, y no puede ser `.` ni `..`.
 * Rama y ruta son más estrictas que GitHub a propósito: nada de `..`, ni `/` al inicio o al final,
 * ni caracteres que haya que escapar.
 */
object ValidadorDeOrigen {
    private val DUENO = Regex("[A-Za-z0-9][A-Za-z0-9-]{0,38}")
    private val REPO = Regex("[A-Za-z0-9._-]{1,100}")
    private val RAMA = Regex("[A-Za-z0-9._/-]{1,255}")
    private val SEGMENTO = Regex("[A-Za-z0-9._-]+")
    private const val LARGO_MAXIMO_RUTA = 255

    fun validar(dueno: String, repo: String, rama: String, ruta: String): OrigenEscrito {
        val origen = OrigenDeDatos(dueno.trim(), repo.trim(), rama.trim(), ruta.trim())
        val campo = when {
            !DUENO.matches(origen.dueno) -> CampoDeOrigen.DUENO
            !repoValido(origen.repo) -> CampoDeOrigen.REPO
            !ramaValida(origen.rama) -> CampoDeOrigen.RAMA
            !rutaValida(origen.ruta) -> CampoDeOrigen.RUTA
            else -> return OrigenEscrito.Valido(origen)
        }
        return OrigenEscrito.Invalido(campo)
    }

    private fun repoValido(r: String) = REPO.matches(r) && r != "." && r != ".."

    private fun ramaValida(r: String) = RAMA.matches(r) && !r.startsWith("-") && !r.endsWith(".lock") &&
        sinBarrasSueltas(r) && ".." !in r

    private fun rutaValida(r: String) = r.length <= LARGO_MAXIMO_RUTA && ".." !in r && sinBarrasSueltas(r) &&
        r.split('/').all { SEGMENTO.matches(it) && it != "." }

    /** Sin `/` al inicio, al final ni dos seguidas. */
    private fun sinBarrasSueltas(r: String) = !r.startsWith("/") && !r.endsWith("/") && "//" !in r
}
