package io.github.el_ermitanho.lafuerza.app.datos

import io.github.el_ermitanho.lafuerza.app.casos.Falla
import io.github.el_ermitanho.lafuerza.app.casos.Uso
import io.github.el_ermitanho.lafuerza.app.dominio.OrigenDeDatos
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.net.SocketTimeoutException
import java.time.Instant

private class TransporteFalso(private val respuesta: () -> Respuesta) : Transporte {
    val urls = mutableListOf<String>()
    val cabeceras = mutableListOf<Map<String, String>>()
    override fun get(url: String, cabeceras: Map<String, String>): Respuesta {
        urls += url
        this.cabeceras += cabeceras
        return respuesta()
    }
}

class UsoEnGitHubTest {
    // Armado por partes: un literal con forma de token real dispara el Secret scanning de GitHub.
    private val token = "github_" + "pat_" + "x".repeat(40)
    private val origen = OrigenDeDatos(dueno = "el-ermitanho", repo = "la-fuerza-datos", rama = "main", ruta = "uso.json")
    private val cuerpo = """{"version":1,"semana":{"porcentaje":41.2,"reinicia":1738857600},"sesion":null,"actualizado":1738420000}"""

    private fun ok(texto: String = cuerpo) = TransporteFalso { Respuesta(200, texto) }
    private fun codigo(c: Int, cabeceras: Map<String, String> = emptyMap()) = TransporteFalso { Respuesta(c, "", cabeceras) }

    private fun leer(t: Transporte, tok: String? = token, o: OrigenDeDatos = origen) =
        UsoEnGitHub({ o }, { tok }, t, "0.2.0").leer()

    @Test fun `lee el dato`() {
        val uso = leer(ok()) as Uso.Leido
        assertEquals(Instant.ofEpochSecond(1738420000), uso.dato.actualizado)
    }

    @Test fun `pide la api de contenidos con la rama`() {
        val t = ok()
        leer(t)
        assertEquals("https://api.github.com/repos/el-ermitanho/la-fuerza-datos/contents/uso.json?ref=main", t.urls.single())
    }

    @Test fun `la ruta con carpetas conserva las barras y codifica el resto`() {
        val t = ok()
        leer(t, o = origen.copy(ruta = "datos/uso.json", rama = "rama/nueva"))
        assertEquals(
            "https://api.github.com/repos/el-ermitanho/la-fuerza-datos/contents/datos/uso.json?ref=rama%2Fnueva",
            t.urls.single(),
        )
    }

    @Test fun `manda las cabeceras de github`() {
        val t = ok()
        leer(t)
        assertEquals(
            mapOf(
                "Accept" to "application/vnd.github.raw+json",
                "Authorization" to "Bearer $token",
                "X-GitHub-Api-Version" to "2022-11-28",
                "User-Agent" to "LaFuerza/0.2.0 (Android)",
            ),
            t.cabeceras.single(),
        )
    }

    @Test fun `sin token no llama a la red`() {
        val t = ok()
        assertEquals(Uso.NoLeido(Falla.SIN_TOKEN), leer(t, tok = null))
        assertEquals(Uso.NoLeido(Falla.SIN_TOKEN), leer(t, tok = "  "))
        assertTrue(t.urls.isEmpty())
    }

    @Test fun `sin duenio no llama a la red`() {
        val t = ok()
        assertEquals(Uso.NoLeido(Falla.SIN_REPOSITORIO), leer(t, o = origen.copy(dueno = "")))
        assertTrue(t.urls.isEmpty())
    }

    @Test fun `401 es token rechazado`() = assertEquals(Uso.NoLeido(Falla.TOKEN_RECHAZADO), leer(codigo(401)))

    @Test fun `403 es sin permiso`() = assertEquals(Uso.NoLeido(Falla.SIN_PERMISO), leer(codigo(403)))

    @Test fun `403 sin cupo es limite de peticiones`() =
        assertEquals(Uso.NoLeido(Falla.LIMITE_DE_PETICIONES), leer(codigo(403, mapOf("x-ratelimit-remaining" to "0"))))

    @Test fun `403 con retry-after es limite secundario`() =
        assertEquals(Uso.NoLeido(Falla.LIMITE_DE_PETICIONES), leer(codigo(403, mapOf("retry-after" to "60"))))

    @Test fun `403 con cupo restante sigue siendo sin permiso`() =
        assertEquals(Uso.NoLeido(Falla.SIN_PERMISO), leer(codigo(403, mapOf("x-ratelimit-remaining" to "4999"))))

    @Test fun `404 es no encontrado`() = assertEquals(Uso.NoLeido(Falla.NO_ENCONTRADO), leer(codigo(404)))

    @Test fun `429 es limite de peticiones`() = assertEquals(Uso.NoLeido(Falla.LIMITE_DE_PETICIONES), leer(codigo(429)))

    @Test fun `5xx es servidor`() {
        assertEquals(Uso.NoLeido(Falla.SERVIDOR), leer(codigo(500)))
        assertEquals(Uso.NoLeido(Falla.SERVIDOR), leer(codigo(503)))
        assertEquals(Uso.NoLeido(Falla.SERVIDOR), leer(codigo(599)))
        assertEquals(Uso.NoLeido(Falla.RESPUESTA_INVALIDA), leer(codigo(600)))
    }

