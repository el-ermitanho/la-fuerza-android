package io.github.el_ermitanho.lafuerza.app.almacen

import android.content.Context
import io.github.el_ermitanho.lafuerza.monitor.CodificadorDeHistoria
import io.github.el_ermitanho.lafuerza.monitor.Lectura
import java.io.File
import java.io.IOException

/** El último minuto de cada PC, en un archivo por PC. Perderlo no importa: se vuelve a llenar en un minuto. */
class Historias(context: Context) {
    private val carpeta = File(context.applicationContext.noBackupFilesDir, "historia")

    fun leer(idDelPc: String): List<Lectura> = CodificadorDeHistoria.decodificar(
        try {
            archivo(idDelPc).takeIf { it.exists() }?.readBytes()
        } catch (e: IOException) {
            null
        },
    )

    /** Escribe aparte y renombra: si el proceso muere a medias queda la historia anterior. */
    fun guardar(idDelPc: String, lecturas: List<Lectura>) {
        try {
            carpeta.mkdirs()
            val temporal = File(carpeta, "$idDelPc.nuevo")
            temporal.writeBytes(CodificadorDeHistoria.codificar(lecturas))
            temporal.renameTo(archivo(idDelPc))
        } catch (e: IOException) {
            // Sin espacio: la gráfica pierde un punto.
        }
    }

    fun borrar(idDelPc: String) {
        archivo(idDelPc).delete()
    }

    private fun archivo(idDelPc: String) = File(carpeta, "$idDelPc.bin")
}
