package fructus.explorer

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import fructus.analysis.Backtest
import fructus.analysis.Periods
import fructus.analysis.Portfolio
import kotlinx.coroutines.runBlocking
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Loads the repository's public series as the desktop explorer does (local ones are ignored here,
 * so the test reads the same on every machine), checks the numbers it shows against the analysis
 * module, and renders each question to `explorer/build/screenshots/` to look at.
 */
class ExplorerTest {
    private val library = runBlocking { Library.load(FileSource, listOf(File("data").absolutePath)) }

    @Test
    fun `the public series load with their kind and attribution`() {
        assertTrue(library.holdable.size >= 14, "${library.holdable.size} holdable series")
        assertEquals(Kind.STOCKS, library["damodaran-sp500"]!!.kind)
        assertEquals(Kind.BONDS, library["us-treasury-5y"]!!.kind)
        assertEquals(Kind.CASH, library["damodaran-us-treasury-bills"]!!.kind)
        assertEquals(Kind.INFLATION, library["us-cpi-u"]!!.kind)
        assertTrue(library["damodaran-sp500"]!!.attribution.contains("Damodaran"))
    }

    @Test
    fun `the explorer's SAFEMAX is the analysis module's`() {
        val spec = PortfolioSpec("A", listOf(Holding("damodaran-sp500", 50.0, stocks = true), Holding("us-treasury-5y", 50.0, stocks = false)))
        val a = (Analyzer.analyze(spec, Settings(), library) as Analyzer.Ok).analysis
        val series = mapOf("damodaran-sp500" to library["damodaran-sp500"]!!.returns, "us-treasury-5y" to library["us-treasury-5y"]!!.returns)
        val direct = Periods.safemax(Periods.all(Backtest.returns(Portfolio(mapOf("damodaran-sp500" to 0.5, "us-treasury-5y" to 0.5)), series).real(library["us-cpi-u"]!!.returns), 30))
        assertEquals(direct.maximumWithdrawalRate, a.safemax!!.maximumWithdrawalRate, 1e-15)
        assertEquals(1966, a.safemax!!.startYear)
        assertEquals(50, a.currentStockPercent)
        assertEquals(11, a.sweep!!.size)
        assertEquals(a.safemax!!.maximumWithdrawalRate, a.sweep!!.first { it.stockPercent == 50 }.safemax, 1e-12)
    }

    @Test
    fun `weights that do not add up say so`() {
        val spec = PortfolioSpec("A", listOf(Holding("damodaran-sp500", 50.0, stocks = true)))
        assertEquals(Analyzer.Problem("The weights add up to 50.0%, not 100%."), Analyzer.analyze(spec, Settings(), library))
    }

    @Test
    fun `each question renders`() {
        val out = File("explorer/build/screenshots").apply { mkdirs() }
        for (q in Question.entries) {
            val scene = ImageComposeScene(1280, 2400, Density(1f)) { ExplorerApp(library, initialQuestion = q) }
            try {
                scene.render(0)
                val image = scene.render(1_000_000_000)
                File(out, "${q.name.lowercase()}.png").writeBytes(image.encodeToData(EncodedImageFormat.PNG)!!.bytes)
            } finally {
                scene.close()
            }
        }
    }
}
