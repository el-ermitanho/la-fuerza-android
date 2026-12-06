package io.github.el_ermitanho.lafuerza.app.almacen

import io.github.el_ermitanho.lafuerza.app.casos.Consumo
import io.github.el_ermitanho.lafuerza.app.casos.Falla
import io.github.el_ermitanho.lafuerza.app.casos.Medicion
import io.github.el_ermitanho.lafuerza.app.dominio.Porcentaje
import io.github.el_ermitanho.lafuerza.app.dominio.Ritmo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant

class CodificadorDeLecturaTest {
    private val semanaPasada = Instant.parse("2026-12-02T00:00:00Z")
    private val estaSemana = Instant.parse("2026-12-09T00:00:00Z")
    private val ahora = Instant.parse("2026-12-04T10:00:00Z")

    private fun medido(tokens: Long = 500) = Consumo.Medido(tokens, Porcentaje.de(62.5, 100.0), Ritmo.ADELANTADO)

    private fun medicion(consumo: Consumo, reinicio: Instant = estaSemana) =
        Medicion(Porcentaje.de(40.0, 100.0), consumo, reinicio, ahora)

    private fun viaje(l: UltimaLectura) = CodificadorDeLectura.decodificar(CodificadorDeLectura.codificar(l))

    private fun buenos() = CodificadorDeLectura.codificar(UltimaLectura(medicion(medido())))

    @Test fun medidoSobreviveElViaje() {
        val l = UltimaLectura(medicion(medido()))
        assertEquals(l, viaje(l))
    }

    @Test fun medidoSinPresupuestoSobreviveElViaje() {
        val l = UltimaLectura(medicion(Consumo.Medido(7, null, null)))
        assertEquals(l, viaje(l))
    }

    @Test fun fallaSobreviveElViaje() {
        val l = UltimaLectura(medicion(Consumo.NoDisponible(Falla.SIN_CLAVE)))
        assertEquals(l, viaje(l))
    }

    @Test fun fallaRecienteSobreviveElViaje() {
        val l = UltimaLectura(medicion(medido()), Falla.SIN_CONEXION)
        assertEquals(l, viaje(l))
    }

    @Test fun sinDatosDaNull() = assertNull(CodificadorDeLectura.decodificar(emptyMap()))

    @Test fun tiempoCorruptoDaNull() =
        assertNull(CodificadorDeLectura.decodificar(buenos() + (CodificadorDeLectura.TIEMPO to "NaN")))

    @Test fun fechaCorruptaDaNull() =
        assertNull(CodificadorDeLectura.decodificar(buenos() + (CodificadorDeLectura.REINICIO to "ayer")))

    @Test fun ritmoCorruptoDaNull() =
        assertNull(CodificadorDeLectura.decodificar(buenos() + (CodificadorDeLectura.RITMO to "VELOZ")))

    @Test fun tokensNegativosDanNull() =
        assertNull(CodificadorDeLectura.decodificar(buenos() + (CodificadorDeLectura.TOKENS to "-1")))

    @Test fun consultaPasajeraFallidaConservaElConsumoDeLaMismaSemana() {
        val anterior = UltimaLectura(medicion(medido()))
        val r = CombinadorDeLecturas.combinar(anterior, medicion(Consumo.NoDisponible(Falla.SIN_CONEXION)))
        assertEquals(medido(), r.medicion.consumo)
        assertEquals(Falla.SIN_CONEXION, r.fallaReciente)
    }

    @Test fun elTiempoSiempreEsElDeLaMedicionNueva() {
        val anterior = UltimaLectura(medicion(medido()))
        val nueva = medicion(Consumo.NoDisponible(Falla.SERVIDOR)).copy(tiempo = Porcentaje.de(41.0, 100.0))
        assertEquals(41, CombinadorDeLecturas.combinar(anterior, nueva).medicion.tiempo.entero)
    }

    @Test fun noConservaConsumoDeOtraSemana() {
        val anterior = UltimaLectura(medicion(medido(), reinicio = semanaPasada))
        val nueva = medicion(Consumo.NoDisponible(Falla.LIMITE_DE_PETICIONES))
        assertEquals(UltimaLectura(nueva), CombinadorDeLecturas.combinar(anterior, nueva))
    }

    @Test fun fallaPermanenteNoConservaNada() {
        val anterior = UltimaLectura(medicion(medido()))
        val nueva = medicion(Consumo.NoDisponible(Falla.CLAVE_RECHAZADA))
        assertEquals(UltimaLectura(nueva), CombinadorDeLecturas.combinar(anterior, nueva))
    }

    @Test fun sinAnteriorGuardaLaNueva() {
        val nueva = medicion(Consumo.NoDisponible(Falla.SIN_CONEXION))
        assertEquals(UltimaLectura(nueva), CombinadorDeLecturas.combinar(null, nueva))
    }

    @Test fun medicionExitosaLimpiaLaFalla() {
        val anterior = UltimaLectura(medicion(medido()), Falla.SERVIDOR)
        assertNull(CombinadorDeLecturas.combinar(anterior, medicion(medido(900))).fallaReciente)
    }

    @Test fun tokensCeroSobreviveElViaje() {
        val l = UltimaLectura(medicion(medido(0)))
        assertEquals(l, viaje(l))
        assertEquals(l, CodificadorDeLectura.decodificar(buenos() + (CodificadorDeLectura.TOKENS to "0")))
    }

    @Test fun cualquierFallaPasajeraConservaElConsumo() {
        for (pasajera in listOf(Falla.LIMITE_DE_PETICIONES, Falla.SIN_CONEXION, Falla.SERVIDOR)) {
            val r = CombinadorDeLecturas.combinar(UltimaLectura(medicion(medido())), medicion(Consumo.NoDisponible(pasajera)))
            assertEquals(medido(), r.medicion.consumo)
            assertEquals(pasajera, r.fallaReciente)
        }
    }

    @Test fun ningunaFallaPermanenteConservaElConsumo() {
        for (permanente in listOf(Falla.SIN_CLAVE, Falla.CLAVE_RECHAZADA, Falla.SIN_PERMISO, Falla.RESPUESTA_INVALIDA)) {
            val nueva = medicion(Consumo.NoDisponible(permanente))
            assertEquals(UltimaLectura(nueva), CombinadorDeLecturas.combinar(UltimaLectura(medicion(medido())), nueva))
        }
    }
}
