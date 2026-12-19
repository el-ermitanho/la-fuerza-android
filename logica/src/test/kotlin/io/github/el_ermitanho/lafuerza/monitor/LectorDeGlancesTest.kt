package io.github.el_ermitanho.lafuerza.monitor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LectorDeGlancesTest {
    private fun red(vararg tarjetas: String) = """{"data":[${tarjetas.joinToString(",")}]}"""
    private fun tarjeta(bajada: String, subida: String, activa: Boolean = true, oculta: Boolean = false, nombre: String = "Ethernet") =
        """{"interface_name":"$nombre","bytes_recv":$bajada,"bytes_sent":$subida,"is_up":$activa,"hidden":$oculta}"""
    private fun todo(cpu: String = """{"total":4.6}""", mem: String = """{"percent":81.6}""", net: String = red(tarjeta("100.5", "20"))) =
        LectorDeGlances.leer("""{"cpu":$cpu,"mem":$mem,"network":$net}""")

    @Test fun `lee cpu, ram y red`() = assertEquals(Medida(5, 82, 100.5f, 20f), todo())

    @Test fun `suma las tarjetas activas y deja fuera las ocultas, las apagadas y la local`() {
        val net = red(
            tarjeta("10", "1"), tarjeta("20", "2"), tarjeta("400", "400", activa = false),
            tarjeta("800", "800", oculta = true), tarjeta("900", "900", nombre = "Loopback Pseudo-Interface 1"),
        )
        assertEquals(Medida(5, 82, 30f, 3f), todo(net = net))
    }

    @Test fun `los ceros medidos son ceros`() =
        assertEquals(Medida(0, 0, 0f, 0f), todo("""{"total":0}""", """{"percent":0.0}""", red(tarjeta("0.0", "0"))))

    @Test fun `lo que falta o no es posible queda sin medir, sin perder lo demas`() {
        assertEquals(Medida(null, 82, 100.5f, 20f), todo(cpu = "{}"))
        assertEquals(Medida(null, 82, 100.5f, 20f), todo(cpu = """{"total":100.6}"""))
        assertEquals(Medida(5, null, 100.5f, 20f), todo(mem = """{"percent":-1}"""))
        assertEquals(Medida(5, null, 100.5f, 20f), todo(mem = """{"percent":"81"}"""))
        assertEquals(Medida(5, 82, null, null), todo(net = "null"))
        assertEquals(Medida(5, 82, null, null), todo(net = red()))
        assertEquals(Medida(5, 82, null, 20f), todo(net = red(tarjeta("null", "20"))))
        assertEquals(Medida(5, 82, 7f, 20f), todo(net = red(tarjeta("-4", "20"), tarjeta("7", "0"))))
    }

    @Test fun `100 es posible`() = assertEquals(Medida(100, 100, 100.5f, 20f), todo("""{"total":100}""", """{"percent":100.0}"""))

    @Test fun `si no es la respuesta de Glances no hay medida`() {
        assertNull(LectorDeGlances.leer("<html>"))
        assertNull(LectorDeGlances.leer("[]"))
        assertNull(LectorDeGlances.leer("{}"))
        assertNull(LectorDeGlances.leer("""{"cpu":{},"mem":{},"network":{}}"""))
    }
}
