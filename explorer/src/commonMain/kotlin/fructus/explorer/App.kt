package fructus.explorer

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.dp
import fructus.analysis.Drawdowns
import fructus.analysis.FlowTiming
import fructus.analysis.Rebalancing
import plusauri.ui.ActionKind
import plusauri.ui.ActionPill
import plusauri.ui.ButtonData
import plusauri.ui.ButtonImage
import plusauri.ui.EnumSelect
import plusauri.ui.IntegerInput
import plusauri.ui.YearInput
import plusauri.ui.LabeledField
import plusauri.ui.MultiButtonSelect
import plusauri.ui.MultiButtonSelectDefaults
import plusauri.ui.PercentInput
import plusauri.ui.SelectionMark
import plusauri.ui.ToggleButtonWidth
import plusauri.ui.ToggleState
import plusauri.ui.TwoOptionToggle

/** The four questions. */
enum class Question(val title: String) {
    SPEND("How much could I have spent?"),
    STAND("Could I have stood it?"),
    TILT("Does my tilt matter?"),
    FRONTIER("Was there a better mix?"),
}

const val TUTILIS_URL = "https://www.plusauri.com"

/** The whole explorer. `library` is null while loading. */
@Composable
fun ExplorerApp(
    library: Library?,
    loadError: String? = null,
    initialQuestion: Question = Question.SPEND,
    /** The first portfolio to show in place of the default 60/40; for tests and links. */
    initialPortfolio: PortfolioSpec? = null,
) {
    MaterialTheme {
        Surface(Modifier.fillMaxSize()) {
            when {
                loadError != null -> Message("Could not load the data: $loadError")
                library == null -> Message("Loading the series…")
                library.holdable.isEmpty() -> Message("No series found. Build them first: ./gradlew :sources:run --args=\"build\"")
                else -> Explorer(library, initialQuestion, initialPortfolio)
            }
        }
    }
}

@Composable
private fun Message(text: String) = Box(Modifier.fillMaxSize().padding(32.dp)) { Text(text) }

@Composable
private fun Explorer(library: Library, initialQuestion: Question, initialPortfolio: PortfolioSpec?) {
    var question by remember { mutableStateOf(initialQuestion) }
    var a by remember { mutableStateOf(initialPortfolio ?: defaultPortfolio(library, tilted = false)) }
    var b by remember { mutableStateOf(defaultPortfolio(library, tilted = true)) }
    var settings by remember { mutableStateOf(Settings()) }
    val resultA = remember(a, settings) { Analyzer.analyze(a, settings, library) }
    val resultB = remember(b, settings) { Analyzer.analyze(b, settings, library) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("fructus explorer", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
            HelpChip(Help.about)
        }
        Text("Questions about a portfolio's history, answered from a century of yearly returns.", style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(12.dp))
        SettingsRow(settings) { settings = it }
        Spacer(Modifier.height(8.dp))
        MultiButtonSelect(
            buttonSelections = Question.entries.map { ButtonData(ButtonImage.Unicode(it.title)) to ToggleState.Deselected },
            selectedIndex = question.ordinal,
            onSelectedIndexChange = { question = Question.entries[it] },
            toolbarOnly = true,
            widthMode = ToggleButtonWidth.Fit,
            buttonSize = 36.dp,
            labelTextStyle = MaterialTheme.typography.titleSmall,
        )
        Spacer(Modifier.height(16.dp))
        when (question) {
            Question.SPEND -> {
                PortfolioEditor(a, library) { a = it }
                Spacer(Modifier.height(16.dp))
                Outcome(resultA) { Spend(it, settings, library) { scaled -> a = a.copy(scaled = scaled) } }
            }
            Question.STAND -> {
                PortfolioEditor(a, library) { a = it }
                Spacer(Modifier.height(16.dp))
                Outcome(resultA) { Stand(it) }
            }
            Question.TILT -> {
                PortfolioEditor(a, library, Palette.a) { a = it }
                Spacer(Modifier.height(8.dp))
                PortfolioEditor(b, library, Palette.b) { b = it }
                Spacer(Modifier.height(16.dp))
                Tilt(resultA, resultB)
            }
            Question.FRONTIER -> {
                PortfolioEditor(a, library) { a = it }
                Spacer(Modifier.height(16.dp))
                Outcome(resultA) { FrontierQuestion(it, settings, library) }
            }
        }
        Spacer(Modifier.height(24.dp))
        HorizontalDivider()
        Spacer(Modifier.height(8.dp))
        SourceRows.Table(library)
        Spacer(Modifier.height(16.dp))
        Footer(library, listOf(a, b).takeIf { question == Question.TILT } ?: listOf(a))
    }
}

