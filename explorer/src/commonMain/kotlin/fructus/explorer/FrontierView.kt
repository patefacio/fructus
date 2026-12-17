package fructus.explorer

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import fructus.analysis.FrontierPoint
import plusauri.ui.ButtonData
import plusauri.ui.ButtonImage
import plusauri.ui.LabeledField
import plusauri.ui.MultiButtonSelect
import plusauri.ui.MultiButtonSelectDefaults
import plusauri.ui.ToggleButtonWidth
import plusauri.ui.ToggleState

/** "Was there a better mix?": the historical efficient frontier of the holdings listed, and how far it moves with the years. */
@Composable
internal fun FrontierQuestion(a: Analysis, settings: Settings, library: Library, initialReward: Reward = Reward.GROWTH, initialTarget: Target = Target.PER_RISK) {
    var reward by remember { mutableStateOf(initialReward) }
    var risk by remember { mutableStateOf(Risk.SWINGS) }
    var target by remember { mutableStateOf(initialTarget) }
    val outcome = remember(a, settings, reward, risk) { FrontierModel.of(a, settings, library, reward, risk) }

    // What the answer is measured by changes the answer, so it sits in the answer's card.
    val measures: @Composable () -> Unit = {
        Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Text("Measured by", style = MaterialTheme.typography.labelLarge, color = muted(), modifier = Modifier.padding(top = 6.dp))
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                LabeledField("Reward") { PickOne(Reward.entries.map { it.label }, reward.ordinal) { reward = Reward.entries[it] } }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    LabeledField("Risk") { PickOne(Risk.entries.map { it.label }, risk.ordinal) { risk = Risk.entries[it] } }
                    HelpChip(Help.frontierMeasures)
                }
            }
        }
    }
    when (outcome) {
        is FrontierModel.Problem -> {
            measures()
            Text(outcome.message, color = Palette.negative)
        }
        is FrontierModel.Ok -> FrontierResultView(outcome.result, library, target, measures) { target = it }
    }
}

@Composable
private fun PickOne(labels: List<String>, selected: Int, tooltips: List<String>? = null, onSelect: (Int) -> Unit) {
    MultiButtonSelect(
        tooltips = tooltips,
        buttonSelections = labels.map { ButtonData(ButtonImage.Unicode(it)) to ToggleState.Deselected },
        selectedIndex = selected,
        onSelectedIndexChange = onSelect,
        toolbarOnly = true,
        widthMode = ToggleButtonWidth.Fit,
        buttonSize = MultiButtonSelectDefaults.CompactHeight,
        labelTextStyle = MaterialTheme.typography.labelSmall,
    )
}

@Composable
private fun FrontierResultView(f: FrontierResult, library: Library, target: Target, measures: @Composable () -> Unit, onTarget: (Target) -> Unit) {
    fun name(i: Int) = FrontierModel.shortName(f.ids[i], library)
    val best = f.best(Target.AT_YOUR_RISK)
    val better = best != null && best.reward > f.yours.reward + 0.00005
    val span = "${f.years.first}–${f.years.last}"
    val bestPerRisk = f.best(Target.PER_RISK)
    AnswerCard(
        if (better) "A better mix: ${pct(best!!.reward)} against your ${pct(f.yours.reward)}" else "Your mix was on the frontier",
        buildString {
            append("Your mix ${f.reward.did(f.yours.reward)} over $span, with ${f.risk.phrase} of ${pct(f.yours.risk)}. ")
            if (better) append("The best of ${f.cloud.size} mixes with no more ${f.risk.phrase}: ${FrontierModel.describe(best!!.weights, f.ids, library)}.")
            else append("None of ${f.cloud.size} mixes did better without more ${f.risk.phrase}.")
            f.narrowedFrom?.let { append(" A holding at 0% covers fewer years, so the frontier uses $span, not ${it.first}–${it.last}.") }
        },
        Help.frontier,
        stats = listOfNotNull(
            Stat("Yours, ${f.reward.short}", pct(f.yours.reward)),
            best?.takeIf { better }?.let { Stat("Best at your risk", pct(it.reward), Palette.c) },
            Stat("Yours, per unit of risk", perRisk(f.yours)),
            bestPerRisk?.let { Stat("Best per unit of risk", perRisk(it), Palette.negative) },
        ),
        controls = measures,
    )

    Section("Every mix of your holdings, $span", Help.frontierChart) { FrontierChart(f, library, target, better, best) }
    Section("How the best mix moves with the years you look at", Help.frontierSwing) { FrontierTable(f, library, target, onTarget) }
}

