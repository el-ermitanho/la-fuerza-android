package io.github.el_ermitanho.lafuerza.monitor

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException

/**
 * La historia en binario, con la versión en el primer byte. Si lo guardado no se entiende (otra versión, cortado,
 * valores imposibles) se empieza de nuevo con una historia vacía.
 */
object CodificadorDeHistoria {
    private const val VERSION = 1
    private const val NO_MEDIDO = -1

    fun codificar(lecturas: List<Lectura>): ByteArray {
        val bytes = ByteArrayOutputStream()
        DataOutputStream(bytes).run {
            writeByte(VERSION)
            writeByte(lecturas.size)
            lecturas.forEach { (enMs, medida) ->
                writeLong(enMs)
                writeByte(medida.cpu ?: NO_MEDIDO)
                writeByte(medida.ram ?: NO_MEDIDO)
                writeFloat(medida.bajada ?: NO_MEDIDO.toFloat())
                writeFloat(medida.subida ?: NO_MEDIDO.toFloat())
            }
        }
        return bytes.toByteArray()
    }

    fun decodificar(bytes: ByteArray?): List<Lectura> {
        if (bytes == null) return emptyList()
        return try {
            leer(DataInputStream(ByteArrayInputStream(bytes)))
        } catch (e: IOException) {
            emptyList()
        }
    }

    private fun leer(entrada: DataInputStream): List<Lectura> {
        exigir(entrada.readByte().toInt() == VERSION)
        val lecturas = List(entrada.readUnsignedByte()) { entrada.leerLectura() }
        exigir(entrada.read() == -1)
        exigir(lecturas.zipWithNext().all { (una, otra) -> una.enMs < otra.enMs })
        return lecturas
    }

    private fun DataInputStream.leerLectura() =
        Lectura(readLong(), Medida(leerPorcentaje(), leerPorcentaje(), leerVelocidad(), leerVelocidad()))

    private fun DataInputStream.leerPorcentaje(): Int? {
        val valor = readByte().toInt()
        exigir(valor in NO_MEDIDO..100)
        return valor.takeIf { it != NO_MEDIDO }
    }

    private fun DataInputStream.leerVelocidad(): Float? {
        val valor = readFloat()
        if (valor == NO_MEDIDO.toFloat()) return null
        exigir(valor in 0f..Float.MAX_VALUE)
        return valor
    }

    private fun exigir(condicion: Boolean) {
        if (!condicion) throw IOException("Historia ilegible")
    }
}
