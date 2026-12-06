package io.github.el_ermitanho.lafuerza.app.almacen

import android.content.SharedPreferences
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate

/** Todo lo guardado como texto (esta app solo guarda textos). */
internal fun SharedPreferences.comoTextos(): Map<String, String> =
    all.mapNotNull { (clave, valor) -> (valor as? String)?.let { clave to it } }.toMap()

/** Deja exactamente [datos], sin pasar por un estado vacío intermedio. */
internal fun SharedPreferences.reemplazarCon(datos: Map<String, String>) {
    val edicion = edit()
    (all.keys - datos.keys).forEach { edicion.remove(it) }
    datos.forEach { (clave, valor) -> edicion.putString(clave, valor) }
    edicion.apply()
}

/** Avisa cada vez que algo guardado cambia (emite una vez al empezar). */
internal fun SharedPreferences.cambios(): Flow<Unit> = callbackFlow {
    val oyente = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> trySend(Unit) }
    registerOnSharedPreferenceChangeListener(oyente)
    trySend(Unit)
    awaitClose { unregisterOnSharedPreferenceChangeListener(oyente) }
}.conflate()
