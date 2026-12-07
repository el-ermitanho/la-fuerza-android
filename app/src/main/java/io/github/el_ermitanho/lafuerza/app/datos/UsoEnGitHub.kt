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
            falla(respuesta)?.let { Uso.NoLeido(it) } ?: Uso.Leido(LectorDeUso.leer(respuesta.cuerpo))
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

        /** Cabeceras de la respuesta que [Transporte] debe conservar (en minúsculas). */
        val CABECERAS_DE_LIMITE = listOf("x-ratelimit-remaining", "retry-after")

        fun urlDe(o: OrigenDeDatos): String {
            val ruta = o.ruta.split('/').joinToString("/") { codificar(it) }
            return "https://$HOST/repos/${codificar(o.dueno)}/${codificar(o.repo)}/contents/$ruta?ref=${codificar(o.rama)}"
        }

        fun cabeceras(token: String, versionApp: String) = mapOf(
            "Accept" to TIPO_CRUDO,
            "Authorization" to "Bearer $token",
            "X-GitHub-Api-Version" to VERSION_API,
            "User-Agent" to "LaFuerza/$versionApp (Android)",
        )

        /** Null si el código es 2xx; de lo contrario, la falla correspondiente. */
        fun falla(r: Respuesta): Falla? = when {
            esExito(r.codigo) -> null
            r.codigo == 401 -> Falla.TOKEN_RECHAZADO
            r.codigo == 403 && sinCupo(r) -> Falla.LIMITE_DE_PETICIONES
            r.codigo == 403 -> Falla.SIN_PERMISO
            r.codigo == 404 -> Falla.NO_ENCONTRADO
            r.codigo == 429 -> Falla.LIMITE_DE_PETICIONES
            r.codigo in 500..599 -> Falla.SERVIDOR
            else -> Falla.RESPUESTA_INVALIDA
        }

        /** GitHub responde 403 tanto por permisos como por límite; el límite trae estas cabeceras. */
        private fun sinCupo(r: Respuesta): Boolean =
            r.cabeceras["x-ratelimit-remaining"] == "0" || r.cabeceras.containsKey("retry-after")

        /** Codificación de URL (RFC 3986): el espacio va como %20, no como «+». */
        private fun codificar(valor: String) = URLEncoder.encode(valor, "UTF-8").replace("+", "%20")
    }
}
