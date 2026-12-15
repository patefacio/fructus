package fructus.analysis

import fructus.io.ObservationCsv
import fructus.model.Component
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Bengen's 1994 study, rerun on the published series. He held 50% large US stocks and 50%
 * intermediate Treasuries, rebalanced yearly, withdrew a fixed real amount for 30 years from every
 * start year, and found that 4.15% had survived every period, the worst starting in the mid-1960s.
 *
 * Our intermediate bond is the 5-year Treasury, which starts in 1954, so the periods start
 * 1954–1996 rather than his 1926–1976; the 1960s starts that bind are in both. Measured
 * 2026-12-15: SAFEMAX 3.98% with withdrawals at the start of each year and 4.10% at the end, both
 * from 1966.
 */
class BengenTest {
    private fun load(id: String, component: Component = Component.COMPONENT_TOTAL_RETURN): ReturnSeries =
        ReturnSeries.from(ObservationCsv.read(File("../data/series/$id.csv").readText()).second, component)

    private val cpi = load("us-cpi-u", Component.COMPONENT_INFLATION)

    private fun periods(bond: String, stocks: Double, timing: FlowTiming): List<PeriodResult> {
        val series = mapOf("damodaran-sp500" to load("damodaran-sp500"), bond to load(bond))
        val nominal = Backtest.returns(Portfolio(mapOf("damodaran-sp500" to stocks, bond to 1.0 - stocks)), series)
        return Periods.all(nominal.real(cpi), 30, timing)
    }

    private fun report(label: String, periods: List<PeriodResult>) {
        val worst = Periods.safemax(periods)
        println(
            "%s, %d periods %d–%d: SAFEMAX %.4f (start %d), 5th percentile %.4f, median %.4f".format(
                label, periods.size, periods.first().startYear, periods.last().startYear, worst.maximumWithdrawalRate,
                worst.startYear, Periods.withdrawalRatePercentile(periods), Periods.withdrawalRatePercentile(periods, 0.5),
            ),
        )
    }

    @Test
    fun `fifty-fifty with intermediate Treasuries reproduces Bengen's SAFEMAX`() {
        for (timing in FlowTiming.entries) {
            val periods = periods("us-treasury-5y", 0.5, timing)
            report("50/50 5-year $timing", periods)
            val worst = Periods.safemax(periods)
            assertEquals(1966, worst.startYear)
            assertTrue(worst.maximumWithdrawalRate in 0.039..0.0425, "SAFEMAX ${worst.maximumWithdrawalRate}")
        }
    }

    /**
     * The longer history with 10-year bonds is lower, 3.67% from 1966 (measured 2026-12-15): the
     * longer bond lost more as rates rose through the 1970s. The test holds the start year and a
     * loose range, so it says when the data move, not what Bengen found.
     */
    @Test
    fun `the 10-year history from 1928 still binds in 1966`() {
        val periods = periods("damodaran-us-treasury-10y", 0.5, FlowTiming.START_OF_YEAR)
        report("50/50 10-year", periods)
        val worst = Periods.safemax(periods)
        assertEquals(1966, worst.startYear)
        assertTrue(worst.maximumWithdrawalRate in 0.034..0.040, "SAFEMAX ${worst.maximumWithdrawalRate}")
    }
}
