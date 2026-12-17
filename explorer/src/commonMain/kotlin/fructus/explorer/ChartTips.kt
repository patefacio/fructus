package fructus.explorer

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import plusauri.ui.CopyIconButton

/** One line of a hover card's table: a label, its figure, and the swatch of what it names. */
class TipRow(val label: String, val value: String, val color: Color? = null, val strong: Boolean = false)

/** A block of rows under an optional small heading, ruled off from the block above. */
class TipGroup(val heading: String?, val rows: List<TipRow>)

/** What a chart point's card shows under its title. */
class TipBody(val groups: List<TipGroup>, val note: String? = null) {
    /** Null groups are left out, for a block that some points have and others do not. */
    constructor(vararg groups: TipGroup?, note: String? = null) : this(groups.filterNotNull(), note)

    /** The card as plain text, for the copy button: one "label: value" per line. */
    fun plain(title: String): String = buildString {
        append(title)
        for (g in groups) {
            append("\n")
            g.heading?.let { append("\n").append(it) }
            for (r in g.rows) append("\n").append(r.label).append(": ").append(r.value)
        }
        note?.let { append("\n\n").append(it) }
    }
}

/**
 * The body of every chart's hover card: the title with its swatch and a copy button, then each
 * group as a two-column table, labels left and figures right-aligned, so the eye runs down the
 * figures. Shaped like the kit's [plusauri.ui.CopyableTooltipBody], whose plain paragraph it
 * replaces for cards that carry figures.
 */
@Composable
fun ChartTipBody(title: String, body: TipBody, accent: Color? = null) {
    val ink = LocalContentColor.current
    val soft = ink.copy(alpha = 0.68f)
    SelectionContainer {
        Column(Modifier.widthIn(min = 240.dp).padding(start = 12.dp, top = 6.dp, end = 6.dp, bottom = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (accent != null) {
                    Box(Modifier.size(10.dp).background(accent, RoundedCornerShape(3.dp)))
                    Spacer(Modifier.width(8.dp))
                }
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                CopyIconButton(textToCopy = { body.plain(title) })
            }
            body.groups.forEachIndexed { i, g ->
                if (i > 0) HorizontalDivider(Modifier.padding(top = 6.dp, end = 6.dp), color = ink.copy(alpha = 0.12f))
                Column(Modifier.padding(top = 6.dp, end = 6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    g.heading?.let {
                        Text(it, style = MaterialTheme.typography.labelSmall, color = soft, modifier = Modifier.padding(bottom = 1.dp))
                    }
                    for (r in g.rows) TipRowView(r, soft)
                }
            }
            body.note?.let {
                Spacer(Modifier.height(8.dp))
                Text(it, style = MaterialTheme.typography.bodySmall, color = soft, modifier = Modifier.padding(end = 6.dp))
            }
        }
    }
}

@Composable
private fun TipRowView(r: TipRow, soft: Color) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        if (r.color != null) {
            Box(Modifier.size(8.dp).background(r.color, RoundedCornerShape(2.dp)))
            Spacer(Modifier.width(6.dp))
        }
        Text(
            r.label,
            style = MaterialTheme.typography.bodySmall,
            color = if (r.strong) LocalContentColor.current else soft,
            modifier = Modifier.weight(1f).padding(end = 12.dp),
        )
        Text(
            r.value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (r.strong) FontWeight.Bold else FontWeight.SemiBold,
            textAlign = TextAlign.End,
        )
    }
}
