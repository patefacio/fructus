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
 * Checks the open reconstructions against Damodaran's published figures. Runs only where both
 * catalogs have been built (`./gradlew :sources:run --args="build"`); skipped everywhere else,
 * since the Damodaran series never leave the machine.
 */
class LocalCrossCheckTest {
    private val repoData = Path.of(System.getProperty("user.dir")).parent.resolve("data")
    private val localData = FructusHome.default().data

    private fun annual(dir: Path, id: String): Map<Int, Double>? {
        val file = dir.resolve("series/$id.csv")
        if (!file.exists()) return null
        val (_, observations) = ObservationCsv.read(file.readText())
        return observations.associate { it.period!!.year to it.valueOf(Component.COMPONENT_TOTAL_RETURN)!! }
    }

    private fun compare(openId: String, localId: String, meanLimit: Double) {
        val open = annual(repoData, openId)
        val theirs = annual(localData, localId)
        assumeTrue(open != null && theirs != null, "both catalogs are needed")
        val years = open!!.keys.intersect(theirs!!.keys)
        assertTrue(years.size >= 30, "only ${years.size} overlapping years")
        val diffs = years.map { abs(open.getValue(it) - theirs.getValue(it)) }
        val mean = diffs.average()
        println("$openId vs $localId: ${years.size} years, mean |difference| ${"%.4f".format(mean)}, largest ${"%.4f".format(diffs.max())}")
        assertTrue(mean < meanLimit, "mean difference $mean")
    }

    @Test
    fun `the rebuilt 10-year Treasury tracks Damodaran's`() = compare("us-treasury-10y", "damodaran-us-treasury-10y", 0.01)

    @Test
    fun `the rebuilt bills track Damodaran's`() = compare("us-treasury-bills-3m", "damodaran-us-treasury-bills", 0.005)

    /** Ours runs from one December's average price to the next; Damodaran's from year end to year end. Measured 0.031 on 2026-12-13. */
    @Test
    fun `December gold tracks Damodaran's`() = compare("gold-usd-december", "damodaran-gold", 0.04)
}
