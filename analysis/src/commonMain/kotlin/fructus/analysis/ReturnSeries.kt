package fructus.analysis

import fructus.model.Component
import fructus.model.Observation
import fructus.valueOf

/**
 * Returns for consecutive calendar years, as fractions: 0.05 is 5%. Every analysis here works on
 * one of these, so a gap in a series is caught once, when it is built, and never inside a formula.
 */
class ReturnSeries(val firstYear: Int, returns: DoubleArray) {
    private val values = returns.copyOf()

    init {
        require(values.isNotEmpty()) { "A series needs at least one year." }
        require(values.all { it.isFinite() && it >= -1.0 }) { "Returns must be finite and no lower than -100%." }
    }

    val size: Int get() = values.size
    val lastYear: Int get() = firstYear + values.size - 1
    val years: IntRange get() = firstYear..lastYear

    operator fun get(year: Int): Double {
        require(year in years) { "$year is outside $years" }
        return values[year - firstYear]
    }

    fun toDoubleArray(): DoubleArray = values.copyOf()

    /** The years `from` to `to`, both included. */
    fun slice(from: Int, to: Int): ReturnSeries {
        require(from in years && to in years && from <= to) { "$from..$to is not inside $years" }
        return ReturnSeries(from, values.copyOfRange(from - firstYear, to - firstYear + 1))
    }

    fun slice(range: IntRange): ReturnSeries = slice(range.first, range.last)

    /** Growth of 1 over the whole series. */
    fun growth(): Double = values.fold(1.0) { g, r -> g * (1.0 + r) }

    /** The same years after inflation: `(1 + r) / (1 + i) - 1`. Needs inflation for every year. */
    fun real(inflation: ReturnSeries): ReturnSeries {
        require(firstYear >= inflation.firstYear && lastYear <= inflation.lastYear) {
            "Inflation covers ${inflation.years}, not all of $years"
        }
        return ReturnSeries(firstYear, DoubleArray(size) { (1.0 + values[it]) / (1.0 + inflation[firstYear + it]) - 1.0 })
    }

    override fun toString(): String = "ReturnSeries($years)"

    companion object {
        /** A series from returns keyed by year. The years must run without a gap. */
        fun of(byYear: Map<Int, Double>): ReturnSeries {
            require(byYear.isNotEmpty()) { "No years given." }
            val first = byYear.keys.min()
            val last = byYear.keys.max()
            require(byYear.size == last - first + 1) { "The years $first..$last have gaps." }
            return ReturnSeries(first, DoubleArray(byYear.size) { byYear.getValue(first + it) })
        }

        /**
         * A series from a fructus series' annual observations, reading one component: the total
         * return for an asset, the inflation for a price index. Observations without the component
         * are left out, and what remains must run without a gap.
         */
        fun from(observations: List<Observation>, component: Component = Component.COMPONENT_TOTAL_RETURN): ReturnSeries =
            of(
                observations
                    .filter { o -> o.period!!.let { it.month == 0 && it.quarter == 0 } }
                    .mapNotNull { o -> o.valueOf(component)?.let { o.period!!.year to it } }
                    .toMap(),
            )
    }
}

/** The years every series covers, or null when they share none. */
fun commonYears(series: Collection<ReturnSeries>): IntRange? {
    require(series.isNotEmpty()) { "No series given." }
    val first = series.maxOf { it.firstYear }
    val last = series.minOf { it.lastYear }
    return if (first <= last) first..last else null
}
