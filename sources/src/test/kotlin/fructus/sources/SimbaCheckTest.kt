package fructus.sources

import fructus.analysis.Backtest
import fructus.analysis.Metrics
import fructus.analysis.Periods
import fructus.analysis.Portfolio
import fructus.analysis.ReturnSeries
import fructus.analysis.Withdrawals
import org.junit.jupiter.api.AfterAll
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.TestInstance
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * Checks fructus's analysis module against the figures saved in your own copy of Simba's
 * spreadsheet, recomputing them from the same returns. It runs only on a machine with a copy in
 * `~/.fructus/inputs/simba/` and is skipped everywhere else; nothing from the workbook is printed
 * except the size of each disagreement.
 *
 * Measured on Rev25c, 2026-12-15: every figure checked agrees to about 1e-14.
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class SimbaCheckTest {
    private val path = SimbaWorkbook.find()
    private val xlsx = path?.let { Xlsx(it) }
    private val workbook = xlsx?.let { SimbaWorkbook(it) }
    private var checked = 0
    private var worst = 0.0

    @BeforeEach
    fun reset() {
        checked = 0
        worst = 0.0
    }

    @AfterAll
    fun close() {
        xlsx?.close()
    }

    private fun requireWorkbook() = assumeTrue(workbook != null, "no copy of Simba's spreadsheet in ~/.fructus/inputs/simba/")

    private fun agree(label: String, expected: Double?, actual: Double, tolerance: Double = 1e-9) {
        if (expected == null) return
        val diff = abs(expected - actual)
        checked++
        worst = maxOf(worst, diff)
        assertTrue(diff <= tolerance * maxOf(1.0, abs(expected)), "$label: differs by $diff")
    }

    private fun series(name: String) = ReturnSeries.of(workbook!!.column(name).nominal)

    /** Analyze_Series: growth rate, standard deviation and Sharpe ratio over each column's full history. */
    @Test
    fun `each series' full-period statistics`() {
        requireWorkbook()
        val sheet = xlsx!!.sheet("Analyze_Series")
        val bills = series("T-Bill")
        for (column in workbook!!.columns) {
            if (sheet.text(column.letters, 175).isNullOrBlank()) continue
            val r = ReturnSeries.of(column.nominal)
            agree("${column.letters} growth rate", sheet.number(column.letters, 176), Metrics.cagr(r) * 100)
            agree("${column.letters} standard deviation", sheet.number(column.letters, 177), Metrics.stdDev(r) * 100)
            if (column.name != "T-Bill") agree("${column.letters} Sharpe", sheet.number(column.letters, 178), Metrics.sharpe(r, bills))
        }
        println("Analyze_Series: $checked figures, largest difference $worst")
        assertTrue(checked > 50)
    }

    /**
     * Compare_Portfolios: the five portfolios and the 60/40 benchmark, rebuilt from their weights,
     * rebalanced yearly, with T-bills as the minimum acceptable return and the risk-free rate.
     */
    @Test
    fun `portfolio metrics and withdrawal rates`() {
        requireWorkbook()
        val sheet = xlsx!!.sheet("Compare_Portfolios")
        val byTicker = workbook!!.columns.associateBy { it.shortName }
        val bills = series("T-Bill")
        val inflation = series("Inflation US")
        for (col in listOf("E", "F", "G", "H", "I", "K")) {
            val weights = (5..80).mapNotNull { row ->
                val w = sheet.number(col, row)?.takeIf { it != 0.0 } ?: return@mapNotNull null
                val ticker = sheet.text("C", row) ?: error("no ticker in row $row")
                (byTicker[ticker] ?: error("no Data_Series column for $ticker")).name to w
            }.toMap()
            if (weights.isEmpty()) continue
            val years = sheet.number(col, 95)!!.toInt()..sheet.number(col, 96)!!.toInt()
            val p = Backtest.returns(Portfolio(weights), weights.keys.associateWith { series(it) }, years)
            val real = p.real(inflation)
            val rf = bills.slice(years)
            agree("$col growth rate", sheet.number(col, 105), Metrics.cagr(p))
            agree("$col real growth rate", sheet.number(col, 106), Metrics.cagr(real))
            agree("$col average", sheet.number(col, 107), Metrics.mean(p))
            agree("$col standard deviation", sheet.number(col, 110), Metrics.stdDev(p))
            agree("$col downside deviation", sheet.number(col, 112), Metrics.downsideDeviation(p, rf))
            agree("$col upside deviation", sheet.number(col, 113), Metrics.upsideDeviation(p, rf))
            agree("$col max drawdown", sheet.number(col, 114), -Metrics.maxDrawdown(p))
            agree("$col Ulcer index", sheet.number(col, 115), Metrics.ulcerIndex(p))
            agree("$col maximum withdrawal rate", sheet.number(col, 117), Withdrawals.maximumRate(real))
            agree("$col perpetual withdrawal rate", sheet.number(col, 118), Withdrawals.perpetualRate(real))
            agree("$col Sharpe", sheet.number(col, 120), Metrics.sharpe(p, rf))
            agree("$col Sortino", sheet.number(col, 121), Metrics.sortino(p, rf))
            agree("$col Ulcer performance", sheet.number(col, 122), Metrics.ulcerPerformance(p, rf))
            val length = sheet.number(col, 99)!!.toInt()
            val periods = Periods.all(real, length)
            val p5 = sheet.number("D", 134)!!
            agree("$col period growth rate, percentile", sheet.number(col, 134), Metrics.percentile(periods.map { it.realCagr }.toDoubleArray(), p5))
            agree("$col period maximum rate, percentile", sheet.number(col, 136), Periods.withdrawalRatePercentile(periods, sheet.number("D", 136)!!))
            agree("$col period perpetual rate, percentile", sheet.number(col, 137), Metrics.percentile(periods.map { it.perpetualWithdrawalRate }.toDoubleArray(), sheet.number("D", 137)!!))
        }
        println("Compare_Portfolios: $checked figures, largest difference $worst")
        assertTrue(checked > 80)
    }
}
