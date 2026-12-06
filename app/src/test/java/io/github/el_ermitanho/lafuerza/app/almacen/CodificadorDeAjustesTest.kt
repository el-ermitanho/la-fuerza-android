package io.github.el_ermitanho.lafuerza.app.almacen

import io.github.el_ermitanho.lafuerza.app.casos.Ajustes
import io.github.el_ermitanho.lafuerza.app.dominio.Presupuesto
import io.github.el_ermitanho.lafuerza.app.dominio.QueContar
import io.github.el_ermitanho.lafuerza.app.dominio.Reinicio
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalTime
import java.time.ZoneId

class CodificadorDeAjustesTest {
    private val defecto = AjustesPorDefecto.ajustes()

    private fun ajustesDePrueba() = Ajustes(
        Reinicio(DayOfWeek.FRIDAY, LocalTime.of(8, 30), ZoneId.of("America/Bogota")),
        Presupuesto(1_000),
        QueContar(escrituraCache = false, lecturaCache = true),
    )

    private fun decodificar(vararg datos: Pair<String, String>) = CodificadorDeAjustes.decodificar(mapOf(*datos))

    @Test fun ajustesCompletosSobrevivenElViaje() {
        val a = ajustesDePrueba()
        assertEquals(a, CodificadorDeAjustes.decodificar(CodificadorDeAjustes.codificar(a)))
    }

    @Test fun sinPresupuestoSobreviveElViaje() {
        val a = ajustesDePrueba().copy(presupuesto = null)
        assertNull(CodificadorDeAjustes.decodificar(CodificadorDeAjustes.codificar(a)).presupuesto)
    }

    @Test fun sinDatosDaLosValoresPorDefecto() = assertEquals(defecto, CodificadorDeAjustes.decodificar(emptyMap()))

    @Test fun elDefectoEsMiercoles2100() {
        assertEquals(DayOfWeek.WEDNESDAY, defecto.reinicio.dia)
        assertEquals(LocalTime.of(21, 0), defecto.reinicio.hora)
        assertNull(defecto.presupuesto)
        assertEquals(QueContar(), defecto.queContar)
    }

    @Test fun diaCorruptoUsaElDefectoSinTocarLoDemas() {
        val datos = CodificadorDeAjustes.codificar(ajustesDePrueba()) + (CodificadorDeAjustes.DIA to "FUNDAY")
        val a = CodificadorDeAjustes.decodificar(datos)
        assertEquals(defecto.reinicio.dia, a.reinicio.dia)
        assertEquals(LocalTime.of(8, 30), a.reinicio.hora)
    }

    @Test fun horaCorruptaUsaElDefecto() =
        assertEquals(defecto.reinicio.hora, decodificar(CodificadorDeAjustes.HORA to "25:99").reinicio.hora)

    @Test fun zonaCorruptaUsaElDefecto() =
        assertEquals(defecto.reinicio.zona, decodificar(CodificadorDeAjustes.ZONA to "Marte/Olimpo").reinicio.zona)

    @Test fun presupuestoNoNumericoONoPositivoSeIgnora() {
        for (malo in listOf("abc", "0", "-3", "")) {
            assertNull(decodificar(CodificadorDeAjustes.PRESUPUESTO to malo).presupuesto)
        }
    }

    @Test fun booleanoCorruptoUsaElDefecto() =
        assertEquals(
            defecto.queContar.escrituraCache,
            decodificar(CodificadorDeAjustes.ESCRITURA_CACHE to "quizas").queContar.escrituraCache,
        )

    @Test fun soloTrueYFalseEnMinusculaSonBooleanosValidos() {
        for (malo in listOf("TRUE", "FALSE", "True", "si", "1", "")) {
            val ajustes = decodificar(
                CodificadorDeAjustes.ESCRITURA_CACHE to malo,
                CodificadorDeAjustes.LECTURA_CACHE to malo,
            )
            assertEquals(defecto.queContar, ajustes.queContar)
        }
        val validos = decodificar(CodificadorDeAjustes.ESCRITURA_CACHE to "false", CodificadorDeAjustes.LECTURA_CACHE to "false")
        assertEquals(QueContar(escrituraCache = false, lecturaCache = false), validos.queContar)
    }
}
