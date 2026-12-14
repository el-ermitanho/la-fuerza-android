package io.github.el_ermitanho.lafuerza.app.widget

import io.github.el_ermitanho.lafuerza.app.casos.Falla
import io.github.el_ermitanho.lafuerza.app.dominio.Ritmo
import java.time.DayOfWeek
import java.time.Duration
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * Todos los textos de la app (widget y pantalla de ajustes), en un solo lugar. Puros; la app es solo en español.
 * Las líneas del widget son cortas (≤ [MAX_CARACTERES_LINEA]) para que quepan a 10 sp en la columna más angosta.
 */
object Textos {
    const val MAX_CARACTERES_LINEA = 16

    private val HORA = DateTimeFormatter.ofPattern("HH:mm")
    private const val SIN_VALOR = "—"
    private const val MINUTOS_POR_HORA = 60L
    private const val HORAS_HASTA_DIAS = 48L
    private const val REINICIADA = "Reiniciada"
    private const val DATO_VIEJO = "dato viejo"
    private const val FECHA_FUTURA = "fecha futura"

    /** Tabla propia: no depende de cómo abrevie el JDK de cada teléfono («mié.» o «mié»). */
    private val DIAS = mapOf(
        DayOfWeek.MONDAY to "lun",
        DayOfWeek.TUESDAY to "mar",
        DayOfWeek.WEDNESDAY to "mié",
        DayOfWeek.THURSDAY to "jue",
        DayOfWeek.FRIDAY to "vie",
        DayOfWeek.SATURDAY to "sáb",
        DayOfWeek.SUNDAY to "dom",
    )

    fun dia(dia: DayOfWeek): String = DIAS.getValue(dia)

    fun centro(modelo: ModeloWidget): String = modelo.usado?.let { "${it.entero} %" } ?: SIN_VALOR

    /**
     * Bajo el número. Sin número: el motivo corto. Si hay líneas de texto aparte, «semana» o «dato viejo».
     * Si solo cabe el medidor, lo que dice si el dato está vivo: «dato viejo», la falla, «Reiniciada» o «hace X».
     */
    fun debajoDelNumero(modelo: ModeloWidget, disposicion: Disposicion): String = when {
        modelo.usado == null -> motivo(modelo.motivo ?: Motivo.SinDatos)
        disposicion != Disposicion.SOLO_MEDIDOR -> if (modelo.viejo) DATO_VIEJO else "semana"
        else -> frescura(modelo) ?: modelo.motivo?.let(::motivo) ?: REINICIADA.takeIf { modelo.reiniciada }
            ?: modelo.actualizadoHace?.let(::hace) ?: "semana"
    }

    /** Motivo corto para el widget (≤ [MAX_CARACTERES_LINEA]). */
    fun motivo(motivo: Motivo): String = when (motivo) {
        Motivo.SinDatos -> "Sin datos"
        Motivo.SinSemana -> "Sin semana"
        Motivo.RepoPublico -> "Repo público"
        is Motivo.PorFalla -> corto(motivo.falla)
    }

    /** Cada falla en pocas palabras (widget). La explicación larga está justo debajo, en [explicacion]. */
    fun corto(falla: Falla): String = when (falla) {
        Falla.SIN_TOKEN -> "Sin token"
        Falla.SIN_REPOSITORIO -> "Sin repositorio"
        Falla.TOKEN_RECHAZADO -> "Token rechazado"
        Falla.TOKEN_CLASICO -> "Token clásico"
        Falla.SIN_PERMISO -> "Sin permiso"
        Falla.NO_ENCONTRADO -> "No encontrado"
        Falla.LIMITE_DE_PETICIONES -> "Límite de GitHub"
        Falla.SIN_CONEXION -> "Sin conexión"
        Falla.RESPUESTA_INVALIDA -> "Dato inválido"
        Falla.FORMATO_NO_SOPORTADO -> "Formato nuevo"
        Falla.SERVIDOR -> "Error de GitHub"
    }

    /** Cada falla explicada (pantalla de ajustes, botón «Probar»). */
    fun explicacion(falla: Falla): String = when (falla) {
        Falla.SIN_TOKEN -> "falta el token"
        Falla.SIN_REPOSITORIO -> "falta el dueño del repositorio"
        Falla.TOKEN_RECHAZADO -> "GitHub rechazó el token (vencido, revocado o mal copiado)"
        Falla.TOKEN_CLASICO ->
            "el token es clásico (ghp_…) y alcanza a todos tus repositorios: crea uno fine-grained de solo lectura"
        Falla.SIN_PERMISO -> "el token no tiene permiso de lectura (Contents: Read-only) sobre ese repositorio"
        Falla.NO_ENCONTRADO -> "no existe ese repositorio, rama o archivo, o el token no tiene acceso a él"
        Falla.LIMITE_DE_PETICIONES -> "GitHub limitó las peticiones; prueba en unos minutos"
        Falla.SIN_CONEXION -> "sin conexión con api.github.com"
        Falla.RESPUESTA_INVALIDA -> "uso.json no tiene el formato esperado"
        Falla.FORMATO_NO_SOPORTADO -> "uso.json es de una versión más nueva; actualiza La Fuerza"
        Falla.SERVIDOR -> "GitHub respondió con un error; prueba más tarde"
    }

