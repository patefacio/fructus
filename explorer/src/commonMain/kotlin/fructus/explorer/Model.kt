package fructus.explorer

import fructus.analysis.Backtest
import fructus.analysis.Drawdowns
import fructus.analysis.FlowTiming
import fructus.analysis.Metrics
import fructus.analysis.PeriodResult
import fructus.analysis.Periods
import fructus.analysis.Portfolio
import fructus.analysis.Rebalancing
import fructus.analysis.ReturnSeries
import fructus.analysis.DrawdownEpisode
import fructus.analysis.Withdrawals
import fructus.analysis.commonYears

/** One row of the portfolio editor: a series, its share in percent and its yearly cost in percent. */
data class Holding(val id: String, val percent: Double, val expenseRatioPercent: Double = 0.0)

/**
 * A portfolio as the user wrote it. [scaled] names the series the mix chart scales up: they rise
 * together from 0% to 100% of the portfolio while the rest shrink together. It is a question about
 * the chart, not a property of a holding, so it lives here and is chosen beside that chart.
 */
data class PortfolioSpec(
    val name: String,
    val holdings: List<Holding>,
    val rebalancing: Rebalancing = Rebalancing.ANNUAL,
    val scaled: Set<String> = emptySet(),
) {
    /** The holdings with a weight, in the order written. */
    val weighted: List<Holding> get() = holdings.filter { it.percent != 0.0 }

    /**
     * The series the mix chart scales up, always a usable choice when there are two or more
     * holdings: at least one is scaled and at least one is not, so the chart never vanishes. An
     * empty choice falls back to the first holding, and a choice of all of them leaves out the last.
     */
    fun effectiveScaled(): Set<String> {
        val ids = weighted.map { it.id }
        if (ids.size < 2) return emptySet()
        val chosen = ids.filter { it in scaled }
        return when {
            chosen.isEmpty() -> setOf(ids.first())
            chosen.size == ids.size -> ids.dropLast(1).toSet()
            else -> chosen.toSet()
        }
    }

    /**
     * The same holdings with their weights scaled to add up to 100%, each to a tenth of a percent.
     * The rounding remainder goes to the largest holding, so the total is exactly 100. Unchanged
     * when the weights add up to nothing.
     */
    fun normalized(): PortfolioSpec {
        val total = holdings.sumOf { it.percent }
        if (total <= 0.0) return this
        val scaledWeights = holdings.map { kotlin.math.round(it.percent / total * 1000.0) / 10.0 }.toMutableList()
        val largest = scaledWeights.indices.maxBy { scaledWeights[it] }
        scaledWeights[largest] = kotlin.math.round((scaledWeights[largest] + 100.0 - scaledWeights.sum()) * 10.0) / 10.0
        return copy(holdings = holdings.mapIndexed { i, h -> h.copy(percent = scaledWeights[i]) })
    }
}

/** The settings shared by every question. */
data class Settings(val periodYears: Int = 30, val timing: FlowTiming = FlowTiming.START_OF_YEAR, val fromYear: Int? = null, val toYear: Int? = null)

/** One point of the mix sweep: the share in the scaled holdings, and what it would have allowed. */
data class SweepPoint(val scaledPercent: Int, val safemax: Double, val fifthPercentile: Double, val median: Double)

/** Everything the four questions show for one portfolio. */
class Analysis(
    val spec: PortfolioSpec,
    val years: IntRange,
    val inflationId: String,
    val riskFreeId: String?,
    val nominal: ReturnSeries,
    val real: ReturnSeries,
    val riskFree: ReturnSeries?,
    val periods: List<PeriodResult>,
    val episodes: List<DrawdownEpisode>,
    val sweep: List<SweepPoint>?,
    val currentScaledPercent: Int?,
) {
    val safemax: PeriodResult? get() = periods.minByOrNull { it.maximumWithdrawalRate }

    fun withdrawalPercentile(p: Double): Double? = periods.takeIf { it.isNotEmpty() }?.let { Periods.withdrawalRatePercentile(it, p) }
}

/** Builds an [Analysis] or says, in a sentence, why it cannot. */
object Analyzer {
    sealed interface Outcome
    data class Ok(val analysis: Analysis) : Outcome
    /** [inEditor] when the portfolio editor already says it, beside its fix, so the results area stays quiet. */
    data class Problem(val message: String, val inEditor: Boolean = false) : Outcome

