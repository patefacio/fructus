package fructus.sources

import fructus.io.ObservationCsv
import fructus.model.Component
import fructus.valueOf
import org.junit.jupiter.api.Assumptions.assumeTrue
import java.nio.file.Path
import kotlin.io.path.exists
import kotlin.io.path.readText
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * Checks series from different sources against each other, year by year. A series is read from
 * the repository's `data/` or, failing that, from `~/.fructus/data`; a check whose series are not
 * built on this machine (the local-only French and Shiller ones on a fresh clone) is skipped.
 * Build both with `./gradlew :sources:run --args="build"`.
 */
class CrossCheckTest {
    private val repoData = Path.of(System.getProperty("user.dir")).parent.resolve("data")
    private val localData = FructusHome.default().data

    private fun annual(id: String, component: Component): Map<Int, Double>? {
        val file = listOf(repoData, localData).map { it.resolve("series/$id.csv") }.firstOrNull { it.exists() } ?: return null
        val (_, observations) = ObservationCsv.read(file.readText())
        return observations.associate { it.period!!.year to it.valueOf(component)!! }
    }

    private fun compare(a: String, b: String, meanLimit: Double, component: Component = Component.COMPONENT_TOTAL_RETURN) {
        val left = annual(a, component)
        val right = annual(b, component)
        assumeTrue(left != null && right != null, "both series are needed: $a, $b")
        val years = left!!.keys.intersect(right!!.keys)
        assertTrue(years.size >= 30, "only ${years.size} overlapping years")
        val diffs = years.map { abs(left.getValue(it) - right.getValue(it)) }
        val mean = diffs.average()
        println("$a vs $b: ${years.size} years, mean |difference| ${"%.4f".format(mean)}, largest ${"%.4f".format(diffs.max())}")
        assertTrue(mean < meanLimit, "mean difference $mean")
    }

    /** Ours compounds monthly par bonds; his reprices a 10-year bond once a year. Measured 0.0092 on 2026-12-14. */
    @Test
    fun `the rebuilt 10-year Treasury tracks Damodaran's`() = compare("us-treasury-10y", "damodaran-us-treasury-10y", 0.01)

    @Test
    fun `the rebuilt bills track Damodaran's`() = compare("us-treasury-bills-3m", "damodaran-us-treasury-bills", 0.005)

    /** Ours runs from one December's average price to the next; Damodaran's from year end to year end. Measured 0.031 on 2026-12-13. */
    @Test
    fun `December gold tracks Damodaran's`() = compare("gold-usd-december", "damodaran-gold", 0.04)

    /** All US stocks against the S&P 500. Measured 0.022 on 2026-12-14. */
    @Test
    fun `French's market tracks the S&P 500`() = compare("french-us-market", "damodaran-sp500", 0.03)

    /** His run from one December's average price to the next; Damodaran's from year end to year end. Measured 0.022 on 2026-12-14. */
    @Test
    fun `Shiller's stocks track the S&P 500`() = compare("shiller-us-stocks", "damodaran-sp500", 0.03)

    /**
     * Identical for 1954 to 1962, where both run from monthly average yields. From 1963 ours runs from
     * month-end yields and his from averages: measured 0.012 on 2026-12-14.
     */
    @Test
    fun `Shiller's 10-year bond tracks ours`() = compare("shiller-us-treasury-10y", "us-treasury-10y", 0.015)

    @Test
    fun `Shiller's CPI matches the BLS CPI-U`() = compare("shiller-us-cpi", "us-cpi-u", 0.002, Component.COMPONENT_INFLATION)
}
