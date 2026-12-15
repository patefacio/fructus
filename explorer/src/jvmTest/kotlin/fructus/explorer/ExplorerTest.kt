package fructus.explorer

import androidx.compose.ui.ImageComposeScene
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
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
        val spec = PortfolioSpec("A", listOf(Holding("damodaran-sp500", 50.0), Holding("us-treasury-5y", 50.0)), scaled = setOf("damodaran-sp500"))
        val a = (Analyzer.analyze(spec, Settings(), library) as Analyzer.Ok).analysis
        val series = mapOf("damodaran-sp500" to library["damodaran-sp500"]!!.returns, "us-treasury-5y" to library["us-treasury-5y"]!!.returns)
        val direct = Periods.safemax(Periods.all(Backtest.returns(Portfolio(mapOf("damodaran-sp500" to 0.5, "us-treasury-5y" to 0.5)), series).real(library["us-cpi-u"]!!.returns), 30))
        assertEquals(direct.maximumWithdrawalRate, a.safemax!!.maximumWithdrawalRate, 1e-15)
        assertEquals(1966, a.safemax!!.startYear)
        assertEquals(50, a.currentScaledPercent)
        assertEquals(11, a.sweep!!.size)
        assertEquals(a.safemax!!.maximumWithdrawalRate, a.sweep!!.first { it.scaledPercent == 50 }.safemax, 1e-12)
    }

    @Test
    fun `weights that do not add up say so`() {
        val spec = PortfolioSpec("A", listOf(Holding("damodaran-sp500", 50.0)))
        assertEquals(Analyzer.Problem("The weights add up to 50.0%, not 100%.", inEditor = true), Analyzer.analyze(spec, Settings(), library))
    }

    @Test
    fun `scaling weights to 100 percent keeps their proportions and lands exactly on 100`() {
        val spec = PortfolioSpec("A", listOf(Holding("a", 65.0), Holding("b", 20.0), Holding("c", 10.0))).normalized()
        assertEquals(listOf(68.4, 21.1, 10.5), spec.holdings.map { it.percent })
        assertEquals(100.0, spec.holdings.sumOf { it.percent }, 1e-9)
        val thirds = PortfolioSpec("A", listOf(Holding("a", 1.0), Holding("b", 1.0), Holding("c", 1.0))).normalized()
        assertEquals(100.0, thirds.holdings.sumOf { it.percent }, 1e-9)
        val empty = PortfolioSpec("A", listOf(Holding("a", 0.0)))
        assertEquals(empty, empty.normalized())
    }

    @Test
    fun `the mix chart always has something to grow and something to shrink`() {
        val three = listOf(Holding("a", 50.0), Holding("b", 30.0), Holding("c", 20.0))
        assertEquals(setOf("a"), PortfolioSpec("A", three).effectiveScaled())
        assertEquals(setOf("a", "b"), PortfolioSpec("A", three, scaled = setOf("a", "b", "c")).effectiveScaled())
        assertEquals(setOf("b"), PortfolioSpec("A", three, scaled = setOf("b", "gone")).effectiveScaled())
        assertEquals(emptySet(), PortfolioSpec("A", listOf(Holding("a", 100.0)), scaled = setOf("a")).effectiveScaled())
        // Gold and Treasuries chosen, the S&P left to shrink: the chart still draws.
        val mix = PortfolioSpec(
            "A",
            listOf(Holding("damodaran-sp500", 65.0), Holding("damodaran-us-treasury-10y", 20.0), Holding("damodaran-gold", 15.0)),
            scaled = setOf("damodaran-us-treasury-10y", "damodaran-gold"),
        )
        val a = (Analyzer.analyze(mix, Settings(), library) as Analyzer.Ok).analysis
        assertEquals(35, a.currentScaledPercent)
        assertEquals(11, a.sweep!!.size)
    }

    @Test
    fun `descriptions are read into words for the sources table`() {
        assertEquals("Gold", Metadata.readable("COMMODITY_KIND_GOLD", "assetClass", "commodity", "kind"))
        assertEquals("Permitted with attribution", Metadata.readable("REDISTRIBUTION_PERMITTED_WITH_ATTRIBUTION", "redistribution"))
        assertEquals("Research portfolio", Metadata.readable("VEHICLE_RESEARCH_PORTFOLIO", "vehicle"))
        val gold = SourceRows.row(library["damodaran-gold"]!!, library)
        assertEquals("Nominal", gold.basis)
        assertEquals("Index", gold.vehicle)
        assertEquals("Total return", gold.measures)
        assertEquals("Permitted with attribution", gold.terms)
        assertTrue("Commodity: Gold" in gold.detail && "Region: Global" in gold.detail, gold.detail)
        val five = SourceRows.row(library["us-treasury-5y"]!!, library).detail
        assertTrue("Country: US" in five && "Maturity: Intermediate" in five && "Issuer: Government" in five, five)
        assertTrue("histretSP, column \"Gold*\"" in gold.detail, gold.detail)
        assertTrue("Credit: Data: Aswath Damodaran" in gold.detail, gold.detail)
        // The card carries what the columns cannot, not the columns again.
        for (shown in listOf("Kind:", "Basis:", "Vehicle:", "Measures:", "Authors:", "Frequency:")) assertTrue(shown !in gold.detail, "$shown in\n${gold.detail}")
        // Every public series has a description and at least one known source.
        for (r in SourceRows.of(library)) {
            assertTrue(r.info.meta != null, "${r.info.id} has no description")
            assertTrue(r.publisher.isNotEmpty(), "${r.info.id} names no known source")
        }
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
        // Every row's hover card as text, to read.
        File(out, "sources-detail.txt").writeText(SourceRows.of(library).joinToString("\n\n==========\n\n") { it.info.title + "\n" + it.detail })
        // A help modal, and the data sources open.
        for ((name, content) in listOf<Pair<String, @androidx.compose.runtime.Composable () -> Unit>>(
            "help-safemax" to { HelpDialog(Help.safemax) {} },
            "help-metrics" to { HelpDialog(Help.metrics) {} },
            "sources" to { SourceRows.Table(library, initiallyExpanded = true) },
        )) {
            val s = ImageComposeScene(1280, 1100, Density(1f)) {
                androidx.compose.material3.MaterialTheme { androidx.compose.material3.Surface { androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.padding(24.dp)) { content() } } }
            }
            try {
                s.render(0)
                File(out, "$name.png").writeBytes(s.render(1_000_000_000).encodeToData(EncodedImageFormat.PNG)!!.bytes)
            } finally {
                s.close()
            }
        }
        // A three-holding mix whose weights fall short of 100%, to show the editor's warning and its fix.
        val short = PortfolioSpec(
            "A",
            listOf(Holding("damodaran-sp500", 65.0), Holding("damodaran-us-treasury-10y", 20.0), Holding("damodaran-gold", 10.0)),
            scaled = setOf("damodaran-sp500"),
        )
        val scene = ImageComposeScene(1280, 900, Density(1f)) { ExplorerApp(library, initialPortfolio = short) }
        try {
            scene.render(0)
            File(out, "editor-short.png").writeBytes(scene.render(1_000_000_000).encodeToData(EncodedImageFormat.PNG)!!.bytes)
        } finally {
            scene.close()
        }
    }
}
