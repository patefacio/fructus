package fructus.sources

import fructus.math.BondMath
import fructus.math.Compounding
import fructus.math.MonthValue
import fructus.model.AssetClass
import fructus.model.Basis
import fructus.model.Component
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
import fructus.model.Observation
import fructus.model.PriceIndex
import fructus.model.PriceIndexScope
import fructus.model.Region
import fructus.model.Segment
import fructus.model.Series
import fructus.model.SeriesDescriptor
import fructus.model.Subject
import fructus.model.Vehicle
import fructus.observation
import org.apache.poi.hssf.usermodel.HSSFWorkbook
import org.apache.poi.ss.usermodel.Cell
import org.apache.poi.ss.usermodel.CellType
import kotlin.io.path.inputStream
import kotlin.math.roundToInt

/**
 * Robert Shiller's monthly data from 1871 (`ie_data.xls`): US stocks with dividends, the long
 * interest rate and the CPI, turned into annual series. Its terms are not settled, so these series
 * are built only under `~/.fructus/data` (see [Sources.shiller]).
 *
 * The file's prices and yields are monthly averages, so each month's return runs from one month's
 * average to the next, and a year runs from one December's average to the next. The last months
 * of the file are the author's estimates until their dividends are published; only years whose
 * December has a dividend are kept, for every series.
 */
class ShillerRecipe : Recipe {
    override val source = Sources.shiller

    private val us = Geography(region = Region.REGION_COUNTRY, country = "US")

    /** One row of the `Data` sheet: price (P), annual dividend rate (D), CPI and the long rate in percent. */
    data class Month(val year: Int, val month: Int, val price: Double, val dividend: Double?, val cpi: Double, val longRate: Double)

