package io.github.el_ermitanho.lafuerza.app.almacen

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MigradorTest {
    private class Rastro(var clave: Boolean, var borraBien: Boolean = true) : RastroDeLaVersionVieja {
        var borrados = 0
        override fun hayClave() = clave
        override fun borrar() {
            borrados++
            if (borraBien) clave = false
        }
        override fun quedoBorrado() = borraBien
    }

    private class Marca(override var version: Int = 1, override var avisarRevocar: Boolean = false) : MarcaDeMigracion

    @Test fun `desde la 0_1 con clave borra, marca y deja el aviso de revocar`() {
        val rastro = Rastro(clave = true)
        val marca = Marca()
        Migrador.migrar(rastro, marca)
        assertEquals(1, rastro.borrados)
        assertEquals(2, marca.version)
        assertTrue(marca.avisarRevocar)
    }

    @Test fun `instalacion nueva marca sin aviso`() {
        val marca = Marca()
        Migrador.migrar(Rastro(clave = false), marca)
        assertEquals(2, marca.version)
        assertFalse(marca.avisarRevocar)
    }

    @Test fun `si la llave no se borro no marca y se reintenta conservando el aviso`() {
        val rastro = Rastro(clave = true, borraBien = false)
        val marca = Marca()
        Migrador.migrar(rastro, marca)
        assertEquals(1, marca.version)
        assertTrue(marca.avisarRevocar)
        rastro.clave = false // lo cifrado ya se fue, la llave no
        Migrador.migrar(rastro, marca)
        assertEquals(2, rastro.borrados)
        assertTrue(marca.avisarRevocar)
        rastro.borraBien = true
        Migrador.migrar(rastro, marca)
        assertEquals(2, marca.version)
    }

    @Test fun `ya migrada no toca nada`() {
        val rastro = Rastro(clave = true)
        Migrador.migrar(rastro, Marca(version = 2))
        assertEquals(0, rastro.borrados)
    }

    @Test fun `al monitor borra el token, marca la 3 y deja el aviso`() {
        val rastro = Rastro(clave = true)
        val marca = Marca()
        Migrador.migrar(rastro, marca, Migrador.VERSION_DEL_MONITOR)
        assertEquals(1, rastro.borrados)
        assertEquals(3, marca.version)
        assertTrue(marca.avisarRevocar)
    }

    @Test fun `una marca de la 2 no impide el paso al monitor`() {
        val rastro = Rastro(clave = true)
        val marca = Marca(version = 2)
        Migrador.migrar(rastro, marca, Migrador.VERSION_DEL_MONITOR)
        assertEquals(1, rastro.borrados)
        assertEquals(3, marca.version)
    }

    @Test fun `el aviso de revocar se muestra una sola vez`() {
        val marca = Marca(version = 2, avisarRevocar = true)
        assertTrue(Migrador.tomarAvisoDeRevocar(marca))
        assertFalse(Migrador.tomarAvisoDeRevocar(marca))
        assertFalse(marca.avisarRevocar)
    }
}
