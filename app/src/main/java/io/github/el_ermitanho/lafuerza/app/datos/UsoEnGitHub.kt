package io.github.el_ermitanho.lafuerza.app.datos

import io.github.el_ermitanho.lafuerza.app.casos.Falla
import io.github.el_ermitanho.lafuerza.app.casos.FuenteDeUso
import io.github.el_ermitanho.lafuerza.app.casos.Uso
import io.github.el_ermitanho.lafuerza.app.dominio.OrigenDeDatos
import java.io.IOException
import java.net.URLEncoder

/**
 * Lee `uso.json` del repositorio privado con la API de contenidos de GitHub (solo GET, solo HTTPS).
 * [token] se pide en cada lectura (viene de la bóveda) y jamás se registra ni se imprime.
 */
class UsoEnGitHub(
    private val origen: () -> OrigenDeDatos,
    private val token: () -> String?,
    private val transporte: Transporte,
    private val versionApp: String,
) : FuenteDeUso {

    override fun leer(): Uso {
        val donde = origen()
        if (donde.dueno.isBlank()) return Uso.NoLeido(Falla.SIN_REPOSITORIO)
        val token = token()?.takeIf { it.isNotBlank() } ?: return Uso.NoLeido(Falla.SIN_TOKEN)
        return try {
            val respuesta = transporte.get(urlDe(donde), cabeceras(token, versionApp))
            val falla = if (esTokenClasico(respuesta)) Falla.TOKEN_CLASICO else falla(respuesta)
            falla?.let { Uso.NoLeido(it) } ?: Uso.Leido(LectorDeUso.leer(respuesta.cuerpo))
        } catch (e: UsoInvalido) {
            Uso.NoLeido(Falla.RESPUESTA_INVALIDA)
        } catch (e: FormatoNoSoportado) {
            Uso.NoLeido(Falla.FORMATO_NO_SOPORTADO)
        } catch (e: IOException) {
            Uso.NoLeido(Falla.SIN_CONEXION)
        } catch (e: IllegalArgumentException) {
            Uso.NoLeido(Falla.RESPUESTA_INVALIDA) // Datos imposibles; nunca debe tumbar el trabajo.
        }
    }

    internal companion object {
        const val HOST = "api.github.com"
        const val VERSION_API = "2022-11-28"
        const val TIPO_CRUDO = "application/vnd.github.raw+json"

        private const val CUPO_RESTANTE = "x-ratelimit-remaining"
        private const val REINTENTAR_DESPUES = "retry-after"

        /** Solo la mandan los tokens clásicos y los de OAuth (con los scopes que tienen, aunque sean ninguno). */
        private const val SCOPES_DE_OAUTH = "x-oauth-scopes"

        /** Cabeceras de la respuesta que [Transporte] debe conservar (en minúsculas). */
        val CABECERAS_DE_INTERES = listOf(CUPO_RESTANTE, REINTENTAR_DESPUES, SCOPES_DE_OAUTH)

        fun urlDe(origen: OrigenDeDatos): String {
            val ruta = origen.ruta.split('/').joinToString("/") { codificar(it) }
            return "${urlDelRepo(origen)}/contents/$ruta?ref=${codificar(origen.rama)}"
        }

        /** `https://api.github.com/repos/{dueño}/{repo}`. */
        fun urlDelRepo(origen: OrigenDeDatos): String =
            "https://$HOST/repos/${codificar(origen.dueno)}/${codificar(origen.repo)}"

        fun cabeceras(token: String, versionApp: String) = mapOf(
            "Accept" to TIPO_CRUDO,
            "Authorization" to "Bearer $token",
            "X-GitHub-Api-Version" to VERSION_API,
            "User-Agent" to "LaFuerza/$versionApp (Android)",
        )

        /** Null si el código es 2xx; de lo contrario, la falla correspondiente. */
        fun falla(respuesta: Respuesta): Falla? = if (esExito(respuesta.codigo)) null else when (respuesta.codigo) {
            401 -> Falla.TOKEN_RECHAZADO
            403 -> if (sinCupo(respuesta)) Falla.LIMITE_DE_PETICIONES else Falla.SIN_PERMISO
            404 -> Falla.NO_ENCONTRADO
            429 -> Falla.LIMITE_DE_PETICIONES
            in 500..599 -> Falla.SERVIDOR
            else -> Falla.RESPUESTA_INVALIDA
        }

        private fun esTokenClasico(respuesta: Respuesta): Boolean = respuesta.cabeceras.containsKey(SCOPES_DE_OAUTH)

        /** GitHub responde 403 tanto por permisos como por límite; el límite trae estas cabeceras. */
        private fun sinCupo(respuesta: Respuesta): Boolean =
            respuesta.cabeceras[CUPO_RESTANTE] == "0" || respuesta.cabeceras.containsKey(REINTENTAR_DESPUES)

        /** Un segmento de URL (RFC 3986): el espacio va como %20, no como «+». */
        fun codificar(valor: String): String = URLEncoder.encode(valor, "UTF-8").replace("+", "%20")
    }
}

/** Si cualquiera puede leer el repositorio de datos. */
enum class Visibilidad { PUBLICO, NO_PUBLICO, DESCONOCIDA }

/**
 * Pregunta a GitHub, **sin token**, por el repositorio de datos: si responde 200, cualquiera puede leer
 * `uso.json` (y su historial, con tus horas de trabajo). Un 404 es lo esperado: privado (o no existe).
 * Solo GET a api.github.com; no lee nada de la respuesta.
 */
class VisibilidadEnGitHub(private val transporte: Transporte, private val versionApp: String) {

    fun consultar(origen: OrigenDeDatos): Visibilidad {
        if (origen.dueno.isBlank()) return Visibilidad.DESCONOCIDA
        val codigo = try {
            transporte.get(UsoEnGitHub.urlDelRepo(origen), cabeceras(versionApp)).codigo
        } catch (e: IOException) {
            return Visibilidad.DESCONOCIDA
        }
        return when (codigo) {
            200 -> Visibilidad.PUBLICO
            404 -> Visibilidad.NO_PUBLICO
            else -> Visibilidad.DESCONOCIDA
        }
    }

    internal companion object {
        const val TIPO_JSON = "application/vnd.github+json"

        /** La respuesta de un repo pesa unos 6 KiB; con 64 KiB sobra y no se guarda nada de ella. */
        const val MAX_CUERPO = 64 * 1024

        fun cabeceras(versionApp: String) = mapOf(
            "Accept" to TIPO_JSON,
            "X-GitHub-Api-Version" to UsoEnGitHub.VERSION_API,
            "User-Agent" to "LaFuerza/$versionApp (Android)",
        )
    }
}
