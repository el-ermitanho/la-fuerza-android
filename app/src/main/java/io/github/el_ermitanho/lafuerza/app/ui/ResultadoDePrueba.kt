package io.github.el_ermitanho.lafuerza.app.ui

import io.github.el_ermitanho.lafuerza.app.almacen.UltimaLectura
import io.github.el_ermitanho.lafuerza.app.casos.Falla
import io.github.el_ermitanho.lafuerza.app.casos.Uso
import io.github.el_ermitanho.lafuerza.app.widget.PresentadorWidget
import io.github.el_ermitanho.lafuerza.app.widget.TextosDelWidget
import java.time.Instant
import java.time.ZoneId

/** El texto que deja el botón «Probar». Puro. Nunca incluye el token. */
object ResultadoDePrueba {

    fun texto(uso: Uso, ahora: Instant, zona: ZoneId): String = when (uso) {
        is Uso.Leido -> correcta(uso, ahora, zona)
        is Uso.NoLeido -> "No se pudo leer: ${explicacion(uso.falla)}."
    }

    private fun correcta(uso: Uso.Leido, ahora: Instant, zona: ZoneId): String {
        val m = PresentadorWidget.presentar(UltimaLectura(uso.dato, null, ahora), ahora)
        val hace = TextosDelWidget.actualizado(m).orEmpty()
        val usado = m.usado ?: return "Lectura correcta, pero uso.json no trae la semana todavía ($hace)."
        return "Lectura correcta: semana ${usado.entero} %, ${TextosDelWidget.reinicio(m, zona)}, $hace."
    }

    fun explicacion(falla: Falla): String = when (falla) {
        Falla.SIN_TOKEN -> "falta el token"
        Falla.SIN_REPOSITORIO -> "falta el dueño del repositorio"
        Falla.TOKEN_RECHAZADO -> "GitHub rechazó el token (vencido, revocado o mal copiado)"
        Falla.SIN_PERMISO -> "el token no tiene permiso de lectura (Contents: Read-only) sobre ese repositorio"
        Falla.NO_ENCONTRADO -> "no existe ese repositorio, rama o archivo, o el token no tiene acceso a él"
        Falla.LIMITE_DE_PETICIONES -> "GitHub limitó las peticiones; prueba en unos minutos"
        Falla.SIN_CONEXION -> "sin conexión con api.github.com"
        Falla.RESPUESTA_INVALIDA -> "uso.json no tiene el formato esperado"
        Falla.FORMATO_NO_SOPORTADO -> "uso.json es de una versión más nueva; actualiza La Fuerza"
        Falla.SERVIDOR -> "GitHub respondió con un error; prueba más tarde"
    }
}
