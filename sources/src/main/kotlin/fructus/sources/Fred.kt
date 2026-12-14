package fructus.sources

import fructus.math.MonthValue
import java.time.LocalDate

/**
 * FRED's graph CSV (`observation_date,<ID>`). FRED is only the delivery route: each series used
 * here is published by the Federal Reserve Board or the BLS, and is credited to them.
 */
object Fred {
    fun url(seriesId: String): String = "https://fred.stlouisfed.org/graph/fredgraph.csv?id=$seriesId"

    /** Each dated value, as published (percent for rates, index points for CPI). Blank values are left out. */
    fun parse(csv: String): List<Pair<LocalDate, Double>> =
        csv.lines().drop(1).filter { it.isNotBlank() }.mapNotNull { line ->
            val (date, value) = line.split(",", limit = 2)
            value.trim().takeIf { it.isNotEmpty() && it != "." }?.let { LocalDate.parse(date.trim()) to it.toDouble() }
        }

    /**
     * Monthly values: one per month as published, or the average of a daily series' days. A daily
     * series' last month is left out until it is nearly over, so a partial month never counts.
     */
    fun monthly(values: List<Pair<LocalDate, Double>>): List<MonthValue> =
        months(values) { days -> days.map { it.second }.average() }

    /**
     * Month-end values of a daily series: each month's last published day. The last month is left
     * out until it is nearly over, as in [monthly].
     */
    fun monthEnd(values: List<Pair<LocalDate, Double>>): List<MonthValue> =
        months(values) { days -> days.maxBy { it.first }.second }

    private fun months(values: List<Pair<LocalDate, Double>>, pick: (List<Pair<LocalDate, Double>>) -> Double): List<MonthValue> {
        val daily = values.groupBy { (d, _) -> d.year to d.monthValue }.values.any { it.size > 1 }
        val last = values.maxOfOrNull { it.first }
        val partial = if (daily && last != null && last.plusDays(7).monthValue == last.monthValue) last.year to last.monthValue else null
        return values.groupBy { (d, _) -> d.year to d.monthValue }
            .filterKeys { it != partial }
            .map { (ym, days) -> MonthValue(ym.first, ym.second, pick(days)) }
            .sortedWith(compareBy({ it.year }, { it.month }))
    }
}
