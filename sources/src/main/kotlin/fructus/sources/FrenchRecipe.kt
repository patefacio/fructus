package fructus.sources

import fructus.model.AssetClass
import fructus.model.Basis
import fructus.model.Component
import fructus.model.EquityFacets
import fructus.model.EquitySize
import fructus.model.EquityStyle
import fructus.model.Frequency
import fructus.model.Geography
import fructus.model.Measurement
import fructus.model.Method
import fructus.model.Region
import fructus.model.Segment
import fructus.model.Series
import fructus.model.SeriesDescriptor
import fructus.model.Subject
import fructus.model.Vehicle
import fructus.observation
import java.math.BigDecimal
import java.util.zip.ZipInputStream
import kotlin.io.path.inputStream

/**
 * Annual returns from Kenneth French's data library: the US market, size and value portfolios
 * (value weighted), and the developed ex-US and emerging markets. Its terms are not settled, so
 * these series are built only under `~/.fructus/data` (see [Sources.french]).
 */
class FrenchRecipe : Recipe {
    override val source = Sources.french

    private val base = "https://mba.tuck.dartmouth.edu/pages/faculty/ken.french/ftp/"
    private val us = Geography(region = Region.REGION_COUNTRY, country = "US")

    /** One block of a French CSV: its title line, its column headers, and its rows by first cell. */
    class Section(val title: String, val header: List<String>, val rows: List<Pair<String, List<String>>>) {
        fun column(name: String): Map<Int, String> {
            val i = header.indexOf(name).also { require(it >= 0) { "Column \"$name\" not found in \"$title\": $header" } }
            return rows.filter { it.first.length == 4 }.associate { (key, cells) -> key.toInt() to cells[i] }
        }
    }

    /** A series made from one file's annual section. */
    private class Spec(
        val file: String, val section: String, val id: String, val title: String, val subject: Subject,
        val columns: List<String>, val notes: String = "",
    )

    private fun equity(geography: Geography, size: EquitySize, style: EquityStyle = EquityStyle.EQUITY_STYLE_BLEND) =
        Subject(asset_class = AssetClass(geography = geography, equity = EquityFacets(size = size, style = style)))

    private val factors = "Annual Factors: January-December"
    private val valueWeighted = "Value Weight Returns -- Annual from January to December"
    private val market = listOf("Mkt-RF", "RF")
    private val marketNote = "The market's excess return plus the one-month bill rate, as published in the annual factors."

    private val specs = listOf(
        Spec("F-F_Research_Data_Factors", factors, "french-us-market", "US stock market, all CRSP firms (French)",
            equity(us, EquitySize.EQUITY_SIZE_TOTAL_MARKET), market, marketNote),
        Spec("Portfolios_Formed_on_ME", valueWeighted, "french-us-micro-cap", "US micro cap, bottom size decile (French)",
            equity(us, EquitySize.EQUITY_SIZE_MICRO), listOf("Lo 10"), "The smallest tenth of NYSE-listed firms by market value, at NYSE breakpoints."),
        Spec("Portfolios_Formed_on_ME", valueWeighted, "french-us-small-cap", "US small cap, bottom 30% by size (French)",
            equity(us, EquitySize.EQUITY_SIZE_SMALL), listOf("Lo 30"), "Firms below the 30th NYSE size percentile."),
        Spec("Portfolios_Formed_on_ME", valueWeighted, "french-us-mid-cap", "US mid cap, middle 40% by size (French)",
            equity(us, EquitySize.EQUITY_SIZE_MID), listOf("Med 40"), "Firms between the 30th and 70th NYSE size percentiles."),
        Spec("Portfolios_Formed_on_ME", valueWeighted, "french-us-large-cap", "US large cap, top 30% by size (French)",
            equity(us, EquitySize.EQUITY_SIZE_LARGE), listOf("Hi 30"), "Firms above the 70th NYSE size percentile."),
        Spec("Portfolios_Formed_on_BE-ME", valueWeighted, "french-us-value", "US value stocks, top 30% by book to market (French)",
            equity(us, EquitySize.EQUITY_SIZE_TOTAL_MARKET, EquityStyle.EQUITY_STYLE_VALUE), listOf("Hi 30")),
        Spec("Portfolios_Formed_on_BE-ME", valueWeighted, "french-us-growth", "US growth stocks, bottom 30% by book to market (French)",
            equity(us, EquitySize.EQUITY_SIZE_TOTAL_MARKET, EquityStyle.EQUITY_STYLE_GROWTH), listOf("Lo 30")),
        Spec("Developed_ex_US_3_Factors", factors, "french-developed-ex-us-market", "Developed markets outside the US (French)",
            equity(Geography(region = Region.REGION_DEVELOPED_EX_US), EquitySize.EQUITY_SIZE_TOTAL_MARKET), market,
            "In US dollars. $marketNote The bill rate is the US one-month bill."),
        Spec("Emerging_5_Factors", factors, "french-emerging-market", "Emerging markets (French)",
            equity(Geography(region = Region.REGION_EMERGING), EquitySize.EQUITY_SIZE_TOTAL_MARKET), market,
            "In US dollars. $marketNote The bill rate is the US one-month bill."),
    )

