package fructus.analysis

/** One N-year period of a portfolio's history, measured in real terms. */
data class PeriodResult(
    val startYear: Int,
    val endYear: Int,
    /** Real compound annual growth rate over the period, with no withdrawals. */
    val realCagr: Double,
    /** See [Withdrawals.maximumRate]. */
    val maximumWithdrawalRate: Double,
    /** See [Withdrawals.perpetualRate]. */
    val perpetualWithdrawalRate: Double,
)

/**
 * The analysis across every N-year period in a history: what Bengen ran to find his SAFEMAX, and
 * what Simba's spreadsheet calls portfolio cycles.
 */
object Periods {
    /** Every period of `length` years inside `real`, one per start year, in order. Periods that would run past the data are left out. */
    fun all(real: ReturnSeries, length: Int, timing: FlowTiming = FlowTiming.START_OF_YEAR): List<PeriodResult> {
        require(length >= 1) { "A period needs at least one year." }
        if (length > real.size) return emptyList()
        return (real.firstYear..real.lastYear - length + 1).map { start ->
            val period = real.slice(start, start + length - 1)
            PeriodResult(
                startYear = start,
                endYear = start + length - 1,
                realCagr = Metrics.cagr(period),
                maximumWithdrawalRate = Withdrawals.maximumRate(period, timing),
                perpetualWithdrawalRate = Withdrawals.perpetualRate(period, timing),
            )
        }
    }

    /** Bengen's SAFEMAX: the period with the lowest maximum withdrawal rate. Its rate survived every period. */
    fun safemax(periods: List<PeriodResult>): PeriodResult = periods.minBy { it.maximumWithdrawalRate }

    /**
     * A percentile of the maximum withdrawal rates. Simba's spreadsheet calls the 5th percentile the
     * safe withdrawal rate: a rate that 95% of periods would have sustained.
     */
    fun withdrawalRatePercentile(periods: List<PeriodResult>, p: Double = 0.05): Double =
        Metrics.percentile(periods.map { it.maximumWithdrawalRate }.toDoubleArray(), p)
}
