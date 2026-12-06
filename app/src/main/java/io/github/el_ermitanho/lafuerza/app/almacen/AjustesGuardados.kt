package io.github.el_ermitanho.lafuerza.app.almacen

import io.github.el_ermitanho.lafuerza.app.casos.Ajustes
import io.github.el_ermitanho.lafuerza.app.dominio.Presupuesto
import io.github.el_ermitanho.lafuerza.app.dominio.QueContar
import io.github.el_ermitanho.lafuerza.app.dominio.Reinicio
import java.time.DayOfWeek
import java.time.LocalTime
import java.time.ZoneId

interface RepositorioDeAjustes {
    fun leer(): Ajustes
    fun guardar(a: Ajustes)
}

/** Los únicos valores por defecto de la app. */
object AjustesPorDefecto {
    val DIA_DE_REINICIO: DayOfWeek = DayOfWeek.WEDNESDAY
    val HORA_DE_REINICIO: LocalTime = LocalTime.of(21, 0)
    val QUE_CONTAR = QueContar()

    fun zona(): ZoneId = ZoneId.systemDefault()

    fun ajustes() = Ajustes(Reinicio(DIA_DE_REINICIO, HORA_DE_REINICIO, zona()), null, QUE_CONTAR)
}

/** Pasa [Ajustes] a texto clave-valor y de vuelta. Pura: no usa Android. Dato corrupto → valor por defecto. */
object CodificadorDeAjustes {
    const val DIA = "dia"
    const val HORA = "hora"
    const val ZONA = "zona"
    const val PRESUPUESTO = "presupuesto"
    const val ESCRITURA_CACHE = "escritura_cache"
    const val LECTURA_CACHE = "lectura_cache"

    fun codificar(a: Ajustes): Map<String, String> = buildMap {
        put(DIA, a.reinicio.dia.name)
        put(HORA, a.reinicio.hora.toString())
        put(ZONA, a.reinicio.zona.id)
        a.presupuesto?.let { put(PRESUPUESTO, it.tokensPorSemana.toString()) }
        put(ESCRITURA_CACHE, a.queContar.escrituraCache.toString())
        put(LECTURA_CACHE, a.queContar.lecturaCache.toString())
    }

    fun decodificar(datos: Map<String, String>): Ajustes {
        val defecto = AjustesPorDefecto.ajustes()
        val reinicio = Reinicio(
            dia = leer(datos[DIA], defecto.reinicio.dia) { DayOfWeek.valueOf(it) },
            hora = leer(datos[HORA], defecto.reinicio.hora) { LocalTime.parse(it) },
            zona = leer(datos[ZONA], defecto.reinicio.zona) { ZoneId.of(it) },
        )
        val queContar = QueContar(
            escrituraCache = leer(datos[ESCRITURA_CACHE], defecto.queContar.escrituraCache) { it.toBooleanStrict() },
            lecturaCache = leer(datos[LECTURA_CACHE], defecto.queContar.lecturaCache) { it.toBooleanStrict() },
        )
        return Ajustes(reinicio, presupuesto(datos[PRESUPUESTO]), queContar)
    }

    private fun presupuesto(texto: String?): Presupuesto? =
        texto?.let { siEsValido { Presupuesto(it.toLong()) } }

    private fun <T : Any> leer(texto: String?, defecto: T, convertir: (String) -> T): T =
        texto?.let { siEsValido { convertir(it) } } ?: defecto
}