private fun defaultPortfolio(library: Library, tilted: Boolean): PortfolioSpec {
    fun pick(vararg ids: String, kind: Kind) = ids.firstNotNullOfOrNull { library[it] } ?: library.holdable.firstOrNull { it.kind == kind } ?: library.holdable.first()
    val stocks = pick("damodaran-sp500", kind = Kind.STOCKS)
    val bonds = pick("damodaran-us-treasury-10y", "us-treasury-10y", kind = Kind.BONDS)
    val small = library["damodaran-us-small-cap"]
    return if (tilted && small != null) {
        PortfolioSpec("Tilted", listOf(Holding(stocks.id, 45.0), Holding(small.id, 15.0), Holding(bonds.id, 40.0)), scaled = setOf(stocks.id, small.id))
    } else {
        PortfolioSpec(if (tilted) "B" else "60/40", listOf(Holding(stocks.id, 60.0), Holding(bonds.id, 40.0)), scaled = setOf(stocks.id))
    }
}

@Composable
private fun SettingsRow(settings: Settings, onChange: (Settings) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        LabeledField("Retirement years") {
            IntegerInput(
                value = settings.periodYears,
                onValueChange = { v -> v?.takeIf { it in 1..80 }?.let { onChange(settings.copy(periodYears = it)) } },
                allowNegative = false,
                range = 1..80,
                modifier = Modifier.width(70.dp),
            )
        }
        LabeledField("From") {
            YearInput(value = settings.fromYear, onValueChange = { onChange(settings.copy(fromYear = it)) }, yearRange = 1800..2100, placeholder = "first")
        }
        LabeledField("To") {
            YearInput(value = settings.toYear, onValueChange = { onChange(settings.copy(toYear = it)) }, yearRange = 1800..2100, placeholder = "last")
        }
        LabeledField("Withdraw at the") {
            TwoOptionToggle("start of each year", "end", settings.timing == FlowTiming.END_OF_YEAR, { end ->
                onChange(settings.copy(timing = if (end) FlowTiming.END_OF_YEAR else FlowTiming.START_OF_YEAR))
            })
        }
        HelpChip(Help.settings)
    }
}

@Composable
private fun PortfolioEditor(spec: PortfolioSpec, library: Library, accent: Color? = null, onChange: (PortfolioSpec) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Portfolio ${spec.name}", style = MaterialTheme.typography.titleMedium, color = accent ?: Color.Unspecified)
            LabeledField("Rebalance") {
                TwoOptionToggle("yearly", "never", spec.rebalancing == Rebalancing.NEVER, { never ->
                    onChange(spec.copy(rebalancing = if (never) Rebalancing.NEVER else Rebalancing.ANNUAL))
                })
            }
            HelpChip(Help.portfolio)
        }
        spec.holdings.forEachIndexed { i, h ->
            // A row is keyed by its position and series, so retyping one field never resets another.
            androidx.compose.runtime.key(i, h.id) {
                HoldingRow(h, library, taken = spec.holdings.map { it.id }.toSet() - h.id,
                    onChange = { nh ->
                        // A new series takes the place of the old one in the mix chart's choice: in it if it is stocks.
                        val scaled = if (nh.id == h.id) spec.scaled else spec.scaled - h.id + listOfNotNull(nh.id.takeIf { library[it]?.kind == Kind.STOCKS })
                        onChange(spec.copy(holdings = spec.holdings.toMutableList().also { it[i] = nh }, scaled = scaled))
                    },
                    onRemove = { onChange(spec.copy(holdings = spec.holdings.filterIndexed { j, _ -> j != i }, scaled = spec.scaled - h.id)) },
                )
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            val unused = library.holdable.firstOrNull { s -> spec.holdings.none { it.id == s.id } }
            ActionPill("Add a holding", ActionKind.Add, enabled = unused != null, onClick = {
                unused ?: return@ActionPill
                onChange(spec.copy(holdings = spec.holdings + Holding(unused.id, 0.0), scaled = spec.scaled + listOfNotNull(unused.id.takeIf { unused.kind == Kind.STOCKS })))
            })
            val total = spec.holdings.sumOf { it.percent }
            if (kotlin.math.abs(total - 100.0) > 0.01) {
                Text("The weights add up to ${fmt(total)}%.", color = Palette.negative, style = MaterialTheme.typography.bodySmall)
                if (total > 0.0) ActionPill("Scale to 100%", ActionKind.Reset, onClick = { onChange(spec.normalized()) })
            }
        }
    }
}

