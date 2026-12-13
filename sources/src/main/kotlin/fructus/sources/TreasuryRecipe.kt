package fructus.sources

import fructus.math.BondMath
import fructus.math.Compounding
import fructus.math.MonthValue
import fructus.model.Basis
import fructus.model.CashFacets
import fructus.model.CashInstrument
import fructus.model.Component
import fructus.model.FixedIncomeFacets
import fructus.model.Frequency
import fructus.model.Geography
import fructus.model.Issuer
import fructus.model.MaturityBucket
import fructus.model.Measurement
import fructus.model.Method
import fructus.model.Period
import fructus.model.Region
import fructus.model.AssetClass
import fructus.model.Segment
import fructus.model.Series
import fructus.model.SeriesDescriptor
import fructus.model.Subject
import fructus.model.Vehicle
import fructus.observation

/**
 * US Treasury returns rebuilt from the Board's constant-maturity yields (H.15), and bill returns
 * from the 3-month bill rate. All public domain.
 *
 * The yields are monthly averages, so each month's return is measured from one month's average
 * yield to the next: the usual approximation when month-end yields are not available this far
 * back. Annual figures compound the twelve months of a calendar year.
 */
class TreasuryRecipe : Recipe {
    override val source = Sources.fedH15

    private val us = Geography(region = Region.REGION_COUNTRY, country = "US")

    override fun build(cache: Cache): List<Series> {
        fun yields(id: String) = Fred.monthly(Fred.parse(cache.fetch(source.id, "$id.csv", Fred.url(id)).text()))
            .map { it.copy(value = it.value / 100.0) }

        val gs1 = yields("GS1")
        val gs5 = yields("GS5")
        val gs10 = yields("GS10")
        val gs20 = yields("GS20")
        val gs30 = yields("GS30")
        val tips = yields("DFII10")
        val bills = yields("TB3MS")

        return listOf(
            constantMaturity("us-treasury-1y", "US Treasury, 1-year constant maturity", 1.0, MaturityBucket.MATURITY_BUCKET_SHORT, listOf(Piece(gs1, "GS1", 1.0))),
            constantMaturity("us-treasury-5y", "US Treasury, 5-year constant maturity", 5.0, MaturityBucket.MATURITY_BUCKET_INTERMEDIATE, listOf(Piece(gs5, "GS5", 5.0))),
            constantMaturity("us-treasury-10y", "US Treasury, 10-year constant maturity", 10.0, MaturityBucket.MATURITY_BUCKET_INTERMEDIATE, listOf(Piece(gs10, "GS10", 10.0))),
            constantMaturity(
                "us-treasury-long", "US Treasury, long term (20-year, and 30-year while the 20-year was not published)", 0.0, MaturityBucket.MATURITY_BUCKET_LONG,
                listOf(Piece(gs20, "GS20", 20.0, lastYear = 1986), Piece(gs30, "GS30", 30.0, firstYear = 1987, lastYear = 1993), Piece(gs20, "GS20", 20.0, firstYear = 1994)),
            ),
            constantMaturity("us-tips-10y", "US Treasury inflation-protected (TIPS), 10-year constant maturity, real return", 10.0, MaturityBucket.MATURITY_BUCKET_INTERMEDIATE, listOf(Piece(tips, "DFII10 (monthly average of daily)", 10.0)), inflationLinked = true),
            bills(bills),
        )
    }

    private class Piece(val yields: List<MonthValue>, val fredId: String, val maturity: Double, val firstYear: Int = Int.MIN_VALUE, val lastYear: Int = Int.MAX_VALUE)

    /** One month's total return and coupon income for each month that has the month before it. */
    private fun monthly(yields: List<MonthValue>, maturity: Double): List<Pair<MonthValue, MonthValue>> {
        val byMonth = yields.associateBy { it.year * 12 + it.month - 1 }
        return yields.mapNotNull { m ->
            val before = byMonth[m.year * 12 + m.month - 2] ?: return@mapNotNull null
            MonthValue(m.year, m.month, BondMath.parBondReturn(before.value, m.value, maturity)) to
                MonthValue(m.year, m.month, BondMath.parBondIncome(before.value))
        }
    }

