package fructus.explorer

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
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

/** Figures of Simba's spreadsheet (Rev25c) that `SimbaCheckTest` recomputes, and how closely they agree. */
private const val SIMBA_FIGURES = 281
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

/** A sentence with its lead phrase in bold. */
private fun lead(bold: String, rest: String): AnnotatedString = buildAnnotatedString {
    withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append(bold) }
    append(" ")
    append(rest)
}

/**
 * For a reader who knows Bengen's 4% rule or Simba's backtesting spreadsheet: how this page's
 * figures compare with both, side by side. [onTryBengen] loads Bengen's portfolio and timing.
 */
@Composable
internal fun Comparisons(library: Library, initiallyExpanded: Boolean = false, onTryBengen: (PortfolioSpec, Settings) -> Unit) {
    val bengen = remember(library) { bengenPortfolio(library) }
    val end = remember(library) { safemaxOf(bengen, FlowTiming.END_OF_YEAR, library) }
    val start = remember(library) { safemaxOf(bengen, FlowTiming.START_OF_YEAR, library) }
    val longEnd = remember(library) { safemaxOf(bengenLong(library), FlowTiming.END_OF_YEAR, library) }
    val longStart = remember(library) { safemaxOf(bengenLong(library), FlowTiming.START_OF_YEAR, library) }
    val body = MaterialTheme.typography.bodyMedium

    Fold("For readers of Bengen and Simba's spreadsheet: how these figures compare", Help.comparisons, initiallyExpanded = initiallyExpanded) {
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
                "$SIMBA_FIGURES of its figures, matched",
                Modifier.weight(1f),
                overline = "Simba's backtesting spreadsheet",
                titleColor = Palette.a,
            ) {
                Text(
                    "The Bogleheads spreadsheet's calculations are rebuilt here. A test reads a copy of the workbook and recomputes its figures from the same yearly returns.",
                    style = body,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(InnerGap - 4.dp)) {
                    StatTile(Stat("Figures recomputed", "$SIMBA_FIGURES"))
                    StatTile(Stat("They agree to", "13 decimals", Palette.a))
                    StatTile(Stat("Its series, on desktop", "$SIMBA_SERIES"))
                }
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    BulletLine(
                        lead(
                            "What is checked:",
                            "each series' growth rate, volatility and Sharpe ratio, and every portfolio it compares: growth, volatility, drawdown, Ulcer index, " +
                                "Sharpe and Sortino, both withdrawal rates and their percentiles across 30-year retirements.",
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
                            "Its series agree with the public ones here",
                            "for the S&P 500, inflation, Treasury bills and intermediate Treasuries, within the small differences of each source's method.",
                        ),
                        body,
                    )
                }
            }
        }
    }
}
