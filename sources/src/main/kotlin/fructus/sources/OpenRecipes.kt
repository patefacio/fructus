package fructus.sources

import fructus.math.Compounding
import fructus.model.AssetClass
import fructus.model.Basis
import fructus.model.CommodityFacets
import fructus.model.CommodityKind
import fructus.model.Component
import fructus.model.Frequency
import fructus.model.Geography
import fructus.model.Measurement
import fructus.model.Method
import fructus.model.PriceIndex
import fructus.model.PriceIndexScope
import fructus.model.Region
import fructus.model.Segment
import fructus.model.Series
import fructus.model.SeriesDescriptor
import fructus.model.Subject
import fructus.model.Vehicle
import fructus.observation

/** US CPI-U inflation, December to December, from 1914. */
class CpiRecipe : Recipe {
    override val source = Sources.blsCpi

    override fun build(cache: Cache): List<Series> {
        val cpi = Fred.parse(cache.fetch(source.id, "CPIAUCNS.csv", Fred.url("CPIAUCNS")).text())
        val december = cpi.filter { (d, _) -> d.monthValue == 12 }.associate { (d, v) -> d.year to v }
        val inflation = Compounding.changes(december)
        val observations = inflation.map { (y, r) ->
            observation(year(y), mapOf(Component.COMPONENT_INFLATION to round6(r), Component.COMPONENT_LEVEL to december.getValue(y)))
        }
        return listOf(series(
            SeriesDescriptor(
                id = "us-cpi-u", title = "US inflation, CPI-U, December to December",
                description = "Change in the CPI-U (U.S. city average, all items, not seasonally adjusted) from one December to the next. Level is December's index (1982-84 = 100).",
                subject = Subject(price_index = PriceIndex(
                    geography = Geography(region = Region.REGION_COUNTRY, country = "US"),
                    scope = PriceIndexScope.PRICE_INDEX_SCOPE_CONSUMER, name = "CPI-U", seasonally_adjusted = false,
                )),
                frequency = Frequency.FREQUENCY_ANNUAL,
                basis = Basis.BASIS_NOMINAL,
                currency = "USD",
                components = listOf(Component.COMPONENT_INFLATION, Component.COMPONENT_LEVEL),
                measurement = Measurement.MEASUREMENT_POINT_TO_POINT,
                vehicle = Vehicle.VEHICLE_STATISTIC,
                segments = listOf(Segment(
                    start = observations.first().period, end = observations.last().period,
                    source_id = source.id, source_location = "FRED CPIAUCNS, December values",
                    method = Method.METHOD_DERIVED, method_notes = "December index / previous December index - 1.",
                )),
                tags = listOf("open"),
            ),
            observations,
        ))
    }
}

/**
 * Gold in US dollars, two ways: from annual average prices since 1833, and December to December
 * since 1961, when monthly prices begin. The second lines up with year-end returns of other assets;
 * the first is the only one that reaches back before 1960.
 */
class GoldRecipe : Recipe {
    override val source = Sources.datahubGold

    private val subject = Subject(asset_class = AssetClass(
        geography = Geography(region = Region.REGION_GLOBAL),
        commodity = CommodityFacets(kind = CommodityKind.COMMODITY_KIND_GOLD),
    ))

    override fun build(cache: Cache): List<Series> {
        val annual = prices(cache.fetch(source.id, "annual.csv", "https://datahub.io/core/gold-prices/r/annual.csv").text())
        val monthly = prices(cache.fetch(source.id, "monthly.csv", "https://datahub.io/core/gold-prices/r/monthly.csv").text())
        // Before 1960 the monthly file repeats the annual average in every month, so December is only real from 1960.
        val december = monthly.filterKeys { it.endsWith("-12") && it.take(4).toInt() >= 1960 }.mapKeys { it.key.take(4).toInt() }
        return listOf(
            gold("gold-usd", "Gold, US dollars per troy ounce, annual average", annual.mapKeys { it.key.take(4).toInt() },
                Measurement.MEASUREMENT_AVERAGE_TO_AVERAGE, "data/annual.csv", "Annual average price / previous year's - 1.",
                "Change in the annual average gold price, from 1833. Use gold-usd-december where year-end returns are wanted."),
            gold("gold-usd-december", "Gold, US dollars per troy ounce, December to December", december,
                Measurement.MEASUREMENT_POINT_TO_POINT, "data/monthly.csv, December", "December average price / previous December's - 1.",
                "Change in the December average gold price, from 1961, comparable with year-end returns of other assets."),
        )
    }

    /** `date -> price` from DataHub's `Date,Price` CSV. */
    private fun prices(csv: String): Map<String, Double> =
        csv.lines().drop(1).filter { it.isNotBlank() }.associate { line ->
            val (date, price) = line.split(",")
            date.trim() to price.trim().toDouble()
        }

    private fun gold(id: String, title: String, prices: Map<Int, Double>, measurement: Measurement, location: String, method: String, description: String): Series {
        val observations = Compounding.changes(prices).map { (y, r) ->
            observation(year(y), mapOf(Component.COMPONENT_TOTAL_RETURN to round6(r), Component.COMPONENT_LEVEL to prices.getValue(y)))
        }
        return series(
            SeriesDescriptor(
                id = id, title = title,
                description = "$description Gold pays no income, so total return is the price change. Before 1971 the price was largely fixed by law. No storage or fund costs.",
                subject = subject,
                frequency = Frequency.FREQUENCY_ANNUAL,
                basis = Basis.BASIS_NOMINAL,
                currency = "USD",
                components = listOf(Component.COMPONENT_TOTAL_RETURN, Component.COMPONENT_LEVEL),
                measurement = measurement,
                vehicle = Vehicle.VEHICLE_STATISTIC,
                segments = listOf(Segment(
                    start = observations.first().period, end = observations.last().period,
                    source_id = source.id, source_location = location,
                    method = Method.METHOD_DERIVED, method_notes = method,
                )),
                tags = listOf("open"),
            ),
            observations,
        )
    }
}
