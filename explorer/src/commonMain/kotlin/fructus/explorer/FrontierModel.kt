package fructus.explorer

import fructus.analysis.Backtest
import fructus.analysis.Frontier
import fructus.analysis.FrontierPoint
import fructus.analysis.Metrics
import fructus.analysis.Periods
import fructus.analysis.Portfolio
import fructus.analysis.ReturnSeries

/** What the frontier counts as reward: the vertical axis. */
enum class Reward(val label: String) {
    GROWTH("Growth after inflation"),
    SAFEMAX("SAFEMAX");

    /** What a mix did, as the end of a sentence: "grew 5.76% a year after inflation". */
    fun did(value: Double): String = when (this) {
        GROWTH -> "grew ${pct(value)} a year after inflation"
        SAFEMAX -> "could have paid a SAFEMAX of ${pct(value)}"
    }
}

/** What the frontier counts as risk: the horizontal axis. Every measure is positive, larger is riskier. */
enum class Risk(val label: String, val phrase: String) {
    SWINGS("Ups and downs", "ups and downs"),
    DEEPEST("Deepest fall", "deepest fall"),
    ULCER("Ulcer index", "Ulcer index"),
}

/** Which mix the table of years calls the best. */
enum class Target(val label: String, val tip: String) {
    AT_YOUR_RISK("At your risk", "The most reward with no more risk than your mix."),
    PER_RISK("Per unit of risk", "The most reward for each unit of risk: the mix an optimizer usually recommends."),
    MOST("Most reward", "The most reward, whatever the risk."),
}

/** Your mix, and the best mixes by each [Target], over one choice of years. */
class WindowBest(val label: String, val yours: FrontierPoint, private val bests: Map<Target, FrontierPoint?>) {
    fun best(target: Target): FrontierPoint? = bests[target]

    companion object {
        /** Your own mix counts among the mixes tried, so no best is worse than yours when it sits between the lattice's steps. */
        fun of(label: String, yours: FrontierPoint, lattice: List<FrontierPoint>): WindowBest {
            val points = lattice + yours
            return WindowBest(
            label, yours,
            mapOf(
                Target.AT_YOUR_RISK to Frontier.bestAtRisk(points, yours.risk),
                Target.PER_RISK to points.filter { it.risk > 0.0 }.maxByOrNull { it.reward / it.risk },
                Target.MOST to points.maxByOrNull { it.reward },
            ),
        )
        }
    }
}

/**
 * The fourth question: across every mix of the holdings you listed, which had the most reward for
 * their risk, and where does your own mix sit? Then the lesson: the same question over slightly
 * different years gives a different answer, often one at a corner.
 */
class FrontierResult(
    /** The holdings, in the order of every point's weights. */
    val ids: List<String>,
    val years: IntRange,
    val reward: Reward,
    val risk: Risk,
    /** The step between mixes tried, in percent. */
    val stepPercent: Int,
    val cloud: List<FrontierPoint>,
    val efficient: List<FrontierPoint>,
    val yours: FrontierPoint,
    /** Each holding on its own, in the order of [ids]. */
    val alone: List<FrontierPoint>,
    val best: FrontierPoint?,
    val windows: List<WindowBest>,
    /** Set when a holding at 0% covers fewer years than the others, so the frontier is on fewer years than the portfolio. */
    val narrowedFrom: IntRange?,
)

object FrontierModel {
    /**
     * The most mixes tried, for the chart and for every row of the table alike, so the table's
     * first row is the chart's answer. Enough for a dense cloud, few enough to redraw at once in a
     * browser: 2% steps for three holdings, 5% for four.
     */
    const val MAX_MIXES = 2000

    sealed interface Outcome
    data class Ok(val result: FrontierResult) : Outcome
    data class Problem(val message: String) : Outcome

