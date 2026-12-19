package io.github.el_ermitanho.lafuerza.monitor

/** Los PC emparejados en un solo texto (va cifrado): sus códigos separados por comas. */
object ListaDePcs {
    private const val MAXIMO = 10
    private const val SEPARADOR = ","

    fun leer(texto: String?): List<Pc> = texto.orEmpty().split(SEPARADOR).mapNotNull(CodigoDeEmparejamiento::leer)

    fun escribir(pcs: List<Pc>): String = pcs.joinToString(SEPARADOR, transform = CodigoDeEmparejamiento::escribir)

    /** Agrega [pc], o lo reemplaza si ya estaba (mismo certificado). null si no cabe otro. */
    fun emparejar(pcs: List<Pc>, pc: Pc): List<Pc>? = when {
        pcs.any { it.id == pc.id } -> pcs.map { if (it.id == pc.id) pc else it }
        pcs.size < MAXIMO -> pcs + pc
        else -> null
    }

    fun quitar(pcs: List<Pc>, id: String): List<Pc> = pcs.filterNot { it.id == id }
}
