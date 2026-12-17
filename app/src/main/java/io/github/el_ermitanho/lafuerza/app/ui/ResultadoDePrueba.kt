package io.github.el_ermitanho.lafuerza.app.ui

import io.github.el_ermitanho.lafuerza.app.almacen.UltimaLectura
import io.github.el_ermitanho.lafuerza.app.casos.Uso
import io.github.el_ermitanho.lafuerza.app.datos.Visibilidad
import io.github.el_ermitanho.lafuerza.app.widget.PresentadorWidget
import io.github.el_ermitanho.lafuerza.app.widget.Textos
import java.time.Instant
import java.time.ZoneId

/** El texto que deja el botón «Probar». Puro. Nunca incluye el token. */
object ResultadoDePrueba {
    private const val COMO_HACERLO_PRIVADO = "(GitHub → Settings → General → Danger Zone → Change visibility)"

    fun texto(uso: Uso, visibilidad: Visibilidad, ahora: Instant, zona: ZoneId): String {
        val lectura = when (uso) {
            is Uso.Leido -> correcta(uso, ahora, zona)
            is Uso.NoLeido -> "No se pudo leer: ${Textos.explicacion(uso.falla)}."
        }
        return when (visibilidad) {
            Visibilidad.PUBLICO -> "${Textos.AVISO_REPO_PUBLICO} $COMO_HACERLO_PRIVADO. $lectura"
            Visibilidad.DESCONOCIDA -> "$lectura No se pudo comprobar si el repo es privado."
            Visibilidad.NO_PUBLICO -> lectura
        }
    }

    private fun correcta(uso: Uso.Leido, ahora: Instant, zona: ZoneId): String {
        val modelo = PresentadorWidget.presentar(UltimaLectura(uso.dato, null, ahora), ahora)
        val hace = Textos.actualizado(modelo).orEmpty()
        val usado = modelo.usado ?: return "Lectura correcta, pero uso.json no trae la semana todavía ($hace)."
        return "Lectura correcta: semana ${usado.entero} %, ${Textos.reinicio(modelo, zona)}, $hace."
    }
}
