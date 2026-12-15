package fructus.analysis

import kotlin.math.pow
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AnalysisTest {
    private fun series(vararg r: Double, first: Int = 2000) = ReturnSeries(first, r)

    @Test
    fun `a series with a gap is refused`() {
        assertFailsWith<IllegalArgumentException> { ReturnSeries.of(mapOf(2000 to 0.1, 2002 to 0.1)) }
    }

    @Test
    fun `real returns take inflation out`() {
        val real = series(0.10, 0.0).real(series(0.10, 0.10))
        assertEquals(0.0, real[2000], 1e-15)
        assertEquals(1.0 / 1.1 - 1.0, real[2001], 1e-15)
    }

    @Test
    fun `an annually rebalanced portfolio returns the weighted average each year`() {
        val s = mapOf("a" to series(0.20, -0.10), "b" to series(0.0, 0.10))
        val p = Backtest.returns(Portfolio(mapOf("a" to 0.5, "b" to 0.5)), s)
        assertEquals(0.10, p[2000], 1e-15)
        assertEquals(0.0, p[2001], 1e-15)
    }

    @Test
    fun `a portfolio left alone drifts toward the winner`() {
        val s = mapOf("a" to series(1.0, 0.0), "b" to series(0.0, 0.30))
        val p = Backtest.returns(Portfolio(mapOf("a" to 0.5, "b" to 0.5), Rebalancing.NEVER), s)
        assertEquals(0.5, p[2000], 1e-15)
        // After year one, a is 1.0 and b is 0.5: b is a third of the portfolio.
        assertEquals(0.10, p[2001], 1e-15)
    }

    @Test
    fun `growth rate — drawdown and Ulcer index`() {
        val r = series(-0.5, 1.0)
        assertEquals(0.0, Metrics.cagr(r), 1e-15)
        assertEquals(-0.5, Metrics.maxDrawdown(r), 1e-15)
        assertEquals(kotlin.math.sqrt(0.125), Metrics.ulcerIndex(r), 1e-15)
    }

    @Test
    fun `downside deviation counts only the shortfalls over every year`() {
        val r = series(-0.10, 0.10, 0.0, 0.20)
        val mar = constantReturns(0.0, r)
        assertEquals(kotlin.math.sqrt(0.01 / 4), Metrics.downsideDeviation(r, mar), 1e-15)
    }

    @Test
    fun `a series correlates perfectly with a scaled copy of itself`() {
        val a = series(0.1, -0.2, 0.05, 0.3)
        val b = series(0.2, -0.4, 0.10, 0.6)
        assertEquals(1.0, Metrics.correlation(a, b), 1e-12)
        assertEquals(0.5, Metrics.beta(a, b), 1e-12)
    }

    @Test
    fun `internal rate of return`() {
        assertEquals(0.10, Metrics.irr(doubleArrayOf(-1.0, 0.0, 1.21))!!, 1e-10)
        assertNull(Metrics.irr(doubleArrayOf(1.0, 1.0)))
    }

    @Test
    fun `percentile interpolates between ranks as spreadsheets do`() {
        val v = doubleArrayOf(4.0, 1.0, 3.0, 2.0, 5.0)
        assertEquals(1.0, Metrics.percentile(v, 0.0))
        assertEquals(3.0, Metrics.percentile(v, 0.5))
        assertEquals(1.2, Metrics.percentile(v, 0.05), 1e-12)
    }

    @Test
    fun `with no growth the maximum withdrawal rate is one over the years`() {
        val r = ReturnSeries(1950, DoubleArray(30))
        assertEquals(1.0 / 30, Withdrawals.maximumRate(r), 1e-15)
        assertEquals(1.0 / 30, Withdrawals.maximumRate(r, FlowTiming.END_OF_YEAR), 1e-15)
        assertEquals(0.0, Withdrawals.perpetualRate(r), 1e-15)
    }

    @Test
    fun `with a constant return the rates are the annuity payments`() {
        val g = 0.04
        val n = 30
        val r = ReturnSeries(1950, DoubleArray(n) { g })
        val endOfYear = g / (1.0 - (1.0 + g).pow(-n))
        assertEquals(endOfYear / (1.0 + g), Withdrawals.maximumRate(r), 1e-12)
        assertEquals(endOfYear, Withdrawals.maximumRate(r, FlowTiming.END_OF_YEAR), 1e-12)
        // Spending only the growth keeps the balance: g at year end, g / (1 + g) at the start.
        assertEquals(g / (1.0 + g), Withdrawals.perpetualRate(r), 1e-12)
        assertEquals(g, Withdrawals.perpetualRate(r, FlowTiming.END_OF_YEAR), 1e-12)
    }

    @Test
    fun `the closed forms agree with running the balance year by year`() {
        val random = Random(7)
        repeat(50) {
            val r = ReturnSeries(1900, DoubleArray(30) { random.nextDouble(-0.4, 0.5) })
            for (timing in FlowTiming.entries) {
                val mwr = Withdrawals.maximumRate(r, timing)
                assertEquals(0.0, Backtest.balances(r, flow = -mwr, timing = timing).last(), 1e-9)
                val pwr = Withdrawals.perpetualRate(r, timing)
                assertEquals(1.0, Backtest.balances(r, flow = -pwr, timing = timing).last(), 1e-9)
            }
        }
    }

    @Test
    fun `periods run one per start year and SAFEMAX is the lowest`() {
        val r = series(0.1, -0.3, 0.2, 0.05, 0.0, first = 1970)
        val periods = Periods.all(r, 3)
        assertEquals(listOf(1970, 1971, 1972), periods.map { it.startYear })
        assertEquals(1974, periods.last().endYear)
        val worst = Periods.safemax(periods)
        assertTrue(periods.all { it.maximumWithdrawalRate >= worst.maximumWithdrawalRate })
        assertEquals(worst.maximumWithdrawalRate, Periods.withdrawalRatePercentile(periods, 0.0))
        assertTrue(Periods.all(r, 6).isEmpty())
    }

    @Test
    fun `an expense ratio comes off its holding's return each year`() {
        val s = mapOf("a" to series(0.10, 0.10), "b" to series(0.0, 0.0))
        val p = Backtest.returns(Portfolio(mapOf("a" to 0.5, "b" to 0.5), expenseRatios = mapOf("a" to 0.01)), s)
        assertEquals(0.045, p[2000], 1e-15)
        assertFailsWith<IllegalArgumentException> { Portfolio(mapOf("a" to 1.0), expenseRatios = mapOf("b" to 0.01)) }
    }

    @Test
    fun `flows may change from year to year`() {
        val r = series(0.10, 0.10, 0.0)
        val b = Backtest.balances(r, 100.0, doubleArrayOf(10.0, 0.0, -50.0))
        assertEquals(121.0, b[1], 1e-12)
        assertEquals(133.1, b[2], 1e-12)
        assertEquals(83.1, b[3], 1e-12)
    }

    @Test
    fun `the money-weighted return of a steady return is that return`() {
        val r = ReturnSeries(1990, DoubleArray(20) { 0.06 })
        for (timing in FlowTiming.entries) {
            assertEquals(0.06, Backtest.moneyWeightedReturn(r, 100.0, DoubleArray(20) { 5.0 + it }, timing)!!, 1e-9)
        }
    }

    @Test
    fun `drawdown episodes run from peak to trough to recovery`() {
        // Levels at year-ends 1999..2005: 1, 1.1, 0.55, 0.66, 1.32, 1.188, 1.2474
        val r = series(0.10, -0.50, 0.20, 1.0, -0.10, 0.05)
        val e = Drawdowns.episodes(r)
        assertEquals(2, e.size)
        assertEquals(DrawdownEpisode(peakYear = 2000, troughYear = 2001, depth = -0.5, recoveryYear = 2003), e[0].copy(depth = kotlin.math.round(e[0].depth * 1e12) / 1e12))
        assertEquals(2003, e[1].peakYear)
        assertEquals(null, e[1].recoveryYear)
        assertEquals(2, e[1].yearsUnderWater(2005))
        assertEquals(Metrics.maxDrawdown(r), e[0].depth, 1e-12)
    }
}
