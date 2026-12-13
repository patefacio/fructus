package fructus

import fructus.io.ObservationCsv
import fructus.model.Component
import fructus.model.ObservationStatus
import fructus.model.Period
import kotlin.test.Test
import kotlin.test.assertEquals

class ObservationCsvTest {
    private val components = listOf(Component.COMPONENT_TOTAL_RETURN, Component.COMPONENT_INCOME_RETURN)

    // Illustrative values, not data.
    private val observations = listOf(
        observation(Period(year = 2000), mapOf(Component.COMPONENT_TOTAL_RETURN to 0.4381, Component.COMPONENT_INCOME_RETURN to 0.0001)),
        observation(Period(year = 2001), mapOf(Component.COMPONENT_TOTAL_RETURN to -0.05, Component.COMPONENT_INCOME_RETURN to null), status = ObservationStatus.OBSERVATION_STATUS_ESTIMATED, note = "split, \"rebased\""),
    )

    @Test
    fun `observations round-trip through CSV`() {
        val csv = ObservationCsv.write(components, observations)
        assertEquals(components to observations, ObservationCsv.read(csv))
    }

    @Test
    fun `the CSV is plain`() {
        assertEquals(
            "period,total_return,income_return,status,note\n2000,0.4381,0.0001,,\n2001,-0.05,,estimated,\"split, \"\"rebased\"\"\"\n",
            ObservationCsv.write(components, observations),
        )
    }

    @Test
    fun `numbers never use exponents`() {
        assertEquals("0.0001", ObservationCsv.plainDecimal(1.0E-4))
        assertEquals("-0.00000123", ObservationCsv.plainDecimal(-1.23E-6))
        assertEquals("12000000", ObservationCsv.plainDecimal(1.2E7))
        assertEquals("0", ObservationCsv.plainDecimal(0.0))
        assertEquals("3", ObservationCsv.plainDecimal(3.0))
    }

    @Test
    fun `periods have a text form`() {
        for (p in listOf(Period(year = 1954), Period(year = 1954, month = 3), Period(year = 1954, quarter = 2))) {
            assertEquals(p, parsePeriod(p.text()))
        }
    }
}
