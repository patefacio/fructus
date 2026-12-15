package fructus.analysis

import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * The usual statistics of a series of annual returns. All take and give fractions. Every one is
 * computed from annual returns, so nothing that happens inside a year is seen: a fall and recovery
 * within one year leaves no drawdown.
 */
object Metrics {
    /** Compound annual growth rate. */
    fun cagr(r: ReturnSeries): Double = r.growth().pow(1.0 / r.size) - 1.0

    /** Arithmetic mean of the yearly returns. */
    fun mean(r: ReturnSeries): Double = r.toDoubleArray().average()

    /** Sample standard deviation (divides by n − 1). */
    fun stdDev(r: ReturnSeries): Double = stdDev(r.toDoubleArray())

    /**
     * Downside deviation below a minimum acceptable return, year by year: the root mean square of
     * the shortfalls, over every year (a year above the minimum counts as zero). This is Sortino's
     * definition. `mar` may be a constant or a series such as bills.
     */
    fun downsideDeviation(r: ReturnSeries, mar: ReturnSeries): Double {
        val gaps = r.years.map { min(0.0, r[it] - mar[it]) }
        return sqrt(gaps.sumOf { it * it } / gaps.size)
    }

    /** The same, above the minimum: the root mean square of the years that beat it. */
    fun upsideDeviation(r: ReturnSeries, mar: ReturnSeries): Double {
        val gaps = r.years.map { max(0.0, r[it] - mar[it]) }
        return sqrt(gaps.sumOf { it * it } / gaps.size)
    }

    /** Drawdown at the end of each year: how far the growth of 1 sits below its earlier peak, as a negative fraction. */
    fun drawdowns(r: ReturnSeries): DoubleArray {
        var level = 1.0
        var peak = 1.0
        return DoubleArray(r.size) { t ->
            level *= 1.0 + r[r.firstYear + t]
            peak = max(peak, level)
            level / peak - 1.0
        }
    }

    /** The deepest drawdown, as a negative fraction: −0.5 for a fall by half. */
    fun maxDrawdown(r: ReturnSeries): Double = drawdowns(r).min()

    /** Ulcer index: the root mean square of the yearly drawdowns, which weighs how deep and how long. */
    fun ulcerIndex(r: ReturnSeries): Double {
        val d = drawdowns(r)
        return sqrt(d.sumOf { it * it } / d.size)
    }

    /** Sharpe ratio: the mean return above the risk-free series, over the standard deviation of that excess. */
    fun sharpe(r: ReturnSeries, riskFree: ReturnSeries): Double {
        val excess = r.years.map { r[it] - riskFree[it] }.toDoubleArray()
        return excess.average() / stdDev(excess)
    }

    /** Sortino ratio: the mean return above the minimum acceptable return, over the downside deviation. */
    fun sortino(r: ReturnSeries, mar: ReturnSeries): Double =
        r.years.map { r[it] - mar[it] }.average() / downsideDeviation(r, mar)

    /**
     * Ulcer performance index: the average return above the average risk-free return, over the
     * Ulcer index. This is how Simba's spreadsheet computes it; Martin's original uses the
     * annualized return in place of the average.
     */
    fun ulcerPerformance(r: ReturnSeries, riskFree: ReturnSeries): Double =
        (mean(r) - mean(riskFree.slice(r.years))) / ulcerIndex(r)

    /** Pearson correlation of two series over the years they share. */
    fun correlation(a: ReturnSeries, b: ReturnSeries): Double {
        val (x, y) = paired(a, b)
        val mx = x.average()
        val my = y.average()
        var sxy = 0.0
        var sxx = 0.0
        var syy = 0.0
        for (i in x.indices) {
            sxy += (x[i] - mx) * (y[i] - my)
            sxx += (x[i] - mx) * (x[i] - mx)
            syy += (y[i] - my) * (y[i] - my)
        }
        return sxy / sqrt(sxx * syy)
    }

    /** Beta of `r` against `market`, over the years they share. */
    fun beta(r: ReturnSeries, market: ReturnSeries): Double {
        val (x, y) = paired(r, market)
        val mx = x.average()
        val my = y.average()
        var cov = 0.0
        var varM = 0.0
        for (i in x.indices) {
            cov += (x[i] - mx) * (y[i] - my)
            varM += (y[i] - my) * (y[i] - my)
        }
        return cov / varM
    }

    /**
     * Internal rate of return of cash flows one year apart, `flows[0]` now: money put in is negative,
     * money taken out positive, the final balance included as a last inflow. Found by bisection
     * between −99% and 1,000%; null when the flows do not change sign there.
     */
    fun irr(flows: DoubleArray): Double? {
        fun npv(rate: Double) = flows.withIndex().sumOf { (t, f) -> f / (1.0 + rate).pow(t) }
        var lo = -0.99
        var hi = 10.0
        var fLo = npv(lo)
        if (fLo * npv(hi) > 0.0) return null
        repeat(200) {
            val mid = (lo + hi) / 2.0
            val fMid = npv(mid)
            if (fLo * fMid <= 0.0) hi = mid else { lo = mid; fLo = fMid }
            if (hi - lo < 1e-12) return (lo + hi) / 2.0
        }
        return (lo + hi) / 2.0
    }

    /**
     * The `p` percentile (0 to 1) by linear interpolation between ranks, as spreadsheets' PERCENTILE
     * and PERCENTILE.INC compute it.
     */
    fun percentile(values: DoubleArray, p: Double): Double {
        require(values.isNotEmpty()) { "No values." }
        require(p in 0.0..1.0) { "p must be between 0 and 1: $p" }
        val sorted = values.sortedArray()
        val rank = p * (sorted.size - 1)
        val below = rank.toInt()
        val above = min(below + 1, sorted.size - 1)
        return sorted[below] + (rank - below) * (sorted[above] - sorted[below])
    }

    internal fun stdDev(x: DoubleArray): Double {
        require(x.size >= 2) { "A standard deviation needs at least two years." }
        val m = x.average()
        return sqrt(x.sumOf { (it - m) * (it - m) } / (x.size - 1))
    }

    private fun paired(a: ReturnSeries, b: ReturnSeries): Pair<DoubleArray, DoubleArray> {
        val years = commonYears(listOf(a, b)) ?: error("The series share no years.")
        require(years.count() >= 2) { "Need at least two shared years." }
        return years.map { a[it] }.toDoubleArray() to years.map { b[it] }.toDoubleArray()
    }
}

/** A constant return for the years of `like`: a fixed minimum acceptable return, say. */
fun constantReturns(value: Double, like: ReturnSeries): ReturnSeries = ReturnSeries(like.firstYear, DoubleArray(like.size) { value })