    @Test fun `un token clasico se rechaza aunque la lectura salga bien`() {
        val clasico = TransporteFalso { Respuesta(200, cuerpo, mapOf("x-oauth-scopes" to "repo")) }
        assertEquals(Uso.NoLeido(Falla.TOKEN_CLASICO), leer(clasico))
    }

    @Test fun `un token clasico sin scopes tambien se rechaza`() =
        assertEquals(Uso.NoLeido(Falla.TOKEN_CLASICO), leer(TransporteFalso { Respuesta(200, cuerpo, mapOf("x-oauth-scopes" to "")) }))

    @Test fun `un token clasico se informa antes que el 404`() =
        assertEquals(Uso.NoLeido(Falla.TOKEN_CLASICO), leer(codigo(404, mapOf("x-oauth-scopes" to "repo"))))

    @Test fun `el transporte conserva cada cabecera que se mira`() {
        val miradas = listOf("x-ratelimit-remaining", "retry-after", "x-oauth-scopes")
        assertEquals(miradas.toSet(), UsoEnGitHub.CABECERAS_DE_INTERES.toSet())
    }

    @Test fun `duenio en blanco es sin repositorio`() {
        val t = ok()
        assertEquals(Uso.NoLeido(Falla.SIN_REPOSITORIO), leer(t, o = origen.copy(dueno = "  ")))
        assertEquals(0, t.urls.size)
    }

    @Test fun `codifica cada segmento con porcentajes y el espacio como 20`() =
        assertEquals("a%20b%2Bc%2Fd%C3%B1", UsoEnGitHub.codificar("a b+c/dñ"))

    @Test fun `otros codigos son respuesta invalida`() {
        assertEquals(Uso.NoLeido(Falla.RESPUESTA_INVALIDA), leer(codigo(302)))
        assertEquals(Uso.NoLeido(Falla.RESPUESTA_INVALIDA), leer(codigo(418)))
    }

    @Test fun `sin red es sin conexion`() {
        assertEquals(Uso.NoLeido(Falla.SIN_CONEXION), leer(TransporteFalso { throw IOException("x") }))
        assertEquals(Uso.NoLeido(Falla.SIN_CONEXION), leer(TransporteFalso { throw SocketTimeoutException() }))
    }

    @Test fun `cuerpo roto es respuesta invalida`() =
        assertEquals(Uso.NoLeido(Falla.RESPUESTA_INVALIDA), leer(ok("{roto")))

    @Test fun `otra version es formato no soportado`() =
        assertEquals(Uso.NoLeido(Falla.FORMATO_NO_SOPORTADO), leer(ok("""{"version":2}""")))

    @Test fun `una carpeta en vez de archivo es respuesta invalida`() =
        assertEquals(Uso.NoLeido(Falla.RESPUESTA_INVALIDA), leer(ok("""[{"name":"uso.json"}]""")))

    @Test fun `el token se pide en cada lectura`() {
        var veces = 0
        val fuente = UsoEnGitHub({ origen }, { veces++; token }, ok(), "0.2.0")
        fuente.leer(); fuente.leer()
        assertEquals(2, veces)
    }
}

class VisibilidadEnGitHubTest {
    private val origen = OrigenDeDatos(dueno = "el-ermitanho", repo = "la-fuerza-datos")

    private fun consultar(t: Transporte, o: OrigenDeDatos = origen) = VisibilidadEnGitHub(t, "0.2.0").consultar(o)

    @Test fun `si responde 200 sin token el repo es publico`() =
        assertEquals(Visibilidad.PUBLICO, consultar(TransporteFalso { Respuesta(200, "") }))

    @Test fun `404 sin token es privado o no existe`() =
        assertEquals(Visibilidad.NO_PUBLICO, consultar(TransporteFalso { Respuesta(404, "") }))

    @Test fun `otra respuesta o sin red no se sabe`() {
        for (c in listOf(301, 403, 429, 500)) assertEquals(Visibilidad.DESCONOCIDA, consultar(TransporteFalso { Respuesta(c, "") }))
        assertEquals(Visibilidad.DESCONOCIDA, consultar(TransporteFalso { throw IOException("x") }))
    }

    @Test fun `pide el repo a api github com sin token`() {
        val t = TransporteFalso { Respuesta(404, "") }
        consultar(t)
        assertEquals("https://api.github.com/repos/el-ermitanho/la-fuerza-datos", t.urls.single())
        assertEquals(false, t.cabeceras.single().keys.any { it.equals("Authorization", ignoreCase = true) })
        assertEquals("application/vnd.github+json", t.cabeceras.single()["Accept"])
    }

    @Test fun `duenio en blanco tampoco llama a la red`() {
        val t = TransporteFalso { Respuesta(200, "") }
        assertEquals(Visibilidad.DESCONOCIDA, consultar(t, origen.copy(dueno = "  ")))
        assertEquals(0, t.urls.size)
    }

    @Test fun `sin duenio no llama a la red`() {
        val t = TransporteFalso { Respuesta(200, "") }
        assertEquals(Visibilidad.DESCONOCIDA, consultar(t, origen.copy(dueno = "")))
        assertEquals(0, t.urls.size)
    }
}
