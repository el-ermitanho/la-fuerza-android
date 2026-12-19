package io.github.el_ermitanho.lafuerza.monitor

/**
 * Un PC emparejado. [huella] es el SHA-256 (hexadecimal) de su certificado: el celular solo habla con quien lo tenga,
 * sin importar la dirección. [direcciones] va de la más probable a la menos.
 */
data class Pc(
    val nombre: String,
    val direcciones: List<String>,
    val puerto: Int,
    val huella: String,
    val clave: String,
) {
    val id: String get() = huella.take(LARGO_DEL_ID)

    /** La que acaba de responder pasa al frente. */
    fun conDireccion(direccion: String): Pc =
        copy(direcciones = (listOf(direccion) + (direcciones - direccion)).take(MAX_DIRECCIONES))

    /** Sin la clave: esto puede acabar en un registro. */
    override fun toString() = "Pc($nombre, $direcciones, $puerto)"

    companion object {
        const val MAX_DIRECCIONES = 8
        private const val LARGO_DEL_ID = 16
    }
}