@Composable
private fun FrontierChart(f: FrontierResult, library: Library, target: Target, better: Boolean, best: FrontierPoint?) {
    fun name(i: Int) = FrontierModel.shortName(f.ids[i], library)
    // The table's own best gets a dot too, so its rows and the chart point at the same mix.
    val tableBest = f.best(target)?.takeIf { target != Target.AT_YOUR_RISK }
    fun card(p: FrontierPoint): () -> TipBody = {
        val g = f.growth(p.weights)
        TipBody(
            TipGroup(
                "The mix",
                f.ids.indices.sortedByDescending { p.weights[it] }.filter { p.weights[it] >= 0.0005 }
                    .map { TipRow(name(it), FrontierModel.percentText(p.weights[it]), Palette.holding(it)) },
            ),
            TipGroup(
                "Growth a year, geometric mean",
                listOf(
                    TipRow("After inflation", pct(g.real), strong = f.reward == Reward.GROWTH),
                    TipRow("Before inflation", pct(g.nominal)),
                    TipRow("Inflation", pct(g.inflation)),
                ),
            ),
            TipGroup(
                "Reward and risk, after inflation",
                listOfNotNull(
                    TipRow("SAFEMAX", pct(p.reward), strong = true).takeIf { f.reward == Reward.SAFEMAX },
                    TipRow("Average year (arithmetic mean)", pct(g.averageReal), strong = f.reward == Reward.AVERAGE),
                    TipRow(f.risk.phrase.replaceFirstChar { it.uppercase() }, pct(p.risk), strong = true),
                    TipRow("${f.reward.short.replaceFirstChar { it.uppercase() }} per unit of risk", perRisk(p)),
                ),
            ),
        )
    }
    val hover = buildList {
        f.cloud.forEach { add(HoverPoint(it.risk, it.reward, "A mix", card(it))) }
        f.efficient.forEach { add(HoverPoint(it.risk, it.reward, "An efficient mix", card(it), Palette.a, priority = 1)) }
        f.alone.forEachIndexed { i, p -> add(HoverPoint(p.risk, p.reward, "${name(i)} alone", card(p), Palette.holding(i), priority = 2)) }
        tableBest?.let { add(HoverPoint(it.risk, it.reward, target.title, card(it), Palette.negative, priority = 3)) }
        best?.takeIf { better }?.let { add(HoverPoint(it.risk, it.reward, "Best at your risk", card(it), Palette.c, priority = 3)) }
        add(HoverPoint(f.yours.risk, f.yours.reward, "Your mix", card(f.yours), Color(0xFF222222), priority = 4))
    }
    Chart(
        lines = listOf(
            Line("Every mix tried", Color(0x5C8A8A8A), f.cloud.map { it.risk to it.reward }, dotsOnly = true),
            Line("The efficient mixes", Palette.a, f.efficient.map { it.risk to it.reward }),
        ),
        formatY = { pct(it, 1) },
        formatX = { pct(it, 1) },
        hover = hover,
        hoverSizeKey = "fructus:frontier",
        // Room for the card's eleven rows inside the plot.
        height = 340.dp,
        dots = f.alone.mapIndexed { i, p -> Dot(name(i), p.risk, p.reward, Palette.holding(i)) } +
            listOfNotNull(
                // Red, a color no holding uses, so it never reads as one of them.
                tableBest?.let { Dot(target.title, it.risk, it.reward, Palette.negative, large = true, labelAbove = true) },
                best?.takeIf { better }?.let { Dot("Best at your risk", it.risk, it.reward, Palette.c, large = true, labelAbove = true) },
                Dot("Your mix", f.yours.risk, f.yours.reward, Color(0xFF222222), large = true),
            ),
    )
    Text("Across: ${f.risk.phrase}, after inflation. Up: ${f.reward.label.replaceFirstChar { it.lowercase() }.replace("sAFEMAX", "SAFEMAX")}. Point at any dot to see its mix.", style = MaterialTheme.typography.bodySmall, color = muted(), modifier = Modifier.padding(start = 56.dp))
}