    const val AVISO_REPO_PUBLICO = "El repo es público: hazlo privado"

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

    /** La línea de estado de la pantalla: el aviso si lo hay, si no el ritmo. */
    fun estado(modelo: ModeloWidget): String? = aviso(modelo) ?: modelo.ritmo?.let(::ritmo)

    /** Aviso de la pantalla: una falla, el repo público (en grande) o que la semana ya se reinició. */
    fun aviso(modelo: ModeloWidget): String? = when (val motivo = modelo.motivo) {
        Motivo.RepoPublico -> AVISO_REPO_PUBLICO
        null -> "Reiniciada, esperando dato nuevo".takeIf { modelo.reiniciada }
        else -> motivo(motivo)
    }

    /** «reinicia mié 21:00» en [zona]. */
    fun reinicio(modelo: ModeloWidget, zona: ZoneId): String? = diaYHora(modelo, zona)?.let { "reinicia $it" }

    fun hace(duracion: Duration): String = when {
        duracion.toMinutes() < 1 -> "hace un momento"
        duracion.toMinutes() < MINUTOS_POR_HORA -> "hace ${duracion.toMinutes()} min"
        duracion.toHours() < HORAS_HASTA_DIAS -> "hace ${duracion.toHours()} h"
        else -> "hace ${duracion.toDays()} d"
    }

    /** Para la pantalla: «hace 5 min», con «· dato viejo» si pasó de 6 h; o el aviso de fecha futura. */
    fun actualizado(modelo: ModeloWidget): String? = when {
        modelo.fechaFutura -> "fecha en el futuro: revisa el reloj del PC"
        else -> modelo.actualizadoHace?.let { hace(it) + if (modelo.viejo) " · $DATO_VIEJO" else "" }
    }

    fun sesion(modelo: ModeloWidget, zona: ZoneId): String? = modelo.sesion?.let {
        "sesión 5 h: ${it.usado.entero} % · reinicia ${it.reinicia.atZone(zona).format(HORA)}"
    }

    /**
     * Las líneas cortas del widget, de la más a la menos importante (las últimas se pierden si no caben):
     * «dato viejo», «hace 5 min», el aviso, «↻ mié 21:00» y «sesión 23 %». Sin número, el motivo ya va bajo él.
     */
    fun lineas(modelo: ModeloWidget, zona: ZoneId): List<String> = listOfNotNull(
        frescura(modelo),
        modelo.actualizadoHace?.let(::hace),
        avisoCorto(modelo).takeIf { modelo.usado != null },
        diaYHora(modelo, zona)?.let { "↻ $it" },
        modelo.sesion?.let { "sesión ${it.usado.entero} %" },
    )

    /** Para lectores de pantalla: «41 % de la semana usado; vas adelantado, el tiempo va en 35 %». */
    fun descripcion(modelo: ModeloWidget): String {
        val usado = modelo.usado ?: return "Sin dato de uso: ${motivo(modelo.motivo ?: Motivo.SinDatos)}"
        val viejo = if (modelo.viejo) " ($DATO_VIEJO)" else ""
        val ritmo = modelo.ritmo?.let(::ritmoEnFrase)
        val detalle = if (ritmo != null && modelo.tiempo != null) "; $ritmo, el tiempo va en ${modelo.tiempo.entero} %" else ""
        return "${usado.entero} % de la semana usado$viejo$detalle"
    }

    private fun frescura(modelo: ModeloWidget): String? = when {
        modelo.fechaFutura -> FECHA_FUTURA
        modelo.viejo -> DATO_VIEJO
        else -> null
    }

    private fun avisoCorto(modelo: ModeloWidget): String? =
        modelo.motivo?.let(::motivo) ?: REINICIADA.takeIf { modelo.reiniciada }

    private fun diaYHora(modelo: ModeloWidget, zona: ZoneId): String? =
        modelo.reinicia?.atZone(zona)?.let { "${dia(it.dayOfWeek)} ${it.format(HORA)}" }
}
