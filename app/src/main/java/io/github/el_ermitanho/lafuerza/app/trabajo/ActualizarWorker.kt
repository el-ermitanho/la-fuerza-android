package io.github.el_ermitanho.lafuerza.app.trabajo

import android.content.Context
import androidx.glance.appwidget.updateAll
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import io.github.el_ermitanho.lafuerza.app.almacen.Almacenes
import io.github.el_ermitanho.lafuerza.app.almacen.CombinadorDeLecturas
import io.github.el_ermitanho.lafuerza.app.casos.FuenteDeUso
import io.github.el_ermitanho.lafuerza.app.casos.MedirSemana
import io.github.el_ermitanho.lafuerza.app.datos.TransporteHttps
import io.github.el_ermitanho.lafuerza.app.datos.UsoAnthropic
import io.github.el_ermitanho.lafuerza.app.widget.FuerzaWidget
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant

/**
 * Mide la semana, guarda el resultado y repinta el widget.
 * Siempre termina con éxito: si la consulta falla, el periodo siguiente lo vuelve a intentar (sin bucles de reintento).
 */
class ActualizarWorker(context: Context, parametros: WorkerParameters) : CoroutineWorker(context, parametros) {

    override suspend fun doWork(): Result {
        withContext(Dispatchers.IO) { medirYGuardar(Almacenes(applicationContext)) }
        FuerzaWidget().updateAll(applicationContext)
        return Result.success()
    }

    private fun medirYGuardar(almacenes: Almacenes) {
        val medicion = MedirSemana(fuenteDeUso(almacenes)).medir(almacenes.ajustes.leer(), Instant.now())
        almacenes.lecturas.guardar(CombinadorDeLecturas.combinar(almacenes.lecturas.leer(), medicion))
    }

    private fun fuenteDeUso(almacenes: Almacenes): FuenteDeUso =
        UsoAnthropic(clave = { almacenes.boveda.leer() }, transporte = TransporteHttps(), versionApp = versionDeLaApp())

    @Suppress("DEPRECATION")
    private fun versionDeLaApp(): String =
        applicationContext.packageManager.getPackageInfo(applicationContext.packageName, 0).versionName ?: VERSION_DESCONOCIDA

    private companion object {
        const val VERSION_DESCONOCIDA = "0"
    }
}
