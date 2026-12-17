package fructus.explorer

import androidx.compose.foundation.background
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import kotlinx.coroutines.launch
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
import plusauri.ui.CollapsibleDetailDivider
import plusauri.ui.CollapsibleStackGap
import plusauri.ui.PlusauriTheme
import plusauri.ui.TipIconButton

/** The four questions. */
enum class Question(val title: String, val subtitle: String) {
    SPEND("How much could I have spent?", "The most a retirement could have withdrawn"),
    STAND("Could I have stood it?", "The deepest falls, and how long they lasted"),
    TILT("Does my tilt matter?", "Two portfolios, side by side"),
    FRONTIER("Was there a better mix?", "Every mix of your holdings, tried"),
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
    /** The view to open on; for tests. */
    initialView: View = View.LIVE,
) {
    PlusauriTheme(isDarkTheme = false) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            when {
                loadError != null -> Message("Could not load the data: $loadError")
                library == null -> Message("Loading the series…")
                library.holdable.isEmpty() -> Message("No series found. Build them first: ./gradlew :sources:run --args=\"build\"")
                else -> Explorer(library, initialQuestion, initialPortfolio, initialView)
            }
        }
    }
}

@Composable
private fun Message(text: String) = Box(Modifier.fillMaxSize().padding(32.dp)) { Text(text) }

@Composable
private fun Explorer(library: Library, initialQuestion: Question, initialPortfolio: PortfolioSpec?, initialView: View) {
    var question by remember { mutableStateOf(initialQuestion) }
    var view by remember { mutableStateOf(initialView) }
    // Set by "Try Bengen's portfolio": scroll to the answer once the live view has laid it out.
    var scrollToAnswer by remember { mutableStateOf(false) }
    var a by remember { mutableStateOf(initialPortfolio ?: defaultPortfolio(library, tilted = false)) }
    var b by remember { mutableStateOf(defaultPortfolio(library, tilted = true)) }
    var settings by remember { mutableStateOf(Settings()) }
    val resultA = remember(a, settings) { Analyzer.analyze(a, settings, library) }
    val resultB = remember(b, settings) { Analyzer.analyze(b, settings, library) }
    val scroll = rememberScrollState()
    val scope = rememberCoroutineScope()
    var answerAt by remember { mutableStateOf(0) }

    Box(Modifier.fillMaxSize().verticalScroll(scroll), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.widthIn(max = 1140.dp).fillMaxWidth().padding(horizontal = 32.dp, vertical = 24.dp)) {
            PageHeader()
            Spacer(Modifier.height(InnerGap))
            ViewToggle(view) { view = it }
            Spacer(Modifier.height(StepGap))
            if (view == View.STUDIES) {
                Studies(library) { spec, s ->
                    a = spec
                    settings = s
                    question = Question.SPEND
                    view = View.LIVE
                    scrollToAnswer = true
                }
            } else {
            StepTitle(1, "Pick a question")
            QuestionCards(question) { question = it }
            Spacer(Modifier.height(StepGap))
            StepTitle(2, if (question == Question.TILT) "Set up the two portfolios" else "Set up the portfolio")
            Column(verticalArrangement = Arrangement.spacedBy(CollapsibleStackGap + 4.dp)) {
                if (question == Question.TILT) {
                    PortfolioEditor(a, library, Palette.a) { a = it }
                    PortfolioEditor(b, library, Palette.b) { b = it }
                } else {
                    PortfolioEditor(a, library) { a = it }
                }
                SettingsSection(settings, question) { settings = it }
            }
            Spacer(Modifier.height(StepGap))
            Column(
                Modifier.onGloballyPositioned {
                    answerAt = it.positionInParent().y.toInt()
                    if (scrollToAnswer) {
                        scrollToAnswer = false
                        scope.launch { scroll.animateScrollTo(answerAt) }
                    }
                },
            ) { StepTitle(3, "The answer") }
            when (question) {
                Question.SPEND -> Outcome(resultA) { Spend(it, settings, library) { scaled -> a = a.copy(scaled = scaled) } }
                Question.STAND -> Outcome(resultA) { Stand(it) }
                Question.TILT -> Tilt(resultA, resultB)
                Question.FRONTIER -> Outcome(resultA) { FrontierQuestion(it, settings, library) }
            }
            }
            Spacer(Modifier.height(StepGap * 2))
            Footer(library, listOf(a, b).takeIf { question == Question.TILT } ?: listOf(a))
        }
    }
}

