package io.github.el_ermitanho.lafuerza.monitor

import kotlin.math.roundToInt

/** Lee la respuesta de `/api/5/all` de Glances. Viene de la red: cada dato se comprueba por separado. */
object LectorDeGlances {
    /** null si el texto no es de Glances o no trae ningún dato útil. */
    fun leer(cuerpo: String): Medida? {
        val raiz = try {
            Json.parsear(cuerpo) as? Map<*, *>
        } catch (e: JsonInvalido) {
            null
        } ?: return null
        val tarjetas = tarjetasDeRed(raiz["network"])
        return Medida(
            cpu = porcentaje(raiz["cpu"], "total"),
            ram = porcentaje(raiz["mem"], "percent"),
            bajada = sumar(tarjetas, "bytes_recv"),
            subida = sumar(tarjetas, "bytes_sent"),
        ).takeIf { it != Medida.NADA }
    }

    private fun porcentaje(modulo: Any?, campo: String): Int? =
        numero(modulo, campo)?.takeIf { it in 0.0..100.0 }?.roundToInt()

    /** Las que están en uso; la local (loopback) es el PC hablando consigo mismo. */
    private fun tarjetasDeRed(modulo: Any?): List<Map<*, *>> =
        ((modulo as? Map<*, *>)?.get("data") as? List<*>).orEmpty()
            .filterIsInstance<Map<*, *>>()
            .filter { it["is_up"] == true && it["hidden"] != true }
            .filterNot { (it["interface_name"] as? String).orEmpty().startsWith("Loopback", ignoreCase = true) }

    private fun sumar(tarjetas: List<Map<*, *>>, campo: String): Float? =
        tarjetas.mapNotNull { tarjeta -> numero(tarjeta, campo)?.takeIf { it >= 0 } }
            .takeIf { it.isNotEmpty() }?.sum()?.toFloat()

    private fun numero(objeto: Any?, campo: String): Double? =
        ((objeto as? Map<*, *>)?.get(campo) as? Number)?.toDouble()
}
