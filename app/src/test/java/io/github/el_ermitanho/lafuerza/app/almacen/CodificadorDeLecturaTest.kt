package io.github.el_ermitanho.lafuerza.app.almacen

import io.github.el_ermitanho.lafuerza.app.casos.Falla
import io.github.el_ermitanho.lafuerza.app.casos.Uso
import io.github.el_ermitanho.lafuerza.app.dominio.DatoDeUso
import io.github.el_ermitanho.lafuerza.app.dominio.Porcentaje
import io.github.el_ermitanho.lafuerza.app.dominio.VentanaDeUso
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant

class CodificadorDeLecturaTest {
    private val ahora = Instant.parse("2026-12-04T10:00:00Z")
    private val semana = VentanaDeUso(Porcentaje.acotado(41.2), Instant.parse("2026-12-10T02:00:00Z"))
    private val sesion = VentanaDeUso(Porcentaje.acotado(23.5), Instant.parse("2026-12-04T12:00:00Z"))
    private val dato = DatoDeUso(semana, sesion, Instant.parse("2026-12-04T09:50:00Z"))

    private fun viaje(l: UltimaLectura) = CodificadorDeLectura.decodificar(CodificadorDeLectura.codificar(l))
    private fun buenos() = CodificadorDeLectura.codificar(UltimaLectura(dato, null, ahora))

    @Test fun datoCompletoSobreviveElViaje() {
        val l = UltimaLectura(dato, null, ahora)
        assertEquals(l, viaje(l))
    }

    @Test fun datoSinVentanasSobreviveElViaje() {
        val l = UltimaLectura(DatoDeUso(null, null, ahora), null, ahora)
        assertEquals(l, viaje(l))
    }

    @Test fun fallaSinDatoSobreviveElViaje() {
        val l = UltimaLectura(null, Falla.SIN_TOKEN, ahora)
        assertEquals(l, viaje(l))
    }

    @Test fun datoConFallaRecienteSobreviveElViaje() {
        val l = UltimaLectura(dato, Falla.SIN_CONEXION, ahora)
        assertEquals(l, viaje(l))
    }

    @Test fun sinDatosDaNull() = assertNull(CodificadorDeLectura.decodificar(emptyMap()))

    @Test fun elFormatoViejoDeLa01DaNull() = assertNull(
        CodificadorDeLectura.decodificar(mapOf("tiempo" to "40.0", "reinicio" to "1", "medido_en" to "1", "falla" to "SIN_CLAVE")),
    )

    @Test fun porcentajeCorruptoDaNull() =
        assertNull(CodificadorDeLectura.decodificar(buenos() + (CodificadorDeLectura.SEMANA_PORCENTAJE to "NaN")))

    @Test fun fechaCorruptaDaNull() =
        assertNull(CodificadorDeLectura.decodificar(buenos() + (CodificadorDeLectura.ACTUALIZADO to "ayer")))

    @Test fun fallaDesconocidaDaNull() =
        assertNull(CodificadorDeLectura.decodificar(buenos() + (CodificadorDeLectura.FALLA to "VELOZ")))

    @Test fun ventanaAMediasDaNull() =
        assertNull(CodificadorDeLectura.decodificar(buenos() - CodificadorDeLectura.SESION_REINICIA))
}

class CombinadorDeLecturasTest {
    private val ahora = Instant.parse("2026-12-04T10:00:00Z")
    private val dato = DatoDeUso(VentanaDeUso(Porcentaje.acotado(41.0), ahora.plusSeconds(86_400)), null, ahora)
    private val nuevo = dato.copy(actualizado = ahora.plusSeconds(60))

    @Test fun lecturaBuenaReemplazaYLimpiaLaFalla() {
        val anterior = UltimaLectura(dato, Falla.SERVIDOR, ahora)
        assertEquals(UltimaLectura(nuevo, null, ahora), CombinadorDeLecturas.combinar(anterior, Uso.Leido(nuevo), ahora))
    }

    private val queConservan = setOf(
        Falla.LIMITE_DE_PETICIONES, Falla.SIN_CONEXION, Falla.SERVIDOR,
        // Un uso.json malo (fecha fuera de rango, versión nueva) no borra el último dato bueno: queda marcado.
        Falla.RESPUESTA_INVALIDA, Falla.FORMATO_NO_SOPORTADO,
    )

    @Test fun cualquierFallaPasajeraOUnDatoMaloConservaElDato() {
        for (pasajera in queConservan) {
            val r = CombinadorDeLecturas.combinar(UltimaLectura(dato, null, ahora), Uso.NoLeido(pasajera), ahora)
            assertEquals(UltimaLectura(dato, pasajera, ahora), r)
        }
    }

    @Test fun ningunaFallaDeAccesoConservaElDato() {
        val permanentes = Falla.values().toSet() - queConservan
        assertEquals(
            setOf(Falla.SIN_TOKEN, Falla.SIN_REPOSITORIO, Falla.TOKEN_RECHAZADO, Falla.TOKEN_CLASICO, Falla.SIN_PERMISO, Falla.NO_ENCONTRADO),
            permanentes,
        )
        for (permanente in permanentes) {
            val r = CombinadorDeLecturas.combinar(UltimaLectura(dato, null, ahora), Uso.NoLeido(permanente), ahora)
            assertEquals(UltimaLectura(null, permanente, ahora), r)
        }
    }

    @Test fun sinAnteriorGuardaLaFalla() =
        assertEquals(UltimaLectura(null, Falla.SIN_CONEXION, ahora), CombinadorDeLecturas.combinar(null, Uso.NoLeido(Falla.SIN_CONEXION), ahora))
}