/** The title band: the name, what it does, and the way into "About". */
/**
 * The Studies and data view: what no control on the page changes. How the figures compare with
 * Bengen and Simba's spreadsheet, then every data series with its source and license.
 */
@Composable
private fun Studies(library: Library, onTryBengen: (PortfolioSpec, Settings) -> Unit) {
    Text(
        "Background for the live analysis: why it exists, the studies its figures are checked against, and where every series comes from. Nothing here changes with the portfolio or the settings.",
        style = MaterialTheme.typography.bodyLarge,
        color = muted(),
        modifier = Modifier.widthIn(max = 900.dp),
    )
    Spacer(Modifier.height(StepGap))
    WhyCard()
    Spacer(Modifier.height(StepGap))
    TopicTitle("How these figures compare with Bengen and Simba's spreadsheet", Help.comparisons)
    ComparisonCards(library, onTryBengen)
    Spacer(Modifier.height(StepGap))
    SourceRows.Table(library, initiallyExpanded = true)
}

@Composable
private fun PageHeader() {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.weight(1f)) {
            Text("fructus explorer", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
            Text("Questions about a portfolio's history, answered from a century of yearly returns.", style = MaterialTheme.typography.bodyLarge, color = muted())
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            HelpChip(Help.about)
            GitHubChip()
        }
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

/**
 * The years and the retirement: folded, since the defaults answer most questions, with a bar that
 * says what is in effect. A question that has no retirement in it is told only the years.
 */
@Composable
private fun SettingsSection(settings: Settings, question: Question, onChange: (Settings) -> Unit) {
    val years = when {
        settings.fromYear == null && settings.toYear == null -> "all years"
        else -> "${settings.fromYear ?: "first"}–${settings.toYear ?: "last"}"
    }
    val retires = question == Question.SPEND || question == Question.TILT
    val summary = if (retires) {
        "Years and retirements: $years · ${settings.periodYears}-year retirements · withdraw at the " +
            (if (settings.timing == FlowTiming.END_OF_YEAR) "end" else "start") + " of each year"
    } else "Years: $years"
    Fold(summary, Help.settings, initiallyExpanded = false) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            LabeledField("From") {
                YearInput(value = settings.fromYear, onValueChange = { onChange(settings.copy(fromYear = it)) }, yearRange = 1800..2100, placeholder = "first")
            }
            LabeledField("To") {
                YearInput(value = settings.toYear, onValueChange = { onChange(settings.copy(toYear = it)) }, yearRange = 1800..2100, placeholder = "last")
            }
            LabeledField("Retirement years") {
                IntegerInput(
                    value = settings.periodYears,
                    onValueChange = { v -> v?.takeIf { it in 1..80 }?.let { onChange(settings.copy(periodYears = it)) } },
                    allowNegative = false,
                    range = 1..80,
                    modifier = Modifier.width(70.dp),
                )
            }
            LabeledField("Withdraw at the") {
                TwoOptionToggle("start of each year", "end", settings.timing == FlowTiming.END_OF_YEAR, { end ->
                    onChange(settings.copy(timing = if (end) FlowTiming.END_OF_YEAR else FlowTiming.START_OF_YEAR))
                })
            }
        }
    }
}