    fun of(a: Analysis, settings: Settings, library: Library, reward: Reward, risk: Risk): Outcome {
        // Every holding listed counts, those at 0% too: adding one at 0% asks whether it would have helped.
        val ids = a.spec.holdings.map { it.id }.distinct()
        if (ids.size < 2) return Problem("Add a second holding: a frontier compares mixes of two or more.")
        val all = ids.associateWith { library[it]?.returns ?: return Problem("No series $it.") }
        val first = maxOf(a.years.first, all.values.maxOf { it.firstYear })
        val last = minOf(a.years.last, all.values.minOf { it.lastYear })
        if (last - first < 1) return Problem("These holdings share too few years with your portfolio.")
        val years = first..last
        val inflation = library[a.inflationId]?.returns ?: return Problem("No inflation series.")
        if (reward == Reward.SAFEMAX && years.count() < settings.periodYears) {
            return Problem("SAFEMAX needs at least ${settings.periodYears} years and these holdings share ${years.count()}: shorten the retirement or choose growth.")
        }
        val costs = a.spec.holdings.associate { it.id to it.expenseRatioPercent / 100.0 }.filterValues { it > 0.0 }
        val yoursWeights = DoubleArray(ids.size) { i -> a.spec.holdings.filter { it.id == ids[i] }.sumOf { it.percent } / 100.0 }

        val whole = Window(ids, all, inflation, years.toList())
        val evaluate = { w: DoubleArray, win: Window -> point(w, win, a.spec.rebalancing, costs, reward, risk, settings) }
        val n = ids.size
        val divisions = Frontier.divisionsFor(n, MAX_MIXES)
        val cloud = Frontier.lattice(n, divisions).mapNotNull { evaluate(it, whole) }
        val yours = evaluate(yoursWeights, whole) ?: return Problem("Your mix has no figure over these years.")

        val lattice = Frontier.lattice(n, divisions)
        val windows = windowsOf(years, settings, reward).mapIndexedNotNull { i, (label, kept) ->
            if (i == 0) return@mapIndexedNotNull WindowBest.of(label, yours, cloud)
            val win = Window(ids, all, inflation, kept)
            val y = evaluate(yoursWeights, win) ?: return@mapIndexedNotNull null
            WindowBest.of(label, y, lattice.mapNotNull { evaluate(it, win) })
        }
        return Ok(
            FrontierResult(
                ids, years, reward, risk, 100 / divisions, cloud, Frontier.efficient(cloud), yours,
                ids.indices.map { i -> evaluate(DoubleArray(n) { if (it == i) 1.0 else 0.0 }, whole)!! },
                Frontier.bestAtRisk(cloud + yours, yours.risk),
                windows,
                years.takeIf { it != a.years }?.let { a.years },
            ),
        )
    }

    /**
     * The choices of years for the table: the whole span, each half, and the whole span less one
     * decade at a time. Leaving out a decade joins the years either side of it, as if the decade
     * had not happened. For SAFEMAX, only spans long enough for one retirement.
     */
    private fun windowsOf(years: IntRange, settings: Settings, reward: Reward): List<Pair<String, List<Int>>> {
        val mid = years.first + years.count() / 2 - 1
        val out = mutableListOf(
            "All of ${years.first}–${years.last}" to years.toList(),
            "First half, ${years.first}–$mid" to (years.first..mid).toList(),
            "Second half, ${mid + 1}–${years.last}" to (mid + 1..years.last).toList(),
        )
        val firstDecade = (years.first + 9) / 10 * 10
        for (d in firstDecade..years.last - 9 step 10) {
            out += "Without the ${d}s" to years.filter { it !in d..d + 9 }
        }
        val minYears = if (reward == Reward.SAFEMAX) settings.periodYears else 2
        return out.filter { it.second.size >= minYears }
    }

    /** The holdings' and inflation's returns on the kept years, joined into one unbroken run. */
    private class Window(ids: List<String>, all: Map<String, ReturnSeries>, inflation: ReturnSeries, kept: List<Int>) {
        val series: Map<String, ReturnSeries> = ids.associateWith { id -> ReturnSeries(kept.first(), DoubleArray(kept.size) { all.getValue(id)[kept[it]] }) }
        val inflation = ReturnSeries(kept.first(), DoubleArray(kept.size) { inflation[kept[it]] })
    }

    private fun point(
        weights: DoubleArray, win: Window, rebalancing: fructus.analysis.Rebalancing, costs: Map<String, Double>,
        reward: Reward, risk: Risk, settings: Settings,
    ): FrontierPoint? {
        val ids = win.series.keys.toList()
        val portfolio = Portfolio(ids.indices.associate { ids[it] to weights[it] }, rebalancing, costs)
        val real = Backtest.returns(portfolio, win.series).real(win.inflation)
        val rewardValue = when (reward) {
            Reward.GROWTH -> Metrics.cagr(real)
            Reward.SAFEMAX -> Periods.all(real, settings.periodYears, settings.timing).takeIf { it.isNotEmpty() }?.let { Periods.safemax(it).maximumWithdrawalRate }
                ?: return null
        }
        val riskValue = when (risk) {
            Risk.SWINGS -> Metrics.stdDev(real)
            Risk.DEEPEST -> -Metrics.maxDrawdown(real)
            Risk.ULCER -> Metrics.ulcerIndex(real)
        }
        return FrontierPoint(weights, riskValue, rewardValue)
    }

    /** A mix written out, largest first, leaving out holdings under half a percent: "70% S&P 500, 30% Gold". */
    fun describe(weights: DoubleArray, ids: List<String>, library: Library): String =
        ids.indices.sortedByDescending { weights[it] }.filter { weights[it] >= 0.005 }
            .joinToString(", ") { "${fmt(weights[it] * 100, 0)}% ${shortName(ids[it], library)}" }

    /**
     * A series' title without what the data sources table already says: its publisher in
     * parentheses and ", total return". "S&P 500, total return (Damodaran)" reads "S&P 500".
     */
    fun shortName(id: String, library: Library): String =
        (library[id]?.title ?: id).substringBefore(" (").replace(", total return", "")
}
