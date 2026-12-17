package fructus.explorer

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import plusauri.ui.CollapsibleSection

/** Room between the page's numbered steps, and inside one. */
internal val StepGap = 24.dp
internal val InnerGap = 12.dp

/** Muted ink for notes and subtitles. */
@Composable
internal fun muted(): Color = MaterialTheme.colorScheme.onSurfaceVariant

/**
 * A numbered step of the page: a small numbered disc and a title. The numbers walk the reader from
 * the question to the answer, so they are quiet: they guide, they do not shout.
 */
@Composable
internal fun StepTitle(number: Int, title: String, trailing: @Composable () -> Unit = {}) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp)) {
            Box(contentAlignment = Alignment.Center) {
                Text("$number", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onPrimary, fontWeight = FontWeight.SemiBold)
            }
        }
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        trailing()
    }
    Spacer(Modifier.height(14.dp))
}

/**
 * The page's two views: the live analysis, which follows every control, and the studies and data,
 * which nothing on the page changes.
 */
enum class View(val label: String, val tip: String) {
    LIVE("Live analysis", "Pick a question and a portfolio; every figure follows your choices."),
    STUDIES("Studies and data", "How these figures compare with Bengen and Simba's spreadsheet, and every data series with its source and license. The same whatever you pick."),
}

/**
 * The switch between the two views: the kit's toggle row with a checkbox on the chosen one, set up
 * as [plusauri.ui.TwoOptionToggle] sets it up, plus each view's hover tip, which that wrapper does
 * not take.
 */
@Composable
internal fun ViewToggle(selected: View, onSelect: (View) -> Unit) {
    plusauri.ui.MultiButtonSelect(
        buttonSelections = View.entries.map { plusauri.ui.ButtonData(plusauri.ui.ButtonImage.Unicode(it.label)) to plusauri.ui.ToggleState.Deselected },
        selectedIndex = selected.ordinal,
        onSelectedIndexChange = { i -> if (i != selected.ordinal) onSelect(View.entries[i]) },
        tooltips = View.entries.map { it.tip },
        toolbarOnly = true,
        buttonSize = plusauri.ui.MultiButtonSelectDefaults.CompactHeight,
        widthMode = plusauri.ui.ToggleButtonWidth.Fit,
        labelTextStyle = MaterialTheme.typography.labelLarge,
        selectionMark = plusauri.ui.SelectionMark.CheckBox,
    )
}

/** A title for a block of the Studies and data view: no step number, since nothing there is a step. */
@Composable
internal fun TopicTitle(title: String, help: HelpTopic? = null) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        if (help != null) HelpChip(help)
    }
    Spacer(Modifier.height(14.dp))
}

/** The four questions as cards: the page's navigation, so it comes first. */
@Composable
internal fun QuestionCards(selected: Question, onSelect: (Question) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(InnerGap), modifier = Modifier.fillMaxWidth()) {
        Question.entries.forEach { q ->
            val on = q == selected
            val scheme = MaterialTheme.colorScheme
            Surface(
                onClick = { onSelect(q) },
                shape = RoundedCornerShape(12.dp),
                color = if (on) scheme.primaryContainer else Color.White,
                border = BorderStroke(if (on) 2.dp else 1.dp, if (on) scheme.primary else scheme.outlineVariant),
                shadowElevation = if (on) 2.dp else 0.dp,
                modifier = Modifier.weight(1f).heightIn(min = 76.dp),
            ) {
                Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(q.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = if (on) scheme.primary else scheme.onSurface)
                    Text(q.subtitle, style = MaterialTheme.typography.bodySmall, color = muted())
                }
            }
        }
    }
}

/**
 * A part of the page the reader can fold away: the kit's collapsible section, with the part's
 * help chip at the right end of its bar, so every bar carries its explanation in the same place.
 * [summary] is the bar's text, which says what is inside while it is folded.
 */
@Composable
internal fun Fold(
    summary: String,
    help: HelpTopic? = null,
    initiallyExpanded: Boolean = true,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    var open by remember { mutableStateOf(initiallyExpanded) }
    CollapsibleSection(
        header = summary,
        isExpanded = open,
        onToggle = { open = !open },
        modifier = modifier.fillMaxWidth(),
        headerTrailing = { if (help != null) HelpChip(help) },
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp)) { content() }
    }
}

/** A holding's color, filled: the key between an editor row, a legend and the charts. */
@Composable
internal fun Swatch(color: Color, size: androidx.compose.ui.unit.Dp = 12.dp) {
    Box(Modifier.size(size).background(color, RoundedCornerShape(3.dp)))
}

/** One figure of an answer: a small label over a large number. */
class Stat(val label: String, val value: String, val color: Color? = null)

/**
 * The answer to the question, as the page's focal point: a card holding the headline, one
 * sentence, the key figures as tiles, and [controls] that change the answer (what it is measured by).
 */
@Composable
internal fun AnswerCard(
    headline: String,
    sentence: String,
    help: HelpTopic,
    stats: List<Stat> = emptyList(),
    controls: (@Composable () -> Unit)? = null,
) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(14.dp),
        // White on the paper page: the theme sets no surfaceContainer tones, and Material's own are lavender.
        color = Color.White,
        border = BorderStroke(1.dp, scheme.outlineVariant),
        shadowElevation = 1.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(InnerGap)) {
            if (controls != null) controls()
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(InnerGap)) {
                Text(headline, style = MaterialTheme.typography.headlineMedium, color = Palette.a, fontWeight = FontWeight.SemiBold)
                HelpChip(help)
            }
            if (sentence.isNotEmpty()) Text(sentence, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.widthIn(max = 900.dp))
            if (stats.isNotEmpty()) Row(horizontalArrangement = Arrangement.spacedBy(InnerGap)) { stats.forEach { StatTile(it) } }
        }
    }
}

@Composable
internal fun StatTile(s: Stat) {
    val scheme = MaterialTheme.colorScheme
    Surface(shape = RoundedCornerShape(10.dp), color = scheme.primaryContainer.copy(alpha = 0.55f)) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp).widthIn(min = 120.dp)) {
            Text(s.label, style = MaterialTheme.typography.labelMedium, color = muted())
            Text(s.value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, color = s.color ?: scheme.onSurface)
        }
    }
}