/** A portfolio in one line, for the bar of its folded editor: "60% S&P 500 · 40% Treasury 10-yr · rebalanced yearly". */
private fun portfolioSummary(spec: PortfolioSpec, library: Library): String =
    spec.holdings.joinToString(" · ") { "${fmt(it.percent, if (it.percent % 1.0 == 0.0) 0 else 1)}% ${FrontierModel.shortName(it.id, library)}" } +
        " · " + if (spec.rebalancing == Rebalancing.NEVER) "never rebalanced" else "rebalanced yearly"

@Composable
private fun PortfolioEditor(spec: PortfolioSpec, library: Library, accent: Color? = null, onChange: (PortfolioSpec) -> Unit) {
    Fold("Portfolio ${spec.name}: ${portfolioSummary(spec, library)}", Help.portfolio) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            LabeledField("Rebalance") {
                TwoOptionToggle("yearly", "never", spec.rebalancing == Rebalancing.NEVER, { never ->
                    onChange(spec.copy(rebalancing = if (never) Rebalancing.NEVER else Rebalancing.ANNUAL))
                })
            }
            spec.holdings.forEachIndexed { i, h ->
                // A row is keyed by its position and series, so retyping one field never resets another.
                androidx.compose.runtime.key(i, h.id) {
                    HoldingRow(h, i, library, taken = spec.holdings.map { it.id }.toSet() - h.id, accent = accent,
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
            // Costs are something a holding carries, so they fold, and arrive folded unless one is set.
            var costsHidden by remember { mutableStateOf(spec.holdings.all { it.expenseRatioPercent == 0.0 }) }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Yearly costs", style = MaterialTheme.typography.labelMedium, color = muted())
                Box(Modifier.weight(1f)) {
                    CollapsibleDetailDivider(costsHidden, { costsHidden = !costsHidden }, hideLabel = "Hide the yearly costs", showLabel = "Show the yearly costs")
                }
            }
            if (!costsHidden) {
                Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                    spec.holdings.forEachIndexed { i, h ->
                        LabeledField(FrontierModel.shortName(h.id, library)) {
                            PercentInput(
                                value = h.expenseRatioPercent / 100.0,
                                onValueChange = { v -> onChange(spec.copy(holdings = spec.holdings.toMutableList().also { it[i] = h.copy(expenseRatioPercent = ((v ?: 0.0) * 100.0).coerceIn(0.0, 20.0)) })) },
                                range = 0.0..0.2,
                                decimalPlaces = 2,
                                blankWhenZero = true,
                                modifier = Modifier.width(80.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HoldingRow(h: Holding, index: Int, library: Library, taken: Set<String>, accent: Color?, onChange: (Holding) -> Unit, onRemove: () -> Unit) {
    // Grouped by kind, so the list reads stocks, then bonds, then cash and the rest.
    val options = remember(library, taken) { library.holdable.filter { it.id !in taken }.sortedBy { it.kind.ordinal } }
    val current = library[h.id]
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        // The holding's color in the charts and mix bars, so the editor is the key to them.
        Swatch(accent ?: Palette.holding(index))
        // A fixed-width cell, so the weight column lines up row to row.
        Box(Modifier.width(360.dp)) {
            if (current != null) EnumSelect(
                options = options,
                value = current,
                onValueChange = { onChange(h.copy(id = it.id)) },
                display = { s -> "${s.kind.label} · ${s.title}  ${s.returns.firstYear}–${s.returns.lastYear}${if (s.local) "  (your data)" else ""}" },
                displaySelected = { it.title },
                modifier = Modifier.fillMaxWidth(),
            ) else Text(h.id)
        }
        PercentInput(
            value = h.percent / 100.0,
            onValueChange = { onChange(h.copy(percent = (it ?: 0.0) * 100.0)) },
            range = 0.0..1.0,
            decimalPlaces = 1,
            blankWhenZero = true,
            modifier = Modifier.width(90.dp),
        )
        TipIconButton("Remove ${current?.title ?: h.id}", onClick = onRemove) {
            TrashIcon(muted())
        }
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
    AnswerCard(
        "SAFEMAX ${pct(worst.maximumWithdrawalRate)}",
        "The most you could have withdrawn each year, rising with inflation, that lasted every ${settings.periodYears}-year retirement " +
            "starting ${a.periods.first().startYear}–${a.periods.last().startYear}.",
        Help.safemax,
        stats = listOf(
            Stat("The worst retirement began", "${worst.startYear}", Palette.negative),
            Stat("Lasted in 95% of them", pct(a.withdrawalPercentile(0.05)!!)),
            Stat("Lasted in half of them", pct(a.withdrawalPercentile(0.5)!!)),
            Stat("Retirements tried", "${a.periods.size}"),
        ),
    )
    MixChart(a, library, onScaled)
    Section("Every retirement by the year it started", Help.retirements) {
        Chart(
            listOf(Line("", Palette.a, a.periods.map { it.startYear.toDouble() to it.maximumWithdrawalRate })),
            formatY = { pct(it, 1) },
            bars = true,
            rules = listOf(Rule("SAFEMAX ${pct(worst.maximumWithdrawalRate)}", worst.maximumWithdrawalRate, Palette.negative)),
            hover = a.periods.map { p -> retirementPoint(p, worst.maximumWithdrawalRate, if (p === worst) Palette.negative else Palette.a) },
            hoverAlong = true,
            hoverSizeKey = "fructus:retirements",
        )
    }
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
    fun name(id: String) = FrontierModel.shortName(id, library)
    val subject = when (chosen.size) {
        0 -> "the holdings you choose"
        1 -> name(chosen.single().id)
        else -> chosen.joinToString(" + ") { name(it.id) }
    }
    Section("What if you had held more or less of $subject?", Help.mix) { MixChartBody(a, library, onScaled, holdings, chosenIds, ::name) }
}

@Composable
private fun MixChartBody(a: Analysis, library: Library, onScaled: (Set<String>) -> Unit, holdings: List<Holding>, chosenIds: Set<String>, name: (String) -> String) {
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
            hover = sweep.map { pt -> sweepPoint(pt, a, holdings, chosenIds, name) },
            hoverAlong = true,
            hoverSizeKey = "fructus:mix",
        )
    } ?: Text(
        "Add a second holding to see how the mix matters.",
        style = MaterialTheme.typography.bodySmall,
    )
}

@Composable
private fun Stand(a: Analysis) {
    val deepest = a.episodes.firstOrNull()
    AnswerCard(
        deepest?.let { "Deepest fall ${pct(it.depth, 0)} after inflation" } ?: "No fall below a previous high",
        deepest?.let {
            "From the end of ${it.peakYear} to the end of ${it.troughYear}. " +
                (it.recoveryYear?.let { r -> "It was back at its high by the end of $r, ${r - deepest.peakYear} years after the peak." } ?: "It had not recovered by ${a.years.last}.")
        } ?: "",
        Help.falls,
        stats = deepest?.let { d ->
            listOfNotNull(
                Stat("Peak to trough", "${d.peakYear}–${d.troughYear}"),
                Stat("Years below the high", "${d.yearsUnderWater(a.years.last)}", Palette.negative),
                a.episodes.getOrNull(1)?.let { Stat("Next deepest", "${pct(it.depth, 0)} (${it.peakYear})") },
                Stat("Falls of 20% or more", "${a.episodes.count { it.depth <= -0.2 }}"),
            )
        } ?: emptyList(),
    )
    val real = Drawdowns.growthPath(a.real)
    val nominal = Drawdowns.growthPath(a.nominal)
    val years = (0..a.real.size).map { (a.years.first - 1 + it).toDouble() }
    Section("Growth of 1, after and before inflation", Help.growth) {
        Chart(
            listOf(Line("After inflation", Palette.a, years.zip(real.toList())), Line("Before inflation", Palette.reference, years.zip(nominal.toList()), dashed = true)),
            formatY = { fmt(it, if (it < 10) 1 else 0) },
            logY = true,
            hover = years.indices.map { i ->
                HoverPoint(years[i], real[i], "End of ${years[i].toInt()}", {
                    TipBody(
                        TipGroup(
                            "1 at the end of ${years.first().toInt()} had grown to",
                            listOf(
                                TipRow("After inflation", fmt(real[i], 2), Palette.a, strong = true),
                                TipRow("Before inflation", fmt(nominal[i], 2), Palette.reference),
                            ),
                        ),
                        yearGroup(a, years[i].toInt()),
                    )
                }, Palette.a)
            },
            hoverAlong = true,
            hoverSizeKey = "fructus:growth",
        )
    }
    var peak = 1.0
    var peakAt = 0
    val highAt = IntArray(real.size)
    val under = real.mapIndexed { i, v -> if (v >= peak) { peak = v; peakAt = i }; highAt[i] = peakAt; v / peak - 1.0 }
    Section("How far below its high, each year", Help.underwater) {
        Chart(
            listOf(Line("", Palette.negative, years.zip(under))),
            formatY = { pct(it, 0) },
            zeroLine = true,
            hover = years.indices.map { i ->
                HoverPoint(years[i], under[i], "End of ${years[i].toInt()}", {
                    val atHigh = highAt[i] == i
                    TipBody(
                        TipGroup(
                            null,
                            listOfNotNull(
                                TipRow("Below its high", if (atHigh) "at a new high" else pct(under[i], 1), Palette.negative, strong = true),
                                TipRow("The high was set at the end of", "${years[highAt[i]].toInt()}").takeIf { !atHigh },
                                TipRow("Years below the high so far", "${i - highAt[i]}").takeIf { !atHigh },
                            ),
                        ),
                        yearGroup(a, years[i].toInt()),
                    )
                }, Palette.negative)
            },
            hoverAlong = true,
            hoverSizeKey = "fructus:underwater",
        )
    }
    Section("The deepest falls", Help.fallsTable) {
        Table(
            listOf("Peak", "Trough", "Fall", "Recovered", "Years below the high"),
            a.episodes.take(6).map { e ->
                listOf("${e.peakYear}", "${e.troughYear}", pct(e.depth, 0), e.recoveryYear?.toString() ?: "not yet", "${e.yearsUnderWater(a.years.last)}")
            },
        )
    }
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
        val ra = a0.real.slice(years)
        val rb = b0.real.slice(years)
        val ga = Drawdowns.growthPath(ra)
        val gb = Drawdowns.growthPath(rb)
        val xs = (0..ra.size).map { (years.first - 1 + it).toDouble() }
        val growA = fructus.analysis.Metrics.cagr(ra)
        val growB = fructus.analysis.Metrics.cagr(rb)
        val (lead, trail) = if (growA >= growB) a0.spec.name to b0.spec.name else b0.spec.name to a0.spec.name
        AnswerCard(
            "$lead grew ${pct(kotlin.math.abs(growA - growB))} a year more than $trail",
            "Growth after inflation (geometric mean) over ${years.first}–${years.last}, the years both cover.",
            Help.tilt,
            stats = listOf(
                Stat("${a0.spec.name}, growth after inflation", pct(growA), Palette.a),
                Stat("${b0.spec.name}, growth after inflation", pct(growB), Palette.b),
                Stat("${a0.spec.name}, deepest fall", pct(fructus.analysis.Metrics.maxDrawdown(ra), 0), Palette.a),
                Stat("${b0.spec.name}, deepest fall", pct(fructus.analysis.Metrics.maxDrawdown(rb), 0), Palette.b),
            ),
        )
        Section("Side by side", Help.metrics) {
            Table(
                listOf("", "Portfolio ${a0.spec.name}", "Portfolio ${b0.spec.name}"),
                run {
                    val ma = metrics(narrow(a0, years))
                    val mb = metrics(narrow(b0, years))
                    ma.indices.map { i -> listOf(ma[i].first, ma[i].second, mb.getOrNull(i)?.second ?: "") }
                },
            )
        }
        Section("Telltale: ${a0.spec.name} relative to ${b0.spec.name}", Help.telltale) {
            Chart(
                listOf(Line("", Palette.a, xs.zip(ga.indices.map { ga[it] / gb[it] }))),
                formatY = { fmt(it, 2) },
                rules = listOf(Rule("even", 1.0)),
                hover = xs.indices.map { i ->
                    val ratio = ga[i] / gb[i]
                    HoverPoint(xs[i], ratio, "End of ${xs[i].toInt()}", {
                        TipBody(
                            TipGroup(
                                "1 at the end of ${years.first - 1} had grown to, after inflation",
                                listOf(
                                    TipRow("Portfolio ${a0.spec.name}", fmt(ga[i], 2), Palette.a),
                                    TipRow("Portfolio ${b0.spec.name}", fmt(gb[i], 2), Palette.b),
                                ),
                            ),
                            TipGroup(
                                null,
                                listOf(
                                    TipRow("${a0.spec.name} ÷ ${b0.spec.name}", fmt(ratio, 2), strong = true),
                                    TipRow(
                                        "So far, ${if (ratio >= 1.0) a0.spec.name else b0.spec.name} is ahead by",
                                        pct(kotlin.math.abs(if (ratio >= 1.0) ratio - 1.0 else 1.0 / ratio - 1.0), 0),
                                    ),
                                ),
                            ),
                        )
                    }, Palette.a)
                },
                hoverAlong = true,
                hoverSizeKey = "fructus:telltale",
            )
        }
        val pa = narrow(a0, years).periods
        val pb = narrow(b0, years).periods
        if (pa.isNotEmpty() && pb.isNotEmpty()) {
            Section("The most each retirement could have withdrawn, by the year it started", Help.tiltRetirements) {
                Chart(
                    listOf(
                        Line("Portfolio ${a0.spec.name}", Palette.a, pa.map { it.startYear.toDouble() to it.maximumWithdrawalRate }),
                        Line("Portfolio ${b0.spec.name}", Palette.b, pb.map { it.startYear.toDouble() to it.maximumWithdrawalRate }),
                    ),
                    formatY = { pct(it, 1) },
                    hover = run {
                        val byYear = pb.associateBy { it.startYear }
                        pa.mapNotNull { p -> byYear[p.startYear]?.let { q -> p to q } }.map { (p, q) ->
                            HoverPoint(p.startYear.toDouble(), maxOf(p.maximumWithdrawalRate, q.maximumWithdrawalRate), "Retirement starting ${p.startYear}", {
                                val d = p.maximumWithdrawalRate - q.maximumWithdrawalRate
                                TipBody(
                                    TipGroup(
                                        "The most it could withdraw each year, ${p.startYear}–${p.endYear}",
                                        listOf(
                                            TipRow("Portfolio ${a0.spec.name}", pct(p.maximumWithdrawalRate), Palette.a, strong = d >= 0),
                                            TipRow("Portfolio ${b0.spec.name}", pct(q.maximumWithdrawalRate), Palette.b, strong = d < 0),
                                            TipRow("${if (d >= 0) a0.spec.name else b0.spec.name} could withdraw more by", pct(kotlin.math.abs(d))),
                                        ),
                                    ),
                                    TipGroup(
                                        "Growth a year after inflation, with nothing withdrawn",
                                        listOf(
                                            TipRow("Portfolio ${a0.spec.name}", pct(p.realCagr), Palette.a),
                                            TipRow("Portfolio ${b0.spec.name}", pct(q.realCagr), Palette.b),
                                        ),
                                    ),
                                )
                            })
                        }
                    },
                    hoverAlong = true,
                    hoverSizeKey = "fructus:tilt-retirements",
                )
            }
        }
    }
}

/** A bar of the retirements chart: what that retirement could withdraw, against SAFEMAX. */
private fun retirementPoint(p: fructus.analysis.PeriodResult, safemax: Double, color: Color) =
    HoverPoint(p.startYear.toDouble(), p.maximumWithdrawalRate, "Retirement starting ${p.startYear}", {
        val worst = p.maximumWithdrawalRate <= safemax
        TipBody(
            TipGroup(
                "${p.startYear}–${p.endYear}, after inflation",
                listOfNotNull(
                    TipRow("The most it could withdraw each year", pct(p.maximumWithdrawalRate), color, strong = true),
                    TipRow("Above SAFEMAX by", pct(p.maximumWithdrawalRate - safemax)).takeIf { !worst },
                    TipRow("Growth a year, nothing withdrawn", pct(p.realCagr)),
                ),
            ),
            note = "The worst retirement of all: its rate is SAFEMAX.".takeIf { worst },
        )
    }, color)

/** A step of the mix chart: the mix at that share, and what it would have allowed. */
private fun sweepPoint(pt: SweepPoint, a: Analysis, holdings: List<Holding>, chosenIds: Set<String>, name: (String) -> String): HoverPoint {
    val up = holdings.filter { it.id in chosenIds }
    val down = holdings.filterNot { it.id in chosenIds }
    val upTotal = up.sumOf { it.percent }
    val downTotal = down.sumOf { it.percent }
    val yours = pt.scaledPercent == a.currentScaledPercent
    return HoverPoint(pt.scaledPercent.toDouble(), pt.safemax, if (yours) "Your mix" else "${pt.scaledPercent}% in the chosen holdings", {
        TipBody(
            TipGroup(
                "The mix",
                holdings.mapNotNull { h ->
                    val w = if (h.id in chosenIds) h.percent / upTotal * pt.scaledPercent else h.percent / downTotal * (100 - pt.scaledPercent)
                    val i = a.spec.holdings.indexOfFirst { it.id == h.id }
                    if (w < 0.05) null else w to TipRow(name(h.id), FrontierModel.percentText(w / 100.0), Palette.holding(i))
                }.sortedByDescending { it.first }.map { it.second },
            ),
            TipGroup(
                "The most each year could have withdrawn",
                listOf(
                    TipRow("SAFEMAX (worst retirement)", pct(pt.safemax), Palette.a, strong = true),
                    TipRow("5th percentile", pct(pt.fifthPercentile), Palette.c),
                    TipRow("Median", pct(pt.median), Palette.b),
                ),
            ),
        )
    }, if (yours) Color(0xFF222222) else Palette.a)
}

/** That year's own returns, for a card on a chart by year. The first point, before any return, has none. */
private fun yearGroup(a: Analysis, year: Int): TipGroup? =
    if (year < a.real.firstYear || year > a.real.lastYear) null
    else TipGroup(
        "Return in $year",
        listOf(
            TipRow("After inflation", pct(a.real[year], 1)),
            TipRow("Before inflation", pct(a.nominal[year], 1)),
        ),
    )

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

/**
 * A chart or table under the answer, in a bar the reader can fold away, with the chip that opens
 * its explanation at the bar's right end.
 */
@Composable
internal fun Section(title: String, help: HelpTopic, initiallyExpanded: Boolean = true, content: @Composable () -> Unit) {
    Spacer(Modifier.height(InnerGap + 4.dp))
    Fold(title, help, initiallyExpanded) { content() }
}

@Composable
private fun Table(header: List<String>, rows: List<List<String>>) {
    Column(Modifier.widthIn(max = 900.dp)) {
        Row { header.forEachIndexed { i, h -> Text(h, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(if (i == 0) 2f else 1f).padding(4.dp)) } }
        HorizontalDivider()
        rows.forEachIndexed { n, r ->
            // Every other row tinted, so a row reads straight across; the same stripe as the frontier table.
            val stripe = if (n % 2 == 1) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f) else Color.Transparent
            Row(Modifier.background(stripe)) { r.forEachIndexed { i, c -> Text(c, modifier = Modifier.weight(if (i == 0) 2f else 1f).padding(4.dp)) } }
        }
    }
}
