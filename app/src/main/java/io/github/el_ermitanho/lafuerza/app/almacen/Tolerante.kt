package io.github.el_ermitanho.lafuerza.app.almacen

import java.time.DateTimeException

/** Ejecuta [lectura] y devuelve null si el dato guardado está corrupto. */
internal inline fun <T : Any> nullSiCorrupto(lectura: () -> T?): T? =
    try {
        lectura()
    } catch (e: IllegalArgumentException) {
        null
    } catch (e: NoSuchElementException) {
        null
    } catch (e: DateTimeException) {
        null
    }
