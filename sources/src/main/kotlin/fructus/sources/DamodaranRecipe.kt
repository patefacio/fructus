package fructus.sources

import fructus.model.AssetClass
import fructus.model.Basis
import fructus.model.CashFacets
import fructus.model.CashInstrument
import fructus.model.CommodityFacets
import fructus.model.CommodityKind
import fructus.model.Component
import fructus.model.CreditQuality
import fructus.model.EquityFacets
import fructus.model.EquitySize
import fructus.model.EquityStyle
import fructus.model.FixedIncomeFacets
import fructus.model.Frequency
import fructus.model.Geography
import fructus.model.Issuer
import fructus.model.MaturityBucket
import fructus.model.Measurement
import fructus.model.Method
import fructus.model.RealEstateFacets
import fructus.model.RealEstateKind
import fructus.model.Region
import fructus.model.Segment
import fructus.model.Series
import fructus.model.SeriesDescriptor
import fructus.model.Subject
import fructus.model.Vehicle
import fructus.observation

/**
 * Damodaran's annual returns table (NYU Stern, `histretSP`), read from its HTML page. Published in
 * the repository with his permission, his name and a link on every series (see [Sources.damodaran]).
 * He updates the table on January 1: rebuild with `--refresh` each January.
 */
class DamodaranRecipe : Recipe {
    override val source = Sources.damodaran

    private val us = Geography(region = Region.REGION_COUNTRY, country = "US")

    /** One column of the table and the series it becomes. */
    class Column(val header: String, val id: String, val title: String, val subject: Subject, val notes: String = "")

    val columns = listOf(
        Column("S&P 500 (includes dividends)", "damodaran-sp500", "S&P 500, total return (Damodaran)",
            Subject(asset_class = AssetClass(geography = us, equity = EquityFacets(size = EquitySize.EQUITY_SIZE_LARGE, style = EquityStyle.EQUITY_STYLE_BLEND)))),
        Column("US Small cap (bottom decile)", "damodaran-us-small-cap", "US small cap, bottom size decile (Damodaran)",
            Subject(asset_class = AssetClass(geography = us, equity = EquityFacets(size = EquitySize.EQUITY_SIZE_SMALL, style = EquityStyle.EQUITY_STYLE_BLEND))),
            notes = "The smallest tenth of US stocks by market value: smaller than a typical small-cap fund holds."),
        Column("3-month T.Bill", "damodaran-us-treasury-bills", "US Treasury bills, 3-month (Damodaran)",
            Subject(asset_class = AssetClass(geography = us, cash = CashFacets(instrument = CashInstrument.CASH_INSTRUMENT_TREASURY_BILL))),
            notes = "The source now reports the year's average bill rate, not the year-end rate."),
        Column("US T. Bond (10-year)", "damodaran-us-treasury-10y", "US Treasury bond, 10-year (Damodaran)",
            Subject(asset_class = AssetClass(geography = us, fixed_income = FixedIncomeFacets(issuer = Issuer.ISSUER_GOVERNMENT, maturity = MaturityBucket.MATURITY_BUCKET_INTERMEDIATE, constant_maturity_years = 10.0)))),
        Column("Baa Corporate Bond", "damodaran-us-corporate-baa", "US corporate bonds, Baa (Damodaran)",
            Subject(asset_class = AssetClass(geography = us, fixed_income = FixedIncomeFacets(issuer = Issuer.ISSUER_CORPORATE, maturity = MaturityBucket.MATURITY_BUCKET_LONG, credit = CreditQuality.CREDIT_QUALITY_INVESTMENT_GRADE)))),
        Column("Real Estate", "damodaran-us-real-estate", "US real estate, house prices (Damodaran)",
            Subject(asset_class = AssetClass(geography = us, real_estate = RealEstateFacets(kind = RealEstateKind.REAL_ESTATE_KIND_RESIDENTIAL))),
            notes = "House prices, not REITs: a loose stand-in for listed real estate."),
        Column("Gold*", "damodaran-gold", "Gold (Damodaran)",
            Subject(asset_class = AssetClass(geography = Geography(region = Region.REGION_GLOBAL), commodity = CommodityFacets(kind = CommodityKind.COMMODITY_KIND_GOLD)))),
    )

    override fun build(cache: Cache): List<Series> {
        val page = cache.fetch(source.id, "histretSP.html", source.url).text()
        val table = parse(page)
        return columns.map { column ->
            val values = table.getValue(column.header)
            val observations = values.map { (y, r) -> observation(year(y), mapOf(Component.COMPONENT_TOTAL_RETURN to r)) }
            series(
                SeriesDescriptor(
                    id = column.id, title = column.title,
                    description = "Annual total return as published in Aswath Damodaran's historical returns table (NYU Stern), used with his permission: ${source.url}",
                    subject = column.subject,
                    frequency = Frequency.FREQUENCY_ANNUAL,
                    basis = Basis.BASIS_NOMINAL,
                    currency = "USD",
                    components = listOf(Component.COMPONENT_TOTAL_RETURN),
                    measurement = Measurement.MEASUREMENT_POINT_TO_POINT,
                    vehicle = Vehicle.VEHICLE_INDEX,
                    segments = listOf(Segment(
                        start = observations.first().period, end = observations.last().period,
                        source_id = source.id, source_location = "histretSP, column \"${column.header}\"",
                        method = Method.METHOD_CONVERTED, method_notes = "Percent to decimal fraction.",
                    )),
                    tags = listOf("permitted"),
                    notes = column.notes,
                ),
                observations,
            )
        }
    }

    /** Each column of the annual returns, by its header: year to return. Later columns (values of $100) are ignored. */
    fun parse(html: String): Map<String, List<Pair<Int, Double>>> {
        val rows = Regex("<tr[^>]*>(.*?)</tr>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
            .findAll(html).map { cells(it.groupValues[1]) }.toList()
        val header = rows.first { it.firstOrNull() == "Year" }
        val wanted = columns.map { it.header }
        val index = wanted.associateWith { name -> header.indexOf(name).also { require(it > 0) { "Column \"$name\" not found in $header" } } }
        val years = rows.filter { it.firstOrNull()?.matches(Regex("\\d{4}")) == true }
        return index.mapValues { (_, i) -> years.map { it[0].toInt() to percentToFraction(it[i]) } }
    }

    private fun cells(row: String): List<String> =
        Regex("<t[dh][^>]*>(.*?)</t[dh]>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
            .findAll(row)
            .map { m -> unescape(m.groupValues[1].replace(Regex("<[^>]+>"), "")).replace(Regex("\\s+"), " ").trim() }
            .toList()

    private fun unescape(s: String) = s.replace("&amp;", "&").replace("&nbsp;", " ").replace("&#160;", " ").replace("&lt;", "<").replace("&gt;", ">")
}