@Composable
private fun HoldingRow(h: Holding, library: Library, taken: Set<String>, onChange: (Holding) -> Unit, onRemove: () -> Unit) {
    // Grouped by kind, so the list reads stocks, then bonds, then cash and the rest.
    val options = remember(library, taken) { library.holdable.filter { it.id !in taken }.sortedBy { it.kind.ordinal } }
    val current = library[h.id]
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        // A fixed-width cell, so the weight and cost columns line up row to row.
        Box(Modifier.width(340.dp)) {
            if (current != null) EnumSelect(
                options = options,
                value = current,
                onValueChange = { onChange(h.copy(id = it.id)) },
                display = { s -> "${s.kind.label} · ${s.title}  ${s.returns.firstYear}–${s.returns.lastYear}${if (s.local) "  (your data)" else ""}" },
                displaySelected = { it.title },
                modifier = Modifier.fillMaxWidth(),
            ) else Text(h.id)
        }
        LabeledField("Weight") {
            PercentInput(
                value = h.percent / 100.0,
                onValueChange = { onChange(h.copy(percent = (it ?: 0.0) * 100.0)) },
                range = 0.0..1.0,
                decimalPlaces = 1,
                blankWhenZero = true,
                modifier = Modifier.width(90.dp),
            )
        }
        LabeledField("Yearly cost") {
            PercentInput(
                value = h.expenseRatioPercent / 100.0,
                onValueChange = { onChange(h.copy(expenseRatioPercent = ((it ?: 0.0) * 100.0).coerceIn(0.0, 20.0))) },
                range = 0.0..0.2,
                decimalPlaces = 2,
                blankWhenZero = true,
                modifier = Modifier.width(90.dp),
            )
        }
        ActionPill("Remove", ActionKind.Remove, onClick = onRemove)
    }
}

@Composable
private fun Outcome(outcome: Analyzer.Outcome, content: @Composable (Analysis) -> Unit) {
    when (outcome) {
        is Analyzer.Problem -> if (!outcome.inEditor) Text(outcome.message, color = Palette.negative)
        is Analyzer.Ok -> Column(Modifier.widthIn(max = 1100.dp)) { content(outcome.analysis) }
    }
}

@Composable
private fun Spend(a: Analysis, settings: Settings, library: Library, onScaled: (Set<String>) -> Unit) {
    val worst = a.safemax
    if (worst == null) {
        Text("The years ${a.years.first}–${a.years.last} are fewer than ${settings.periodYears}: shorten the retirement or widen the years.")
        return
    }
    Headline(
        "SAFEMAX ${pct(worst.maximumWithdrawalRate)}",
        "The most you could have withdrawn each year, rising with inflation, that lasted every ${settings.periodYears}-year retirement " +
            "starting ${a.periods.first().startYear}–${a.periods.last().startYear}. The worst began in ${worst.startYear}. " +
            "In 95% of those retirements ${pct(a.withdrawalPercentile(0.05)!!)} would have lasted, and in half of them ${pct(a.withdrawalPercentile(0.5)!!)}.",
        Help.safemax,
    )
    MixChart(a, library, onScaled)
    Section("Every retirement by the year it started", Help.retirements)
    Chart(
        listOf(Line("", Palette.a, a.periods.map { it.startYear.toDouble() to it.maximumWithdrawalRate })),
        formatY = { pct(it, 1) },
        bars = true,
        rules = listOf(Rule("SAFEMAX ${pct(worst.maximumWithdrawalRate)}", worst.maximumWithdrawalRate, Palette.negative)),
    )
}

/**
 * What if the mix had leaned more or less on some of the holdings? The choice of which ones sits on
 * the chart, because it changes only this chart: the portfolio's own figures do not depend on it.
 */
