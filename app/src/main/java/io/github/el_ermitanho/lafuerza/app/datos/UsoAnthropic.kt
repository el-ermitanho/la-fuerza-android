package io.github.el_ermitanho.lafuerza.app.datos

import io.github.el_ermitanho.lafuerza.app.casos.Falla
import io.github.el_ermitanho.lafuerza.app.casos.FuenteDeUso
import io.github.el_ermitanho.lafuerza.app.casos.Uso
import io.github.el_ermitanho.lafuerza.app.dominio.Tokens
import java.io.IOException
import java.net.URLEncoder
import java.time.Instant
import java.time.temporal.ChronoUnit

/** Fallo ya clasificado; se usa solo para cortar el recorrido de páginas. */
private class FallaDeUso(val falla: Falla) : Exception(falla.name)

/**
 * Lee el uso de la organización con el Usage API de Anthropic.
 * [clave] se pide en cada consulta (viene de una bóveda) y jamás se registra ni se imprime.
 */
class UsoAnthropic(
    private val clave: () -> String?,
    private val transporte: Transporte,
    private val versionApp: String,
) : FuenteDeUso {

    override fun tokensEntre(desde: Instant, hasta: Instant): Uso {
        val clave = clave()?.takeIf { it.isNotBlank() } ?: return Uso.NoLeido(Falla.SIN_CLAVE)
        return try {
            Uso.Leido(recorrerPaginas(desde, hasta, cabeceras(clave)))
        } catch (e: FallaDeUso) {
            Uso.NoLeido(e.falla)
        } catch (e: InformeInvalido) {
            Uso.NoLeido(Falla.RESPUESTA_INVALIDA)
        } catch (e: IOException) {
            Uso.NoLeido(Falla.SIN_CONEXION)
        } catch (e: ArithmeticException) {
            Uso.NoLeido(Falla.RESPUESTA_INVALIDA) // Totales que no caben en un Long.
        } catch (e: IllegalArgumentException) {
            Uso.NoLeido(Falla.RESPUESTA_INVALIDA) // Datos imposibles; nunca debe tumbar el trabajo.
        }
    }

    private fun recorrerPaginas(desde: Instant, hasta: Instant, cabeceras: Map<String, String>): Tokens {
        var total = Tokens.NINGUNO
        var pagina: String? = null
        repeat(MAX_PAGINAS) {
            val leida = LectorDeInforme.leer(pedir(urlDe(desde, hasta, pagina), cabeceras))
            total += leida.tokens
            pagina = leida.siguiente ?: return total
        }
        throw FallaDeUso(Falla.RESPUESTA_INVALIDA)
    }

    private fun pedir(url: String, cabeceras: Map<String, String>): String {
        val respuesta = transporte.get(url, cabeceras)
        falla(respuesta.codigo)?.let { throw FallaDeUso(it) }
        return respuesta.cuerpo
    }

    private fun cabeceras(clave: String) = mapOf(
        "x-api-key" to clave,
        "anthropic-version" to VERSION_API,
        "User-Agent" to "LaFuerza/$versionApp",
        "Accept" to "application/json",
    )

    internal companion object {
        const val HOST = "https://api.anthropic.com"
        const val RUTA = "/v1/organizations/usage_report/messages"
        const val VERSION_API = "2026-10-21"
        const val MAX_PAGINAS = 10
        private const val CUBETAS_POR_PAGINA = 168

        fun urlDe(desde: Instant, hasta: Instant, pagina: String?): String {
            // La API agrupa por hora UTC: se redondea el inicio hacia abajo para no perder
            // los tokens de la hora en curso al inicio de la ventana.
            val inicio = desde.truncatedTo(ChronoUnit.HOURS)
            val fin = hasta.truncatedTo(ChronoUnit.SECONDS)
            val base = "$HOST$RUTA?starting_at=${codificar(inicio.toString())}" +
                "&ending_at=${codificar(fin.toString())}&bucket_width=1h&limit=$CUBETAS_POR_PAGINA"
            return if (pagina == null) base else "$base&page=${codificar(pagina)}"
        }

        private fun codificar(valor: String) = URLEncoder.encode(valor, "UTF-8")

        /** Null si el código es 2xx; de lo contrario, la falla correspondiente. */
        fun falla(codigo: Int): Falla? = when {
            codigo in 200..299 -> null
            codigo == 401 -> Falla.CLAVE_RECHAZADA
            codigo == 403 -> Falla.SIN_PERMISO
            codigo == 429 -> Falla.LIMITE_DE_PETICIONES
            codigo in 500..599 -> Falla.SERVIDOR
            else -> Falla.RESPUESTA_INVALIDA
        }
    }
}
