package fructus.explorer

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import fructus.analysis.FlowTiming

/** Bengen's SAFEMAX for half stocks and half intermediate Treasuries, withdrawing at the end of each year (1994). */
const val BENGEN_SAFEMAX = 0.0415

/**
 * Results on the two results tabs of Simba's spreadsheet (Rev25c) that `SimbaCheckTest` recomputes,
 * every one agreeing to about 4e-15; [SIMBA_LEFT_OUT] more are defined the spreadsheet's own way.
 * Measured 2026-12-17; change them when the test's count changes.
 */
internal const val SIMBA_FIGURES = 4441
internal const val SIMBA_LEFT_OUT = 24

/** A whole number with thousands separators: "4,441". */
internal fun grouped(n: Int): String = n.toString().reversed().chunked(3).joinToString(",").reversed()
private const val SIMBA_SERIES = 62

/** Bengen's portfolio on this page's data: half S&P 500, half 5-year Treasuries, rebalanced yearly. */
internal fun bengenPortfolio(library: Library): PortfolioSpec? {
    val stocks = library["damodaran-sp500"] ?: return null
    val bonds = library["us-treasury-5y"] ?: return null
    return PortfolioSpec("Bengen 50/50", listOf(Holding(stocks.id, 50.0), Holding(bonds.id, 50.0)), scaled = setOf(stocks.id))
}

/** The same with the 10-year bond that reaches back to 1928. */
private fun bengenLong(library: Library): PortfolioSpec? {
    val stocks = library["damodaran-sp500"] ?: return null
    val bonds = library["damodaran-us-treasury-10y"] ?: return null
    return PortfolioSpec("Bengen 50/50, 10-year", listOf(Holding(stocks.id, 50.0), Holding(bonds.id, 50.0)), scaled = setOf(stocks.id))
}

/** SAFEMAX and its worst start for [spec] over 30-year retirements, or null if it cannot be found. */
internal fun safemaxOf(spec: PortfolioSpec?, timing: FlowTiming, library: Library): Pair<Double, Int>? {
    spec ?: return null
    val ok = Analyzer.analyze(spec, Settings(periodYears = 30, timing = timing), library) as? Analyzer.Ok ?: return null
    return ok.analysis.safemax?.let { it.maximumWithdrawalRate to it.startYear }
}

/**
 * Why fructus exists: history that is free and sourced, for the many planning questions plain
 * yearly returns can answer. Says plainly that Plusauri built it for Tutilis, so the gift has a
 * stated reason.
 */
@Composable
internal fun WhyCard() {
    val body = MaterialTheme.typography.bodyMedium
    PaperCard("Free, sourced history for retirement questions", overline = "Why fructus", titleColor = Palette.a) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.widthIn(max = 900.dp)) {
            BulletLine(
                lead(
                    "History is not free.",
                    "The long return series most studies rest on are licensed, and many are not cheap. Simba's spreadsheet meets the same wall: " +
                        "most of its series are licensed index data, so its terms allow personal use only.",
                ),
                body,
            )
            BulletLine(
                lead(
                    "Plain history answers a lot.",
                    "Yearly returns on stocks, bonds, bills, inflation and gold are enough for many retirement questions: how much could have been spent, " +
                        "how deep the falls went, whether a tilt mattered.",
                ),
                body,
            )
            BulletLine(
                lead(
                    "So fructus collects what may be shared,",
                    "built from public sources or published with the author's permission, each series with its source, license and method, " +
                        "free to download and use (Apache 2.0). Its methods are checked against Bengen's study and Simba's spreadsheet, below.",
                ),
                body,
            )
            BulletLine(
                lead(
                    "Plusauri built it for Tutilis,",
                    "its planner, which replays a household's whole plan through these same years, and publishes it so anyone can use the same history.",
                ),
                body,
            )
        }
        Spacer(Modifier.height(4.dp))
        GitHubChip("The data and code on GitHub")
    }
}

/** A sentence with its lead phrase in bold. */
private fun lead(bold: String, rest: String): AnnotatedString = buildAnnotatedString {
    withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append(bold) }
    append(" ")
    append(rest)
}

/**
 * For a reader who knows Bengen's 4% rule or Simba's backtesting spreadsheet: how this page's
 * figures compare with both, side by side. Nothing the reader picks changes them, so they sit on
 * the Studies and data view, not under the answer. [onTryBengen] loads Bengen's portfolio and timing.
 */
