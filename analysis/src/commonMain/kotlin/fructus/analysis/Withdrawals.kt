package fructus.analysis

/**
 * Withdrawal rates for one period of real returns, as a fraction of the starting balance withdrawn
 * every year in constant dollars.
 *
 * Both rates have exact formulas, so no search is needed. Let `G(k)` be the growth of 1 from the
 * start of the period to the start of year k (`G(0) = 1`). A withdrawal `W` at the start of each
 * year leaves, after N years, `G(N) · (1 − W · Σ 1/G(k))` with k from 0 to N − 1. Setting that to
 * zero gives the maximum rate; setting it to the starting balance, 1, gives the perpetual rate.
 * With withdrawals at the end of each year, k runs from 1 to N instead.
 */
object Withdrawals {
    /**
     * The maximum withdrawal rate: the most that could have been withdrawn every year, adjusted for
     * inflation, leaving nothing at the end of the period. Estrada calls it the MWR; the lowest of
     * these over every historical period is Bengen's SAFEMAX.
     */
    fun maximumRate(real: ReturnSeries, timing: FlowTiming = FlowTiming.START_OF_YEAR): Double = 1.0 / discountSum(real, timing)

    /**
     * The perpetual withdrawal rate: the most that could have been withdrawn every year, adjusted
     * for inflation, while ending the period with the starting balance's buying power intact (Otar).
     * Negative when the period lost money even with no withdrawals.
     */
    fun perpetualRate(real: ReturnSeries, timing: FlowTiming = FlowTiming.START_OF_YEAR): Double =
        (1.0 - 1.0 / real.growth()) / discountSum(real, timing)

    private fun discountSum(real: ReturnSeries, timing: FlowTiming): Double {
        val r = real.toDoubleArray()
        var growth = 1.0
        var sum = 0.0
        for (t in r.indices) {
            if (timing == FlowTiming.START_OF_YEAR) sum += 1.0 / growth
            growth *= 1.0 + r[t]
            if (timing == FlowTiming.END_OF_YEAR) sum += 1.0 / growth
        }
        return sum
    }
}
