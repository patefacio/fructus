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
 *
 * `expenseRatios` holds a yearly cost by series id, as a fraction (0.0004 for 0.04%), to model
 * holding an index through a fund. It is taken off that holding's return each year:
 * `r − expense ratio`, which is how a fund's published return relates to its index's to within
 * the fund's tracking. Leave it out for a series that is already a fund's return, net of its costs,
 * such as the funds in Simba's spreadsheet; charging it again would count the cost twice.
 */
data class Portfolio(
    val weights: Map<String, Double>,
    val rebalancing: Rebalancing = Rebalancing.ANNUAL,
    val expenseRatios: Map<String, Double> = emptyMap(),
) {
    init {
        require(weights.isNotEmpty()) { "A portfolio needs at least one holding." }
        require(kotlin.math.abs(weights.values.sum() - 1.0) < 1e-9) { "Weights sum to ${weights.values.sum()}, not 1." }
        require(expenseRatios.keys.all { it in weights }) { "Expense ratios for series not held: ${expenseRatios.keys - weights.keys}" }
        require(expenseRatios.values.all { it in 0.0..0.2 }) { "An expense ratio is a yearly fraction between 0 and 0.2: $expenseRatios" }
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
        val costs = DoubleArray(ids.size) { portfolio.expenseRatios[ids[it]] ?: 0.0 }
        val result = DoubleArray(span.last - span.first + 1)
        val values = weights.copyOf()
        for ((t, year) in span.withIndex()) {
            if (portfolio.rebalancing == Rebalancing.ANNUAL) {
                val total = values.sum()
                for (i in ids.indices) values[i] = weights[i] * total
            }
            val before = values.sum()
            for (i in ids.indices) values[i] *= (1.0 + held.getValue(ids[i])[year] - costs[i]).coerceAtLeast(0.0)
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
    ): DoubleArray = balances(returns, initial, DoubleArray(returns.size) { flow }, timing)

    /**
     * The same with a different flow each year: `flows[k]` is added in the k-th year of `returns`.
     * Use it for contributions that grow with pay, or spending that changes in retirement.
     */
    fun balances(
        returns: ReturnSeries,
        initial: Double,
        flows: DoubleArray,
        timing: FlowTiming = FlowTiming.START_OF_YEAR,
    ): DoubleArray {
        require(flows.size == returns.size) { "${flows.size} flows for ${returns.size} years" }
        val r = returns.toDoubleArray()
        val out = DoubleArray(r.size + 1)
        out[0] = initial
        var balance = initial
        for (t in r.indices) {
            balance = when (timing) {
                FlowTiming.START_OF_YEAR -> (balance + flows[t]).coerceAtLeast(0.0) * (1.0 + r[t])
                FlowTiming.END_OF_YEAR -> (balance * (1.0 + r[t]) + flows[t]).coerceAtLeast(0.0)
            }
            out[t + 1] = balance
        }
        return out
    }

    /**
     * The investor's own rate of return, given what went in and came out: the internal rate of return
     * of `initial`, each year's flow and the ending balance (see [Metrics.irr]). Unlike the growth
     * rate, it weighs the years by how much money was invested in them. Null when no rate fits,
     * for example after the balance ran out.
     */
    fun moneyWeightedReturn(
        returns: ReturnSeries,
        initial: Double,
        flows: DoubleArray,
        timing: FlowTiming = FlowTiming.START_OF_YEAR,
    ): Double? {
        val end = balances(returns, initial, flows, timing).last()
        val cash = DoubleArray(returns.size + 1)
        cash[0] = -initial
        for (t in flows.indices) {
            val at = if (timing == FlowTiming.START_OF_YEAR) t else t + 1
            cash[at] -= flows[t]
        }
        cash[returns.size] += end
        return Metrics.irr(cash)
    }
}
