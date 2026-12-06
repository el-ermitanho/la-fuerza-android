package io.github.el_ermitanho.lafuerza.app.trabajo

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import java.util.concurrent.TimeUnit

/** Encola las actualizaciones. Es seguro llamarlo las veces que haga falta. */
object Programador {
    private const val TRABAJO_PERIODICO = "lafuerza.actualizar.periodico"
    private const val TRABAJO_INMEDIATO = "lafuerza.actualizar.ahora"
    private const val MINUTOS_ENTRE_ACTUALIZACIONES = 15L

    /** Cada 15 min, solo con red. Si ya está programado, no lo toca. */
    fun asegurarPeriodico(context: Context) {
        val peticion = PeriodicWorkRequestBuilder<ActualizarWorker>(MINUTOS_ENTRE_ACTUALIZACIONES, TimeUnit.MINUTES)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        WorkManager.getInstance(context)
            .enqueueUniquePeriodicWork(TRABAJO_PERIODICO, ExistingPeriodicWorkPolicy.KEEP, peticion)
    }

    /**
     * Ahora mismo, también sin red: el tiempo de la semana se recalcula igual.
     * KEEP: tocar el widget muchas veces seguidas no multiplica las consultas a la API.
     */
    fun actualizarYa(context: Context) {
        WorkManager.getInstance(context)
            .enqueueUniqueWork(TRABAJO_INMEDIATO, ExistingWorkPolicy.KEEP, OneTimeWorkRequestBuilder<ActualizarWorker>().build())
    }
}
