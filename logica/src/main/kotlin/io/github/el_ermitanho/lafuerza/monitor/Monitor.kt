package io.github.el_ermitanho.lafuerza.monitor

/** Lo leído de Android en un paso. null = no se puede medir. */
data class Crudas(val cpu: Int?, val ram: Int?, val bateria: Int?, val bytesDeRed: Long?)

/** Un punto de la historia. [enMs] es el reloj de arranque; [red], bytes por segundo. */
data class Lectura(val enMs: Long, val cpu: Int?, val ram: Int?, val bateria: Int?, val red: Float?)

/** Todo lo que hay que recordar entre un paso y el siguiente. Las lecturas van de la más vieja a la más nueva. */
data class EstadoDelMonitor(val referencia: ReferenciaDeRed?, val lecturas: List<Lectura>) {
    val ultima: Lectura? get() = lecturas.lastOrNull()

    companion object {
        val VACIO = EstadoDelMonitor(null, emptyList())
    }
}

/** Una muestra por paso, compartida por todos los widgets. */
object Monitor {
    const val VENTANA_MS = 60_000L

    /** Dos avisos casi juntos (p. ej. al redimensionar) no son dos muestras. */
    private const val SEPARACION_MINIMA_MS = 1_000L

    fun tomar(estado: EstadoDelMonitor, crudas: Crudas, ahoraMs: Long): EstadoDelMonitor {
        val previas = deEsteArranque(estado.lecturas, ahoraMs)
        if (previas.isNotEmpty() && ahoraMs - previas.last().enMs < SEPARACION_MINIMA_MS) return estado
        val referencia = crudas.bytesDeRed?.let { ReferenciaDeRed(it, ahoraMs) }
        val red = referencia?.let { Red.velocidad(estado.referencia, it) }
        val nueva = Lectura(ahoraMs, crudas.cpu, crudas.ram, crudas.bateria, red)
        return EstadoDelMonitor(referencia, previas.filter { it.enMs >= ahoraMs - VENTANA_MS } + nueva)
    }

    /** Si la última lectura está en el futuro, el reloj de arranque volvió a cero: todas son de antes del reinicio. */
    private fun deEsteArranque(lecturas: List<Lectura>, ahoraMs: Long): List<Lectura> =
        if (lecturas.isNotEmpty() && lecturas.last().enMs > ahoraMs) emptyList() else lecturas
}
