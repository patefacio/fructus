package fructus.sources

import fructus.analysis.Backtest
import fructus.analysis.Metrics
import fructus.analysis.Periods
import fructus.analysis.Portfolio
import fructus.analysis.Rebalancing
import fructus.analysis.ReturnSeries
import fructus.analysis.Withdrawals
import org.junit.jupiter.api.AfterAll
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.TestInstance
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * Checks fructus's analysis module against the results in your own copy of Simba's spreadsheet,
 * recomputing them from the same returns. It runs only on a machine with a copy in
 * `~/.fructus/inputs/simba/` and is skipped everywhere else; nothing from the workbook is printed
 * except counts and the size of each disagreement.
 *
 * It covers every result table on the two tabs that report results, not the workings under them:
 * - **Analyze_Series:** each series' full-period block, the 1970 and 1985 blocks, the correlation
 *   matrix, the decade and five-year returns, and the fixed-start returns.
 * - **Compare_Portfolios:** the whole summary table for each portfolio and the 60/40 benchmark.
 *
 * A figure is left out only for a stated reason, counted under [skipped]: a decade the series
 * covers only in part (the spreadsheet still annualizes it over ten years), and the rows whose
 * definitions are the spreadsheet's own (see the portfolio test).
 *
 * Measured on Rev25c, 2026-12-17: 4,441 figures compared, every one agreeing to about 4e-15
 * (relative); 24 left out, all of them the Compare_Portfolios rows with the spreadsheet's own
 * definitions. No decade was partly covered. The explorer's Studies card quotes these counts
 * (`SIMBA_FIGURES`, `SIMBA_LEFT_OUT`): change them together.
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class SimbaCheckTest {
    private val path = SimbaWorkbook.find()
    private val xlsx = path?.let { Xlsx(it) }
    private val workbook = xlsx?.let { SimbaWorkbook(it) }

    /** Figures compared, by table; the largest difference; the disagreements; and what was left out, with why. */
    private val checked = LinkedHashMap<String, Int>()
    private var worst = 0.0
    private val failures = mutableListOf<String>()
    private val skipped = LinkedHashMap<String, Int>()

    @AfterAll
    fun close() {
        xlsx?.close()
        if (checked.isEmpty()) return
        println("Simba check: ${checked.values.sum()} figures compared, largest difference $worst")
        checked.forEach { (k, n) -> println("  $k: $n") }
        if (skipped.isNotEmpty()) println("Left out: ${skipped.values.sum()}")
        skipped.forEach { (k, n) -> println("  $k: $n") }
    }

    private fun requireWorkbook() = assumeTrue(workbook != null, "no copy of Simba's spreadsheet in ~/.fructus/inputs/simba/")

    private fun agree(table: String, label: String, expected: Double?, actual: Double, tolerance: Double = 1e-9) {
        if (expected == null) return
        val diff = abs(expected - actual)
        checked.merge(table, 1, Int::plus)
        if (diff.isNaN() || diff > tolerance * maxOf(1.0, abs(expected))) failures += "$table, $label: expected $expected, got $actual"
        else worst = maxOf(worst, diff / maxOf(1.0, abs(expected)))
    }

    private fun skip(why: String) {
        skipped.merge(why, 1, Int::plus)
    }

    private fun assertNoFailures(table: String) {
        val mine = failures.filter { it.startsWith("$table,") }
        assertTrue(mine.isEmpty(), "${mine.size} disagreements in $table:\n" + mine.take(40).joinToString("\n"))
    }

    private fun series(name: String) = ReturnSeries.of(workbook!!.column(name).nominal)

    /** Sharpe ratio as the spreadsheet writes it: 0 when the excess averages 0 (T-bills against themselves). */
    private fun sharpe(r: ReturnSeries, bills: ReturnSeries): Double =
        if (r.years.all { r[it] == bills[it] }) 0.0 else Metrics.sharpe(r, bills)

    /** Analyze_Series: growth rate, standard deviation, Sharpe ratio and growth of $1 over each column's full history. */
    @Test
    fun `each series' full-period statistics`() {
        requireWorkbook()
        val sheet = xlsx!!.sheet("Analyze_Series")
        val bills = series("T-Bill")
        val t = "Analyze_Series, full period"
        for (column in workbook!!.columns) {
            if (sheet.text(column.letters, 175).isNullOrBlank()) continue
            val r = ReturnSeries.of(column.nominal)
            agree(t, "${column.letters} growth rate", sheet.number(column.letters, 176), Metrics.cagr(r) * 100)
            agree(t, "${column.letters} standard deviation", sheet.number(column.letters, 177), Metrics.stdDev(r) * 100)
            agree(t, "${column.letters} Sharpe", sheet.number(column.letters, 178), sharpe(r, bills))
            agree(t, "${column.letters} growth of 1", sheet.number(column.letters, 179), r.growth())
        }
        assertNoFailures(t)
        assertTrue(checked.getValue(t) > 200)
    }

    /**
     * Analyze_Series, the 1970 and 1985 blocks: the same statistics from that year on, plus each
     * series' correlation with the US market (column B) and the international market (column C).
     * A series with no return for the first year shows nothing there.
     */
    @Test
    fun `each series' statistics from 1970 and from 1985`() {
        requireWorkbook()
        val sheet = xlsx!!.sheet("Analyze_Series")
        val bills = series("T-Bill")
        val byLetters = workbook!!.columns.associateBy { it.letters }
        val usMarket = ReturnSeries.of(byLetters.getValue("B").nominal)
        val intlMarket = ReturnSeries.of(byLetters.getValue("C").nominal)
        val last = sheet.number("A", 7)!!.toInt()
        for ((start, top) in listOf(1970 to 183, 1985 to 192)) {
            val t = "Analyze_Series, $start on"
            for (column in workbook.columns) {
                if (sheet.text(column.letters, 175).isNullOrBlank() || column.nominal[start] == null) continue
                val r = ReturnSeries.of(column.nominal).slice(start, last)
                agree(t, "${column.letters} growth rate", sheet.number(column.letters, top), Metrics.cagr(r) * 100)
                agree(t, "${column.letters} standard deviation", sheet.number(column.letters, top + 1), Metrics.stdDev(r) * 100)
                agree(t, "${column.letters} Sharpe", sheet.number(column.letters, top + 2), sharpe(r, bills))
                agree(t, "${column.letters} correlation with the US market", sheet.number(column.letters, top + 3), Metrics.correlation(usMarket.slice(start, last), r))
                agree(t, "${column.letters} correlation with the international market", sheet.number(column.letters, top + 4), Metrics.correlation(intlMarket.slice(maxOf(start, intlMarket.firstYear), last), r))
                agree(t, "${column.letters} growth of 1", sheet.number(column.letters, top + 5), r.growth())
            }
            assertNoFailures(t)
        }
    }

    /**
     * Analyze_Series, the correlation matrix: each pair's Pearson correlation over the years both
     * cover. Row by row, column CB names the row's series by its place (1 is column B).
     */
    @Test
    fun `correlations between every pair of series`() {
        requireWorkbook()
        val sheet = xlsx!!.sheet("Analyze_Series")
        val byLetters = workbook!!.columns.associateBy { it.letters }
        val t = "Analyze_Series, correlation matrix"
        var row = 206
        while (true) {
            val place = sheet.number("CB", row)?.toInt() ?: break
            val rowSeries = byLetters[columnLetters(place + 1)]
            if (rowSeries != null && !sheet.text("A", row).isNullOrBlank()) {
                val a = ReturnSeries.of(rowSeries.nominal)
                for (j in 1..place) {
                    val letters = columnLetters(j + 1)
                    val other = byLetters[letters] ?: continue
                    agree(t, "${rowSeries.letters}×$letters", sheet.number(letters, row), Metrics.correlation(a, ReturnSeries.of(other.nominal)))
                }
            }
            row++
        }
        assertNoFailures(t)
        assertTrue(checked.getValue(t) > 1000)
    }

    /**
     * Analyze_Series, the period returns: compound growth over each decade from 1871 and from 1970
     * and each five years from 1970 (column CA is the length, CB the offset from 1871), and over
     * each fixed start to the last year. A decade the series covers only in part is left out: the
     * spreadsheet still takes its tenth root, which is not a growth rate over the years it has.
     */
    @Test
    fun `each series' decade and fixed-start returns`() {
        requireWorkbook()
        val sheet = xlsx!!.sheet("Analyze_Series")
        val last = sheet.number("A", 291)!!.toInt()
        val columns = workbook!!.columns.filter { !sheet.text(it.letters, 291).isNullOrBlank() }
        val t = "Analyze_Series, decade and five-year returns"
        for (row in 293..327) {
            val length = sheet.number("CA", row)?.toInt() ?: continue
            val first = 1871 + sheet.number("CB", row)!!.toInt()
            val window = first until first + length
            for (column in columns) {
                val expected = sheet.number(column.letters, row) ?: continue
                if (window.any { column.nominal[it] == null }) {
                    skip("a decade or five years the series covers only in part")
                    continue
                }
                agree(t, "${column.letters} $first+$length", expected, Metrics.cagr(ReturnSeries.of(column.nominal).slice(window.first, window.last)))
            }
        }
        assertNoFailures(t)
        val f = "Analyze_Series, fixed-start returns"
        for (row in 330..335) {
            val start = sheet.text("A", row)?.substringBefore("-")?.trim()?.toIntOrNull() ?: continue
            for (column in columns) {
                val expected = sheet.number(column.letters, row) ?: continue
                val r = ReturnSeries.of(column.nominal)
                agree(f, "${column.letters} from $start", expected, Metrics.cagr(r.slice(maxOf(start, r.firstYear), last)))
            }
        }
        assertNoFailures(f)
    }

    /**
     * Compare_Portfolios: the five portfolios and the 60/40 benchmark, rebuilt from their weights,
     * rebalanced yearly (or left to drift, for the unbalanced total), with T-bills as the minimum
     * acceptable return and the risk-free rate. The spreadsheet's market references are on
     * Portfolio_Math: the US market is the total US market, the international market the total
     * world market, and its reference market 60% total US market and 40% total bond market.
     *
     * Four rows are the spreadsheet's own definitions, not compared, and counted as left out:
     * beta (its covariance with the reference market over the portfolio's own variance, not the
     * market's), alpha (built on that beta), and the two internal rates of return (the rate at
     * which a yearly deposit grows to the real total divided by the maximum withdrawal rate).
     */
    @Test
    fun `portfolio metrics and withdrawal rates`() {
        requireWorkbook()
        val sheet = xlsx!!.sheet("Compare_Portfolios")
        val byTicker = workbook!!.columns.associateBy { it.shortName }
        val bills = series("T-Bill")
        val inflation = series("Inflation US")
        val usMarket = ReturnSeries.of(workbook.columns.first { it.letters == "B" }.nominal)
        val worldMarket = series("Total World")
        val t = "Compare_Portfolios"
        for (col in listOf("E", "F", "G", "H", "I", "K")) {
            val weights = (5..80).mapNotNull { row ->
                val w = sheet.number(col, row)?.takeIf { it != 0.0 } ?: return@mapNotNull null
                val ticker = sheet.text("C", row) ?: error("no ticker in row $row")
                (byTicker[ticker] ?: error("no Data_Series column for $ticker")).name to w
            }.toMap()
            if (weights.isEmpty()) continue
            val years = sheet.number(col, 95)!!.toInt()..sheet.number(col, 96)!!.toInt()
            val holdings = weights.keys.associateWith { series(it) }
            val p = Backtest.returns(Portfolio(weights), holdings, years)
            val drift = Backtest.returns(Portfolio(weights, Rebalancing.NEVER), holdings, years)
            val real = p.real(inflation)
            val rf = bills.slice(years)
            val initial = sheet.number(col, 94)!!
            agree(t, "$col growth rate", sheet.number(col, 105), Metrics.cagr(p))
            agree(t, "$col real growth rate", sheet.number(col, 106), Metrics.cagr(real))
            agree(t, "$col average", sheet.number(col, 107), Metrics.mean(p))
            agree(t, "$col standard deviation", sheet.number(col, 110), Metrics.stdDev(p))
            agree(t, "$col standard deviation above T-bills", sheet.number(col, 111), Metrics.stdDev(ReturnSeries.of(years.associateWith { p[it] - rf[it] })))
            agree(t, "$col downside deviation", sheet.number(col, 112), Metrics.downsideDeviation(p, rf))
            agree(t, "$col upside deviation", sheet.number(col, 113), Metrics.upsideDeviation(p, rf))
            agree(t, "$col max drawdown", sheet.number(col, 114), -Metrics.maxDrawdown(p))
            agree(t, "$col Ulcer index", sheet.number(col, 115), Metrics.ulcerIndex(p))
            agree(t, "$col maximum withdrawal rate", sheet.number(col, 117), Withdrawals.maximumRate(real))
            agree(t, "$col perpetual withdrawal rate", sheet.number(col, 118), Withdrawals.perpetualRate(real))
            agree(t, "$col Sharpe", sheet.number(col, 120), Metrics.sharpe(p, rf))
            agree(t, "$col Sortino", sheet.number(col, 121), Metrics.sortino(p, rf))
            agree(t, "$col Ulcer performance", sheet.number(col, 122), Metrics.ulcerPerformance(p, rf))
            agree(t, "$col correlation with the US market", sheet.number(col, 125), Metrics.correlation(p, usMarket.slice(years)))
            agree(t, "$col correlation with the international market", sheet.number(col, 126), Metrics.correlation(p, worldMarket.slice(years)))
            agree(t, "$col total, rebalanced", sheet.number(col, 128), initial * p.growth())
            agree(t, "$col total, unbalanced", sheet.number(col, 129), initial * drift.growth())
            agree(t, "$col total after inflation", sheet.number(col, 130), initial * real.growth())
            val length = sheet.number(col, 99)!!.toInt()
            val periods = Periods.all(real, length)
            agree(t, "$col period growth rate, percentile", sheet.number(col, 134), Metrics.percentile(periods.map { it.realCagr }.toDoubleArray(), sheet.number("D", 134)!!))
            agree(t, "$col period maximum rate, percentile", sheet.number(col, 136), Periods.withdrawalRatePercentile(periods, sheet.number("D", 136)!!))
            agree(t, "$col period perpetual rate, percentile", sheet.number(col, 137), Metrics.percentile(periods.map { it.perpetualWithdrawalRate }.toDoubleArray(), sheet.number("D", 137)!!))
            for (row in listOf(108, 116, 123, 135)) if (sheet.number(col, row) != null) skip("a Compare_Portfolios row defined the spreadsheet's own way (beta, alpha, the two internal rates of return)")
        }
        assertNoFailures(t)
        assertTrue(checked.getValue(t) > 120)
    }
}