    fun analyze(spec: PortfolioSpec, settings: Settings, library: Library): Outcome {
        val holdings = spec.holdings.filter { it.percent != 0.0 }
        if (holdings.isEmpty()) return Problem("Add at least one holding.")
        val total = holdings.sumOf { it.percent }
        if (kotlin.math.abs(total - 100.0) > 0.01) return Problem("The weights add up to ${fmt(total)}%, not 100%.", inEditor = true)
        val dupes = holdings.groupBy { it.id }.filterValues { it.size > 1 }.keys
        if (dupes.isNotEmpty()) return Problem("${dupes.first()} is listed twice.")
        val series = holdings.associate { h -> h.id to (library[h.id]?.returns ?: return Problem("No series ${h.id}.")) }
        var years = commonYears(series.values) ?: return Problem("These series share no years.")
        settings.fromYear?.let { years = maxOf(it, years.first)..years.last }
        settings.toYear?.let { years = years.first..minOf(it, years.last) }
        val inflation = library.inflationFor(years) ?: return Problem("No inflation series is available.")
        years = maxOf(years.first, inflation.returns.firstYear)..minOf(years.last, inflation.returns.lastYear)
        if (years.first > years.last) return Problem("No years are left once inflation is required.")
        if (years.count() < 2) return Problem("Only one year: widen the range.")
        val riskFree = library.riskFreeFor(years)

        val portfolio = portfolioOf(holdings, spec.rebalancing)
        val nominal = Backtest.returns(portfolio, series, years)
        val real = nominal.real(inflation.returns)
        val periods = Periods.all(real, settings.periodYears, settings.timing)
        val chosen = spec.effectiveScaled()
        val up = holdings.filter { it.id in chosen }
        val down = holdings.filterNot { it.id in chosen }
        val sweep = if (up.isEmpty() || down.isEmpty() || periods.isEmpty()) null else (0..100 step 10).map { share ->
            val reweighted = holdings.map { h ->
                val isUp = h.id in chosen
                val groupTotal = (if (isUp) up else down).sumOf { it.percent }
                val groupShare = if (isUp) share.toDouble() else 100.0 - share
                h.copy(percent = h.percent / groupTotal * groupShare)
            }.filter { it.percent > 0.0 }
            val p = Periods.all(Backtest.returns(portfolioOf(reweighted, spec.rebalancing), series, years).real(inflation.returns), settings.periodYears, settings.timing)
            SweepPoint(share, Periods.safemax(p).maximumWithdrawalRate, Periods.withdrawalRatePercentile(p, 0.05), Periods.withdrawalRatePercentile(p, 0.5))
        }
        return Ok(
            Analysis(
                spec, years, inflation.id, riskFree?.id, nominal, real, riskFree?.returns?.slice(years), periods,
                Drawdowns.episodes(real), sweep, up.sumOf { it.percent }.toInt().takeIf { sweep != null },
            ),
        )
    }

    private fun portfolioOf(holdings: List<Holding>, rebalancing: Rebalancing): Portfolio {
        val weights = holdings.associate { it.id to it.percent / 100.0 }
        val sum = weights.values.sum()
        return Portfolio(
            weights.mapValues { it.value / sum },
            rebalancing,
            holdings.filter { it.expenseRatioPercent > 0.0 }.associate { it.id to it.expenseRatioPercent / 100.0 },
        )
    }
}

/** A figure for one metric, in the comparison table. */
fun metrics(a: Analysis): List<Pair<String, String>> = buildList {
    add("Years" to "${a.years.first}–${a.years.last}")
    add("Growth rate per year, real, geometric mean" to pct(Metrics.cagr(a.real)))
    add("Growth rate per year, nominal, geometric mean" to pct(Metrics.cagr(a.nominal)))
    add("Standard deviation" to pct(Metrics.stdDev(a.nominal)))
    add("Deepest drawdown, real" to pct(Metrics.maxDrawdown(a.real)))
    add("Ulcer index, real" to pct(Metrics.ulcerIndex(a.real)))
    a.riskFree?.let { rf ->
        add("Sharpe ratio" to num(Metrics.sharpe(a.nominal, rf)))
        add("Sortino ratio" to num(Metrics.sortino(a.nominal, rf)))
    }
    add("SAFEMAX" to (a.safemax?.let { "${pct(it.maximumWithdrawalRate)} (${it.startYear})" } ?: "—"))
    add("Maximum withdrawal rate, 5th percentile" to (a.withdrawalPercentile(0.05)?.let(::pct) ?: "—"))
    add("Maximum withdrawal rate, whole span" to pct(Withdrawals.maximumRate(a.real)))
}

fun pct(x: Double, places: Int = 2): String = fmt(x * 100, places) + "%"

fun num(x: Double): String = fmt(x, 2)

/** A fixed number of decimal places, in common code (no String.format on wasm). */
fun fmt(x: Double, places: Int = 1): String {
    if (x.isNaN()) return "—"
    var factor = 1.0
    repeat(places) { factor *= 10 }
    val rounded = kotlin.math.round(x * factor) / factor
    val negative = rounded < 0
    val abs = kotlin.math.abs(rounded)
    val whole = abs.toLong()
    val frac = kotlin.math.round((abs - whole) * factor).toLong()
    val text = if (places == 0) "$whole" else "$whole." + frac.toString().padStart(places, '0')
    return if (negative && (whole != 0L || frac != 0L)) "-$text" else text
}