@Composable
private fun FrontierTable(f: FrontierResult, library: Library, target: Target, onTarget: (Target) -> Unit) {
    fun name(i: Int) = FrontierModel.shortName(f.ids[i], library)
    LabeledField("Best") { PickOne(Target.entries.map { it.label }, target.ordinal, Target.entries.map { it.tip }) { onTarget(Target.entries[it]) } }
    Spacer(Modifier.height(6.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp), modifier = Modifier.padding(bottom = 6.dp)) {
        f.ids.indices.forEach { i ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Swatch(Palette.holding(i))
                Spacer(Modifier.width(6.dp))
                Text(name(i), style = MaterialTheme.typography.bodySmall)
            }
        }
    }
    // Each mix by both figures, its reward and its reward per unit of risk, so yours compares like
    // for like with the best. The figure the chosen best ranks on is bold.
    val ranksOnRatio = target == Target.PER_RISK
    val rewardTitle = f.reward.short
    Column(Modifier.widthIn(max = 1100.dp)) {
        Row(verticalAlignment = Alignment.Bottom) {
            listOf(
                Triple("Years", 1.9f, false),
                Triple("Yours, $rewardTitle", 1f, !ranksOnRatio),
                Triple("Yours, per unit of risk", 1f, ranksOnRatio),
                // The Best choice above names which best these are.
                Triple("Best, $rewardTitle", 1.1f, !ranksOnRatio),
                Triple("Best, per unit of risk", 1.1f, ranksOnRatio),
                Triple("The best mix", 3.2f, false),
            ).forEach { (h, w, ranked) ->
                Text(h, fontWeight = FontWeight.SemiBold, color = if (ranked) Palette.a else Color.Unspecified, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(w).padding(4.dp))
            }
        }
        HorizontalDivider()
        f.windows.forEachIndexed { r, row ->
            // Every other row tinted, so a long row reads straight across.
            val stripe = if (r % 2 == 1) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f) else Color.Transparent
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.background(stripe)) {
                val rowBest = row.best(target)
                @Composable fun cell(text: String, w: Float, ranked: Boolean) =
                    Text(text, fontWeight = if (ranked) FontWeight.SemiBold else null, modifier = Modifier.weight(w).padding(4.dp))
                cell(row.label, 1.9f, false)
                cell(pct(row.yours.reward), 1f, !ranksOnRatio)
                cell(perRisk(row.yours), 1f, ranksOnRatio)
                cell(rowBest?.let { pct(it.reward) } ?: "—", 1.1f, !ranksOnRatio)
                cell(rowBest?.let { perRisk(it) } ?: "—", 1.1f, ranksOnRatio)
                Column(Modifier.weight(3.2f).padding(4.dp)) {
                    rowBest?.let { MixBar(it) }
                    Text(rowBest?.let { FrontierModel.describe(it.weights, f.ids, library) } ?: "No mix was as safe as yours.", style = MaterialTheme.typography.bodySmall, color = muted())
                }
            }
        }
    }
}

/** A mix as one bar, each holding's share in its color. */
@Composable
private fun MixBar(p: FrontierPoint) {
    Row(Modifier.fillMaxWidth().height(12.dp)) {
        p.weights.forEachIndexed { i, w -> if (w > 0.0) Box(Modifier.weight(w.toFloat()).fillMaxHeight().background(Palette.holding(i))) }
    }
}