@Composable
private fun MixChart(a: Analysis, library: Library, onScaled: (Set<String>) -> Unit) {
    val holdings = a.spec.weighted
    val chosenIds = a.spec.effectiveScaled()
    val chosen = holdings.filter { it.id in chosenIds }
    fun name(id: String) = library[id]?.title ?: id
    val subject = when (chosen.size) {
        0 -> "the holdings you choose"
        1 -> name(chosen.single().id)
        else -> chosen.joinToString(" + ") { name(it.id) }
    }
    Section("What if you had held more or less of $subject?", Help.mix)
    if (holdings.size >= 2) {
        val mask = holdings.map { it.id in chosenIds }
        // The last unchosen holding cannot be chosen too: something has to shrink. The floor of one
        // chosen is the control's own (minSelected), so the chart never has nothing to draw.
        val lastLeft = mask.count { !it } == 1
        LabeledField("Scale up") {
            MultiButtonSelect(
                buttonSelections = holdings.map { ButtonData(ButtonImage.Unicode(name(it.id))) to ToggleState.Deselected },
                selectedMask = mask,
                onToggle = { i -> val id = holdings[i].id; onScaled(if (id in chosenIds) chosenIds - id else chosenIds + id) },
                minSelected = 1,
                enabledMask = mask.map { on -> on || !lastLeft },
                tooltips = mask.map { on ->
                    when {
                        on && mask.count { it } == 1 -> "At least one holding has to grow."
                        !on && lastLeft -> "At least one holding has to shrink."
                        on -> "Grows from 0% to 100%. Click to hold it steady with the others."
                        else -> "Shrinks as the chosen ones grow. Click to grow it with them."
                    }
                },
                toolbarOnly = true,
                widthMode = ToggleButtonWidth.Fit,
                buttonSize = MultiButtonSelectDefaults.CompactHeight,
                labelTextStyle = MaterialTheme.typography.labelSmall,
                wrap = true,
                // Each holding is on or off on its own, so no "odd one out" says which: a box does.
                selectionMark = SelectionMark.CheckBox,
            )
        }
    }
    Spacer(Modifier.height(4.dp))
    a.sweep?.let { sweep ->
        Chart(
            listOf(
                Line("SAFEMAX (worst retirement)", Palette.a, sweep.map { it.scaledPercent.toDouble() to it.safemax }),
                Line("5th percentile", Palette.c, sweep.map { it.scaledPercent.toDouble() to it.fifthPercentile }, dashed = true),
                Line("Median", Palette.b, sweep.map { it.scaledPercent.toDouble() to it.median }),
            ),
            formatY = { pct(it, 1) },
            formatX = { "${it.toInt()}%" },
            marker = a.currentScaledPercent?.toDouble(),
        )
    } ?: Text(
        "Add a second holding to see how the mix matters.",
        style = MaterialTheme.typography.bodySmall,
    )
}

@Composable
private fun Stand(a: Analysis) {
    val deepest = a.episodes.firstOrNull()
    Headline(
        deepest?.let { "Deepest fall ${pct(it.depth, 0)} after inflation" } ?: "No fall below a previous high",
        deepest?.let {
            "From the end of ${it.peakYear} to the end of ${it.troughYear}. " +
                (it.recoveryYear?.let { r -> "It was back at its high by the end of $r, ${r - deepest.peakYear} years after the peak." } ?: "It had not recovered by ${a.years.last}.")
        } ?: "",
        Help.falls,
    )
    val real = Drawdowns.growthPath(a.real)
    val nominal = Drawdowns.growthPath(a.nominal)
    val years = (0..a.real.size).map { (a.years.first - 1 + it).toDouble() }
    Section("Growth of 1, after and before inflation", Help.growth)
    Chart(
        listOf(Line("After inflation", Palette.a, years.zip(real.toList())), Line("Before inflation", Palette.reference, years.zip(nominal.toList()), dashed = true)),
        formatY = { fmt(it, if (it < 10) 1 else 0) },
        logY = true,
    )
    Section("How far below its high, each year", Help.underwater)
    var peak = 1.0
    val under = real.map { v -> peak = maxOf(peak, v); v / peak - 1.0 }
    Chart(listOf(Line("", Palette.negative, years.zip(under))), formatY = { pct(it, 0) }, zeroLine = true)
    Section("The deepest falls", Help.fallsTable)
    Table(
        listOf("Peak", "Trough", "Fall", "Recovered", "Years below the high"),
        a.episodes.take(6).map { e ->
            listOf("${e.peakYear}", "${e.troughYear}", pct(e.depth, 0), e.recoveryYear?.toString() ?: "not yet", "${e.yearsUnderWater(a.years.last)}")
        },
    )
}

