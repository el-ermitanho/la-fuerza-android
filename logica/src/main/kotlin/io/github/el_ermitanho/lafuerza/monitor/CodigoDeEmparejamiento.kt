package io.github.el_ermitanho.lafuerza.monitor

import java.util.Base64

/**
 * El texto que muestra el PC al emparejar: `LF1.` y un JSON en Base64 con nombre (n), direcciones (d), puerto (p),
 * huella del certificado (h) y clave (c). Puede venir de cualquier QR, así que se comprueba todo; en particular,
 * solo se aceptan direcciones de redes privadas para que un código ajeno no mande la app a internet.
 */
object CodigoDeEmparejamiento {
    private const val PREFIJO = "LF1."
    private const val LARGO_MAXIMO = 2_000
    private const val LARGO_DEL_NOMBRE = 40
    private val PUERTOS = 1_024L..65_535L
    private val HUELLA = Regex("[0-9a-f]{64}")
    private val CLAVE = Regex("[A-Za-z0-9_-]{20,128}")

    fun leer(texto: String): Pc? {
        val limpio = texto.trim()
        if (!limpio.startsWith(PREFIJO) || limpio.length > LARGO_MAXIMO) return null
        return try {
            val json = String(Base64.getUrlDecoder().decode(limpio.removePrefix(PREFIJO)), Charsets.UTF_8)
            (Json.parsear(json) as? Map<*, *>)?.let(::comprobar)
        } catch (e: IllegalArgumentException) {
            null
        } catch (e: JsonInvalido) {
            null
        }
    }

    fun escribir(pc: Pc): String {
        val direcciones = pc.direcciones.joinToString(",") { "\"$it\"" }
        val json = """{"n":${citar(pc.nombre)},"d":[$direcciones],"p":${pc.puerto},"h":"${pc.huella}","c":"${pc.clave}"}"""
        return PREFIJO + Base64.getUrlEncoder().withoutPadding().encodeToString(json.toByteArray())
    }

    private fun comprobar(datos: Map<*, *>): Pc? {
        val nombre = (datos["n"] as? String)?.takeIf(::esNombre) ?: return null
        val direcciones = (datos["d"] as? List<*>)?.takeIf(::sonDirecciones) ?: return null
        val puerto = (datos["p"] as? Long)?.takeIf { it in PUERTOS } ?: return null
        val huella = (datos["h"] as? String)?.takeIf(HUELLA::matches) ?: return null
        val clave = (datos["c"] as? String)?.takeIf(CLAVE::matches) ?: return null
        return Pc(nombre, direcciones.filterIsInstance<String>(), puerto.toInt(), huella, clave)
    }

    private fun esNombre(nombre: String) =
        nombre.isNotBlank() && nombre.length <= LARGO_DEL_NOMBRE && nombre.none(Char::isISOControl)

    private fun sonDirecciones(direcciones: List<*>) =
        direcciones.size in 1..Pc.MAX_DIRECCIONES && direcciones.all { it is String && Subred.esPrivada(it) }

    /** El nombre es lo único libre, y ya se comprobó que no trae caracteres de control. */
    private fun citar(texto: String) = "\"" + texto.replace("\\", "\\\\").replace("\"", "\\\"") + "\""
}
