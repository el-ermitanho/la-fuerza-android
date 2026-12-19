package io.github.el_ermitanho.lafuerza.monitor

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException

/**
 * El estado en binario, con la versión en el primer byte. Lo guardado que no se entienda (otra versión, cortado,
 * valores imposibles) da el estado vacío: se vuelve a empezar, sin inventar datos.
 */
object CodificadorDelEstado {
    private const val VERSION = 1
    private const val NO_MEDIDO = -1

    fun codificar(estado: EstadoDelMonitor): ByteArray {
        val bytes = ByteArrayOutputStream()
        DataOutputStream(bytes).run {
            writeByte(VERSION)
            writeBoolean(estado.referencia != null)
            estado.referencia?.let {
                writeLong(it.bytes)
                writeLong(it.enMs)
            }
            writeByte(estado.lecturas.size)
            estado.lecturas.forEach { escribir(it) }
        }
        return bytes.toByteArray()
    }

    fun decodificar(bytes: ByteArray?): EstadoDelMonitor {
        if (bytes == null) return EstadoDelMonitor.VACIO
        return try {
            leer(DataInputStream(ByteArrayInputStream(bytes))).takeIf(::esPosible) ?: EstadoDelMonitor.VACIO
        } catch (e: IOException) {
            EstadoDelMonitor.VACIO
        }
    }

    private fun DataOutputStream.escribir(lectura: Lectura) {
        writeLong(lectura.enMs)
        writeByte(lectura.cpu ?: NO_MEDIDO)
        writeByte(lectura.ram ?: NO_MEDIDO)
        writeByte(lectura.bateria ?: NO_MEDIDO)
        writeFloat(lectura.red ?: NO_MEDIDO.toFloat())
    }

    private fun leer(entrada: DataInputStream): EstadoDelMonitor {
        if (entrada.readByte().toInt() != VERSION) throw IOException("Versión desconocida")
        val referencia = if (entrada.readBoolean()) ReferenciaDeRed(entrada.readLong(), entrada.readLong()) else null
        val lecturas = List(entrada.readUnsignedByte()) { entrada.leerLectura() }
        if (entrada.read() != -1) throw IOException("Sobran datos")
        return EstadoDelMonitor(referencia, lecturas)
    }

    private fun DataInputStream.leerLectura() =
        Lectura(readLong(), leerPorcentaje(), leerPorcentaje(), leerPorcentaje(), readFloat().takeIf { it != NO_MEDIDO.toFloat() })

    private fun DataInputStream.leerPorcentaje(): Int? = readByte().toInt().takeIf { it != NO_MEDIDO }

    private fun esPosible(estado: EstadoDelMonitor): Boolean =
        (estado.referencia == null || estado.referencia.bytes >= 0) &&
            estado.lecturas.all(::esPosible) &&
            estado.lecturas.zipWithNext().all { (una, otra) -> una.enMs < otra.enMs }

    private fun esPosible(lectura: Lectura): Boolean =
        listOfNotNull(lectura.cpu, lectura.ram, lectura.bateria).all { it in 0..100 } &&
            (lectura.red == null || (lectura.red.isFinite() && lectura.red >= 0f))
}
