package fructus.explorer

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import plusauri.ui.CollapsibleSection
import plusauri.ui.CopyableTooltipBody
import plusauri.ui.DescriptionInfoChip
import plusauri.ui.HoverFlightState
import plusauri.ui.InfoChip
import plusauri.ui.LocalHoverFlight
import plusauri.ui.OverflowTooltipText
import plusauri.ui.TableRowCardOptions
import plusauri.ui.HoverDetailPopup

/** One row of the data sources table, worked out from a series and the sources it names. */
class SourceRow(
    val info: SeriesInfo,
    val basis: String,
    val vehicle: String,
    val measures: String,
    val publisher: String,
    val terms: String,
    /** Everything recorded about the series and its sources, for the row's hover card. */
    val detail: String,
)

object SourceRows {
    private class Column(val label: String, val meaning: String, val weight: Float)

    fun of(library: Library): List<SourceRow> = library.series
        .sortedWith(compareBy({ it.kind.ordinal }, { it.title }))
        .map { row(it, library) }

    fun row(info: SeriesInfo, library: Library): SourceRow {
        val m = info.meta
        val sources = m?.segments.orEmpty().map { it.sourceId }.distinct().mapNotNull { library.sources[it] }
        return SourceRow(
            info = info,
            basis = m?.basis.orEmpty(),
            vehicle = m?.vehicle.orEmpty(),
            measures = m?.measures.orEmpty().joinToString(", "),
            publisher = sources.map { s -> s.authors.joinToString(", ").ifEmpty { s.title } }.distinct().joinToString("; "),
            terms = if (info.local) "Your copy only" else sources.map { it.redistribution }.distinct().joinToString("; "),
            detail = detail(info, sources),
        )
    }

    /**
     * The hover card's text: what the columns cannot show. The kind, years, basis, vehicle, measures,
     * publisher and terms are in the row already, so the card carries the description and the
     * provenance behind them. Plain lines, so it copies cleanly.
     */
    fun detail(info: SeriesInfo, sources: List<SourceMeta>): String = buildString {
        val m = info.meta
        fun line(label: String, value: String) { if (value.isNotBlank()) append(label).append(": ").append(value).append('\n') }
        m?.description?.takeIf { it.isNotBlank() }?.let { append(it).append("\n\n") }
        // "Region: Country" says only that a Country line follows.
        val facets = m?.facets.orEmpty()
        facets.filterNot { (k, v) -> k == "Region" && v == "Country" && facets.any { it.first == "Country" } }.forEach { (k, v) -> line(k, v) }
        if (m != null) {
            if (m.currency != "USD") line("Currency", m.currency)
            m.fund.forEach { (k, v) -> line("Fund ${k.lowercase()}", v) }
            for (s in m.segments) {
                append('\n')
                line("${s.years}", listOf(s.location, sources.firstOrNull { it.id == s.sourceId }?.title ?: s.sourceId).filter { it.isNotBlank() }.joinToString(", in "))
                line("How", listOf(s.method, s.methodNotes).filter { it.isNotBlank() }.joinToString(". "))
                line("Built from", s.inputs.joinToString(", "))
            }
            if (m.revisions.isNotEmpty()) { append('\n'); m.revisions.forEach { line("Revised", it) } }
            line("Notes", m.notes)
        }
        if (info.local) line("Stored", "your own copy, in your fructus folder; never part of the web page")
        for (s in sources) {
            append('\n')
            line("Cite as", s.citation.ifBlank { s.title })
            line("Edition", s.edition)
            line("Retrieved", s.retrievedOn)
            line("Link", s.url)
            line("License", s.license)
            line("Terms", s.termsSummary)
            line("Terms link", s.termsUrl)
            line("Credit", s.attribution)
            line("Source notes", s.notes)
        }
        append('\n')
        line("Id", info.id)
    }.trimEnd()

    /** One card size for every row, remembered across rows as Tutilis's tables do. */
    private val RowCardOptions = TableRowCardOptions.copy(maxWidth = 560.dp, sizeKey = "fructus:data-sources")

    private val columns = listOf(
        Column("Series", "Its name. Hover over a row for everything recorded about it.", 3.3f),
        Column("Kind", "Stocks, bonds, cash, real assets or inflation.", 0.9f),
        Column("Years", "The first and last years it covers.", 1.0f),
        Column("Basis", "Nominal is in dollars of the day. Real has inflation already taken out.", 0.85f),
        Column("Vehicle", "Index: a market index, with no costs. Fund: a real fund's returns, net of its costs. Research portfolio: built from rules rather than bought, such as the smallest tenth of companies, or a bond rebuilt from its published yields. Statistic: a measure such as inflation.", 1.3f),
        Column("Measures", "What each yearly figure is. Total return includes dividends or interest reinvested.", 1.6f),
        Column("Source", "Who published it.", 1.9f),
        Column("Terms", "Whether it may be shared. Series that may not be shared appear only in the desktop explorer, from your own copy.", 1.9f),
    )

    @Composable
    fun Table(library: Library, initiallyExpanded: Boolean = false) {
        val rows = of(library)
        CollapsibleSection(header = "Data sources · ${rows.size} series", initiallyExpanded = initiallyExpanded, modifier = Modifier.widthIn(max = 1100.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Every series the explorer can use.", style = MaterialTheme.typography.bodySmall)
                    androidx.compose.foundation.layout.Spacer(Modifier.padding(start = 8.dp))
                    HelpChip(Help.sources)
                }
                Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    for (c in columns) Cell(c.weight) { DescriptionInfoChip(c.label, c.meaning, style = MaterialTheme.typography.labelMedium) }
                }
                HorizontalDivider()
                // Tutilis's table row cards: the series name is a chip, its card opens off the chip's
                // trailing edge at the pointer's height (so moving down the column is never covered),
                // and one flight state per table holds a latched card while the pointer reaches for it.
                val flight = LocalHoverFlight.current ?: remember { HoverFlightState() }
                CompositionLocalProvider(LocalHoverFlight provides flight) {
                    for (r in rows) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Cell(columns[0].weight) {
                                HoverDetailPopup(
                                    detail = { CopyableTooltipBody(title = r.info.title, detail = r.detail) },
                                    options = RowCardOptions,
                                ) {
                                    InfoChip(
                                        text = AnnotatedString(r.info.title + if (r.info.local) "  (your data)" else ""),
                                        style = MaterialTheme.typography.bodySmall,
                                    )
                                }
                            }
                            val cells = listOf(
                                r.info.kind.label,
                                "${r.info.returns.firstYear}–${r.info.returns.lastYear}",
                                r.basis, r.vehicle, r.measures, r.publisher, r.terms,
                            )
                            cells.forEachIndexed { i, text ->
                                Cell(columns[i + 1].weight) {
                                    // Clipped to one line; the whole text on hover when it does not fit.
                                    OverflowTooltipText(text, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun RowScope.Cell(weight: Float, content: @Composable () -> Unit) {
        androidx.compose.foundation.layout.Box(Modifier.weight(weight).padding(horizontal = 4.dp, vertical = 3.dp)) { content() }
    }
}
