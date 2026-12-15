package fructus.analysis

/** How a portfolio is kept at its weights. */
enum class Rebalancing {
    /** Back to the target weights at the start of every year. */
    ANNUAL,

    /** Bought at the target weights once and left to drift. */
    NEVER,
}

/** When in the year a contribution or withdrawal is made. */
enum class FlowTiming { START_OF_YEAR, END_OF_YEAR }

/**
 * A portfolio: weights by fructus series id, summing to 1. A negative weight is a short position
 * or borrowing, for example `-0.2` on bills to hold 120% stocks.
 */
data class Portfolio(val weights: Map<String, Double>, val rebalancing: Rebalancing = Rebalancing.ANNUAL) {
    init {
        require(weights.isNotEmpty()) { "A portfolio needs at least one holding." }
        require(kotlin.math.abs(weights.values.sum() - 1.0) < 1e-9) { "Weights sum to ${weights.values.sum()}, not 1." }
    }
}

object Backtest {
    /**
     * The portfolio's return in each year of `years`, by default every year all its series cover.
     *
     * A contribution or withdrawal is assumed to be spread across the holdings in proportion to
     * their values, which leaves the weights where they were. So the portfolio's returns do not
     * depend on the money moving in or out, and [balances] can apply the flows afterward: the two
     * steps together are exact for both kinds of rebalancing.
     */
    fun returns(portfolio: Portfolio, series: Map<String, ReturnSeries>, years: IntRange? = null): ReturnSeries {
        val held = portfolio.weights.keys.associateWith { id -> series[id] ?: error("No series for $id") }
        val span = years ?: commonYears(held.values) ?: error("The series share no years.")
        held.forEach { (id, s) -> require(span.first >= s.firstYear && span.last <= s.lastYear) { "$id covers ${s.years}, not $span" } }
        val ids = held.keys.toList()
        val weights = DoubleArray(ids.size) { portfolio.weights.getValue(ids[it]) }
        val result = DoubleArray(span.last - span.first + 1)
        val values = weights.copyOf()
        for ((t, year) in span.withIndex()) {
            if (portfolio.rebalancing == Rebalancing.ANNUAL) {
                val total = values.sum()
                for (i in ids.indices) values[i] = weights[i] * total
            }
            val before = values.sum()
            for (i in ids.indices) values[i] *= 1.0 + held.getValue(ids[i])[year]
            result[t] = values.sum() / before - 1.0
        }
        return ReturnSeries(span.first, result)
    }

    /**
     * Balances at the end of each year, starting from `initial`, with `flow` added each year: a
     * contribution when positive, a withdrawal when negative. Element 0 is `initial`; element k is
     * the balance after k years. A balance that runs out stays at zero.
     *
     * The flow is a constant amount in the units of `returns`. Pass real returns to model a flow
     * that keeps its buying power, which is how a retiree's spending is usually modeled.
     */
    fun balances(
        returns: ReturnSeries,
        initial: Double = 1.0,
        flow: Double = 0.0,
        timing: FlowTiming = FlowTiming.START_OF_YEAR,
    ): DoubleArray {
        val r = returns.toDoubleArray()
        val out = DoubleArray(r.size + 1)
        out[0] = initial
        var balance = initial
        for (t in r.indices) {
            balance = when (timing) {
                FlowTiming.START_OF_YEAR -> (balance + flow).coerceAtLeast(0.0) * (1.0 + r[t])
                FlowTiming.END_OF_YEAR -> (balance * (1.0 + r[t]) + flow).coerceAtLeast(0.0)
            }
            out[t + 1] = balance
        }
        return out
    }
}
