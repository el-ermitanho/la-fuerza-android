package io.github.el_ermitanho.lafuerza.monitor

/** Direcciones IPv4 de la red de la casa o del cable USB. */
object Subred {
    private const val PREFIJO_MAS_AMPLIO = 24
    private const val BITS = 32

    /**
     * Las demás direcciones de la red de [direccion], para buscar el PC cuando cambió la suya. Nunca más de 253:
     * en una red enorme solo se miran las cercanas.
     */
    fun vecinos(direccion: String, prefijo: Int): List<String> {
        val propia = aNumero(direccion)?.takeIf(::esPrivada) ?: return emptyList()
        val tamano = 1L shl (BITS - prefijo.coerceIn(PREFIJO_MAS_AMPLIO, BITS))
        val red = propia - propia % tamano
        // La primera es la de la red y la última la de difusión: no son de ningún equipo.
        return (red + 1..red + tamano - 2).filter { it != propia }.map(::aTexto)
    }

    /** Escrita como IPv4 normal y dentro de 10/8, 172.16/12 o 192.168/16. */
    fun esPrivada(direccion: String): Boolean = aNumero(direccion)?.let(::esPrivada) ?: false

    private fun esPrivada(numero: Long): Boolean {
        val primero = numero shr 24
        val segundo = numero shr 16 and 0xFF
        return primero == 10L || (primero == 172L && segundo in 16..31) || (primero == 192L && segundo == 168L)
    }

    private fun aNumero(direccion: String): Long? {
        val partes = direccion.split(".").map { parte -> parte.toLongOrNull()?.takeIf { it in 0..255 && it.toString() == parte } }
        if (partes.size != 4) return null
        return partes.fold(0L) { numero, parte -> numero * 256 + (parte ?: return null) }
    }

    private fun aTexto(numero: Long): String = listOf(24, 16, 8, 0).joinToString(".") { (numero shr it and 0xFF).toString() }
}
