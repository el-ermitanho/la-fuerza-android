package io.github.el_ermitanho.lafuerza.app.widget

import io.github.el_ermitanho.lafuerza.app.almacen.Dato
import io.github.el_ermitanho.lafuerza.monitor.Lectura
import io.github.el_ermitanho.lafuerza.monitor.Medida
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Locale

class ModeloDelWidgetTest {
    private fun modelo(pc: String?, medida: Medida, edadMs: Long = 0) =
        ModeloDelWidget(pc, listOf(Lectura(100_000 - edadMs, medida)), 100_000, Dato.CPU)

    private val medida = Medida(5, 82, 2_048f, 10f)

    @Test fun `el estado dice si el dato es de ahora`() {
        assertEquals("En línea", modelo("PC", medida).estado)
        assertEquals("Sin conexión", modelo("PC", medida, edadMs = 15_001).estado)
        assertEquals("Sin conexión", modelo("PC", Medida.NADA).estado)
        assertEquals("Toca para emparejar", modelo(null, medida).estado)
    }

    @Test fun `la descripcion lee los datos, tambien los que faltan`() {
        assertEquals("PC. En línea. CPU 5%, RAM 82%, bajada 2 KB/s, subida 10 B/s", modelo("PC", medida).descripcion(Locale.US))
        assertEquals("La Fuerza. Toca para emparejar. CPU --, RAM --, bajada --, subida --", modelo(null, Medida.NADA).descripcion(Locale.US))
    }
}