    override fun build(cache: Cache): List<Series> {
        val page = cache.fetch(source.id, "index.html", source.url).text()
        val link = Regex("""href="([^"]*ie_data\.xls[^"]*)"""").find(page)?.groupValues?.get(1)
            ?: error("No ie_data.xls link on ${source.url}")
        val url = if (link.startsWith("//")) "https:$link" else link
        val months = read(cache.fetch(source.id, "ie_data.xls", url).path.inputStream().use { HSSFWorkbook(it) })
        return listOf(stocks(months), bonds(months), cpi(months))
    }

    /** The `Data` sheet's monthly rows, read from the cells' stored values. */
    fun read(workbook: HSSFWorkbook): List<Month> = workbook.use { wb ->
        val sheet = wb.getSheet("Data") ?: error("No Data sheet")
        val header = (0..10).map { sheet.getRow(it) }.firstOrNull { row -> row?.getCell(0)?.let { text(it) } == "Date" }
            ?: error("No Date header")
        require(text(header.getCell(1)) == "P" && text(header.getCell(2)) == "D" && text(header.getCell(4)) == "CPI") {
            "Unexpected columns: ${(0..6).map { text(header.getCell(it)) }}"
        }
        (header.rowNum + 1..sheet.lastRowNum).mapNotNull { r ->
            val row = sheet.getRow(r) ?: return@mapNotNull null
            val date = number(row.getCell(0)) ?: return@mapNotNull null
            val y = date.toInt()
            val m = ((date - y) * 100).roundToInt()
            val price = number(row.getCell(1)) ?: return@mapNotNull null
            val cpi = number(row.getCell(4)) ?: return@mapNotNull null
            val rate = number(row.getCell(6)) ?: return@mapNotNull null
            Month(y, m, price, number(row.getCell(2)), cpi, rate)
        }
    }

    private fun type(cell: Cell) = if (cell.cellType == CellType.FORMULA) cell.cachedFormulaResultType else cell.cellType
    private fun number(cell: Cell?): Double? = cell?.takeIf { type(it) == CellType.NUMERIC }?.numericCellValue
    private fun text(cell: Cell?): String? = cell?.takeIf { type(it) == CellType.STRING }?.stringCellValue?.trim()

    /** The last year whose December has a published dividend. */
    private fun lastYear(months: List<Month>) = months.filter { it.month == 12 && it.dividend != null }.maxOf { it.year }

    private fun pairs(months: List<Month>) = months.zipWithNext().filter { (a, b) -> b.year * 12 + b.month == a.year * 12 + a.month + 1 }

    private fun stocks(months: List<Month>): Series {
        val last = lastYear(months)
        val monthly = pairs(months).mapNotNull { (a, b) ->
            val d = b.dividend ?: return@mapNotNull null
            MonthValue(b.year, b.month, (b.price + d / 12.0) / a.price - 1.0)
        }
        val annual = Compounding.annualFromMonthly(monthly).filterKeys { it <= last }
        val observations = annual.map { (y, r) -> observation(year(y), mapOf(Component.COMPONENT_TOTAL_RETURN to round6(r))) }
        return describe(
            "shiller-us-stocks", "US stocks, S&P Composite with dividends (Shiller)",
            "Total return of the S&P Composite with dividends reinvested monthly: each month, (P + D/12) / previous P - 1, compounded to calendar years. P is the month's average of daily closes, D the annual dividend rate.",
            Subject(asset_class = AssetClass(geography = us, equity = EquityFacets(size = EquitySize.EQUITY_SIZE_LARGE, style = EquityStyle.EQUITY_STYLE_BLEND))),
            listOf(Component.COMPONENT_TOTAL_RETURN), Vehicle.VEHICLE_INDEX, "Data sheet, columns P and D", observations,
        )
    }

    private fun bonds(months: List<Month>): Series {
        val last = lastYear(months)
        val legs = pairs(months).map { (a, b) ->
            MonthValue(b.year, b.month, BondMath.parBondReturn(a.longRate / 100.0, b.longRate / 100.0, 10.0)) to
                MonthValue(b.year, b.month, BondMath.parBondIncome(a.longRate / 100.0))
        }
        val total = Compounding.annualFromMonthly(legs.map { it.first }).filterKeys { it <= last }
        val income = legs.map { it.second }.groupBy { it.year }.mapValues { (_, ms) -> ms.sumOf { it.value } }
        val december = months.filter { it.month == 12 }.associate { it.year to it.longRate / 100.0 }
        val observations = total.map { (y, r) ->
            observation(year(y), mapOf(
                Component.COMPONENT_TOTAL_RETURN to round6(r),
                Component.COMPONENT_INCOME_RETURN to round6(income.getValue(y)),
                Component.COMPONENT_YIELD to round6(december.getValue(y)),
            ))
        }
        return describe(
            "shiller-us-treasury-10y", "US government bonds, 10-year, from the long interest rate (Shiller)",
            "Total return of a 10-year par bond rebuilt from the file's long interest rate (GS10 from 1953; earlier, the author's long government bond yields, interpolated between years): bought each month at the previous month's yield, priced at this month's, semiannual coupons; months compounded to calendar years. Yield is December's.",
            Subject(asset_class = AssetClass(geography = us, fixed_income = FixedIncomeFacets(issuer = Issuer.ISSUER_GOVERNMENT, maturity = MaturityBucket.MATURITY_BUCKET_INTERMEDIATE, constant_maturity_years = 10.0))),
            listOf(Component.COMPONENT_TOTAL_RETURN, Component.COMPONENT_INCOME_RETURN, Component.COMPONENT_YIELD),
            Vehicle.VEHICLE_RESEARCH_PORTFOLIO, "Data sheet, column \"Long Interest Rate GS10\"", observations, Method.METHOD_RECONSTRUCTED,
        )
    }

    private fun cpi(months: List<Month>): Series {
        val last = lastYear(months)
        val december = months.filter { it.month == 12 && it.year <= last }.associate { it.year to it.cpi }
        val observations = Compounding.changes(december).map { (y, r) ->
            observation(year(y), mapOf(Component.COMPONENT_INFLATION to round6(r), Component.COMPONENT_LEVEL to december.getValue(y)))
        }
        return describe(
            "shiller-us-cpi", "US inflation, December to December, from 1871 (Shiller)",
            "Change in the file's consumer price index from one December to the next: CPI-U from 1913, the author's splice of earlier indexes before. Level is December's index.",
            Subject(price_index = PriceIndex(geography = us, scope = PriceIndexScope.PRICE_INDEX_SCOPE_CONSUMER, name = "CPI (Shiller splice)", seasonally_adjusted = false)),
            listOf(Component.COMPONENT_INFLATION, Component.COMPONENT_LEVEL), Vehicle.VEHICLE_STATISTIC, "Data sheet, column CPI, December values", observations, Method.METHOD_DERIVED,
        )
    }

    private fun describe(
        id: String, title: String, description: String, subject: Subject, components: List<Component>, vehicle: Vehicle,
        location: String, observations: List<Observation>, method: Method = Method.METHOD_DERIVED,
    ): Series = series(
        SeriesDescriptor(
            id = id, title = title,
            description = "$description From Robert Shiller's data: ${source.url}",
            subject = subject,
            frequency = Frequency.FREQUENCY_ANNUAL,
            basis = Basis.BASIS_NOMINAL,
            currency = "USD",
            components = components,
            measurement = Measurement.MEASUREMENT_POINT_TO_POINT,
            vehicle = vehicle,
            segments = listOf(Segment(
                start = observations.first().period, end = observations.last().period,
                source_id = source.id, source_location = "ie_data.xls, $location", method = method,
                method_notes = "Monthly values from the file; each year runs from one December's monthly average to the next.",
            )),
            tags = listOf("restricted"),
        ),
        observations,
    )
}
