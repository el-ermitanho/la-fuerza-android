package io.github.el_ermitanho.lafuerza.app.trabajo

import android.content.Context
import androidx.glance.appwidget.updateAll
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import io.github.el_ermitanho.lafuerza.app.almacen.Almacenes
import io.github.el_ermitanho.lafuerza.app.almacen.CombinadorDeLecturas
import io.github.el_ermitanho.lafuerza.app.casos.Uso
import io.github.el_ermitanho.lafuerza.app.registro.Registro
import io.github.el_ermitanho.lafuerza.app.widget.FuerzaWidget
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant

/**
 * Lee `uso.json`, guarda el resultado y repinta el widget.
 * Siempre termina con éxito: si la lectura falla, el periodo siguiente lo vuelve a intentar (sin bucles de reintento).
 */
class ActualizarWorker(context: Context, parametros: WorkerParameters) : CoroutineWorker(context, parametros) {

    override suspend fun doWork(): Result {
        withContext(Dispatchers.IO) { leerYGuardar(Almacenes(applicationContext)) }
        FuerzaWidget().updateAll(applicationContext)
        return Result.success()
    }

    private fun leerYGuardar(almacenes: Almacenes) {
        val uso = Fuentes.github(applicationContext, almacenes).leer()
        if (uso is Uso.NoLeido) Registro.evento("LECTURA", "falla", "motivo" to uso.falla.name)
        almacenes.lecturas.guardar(CombinadorDeLecturas.combinar(almacenes.lecturas.leer(), uso, Instant.now()))
    }
}
