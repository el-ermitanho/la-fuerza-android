package io.github.el_ermitanho.lafuerza.app.almacen

import android.app.job.JobScheduler
import android.content.Context
import java.io.File

/** Lo que WorkManager y Glance dejaron de la 0.2. Esta versión no usa trabajos programados, así que se cancelan todos. */
object LimpiezaDeLaVersionVieja {
    fun aplicar(context: Context) {
        val app = context.applicationContext
        app.getSystemService(JobScheduler::class.java).cancelAll()
        listOf("", "-shm", "-wal", "-journal").forEach { File(app.noBackupFilesDir, "androidx.work.workdb$it").delete() }
        File(app.filesDir, "datastore").deleteRecursively()
    }
}
