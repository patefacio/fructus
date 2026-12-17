package fructus.explorer

import fructus.analysis.Backtest
import fructus.analysis.Frontier
import fructus.analysis.FrontierPoint
import fructus.analysis.Metrics
import fructus.analysis.Periods
import fructus.analysis.Portfolio
import fructus.analysis.ReturnSeries

/** What the frontier counts as reward: the vertical axis. */
enum class Reward(
    val label: String,
    /** The figure's name in a column title: "geometric mean", "SAFEMAX". */
    val short: String,
) {
    /** The geometric mean of the yearly returns after inflation: compound growth, not the plain (arithmetic) average year. */
    GROWTH("Growth after inflation, geometric mean", "geometric mean"),

    /**
     * The arithmetic mean of the yearly returns after inflation: the plain average year. With ups
     * and downs as the risk this is the textbook mean-variance frontier, and reward per unit of risk
     * is a Sharpe-style ratio measured from 0% after inflation, with no double penalty for swings.
     */
    AVERAGE("Average year after inflation, arithmetic mean", "arithmetic mean"),
    SAFEMAX("SAFEMAX", "SAFEMAX");

    /** What a mix did, as the end of a sentence: "grew 5.76% a year after inflation (geometric mean)". */
    fun did(value: Double): String = when (this) {
        GROWTH -> "grew ${pct(value)} a year after inflation (geometric mean)"
        AVERAGE -> "returned ${pct(value)} in an average year after inflation (arithmetic mean)"
        SAFEMAX -> "could have paid a SAFEMAX of ${pct(value)}"
    }
}

/** Reward for each unit of risk: the [Target.PER_RISK] ratio, written to three places ("0.452"). */
fun perRisk(p: FrontierPoint): String = if (p.risk > 0.0) fmt(p.reward / p.risk, 3) else "—"

/** What the frontier counts as risk: the horizontal axis. Every measure is positive, larger is riskier. */
enum class Risk(val label: String, val phrase: String) {
    /** The sample standard deviation of the yearly returns after inflation. */
    SWINGS("Ups and downs", "ups and downs (standard deviation)"),
    DEEPEST("Deepest fall", "deepest fall"),
    ULCER("Ulcer index", "Ulcer index"),
}

/** A mix's growth over the whole span, before and after inflation, for its hover card. */
class Growth(
    /** Compound (geometric) yearly growth after inflation. */
    val real: Double,
    /** The same before inflation. */
    val nominal: Double,
    /** Compound yearly inflation over the span. */
    val inflation: Double,
    /** The plain (arithmetic) average of the yearly returns after inflation. */
    val averageReal: Double,
)

/** Which mix the table of years calls the best. */
enum class Target(val label: String, val title: String, val tip: String) {
    AT_YOUR_RISK("At your risk", "Best at your risk", "The most reward with no more risk than your mix."),
    PER_RISK("Per unit of risk", "Best per unit of risk", "The most reward for each unit of risk (reward ÷ risk): the mix an optimizer usually recommends."),
    MOST("Most reward", "Most reward", "The most reward, whatever the risk.");

    /** How this target ranks a mix, and which mixes it may choose, given yours. */
    fun score(p: FrontierPoint): Double = when (this) {
        PER_RISK -> if (p.risk > 0.0) p.reward / p.risk else Double.NEGATIVE_INFINITY
        else -> p.reward
    }

    fun allows(p: FrontierPoint, yours: FrontierPoint): Boolean = when (this) {
        AT_YOUR_RISK -> p.risk <= yours.risk + 1e-12
        PER_RISK -> p.risk > 0.0
        MOST -> true
    }
}

/** Your mix, and the best mixes by each [Target], over one choice of years. */
class WindowBest(val label: String, val yours: FrontierPoint, private val bests: Map<Target, FrontierPoint?>) {
    fun best(target: Target): FrontierPoint? = bests[target]