@Composable
private fun Tilt(oa: Analyzer.Outcome, ob: Analyzer.Outcome) {
    if (oa is Analyzer.Problem) { Text("Portfolio A: ${oa.message}", color = Palette.negative); return }
    if (ob is Analyzer.Problem) { Text("Portfolio B: ${ob.message}", color = Palette.negative); return }
    val a0 = (oa as Analyzer.Ok).analysis
    val b0 = (ob as Analyzer.Ok).analysis
    // Compare over the years both cover, so neither gets a head start.
    val years = maxOf(a0.years.first, b0.years.first)..minOf(a0.years.last, b0.years.last)
    if (years.first >= years.last) { Text("The two portfolios share no years.", color = Palette.negative); return }
    Column(Modifier.widthIn(max = 1100.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Both over ${years.first}–${years.last}, the years both cover.", style = MaterialTheme.typography.bodyMedium)
            HelpChip(Help.tilt)
            HelpChip(Help.metrics)
        }
        Spacer(Modifier.height(8.dp))
        val ra = a0.real.slice(years)
        val rb = b0.real.slice(years)
        val ga = Drawdowns.growthPath(ra)
        val gb = Drawdowns.growthPath(rb)
        val xs = (0..ra.size).map { (years.first - 1 + it).toDouble() }
        Table(
            listOf("", "Portfolio ${a0.spec.name}", "Portfolio ${b0.spec.name}"),
            run {
                val ma = metrics(narrow(a0, years))
                val mb = metrics(narrow(b0, years))
                ma.indices.map { i -> listOf(ma[i].first, ma[i].second, mb.getOrNull(i)?.second ?: "") }
            },
        )
        Section("Telltale: ${a0.spec.name} relative to ${b0.spec.name}", Help.telltale)
        Chart(listOf(Line("", Palette.a, xs.zip(ga.indices.map { ga[it] / gb[it] }))), formatY = { fmt(it, 2) }, rules = listOf(Rule("even", 1.0)))
        val pa = narrow(a0, years).periods
        val pb = narrow(b0, years).periods
        if (pa.isNotEmpty() && pb.isNotEmpty()) {
            Section("The most each retirement could have withdrawn, by the year it started", Help.tiltRetirements)
            Chart(
                listOf(
                    Line("Portfolio ${a0.spec.name}", Palette.a, pa.map { it.startYear.toDouble() to it.maximumWithdrawalRate }),
                    Line("Portfolio ${b0.spec.name}", Palette.b, pb.map { it.startYear.toDouble() to it.maximumWithdrawalRate }),
                ),
                formatY = { pct(it, 1) },
            )
        }
    }
}

/** An analysis cut to `years`, so two portfolios are compared on the same span. */
private fun narrow(a: Analysis, years: IntRange): Analysis {
    if (years == a.years) return a
    val real = a.real.slice(years)
    val length = a.periods.firstOrNull()?.let { it.endYear - it.startYear + 1 } ?: return a
    return Analysis(
        a.spec, years, a.inflationId, a.riskFreeId, a.nominal.slice(years), real, a.riskFree?.slice(years),
        fructus.analysis.Periods.all(real, length), Drawdowns.episodes(real), null, null,
    )
}

@Composable
internal fun Headline(big: String, small: String, help: HelpTopic) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(big, style = MaterialTheme.typography.headlineMedium, color = Palette.a, fontWeight = FontWeight.SemiBold)
        HelpChip(help)
    }
    if (small.isNotEmpty()) Text(small, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.widthIn(max = 900.dp))
    Spacer(Modifier.height(8.dp))
}

/** A chart's or table's title, with the chip that opens its explanation. */
@Composable
internal fun Section(title: String, help: HelpTopic) {
    Spacer(Modifier.height(16.dp))
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        HelpChip(help)
    }
    Spacer(Modifier.height(4.dp))
}

@Composable
private fun Table(header: List<String>, rows: List<List<String>>) {
    Column(Modifier.widthIn(max = 900.dp)) {
        Row { header.forEachIndexed { i, h -> Text(h, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(if (i == 0) 2f else 1f).padding(4.dp)) } }
        HorizontalDivider()
        for (r in rows) {
            Row { r.forEachIndexed { i, c -> Text(c, modifier = Modifier.weight(if (i == 0) 2f else 1f).padding(4.dp)) } }
        }
    }
}

@Composable
private fun Footer(library: Library, portfolios: List<PortfolioSpec>) {
    val used = portfolios.flatMap { p -> p.holdings.mapNotNull { library[it.id] } } +
        listOfNotNull(library["us-cpi-u"], library["damodaran-us-treasury-bills"])
    val credits = used.map { it.attribution }.filter { it.isNotEmpty() }.distinct()
    Text("Data", style = MaterialTheme.typography.labelLarge)
    credits.forEach { Text(it, style = MaterialTheme.typography.bodySmall) }
    Spacer(Modifier.height(12.dp))
    val link = buildAnnotatedString {
        append("This shows a portfolio's history, not a plan. To replay your whole plan through these years, with its taxes, income and spending, try ")
        withLink(LinkAnnotation.Url(TUTILIS_URL, TextLinkStyles(SpanStyle(color = Palette.a, textDecoration = TextDecoration.Underline)))) { append("Tutilis") }
        append(". The explorer is part of fructus, free and open source.")
    }
    Text(link, style = MaterialTheme.typography.bodySmall)
}
