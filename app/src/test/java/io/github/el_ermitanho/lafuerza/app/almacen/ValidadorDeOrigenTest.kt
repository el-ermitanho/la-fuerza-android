package io.github.el_ermitanho.lafuerza.app.almacen

import io.github.el_ermitanho.lafuerza.app.dominio.OrigenDeDatos
import org.junit.Assert.assertEquals
import org.junit.Test

class ValidadorDeOrigenTest {
    private fun validar(dueno: String = "el-ermitanho", repo: String = "la-fuerza-datos", rama: String = "main", ruta: String = "uso.json") =
        ValidadorDeOrigen.validar(dueno, repo, rama, ruta)

    private fun malo(campo: CampoDeOrigen, r: OrigenEscrito) = assertEquals(OrigenEscrito.Invalido(campo), r)

    @Test fun `acepta los valores por defecto`() =
        assertEquals(OrigenEscrito.Valido(OrigenDeDatos("el-ermitanho")), validar())

    @Test fun `recorta espacios de los bordes`() =
        assertEquals(OrigenEscrito.Valido(OrigenDeDatos("yo")), validar(dueno = " yo ", repo = " la-fuerza-datos", rama = "main ", ruta = " uso.json"))

    @Test fun `duenio valido de github`() {
        assertEquals(OrigenEscrito.Valido(OrigenDeDatos("a")), validar(dueno = "a"))
        assertEquals(OrigenEscrito.Valido(OrigenDeDatos("A1-b2")), validar(dueno = "A1-b2"))
        assertEquals(OrigenEscrito.Valido(OrigenDeDatos("x".repeat(39))), validar(dueno = "x".repeat(39)))
    }

    @Test fun `duenio invalido`() {
        for (d in listOf("", "-yo", "yo-", "y o", "yo/otro", "yo.otro", "yo_otro", "x".repeat(40), "ñandú", "..")) {
            malo(CampoDeOrigen.DUENO, validar(dueno = d))
        }
    }

    @Test fun `repo valido`() {
        assertEquals(OrigenEscrito.Valido(OrigenDeDatos("yo", repo = "Datos_v2.priv-1")), validar(dueno = "yo", repo = "Datos_v2.priv-1"))
    }

    @Test fun `repo invalido`() {
        for (r in listOf("", ".", "..", "a..b", "a/b", "a b", "x".repeat(101), "dátos")) {
            malo(CampoDeOrigen.REPO, validar(repo = r))
        }
    }

    @Test fun `rama con barras valida`() {
        assertEquals("datos/celular", (validar(rama = "datos/celular") as OrigenEscrito.Valido).origen.rama)
    }

    @Test fun `rama invalida`() {
        for (r in listOf("", "/main", "main/", "a//b", "a..b", "-rama", "a b", "rama.lock", "a~b", "a^b", "a:b", "a?b", "a*b", "a[b", "a\\b", "@", "a@{b")) {
            malo(CampoDeOrigen.RAMA, validar(rama = r))
        }
    }

    @Test fun `ruta con carpetas valida`() {
        assertEquals("datos/uso.json", (validar(ruta = "datos/uso.json") as OrigenEscrito.Valido).origen.ruta)
    }

    @Test fun `ruta invalida`() {
        for (r in listOf("", "/uso.json", "uso.json/", "a//uso.json", "../uso.json", "datos/../uso.json", "./uso.json", "uso json", "uso?.json", "uso#.json", "x".repeat(256))) {
            malo(CampoDeOrigen.RUTA, validar(ruta = r))
        }
    }

    @Test fun `se informa el primer campo con problema`() =
        malo(CampoDeOrigen.DUENO, validar(dueno = "", repo = "", rama = "", ruta = ""))
}
