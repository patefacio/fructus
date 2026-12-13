package fructus

import fructus.model.AssetClass
import fructus.model.Basis
import fructus.model.Component
import fructus.model.EquityFacets
import fructus.model.EquitySize
import fructus.model.EquityStyle
import fructus.model.Frequency
import fructus.model.Geography
import fructus.model.Method
import fructus.model.Observation
import fructus.model.Period
import fructus.model.Region
import fructus.model.Segment
import fructus.model.Series
import fructus.model.SeriesDescriptor
import fructus.model.Subject
import fructus.model.Vehicle
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** The generated model compiles on every target and round-trips through its wire encoding. */
class ModelTest {
    private val descriptor = SeriesDescriptor(
        id = "example-us-large-cap-blend",
        title = "Example US large-cap blend",
        subject = Subject(
            asset_class = AssetClass(
                geography = Geography(region = Region.REGION_COUNTRY, country = "US"),
                equity = EquityFacets(size = EquitySize.EQUITY_SIZE_LARGE, style = EquityStyle.EQUITY_STYLE_BLEND),
            ),
        ),
        frequency = Frequency.FREQUENCY_ANNUAL,
        basis = Basis.BASIS_NOMINAL,
        currency = "USD",
        components = listOf(Component.COMPONENT_TOTAL_RETURN, Component.COMPONENT_INCOME_RETURN),
        vehicle = Vehicle.VEHICLE_INDEX,
        first = Period(year = 2000),
        last = Period(year = 2001),
        segments = listOf(
            Segment(
                start = Period(year = 2000),
                end = Period(year = 2001),
                source_id = "example-source",
                method = Method.METHOD_AS_PUBLISHED,
            ),
        ),
    )

    // Illustrative values, not data.
    private val series = Series(
        descriptor = descriptor,
        observations = listOf(
            Observation(period = Period(year = 2000), total_return = 0.10, income_return = 0.02),
            Observation(period = Period(year = 2001), total_return = -0.05, income_return = 0.015),
        ),
    )

    @Test
    fun `a series round-trips through its encoding`() {
        assertEquals(series, Series.ADAPTER.decode(Series.ADAPTER.encode(series)))
    }

    @Test
    fun `an undeclared component stays unset`() {
        assertNull(series.observations.first().price_return)
    }
}
