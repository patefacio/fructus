package fructus.sources

import java.nio.file.Files
import kotlin.io.path.createDirectories
import kotlin.io.path.writeText
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertFailsWith

class AnalyzeTest {
    /** A store with a flat 5% asset, a flat 0% asset and zero inflation, 1950–1989. */
    private fun store(): SeriesStore {
        val dir = Files.createTempDirectory("fructus-analyze")
        val series = dir.resolve("series").createDirectories()
        fun write(id: String, header: String, value: String) =
            series.resolve("$id.csv").writeText("period,$header,status,note\n" + (1950..1989).joinToString("") { "$it,$value,,\n" })
        write("five", "total_return", "0.05")
        write("zero", "total_return", "0")
        write("us-cpi-u", "inflation", "0")
        return SeriesStore(listOf(dir))
    }

    @Test
    fun `a flat portfolio's SAFEMAX is the annuity rate`() {
        val out = Analyze.run(listOf("five=50%", "zero=0.5", "--years", "20"), store())
        // 2.5% a year for 20 years, withdrawals at the start: 0.025 / (1 − 1.025^−20) / 1.025.
        assertContains(out, "**SAFEMAX 6.26%**")
        assertContains(out, "21 periods, starting 1950–1970.")
        assertContains(out, "Risk-free: none covers these years")
    }

    @Test
    fun `an expense ratio lowers the result`() {
        val out = Analyze.run(listOf("five=1", "--er", "five=0.5%", "--years", "40", "--timing", "end"), store())
        // 4.5% a year for 40 years, withdrawals at the end: 0.045 / (1 − 1.045^−40).
        assertContains(out, "**SAFEMAX 5.43%**")
        assertContains(out, "| five | 100.0% | 0.50% |")
    }

    @Test
    fun `weights that do not sum to one are refused`() {
        assertFailsWith<IllegalArgumentException> { Analyze.run(listOf("five=60%", "zero=30%"), store()) }
    }
}