    override fun build(cache: Cache): List<Series> {
        val files = specs.map { it.file }.distinct().associateWith { parse(csv(cache, it)) }
        return specs.map { spec ->
            val section = files.getValue(spec.file).single { it.title == spec.section }
            val columns = spec.columns.map { section.column(it) }
            val years = columns.first().keys.sorted().filter { y -> columns.all { c -> c[y]?.let { !missing(it) } == true } }
            val observations = years.map { y ->
                val percent = columns.map { BigDecimal(it.getValue(y).trim()) }.reduce(BigDecimal::add)
                observation(year(y), mapOf(Component.COMPONENT_TOTAL_RETURN to percent.movePointLeft(2).toDouble()))
            }
            series(
                SeriesDescriptor(
                    id = spec.id, title = spec.title,
                    description = "Annual total return, January to December, value weighted, from Kenneth French's data library: ${source.url}",
                    subject = spec.subject,
                    frequency = Frequency.FREQUENCY_ANNUAL,
                    basis = Basis.BASIS_NOMINAL,
                    currency = "USD",
                    components = listOf(Component.COMPONENT_TOTAL_RETURN),
                    measurement = Measurement.MEASUREMENT_POINT_TO_POINT,
                    vehicle = Vehicle.VEHICLE_RESEARCH_PORTFOLIO,
                    segments = listOf(Segment(
                        start = observations.first().period, end = observations.last().period,
                        source_id = source.id, source_location = "${spec.file}.csv, \"${spec.section}\", ${spec.columns.joinToString(" + ")}",
                        method = if (spec.columns.size > 1) Method.METHOD_DERIVED else Method.METHOD_CONVERTED,
                        method_notes = if (spec.columns.size > 1) "Sum of the columns in percent, then percent to decimal fraction." else "Percent to decimal fraction.",
                    )),
                    tags = listOf("restricted"),
                    notes = spec.notes,
                ),
                observations,
            )
        }
    }

    private fun missing(cell: String) = cell.trim().let { it == "-99.99" || it == "-999" || it.isEmpty() }

    /** The CSV inside a library zip, fetched once into the cache. */
    private fun csv(cache: Cache, name: String): String {
        val fetched = cache.fetch(source.id, "${name}_CSV.zip", "$base${name}_CSV.zip")
        ZipInputStream(fetched.path.inputStream()).use { zip ->
            val entry = generateSequence { zip.nextEntry }.first { it.name.endsWith(".csv", ignoreCase = true) }
            check(!entry.isDirectory)
            return String(zip.readBytes(), Charsets.ISO_8859_1)
        }
    }

    /**
     * The sections of a library CSV. Each starts with a title line and a header line beginning
     * with a comma, and runs while rows start with a year (`1927`) or a month (`192607`).
     */
    fun parse(text: String): List<Section> {
        val lines = text.replace("\r", "").lines()
        val rowStart = Regex("^\\s*(\\d{4}|\\d{6})\\s*,")
        val sections = mutableListOf<Section>()
        var i = 0
        while (i < lines.size) {
            if (lines[i].startsWith(",")) {
                val title = lines.subList(0, i).lastOrNull { it.isNotBlank() }?.trim().orEmpty()
                val header = lines[i].split(",").map { it.trim() }
                val rows = mutableListOf<Pair<String, List<String>>>()
                var j = i + 1
                while (j < lines.size && rowStart.containsMatchIn(lines[j])) {
                    val cells = lines[j].split(",").map { it.trim() }
                    rows += cells[0] to cells
                    j++
                }
                sections += Section(title, header, rows)
                i = j
            } else {
                i++
            }
        }
        return sections
    }
}