    companion object {
        /**
         * The best on the lattice by each target, then refined in whole-percent steps between the
         * lattice's (see [Frontier.refine]), so the answer does not hang on the lattice's step. Your
         * own mix counts among those tried, so no best is worse than yours.
         */
        fun of(label: String, yours: FrontierPoint, lattice: List<FrontierPoint>, step: Double, evaluate: (DoubleArray) -> FrontierPoint?): WindowBest {
            val points = lattice + yours
            return WindowBest(
                label, yours,
                Target.entries.associateWith { t ->
                    points.filter { t.allows(it, yours) }.maxByOrNull { t.score(it) }
                        ?.let { Frontier.refine(it, step, evaluate, t::score, { p -> t.allows(p, yours) }) }
                },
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
    val stepPercent: Double,
    val cloud: List<FrontierPoint>,
    val efficient: List<FrontierPoint>,
    val yours: FrontierPoint,
    /** Each holding on its own, in the order of [ids]. */
    val alone: List<FrontierPoint>,
    val windows: List<WindowBest>,
    /** Set when a holding at 0% covers fewer years than the others, so the frontier is on fewer years than the portfolio. */
    val narrowedFrom: IntRange?,
    /** A mix's growth before and after inflation; run on demand, for one hover card at a time. */
    val growth: (DoubleArray) -> Growth,
) {
    /** The best mix over the whole span by `target`: the table's first row. */
    fun best(target: Target): FrontierPoint? = windows.first().best(target)
}

object FrontierModel {
    /**
     * The most mixes tried, for the chart and for every row of the table alike, so the table's
     * first row is the chart's answer. Enough for a dense cloud, few enough to redraw at once in a
     * browser: 2% steps for three holdings, 5% for four, 12.5% for six. Each best is then refined
     * to the whole percent.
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
        val step = 1.0 / divisions
        val lattice = Frontier.lattice(n, divisions)
        val cloud = lattice.mapNotNull { evaluate(it, whole) }
        val yours = evaluate(yoursWeights, whole) ?: return Problem("Your mix has no figure over these years.")

        val windows = windowsOf(years, settings, reward).mapIndexedNotNull { i, (label, kept) ->
            if (i == 0) return@mapIndexedNotNull WindowBest.of(label, yours, cloud, step) { evaluate(it, whole) }
            val win = Window(ids, all, inflation, kept)
            val y = evaluate(yoursWeights, win) ?: return@mapIndexedNotNull null
            WindowBest.of(label, y, lattice.mapNotNull { evaluate(it, win) }, step) { evaluate(it, win) }
        }
        // The refined bests are mixes too, so the frontier line runs through them.
        val refined = Target.entries.mapNotNull { windows.first().best(it) }
        return Ok(
            FrontierResult(
                ids, years, reward, risk, 100.0 / divisions, cloud, Frontier.efficient(cloud + yours + refined), yours,
                ids.indices.map { i -> evaluate(DoubleArray(n) { if (it == i) 1.0 else 0.0 }, whole)!! },
                windows,
                years.takeIf { it != a.years }?.let { a.years },
            ) { w ->
                val nominal = Backtest.returns(Portfolio(ids.indices.associate { ids[it] to w[it] }, a.spec.rebalancing, costs), whole.series)
                val real = nominal.real(whole.inflation)
                Growth(Metrics.cagr(real), Metrics.cagr(nominal), Metrics.cagr(whole.inflation), Metrics.mean(real))
            },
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
            Reward.AVERAGE -> Metrics.mean(real)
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
    fun describe(weights: DoubleArray, ids: List<String>, library: Library, separator: String = ", "): String =
        ids.indices.sortedByDescending { weights[it] }.filter { weights[it] >= 0.0005 }
            .joinToString(separator) { "${percentText(weights[it])} ${shortName(ids[it], library)}" }

    /** A weight in percent, whole unless it is not: "62%", "12.5%". */
    fun percentText(w: Double): String {
        val pct = w * 100
        return if (kotlin.math.abs(pct - kotlin.math.round(pct)) < 0.05) "${fmt(pct, 0)}%" else "${fmt(pct, 1)}%"
    }

    /**
     * A series' title without what the data sources table already says: its publisher in
     * parentheses and ", total return". "S&P 500, total return (Damodaran)" reads "S&P 500".
     */
    fun shortName(id: String, library: Library): String =
        (library[id]?.title ?: id).substringBefore(" (").replace(", total return", "")
            // The long bond names, which repeat in every table row and summary.
            .replace("US Treasury bond, ", "Treasury ").replace("US Treasury bills, ", "T-bills ")
            .replace("US Treasury, ", "Treasury ").replace(" constant maturity", "").replace("-year", "-yr")
}