@Composable
internal fun ComparisonCards(library: Library, onTryBengen: (PortfolioSpec, Settings) -> Unit) {
    val bengen = remember(library) { bengenPortfolio(library) }
    val end = remember(library) { safemaxOf(bengen, FlowTiming.END_OF_YEAR, library) }
    val start = remember(library) { safemaxOf(bengen, FlowTiming.START_OF_YEAR, library) }
    val longEnd = remember(library) { safemaxOf(bengenLong(library), FlowTiming.END_OF_YEAR, library) }
    val longStart = remember(library) { safemaxOf(bengenLong(library), FlowTiming.START_OF_YEAR, library) }
    val body = MaterialTheme.typography.bodyMedium

    Row(horizontalArrangement = Arrangement.spacedBy(InnerGap), verticalAlignment = Alignment.Top, modifier = Modifier.fillMaxWidth()) {
        PaperCard(
            if (end != null) "${pct(end.first)} here, against his ${pct(BENGEN_SAFEMAX)}" else "Bengen's SAFEMAX",
            Modifier.weight(1f),
            overline = "Bengen's 4% rule",
            titleColor = Palette.a,
        ) {
            Text(
                "His classic case, rerun on this page's public data: half S&P 500 and half intermediate Treasuries, rebalanced yearly, " +
                    "over every 30-year retirement" + (end?.let { ". The worst began in ${it.second}, as in his study." } ?: "."),
                style = body,
            )
            if (end != null && start != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(InnerGap - 4.dp)) {
                    StatTile(Stat("Bengen, 1994", pct(BENGEN_SAFEMAX)))
                    StatTile(Stat("Here, end of year", pct(end.first), Palette.a))
                    StatTile(Stat("Here, start of year", pct(start.first)))
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                BulletLine(
                    lead(
                        "He withdraws at the end of each year,",
                        "after a year of returns. This page starts at the start of each year, as Simba's spreadsheet does: " +
                            "the more cautious choice${start?.let { ", ${pct(it.first)} for the same mix" } ?: ""}. Change it under Years and retirements.",
                    ),
                    body,
                )
                BulletLine(
                    lead(
                        "What is left is the data.",
                        "He used the Ibbotson (SBBI) series from 1926; the 5-year Treasury here is rebuilt from Federal Reserve yields and begins in 1954.",
                    ),
                    body,
                )
                if (longEnd != null && longStart != null) BulletLine(
                    lead(
                        "Back to 1928,",
                        "with the 10-year Treasury bond in place of the 5-year: ${pct(longEnd.first)} at the end of the year and ${pct(longStart.first)} at the start, again from ${longEnd.second}.",
                    ),
                    body,
                )
                BulletLine(
                    lead(
                        "His later 4.5% and 4.7%",
                        "add small companies, international stocks and more. Those need series that are not public yet.",
                    ),
                    body,
                )
            }
            if (bengen != null) {
                Spacer(Modifier.height(4.dp))
                PillChip(
                    "Try Bengen's portfolio",
                    "Load half S&P 500 and half 5-year Treasuries, 30-year retirements, withdrawing at the end of each year, and show its SAFEMAX",
                ) { onTryBengen(bengen, Settings(periodYears = 30, timing = FlowTiming.END_OF_YEAR)) }
            }
        }
        PaperCard(
            "${grouped(SIMBA_FIGURES)} of its results, every one matched",
            Modifier.weight(1f),
            overline = "Simba's backtesting spreadsheet",
            titleColor = Palette.a,
        ) {
            Text(
                "The Bogleheads spreadsheet's calculations are rebuilt here. A test reads a copy of the workbook and recomputes every result on its two results tabs from the same yearly returns.",
                style = body,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(InnerGap - 4.dp)) {
                StatTile(Stat("Results recomputed", grouped(SIMBA_FIGURES)))
                StatTile(Stat("They agree to", "14 digits", Palette.a))
                StatTile(Stat("Its series, on desktop", "$SIMBA_SERIES"))
            }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                BulletLine(
                    lead(
                        "What is checked:",
                        "every result table on Analyze_Series (each series over its whole history, from 1970 and from 1985, every pair's correlation, " +
                            "decade and five-year returns) and on Compare_Portfolios (growth, volatility, drawdown, Ulcer index, Sharpe and Sortino, " +
                            "the totals, both withdrawal rates and their percentiles across 30-year retirements). The workings underneath are not compared.",
                    ),
                    body,
                )
                BulletLine(
                    lead(
                        "It withdraws at the start of each year;",
                        "the match settles it. This page uses the same default, so its withdrawal rates read like the spreadsheet's.",
                    ),
                    body,
                )
                BulletLine(
                    lead(
                        "Its data is not on this page.",
                        "The spreadsheet's terms allow personal, non-commercial use, and most of its series are licensed index data. " +
                            "The desktop explorer reads your own copy: put it in ~/.fructus/inputs/simba/ and run the build, and its $SIMBA_SERIES series appear marked \"your data\".",
                    ),
                    body,
                )
                BulletLine(
                    lead(
                        "$SIMBA_LEFT_OUT figures are left out:",
                        "beta, alpha and two internal rates of return, which it defines its own way (its beta divides by the portfolio's variance, " +
                            "not the market's), so there is no figure here to set beside them.",
                    ),
                    body,
                )
            }
        }
    }
}