    private fun constantMaturity(
        id: String, title: String, maturityYears: Double, bucket: MaturityBucket, pieces: List<Piece>, inflationLinked: Boolean = false,
    ): Series {
        val observations = pieces.flatMap { piece ->
            val months = monthly(piece.yields, piece.maturity)
            val total = Compounding.annualFromMonthly(months.map { it.first })
            val income = months.map { it.second }.groupBy { it.year }.mapValues { (_, ms) -> ms.sumOf { it.value } }
            val december = piece.yields.filter { it.month == 12 }.associate { it.year to it.value }
            total.filterKeys { it in piece.firstYear..piece.lastYear }.map { (y, r) ->
                val values = buildMap {
                    put(Component.COMPONENT_TOTAL_RETURN, round6(r))
                    if (!inflationLinked) put(Component.COMPONENT_INCOME_RETURN, round6(income.getValue(y)))
                    put(Component.COMPONENT_YIELD, round6(december.getValue(y)))
                }
                observation(year(y), values)
            }
        }.sortedBy { it.period!!.year }
        val components = if (inflationLinked) listOf(Component.COMPONENT_TOTAL_RETURN, Component.COMPONENT_YIELD)
        else listOf(Component.COMPONENT_TOTAL_RETURN, Component.COMPONENT_INCOME_RETURN, Component.COMPONENT_YIELD)

        val segments = pieces.map { piece ->
            val years = observations.map { it.period!!.year }.filter { it in piece.firstYear..piece.lastYear }
            Segment(
                start = year(years.first()), end = year(years.last()),
                source_id = source.id,
                source_location = "FRED ${piece.fredId}",
                method = Method.METHOD_RECONSTRUCTED,
                method_notes = "Par bond of ${piece.maturity.toInt()} years bought each month at the previous month's average yield, priced at this month's, semiannual coupons; months compounded to calendar years.",
            )
        }
        return series(
            SeriesDescriptor(
                id = id, title = title,
                description = "Total return of a constant-maturity US Treasury rebuilt from H.15 yields. Income return is the sum of the twelve monthly coupons; yield is December's average. No costs.",
                subject = Subject(asset_class = AssetClass(geography = us, fixed_income = FixedIncomeFacets(
                    issuer = Issuer.ISSUER_GOVERNMENT, maturity = bucket, constant_maturity_years = maturityYears, inflation_linked = inflationLinked,
                ))),
                frequency = Frequency.FREQUENCY_ANNUAL,
                basis = if (inflationLinked) Basis.BASIS_REAL else Basis.BASIS_NOMINAL,
                deflator_series_id = if (inflationLinked) "us-cpi-u" else "",
                currency = "USD",
                components = components,
                measurement = Measurement.MEASUREMENT_POINT_TO_POINT,
                vehicle = Vehicle.VEHICLE_RESEARCH_PORTFOLIO,
                segments = segments,
                tags = listOf("open", "reconstructed"),
                notes = if (inflationLinked) "A real return: the inflation accrual on the principal is not included. Add the year's CPI-U inflation for an approximate nominal return." else "",
            ),
            observations,
        )
    }

    private fun bills(rates: List<MonthValue>): Series {
        // Each month earns one twelfth of the month's average 3-month bill rate (discount basis).
        val months = rates.map { it.copy(value = it.value / 12.0) }
        val total = Compounding.annualFromMonthly(months)
        val december = rates.filter { it.month == 12 }.associate { it.year to it.value }
        val observations = total.map { (y, r) ->
            observation(year(y), mapOf(
                Component.COMPONENT_TOTAL_RETURN to round6(r),
                Component.COMPONENT_INCOME_RETURN to round6(r),
                Component.COMPONENT_YIELD to round6(december.getValue(y)),
            ))
        }
        return series(
            SeriesDescriptor(
                id = "us-treasury-bills-3m", title = "US Treasury bills, 3-month",
                description = "Return of rolling 3-month Treasury bills: each month earns a twelfth of that month's average secondary-market rate (discount basis), compounded to calendar years. All income. No costs.",
                subject = Subject(asset_class = AssetClass(geography = us, cash = CashFacets(instrument = CashInstrument.CASH_INSTRUMENT_TREASURY_BILL))),
                frequency = Frequency.FREQUENCY_ANNUAL,
                basis = Basis.BASIS_NOMINAL,
                currency = "USD",
                components = listOf(Component.COMPONENT_TOTAL_RETURN, Component.COMPONENT_INCOME_RETURN, Component.COMPONENT_YIELD),
                measurement = Measurement.MEASUREMENT_POINT_TO_POINT,
                vehicle = Vehicle.VEHICLE_RESEARCH_PORTFOLIO,
                segments = listOf(Segment(
                    start = year(observations.first().period!!.year), end = year(observations.last().period!!.year),
                    source_id = source.id, source_location = "FRED TB3MS", method = Method.METHOD_RECONSTRUCTED,
                    method_notes = "Monthly average rate / 12, compounded to calendar years.",
                )),
                tags = listOf("open", "reconstructed"),
            ),
            observations,
        )
    }
}
