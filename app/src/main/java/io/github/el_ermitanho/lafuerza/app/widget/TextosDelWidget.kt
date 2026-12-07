package io.github.el_ermitanho.lafuerza.app.widget

import io.github.el_ermitanho.lafuerza.app.dominio.Ritmo
import java.time.Duration
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

/** Los textos del widget y de la pantalla. Puros (la app es solo en español). */
object TextosDelWidget {
    private val ESPANOL: Locale = Locale.forLanguageTag("es")
    private val HORA = DateTimeFormatter.ofPattern("HH:mm")
    private const val SIN_VALOR = "—"
    private const val MINUTOS_POR_HORA = 60L
    private const val HORAS_HASTA_DIAS = 48L

    fun centro(m: ModeloWidget): String = m.usado?.let { "${it.entero} %" } ?: SIN_VALOR

    /** Bajo el número: «semana», «dato viejo», o el motivo corto si no hay número. */
    fun debajoDelNumero(m: ModeloWidget): String = when {
        m.usado == null -> motivo(m.motivo ?: Motivo.SIN_DATOS)
        m.viejo -> "dato viejo"
        else -> "semana"
    }

    fun motivo(motivo: Motivo): String = when (motivo) {
        Motivo.SIN_DATOS -> "Sin datos"
        Motivo.SIN_SEMANA -> "Sin semana"
        Motivo.SIN_TOKEN -> "Sin token"
        Motivo.SIN_REPOSITORIO -> "Sin repositorio"
        Motivo.TOKEN_RECHAZADO -> "Token rechazado"
        Motivo.SIN_PERMISO -> "Sin permiso"
        Motivo.NO_ENCONTRADO -> "No encontrado"
        Motivo.LIMITE_DE_PETICIONES -> "Límite de GitHub"
        Motivo.SIN_CONEXION -> "Sin conexión"
        Motivo.RESPUESTA_INVALIDA -> "Dato inválido"
        Motivo.FORMATO_NO_SOPORTADO -> "Formato nuevo"
        Motivo.SERVIDOR -> "Error de GitHub"
    }

    fun ritmo(ritmo: Ritmo): String = when (ritmo) {
        Ritmo.HOLGADO -> "Te sobra"
        Ritmo.PAREJO -> "Parejo"
        Ritmo.ADELANTADO -> "Vas adelantado"
        Ritmo.AGOTADO -> "Límite agotado"
    }

    /** Para la descripción accesible: «vas adelantado». */
    fun ritmoEnFrase(ritmo: Ritmo): String = when (ritmo) {
        Ritmo.HOLGADO -> "te sobra"
        Ritmo.PAREJO -> "vas parejo"
        Ritmo.ADELANTADO -> "vas adelantado"
        Ritmo.AGOTADO -> "límite agotado"
    }

    /** La línea de estado: el aviso si lo hay, si no el ritmo. */
    fun estado(m: ModeloWidget): String? = aviso(m) ?: m.ritmo?.let(::ritmo)

    /** Solo lo que merece una línea en el widget: una falla o que la semana ya se reinició. */
    fun aviso(m: ModeloWidget): String? = when {
        m.motivo != null -> motivo(m.motivo)
        m.reiniciada -> "Reiniciada, esperando dato nuevo"
        else -> null
    }

    /** «reinicia mié 21:00» en [zona]. */
    fun reinicio(m: ModeloWidget, zona: ZoneId): String? = m.reinicia?.atZone(zona)?.let {
        "reinicia ${it.dayOfWeek.getDisplayName(TextStyle.SHORT, ESPANOL).removeSuffix(".")} ${it.format(HORA)}"
    }

    fun hace(d: Duration): String = when {
        d.toMinutes() < 1 -> "hace un momento"
        d.toMinutes() < MINUTOS_POR_HORA -> "hace ${d.toMinutes()} min"
        d.toHours() < HORAS_HASTA_DIAS -> "hace ${d.toHours()} h"
        else -> "hace ${d.toDays()} d"
    }

    /** «hace 5 min», con «· dato viejo» si pasó de 6 h. */
    fun actualizado(m: ModeloWidget): String? =
        m.actualizadoHace?.let { hace(it) + if (m.viejo) " · dato viejo" else "" }

    /** «reinicia mié 21:00 · hace 5 min». */
    fun reinicioYHace(m: ModeloWidget, zona: ZoneId): String? =
        listOfNotNull(reinicio(m, zona), actualizado(m)).takeIf { it.isNotEmpty() }?.joinToString(" · ")

    fun sesion(m: ModeloWidget, zona: ZoneId): String? = m.sesion?.let {
        "sesión 5 h: ${it.usado.entero} % · reinicia ${it.reinicia.atZone(zona).format(HORA)}"
    }

    /** Para lectores de pantalla: «41 % de la semana usado; vas adelantado, el tiempo va en 35 %». */
    fun descripcion(m: ModeloWidget): String {
        val usado = m.usado ?: return "Sin dato de uso: ${debajoDelNumero(m)}"
        val viejo = if (m.viejo) " (dato viejo)" else ""
        val ritmo = m.ritmo?.let(::ritmoEnFrase)
        val detalle = if (ritmo != null && m.tiempo != null) "; $ritmo, el tiempo va en ${m.tiempo.entero} %" else ""
        return "${usado.entero} % de la semana usado$viejo$detalle"
    }
}
