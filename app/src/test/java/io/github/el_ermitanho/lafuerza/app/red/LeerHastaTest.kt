package io.github.el_ermitanho.lafuerza.app.red

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.IOException

class LeerHastaTest {
    @Test fun `lee hasta el tope exacto y no mas`() {
        assertEquals("ñaa", leerHasta("ñaa".toByteArray().inputStream(), 4))
        assertThrows(IOException::class.java) { leerHasta("ñaaa".toByteArray().inputStream(), 4) }
    }
}
