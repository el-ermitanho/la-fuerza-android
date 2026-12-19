package io.github.el_ermitanho.lafuerza.monitor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

import java.util.Locale

class FormatosTest {
    private val es = Locale.forLanguageTag("es-CO")
    private fun red(valor: Float?) = Formatos.velocidad(valor, es)

    @Test fun `lo no medible son dos rayas`() {
        assertEquals("--", Formatos.porcentaje(null))
        assertEquals("--", red(null))
    }

    @Test fun `porcentaje, tambien el cero medido`() {
        assertEquals("0%", Formatos.porcentaje(0))
        assertEquals("42%", Formatos.porcentaje(42))
    }

    @Test fun `velocidad en la unidad que toca`() {
        assertEquals("0 B/s", red(0f))
        assertEquals("1023 B/s", red(1_023f))
        assertEquals("1 KB/s", red(1_024f))
        assertEquals("64 KB/s", red(65_536f))
        assertEquals("1,0 MB/s", red(1_048_576f))
        assertEquals("2,5 MB/s", red(2.5f * 1_048_576f))
    }

    @Test fun `al redondear no aparece 1024 de una unidad`() {
        assertEquals("1 KB/s", red(1_023.6f))
        assertEquals("1,0 MB/s", red(1_048_500f))
    }

    @Test fun `separa el numero de la unidad`() {
        assertEquals("42" to "%", Formatos.partes("42%"))
        assertEquals("2,5" to "MB/s", Formatos.partes("2,5 MB/s"))
        assertEquals("--" to "", Formatos.partes("--"))
    }

    @Test fun `el decimal sigue el idioma`() = assertEquals("2.5 MB/s", Formatos.velocidad(2.5f * 1_048_576f, Locale.US))
}
