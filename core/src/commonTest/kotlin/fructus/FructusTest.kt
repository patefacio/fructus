package fructus

import kotlin.test.Test
import kotlin.test.assertEquals

class FructusTest {
    @Test
    fun `the library knows its name`() {
        assertEquals("fructus", Fructus.NAME)
    }
}
