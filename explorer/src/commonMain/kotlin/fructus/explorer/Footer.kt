package fructus.explorer

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.dp
import plusauri.ui.HoverTooltip

const val FRUCTUS_REPO_URL = "https://github.com/patefacio/fructus"

/** The Plusauri pages the footer points to: the planner, what it does, the free lessons, the download. */
private val PlusauriLinks = listOf(
    Triple("Tutilis", TUTILIS_URL, "The household financial planner that shows its work"),
    Triple("Features", "$TUTILIS_URL/features", "What the planner does"),
    Triple("Learning Center", "$TUTILIS_URL/learn", "Free lessons, each with a plan you can open"),
    Triple("Download", "$TUTILIS_URL/download", "Try it on your own computer"),
)

/** GitHub's own near-black, so the chip reads as GitHub at a glance. */
private val GitHubInk = Color(0xFF24292F)

/**
 * A pill that opens a page in a new tab. [dark] fills it, for the one link that should stand out
 * (the code on GitHub); the rest are outlined.
 */
@Composable
internal fun LinkChip(label: String, url: String, tip: String, dark: Boolean = false) {
    val uri = LocalUriHandler.current
    val scheme = MaterialTheme.colorScheme
    HoverTooltip(tip) {
        Surface(
            onClick = { uri.openUri(url) },
            shape = RoundedCornerShape(50),
            color = if (dark) GitHubInk else Color.White,
            border = if (dark) null else BorderStroke(1.dp, scheme.outlineVariant),
            modifier = Modifier.pointerHoverIcon(PointerIcon.Hand),
        ) {
            Text(
                label,
                style = MaterialTheme.typography.labelLarge,
                color = if (dark) Color.White else scheme.primary,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
            )
        }
    }
}

/** The repository's chip, for the page's title band. */
@Composable
internal fun GitHubChip() = LinkChip("GitHub ↗", FRUCTUS_REPO_URL, "fructus on GitHub: the code and the data, free and open source (Apache 2.0)", dark = true)

/** Any web address in [text] made a link, so a source's own page opens with a click. */
private fun linked(text: String): AnnotatedString = buildAnnotatedString {
    val style = TextLinkStyles(SpanStyle(color = Palette.a, textDecoration = TextDecoration.Underline))
    var at = 0
    for (m in Regex("""https?://\S+""").findAll(text)) {
        append(text.substring(at, m.range.first))
        val url = m.value.trimEnd('.', ',', ')')
        withLink(LinkAnnotation.Url(url, style)) { append(url) }
        at = m.range.first + url.length
    }
    append(text.substring(at))
}

@Composable
private fun FooterCard(title: String, content: @Composable () -> Unit) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = Color.White,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            content()
        }
    }
}

/**
 * The foot of the page: who the data comes from, with thanks, and where the explorer comes from,
 * with the way to the planner that replays a whole plan through the same years.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun Footer(library: Library, portfolios: List<PortfolioSpec>) {
    val used = portfolios.flatMap { p -> p.holdings.mapNotNull { library[it.id] } } +
        listOfNotNull(library["us-cpi-u"], library["damodaran-us-treasury-bills"])
    // A bullet already says "this is a source", so the attribution's own "Data:" or "Source:" goes.
    val credits = used.map { it.attribution.removePrefix("Data: ").removePrefix("Source: ") }.filter { it.isNotEmpty() }.distinct()
    Row(horizontalArrangement = Arrangement.spacedBy(InnerGap), verticalAlignment = Alignment.Top, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.weight(1f)) {
            FooterCard("Credits") {
                Text("The yearly returns on this page come from these sources, with thanks to the people who publish them.", style = MaterialTheme.typography.bodyMedium, color = muted())
                credits.forEach { c ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("•", color = Palette.a)
                        Text(linked(c), style = MaterialTheme.typography.bodySmall)
                    }
                }
                Text("Every series, with its license and source, is listed under Data sources above.", style = MaterialTheme.typography.bodySmall, color = muted())
            }
        }
        Column(Modifier.weight(1f)) {
            FooterCard("Replay your whole plan") {
                Text(
                    "This explorer shows a portfolio's history. Tutilis, from Plusauri, replays a whole household plan through these same years, with its taxes, income and spending.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    PlusauriLinks.forEach { (label, url, tip) -> LinkChip(label, url, tip) }
                }
                Text(
                    "The explorer is part of fructus, free and open source under the Apache 2.0 license.",
                    style = MaterialTheme.typography.bodySmall,
                    color = muted(),
                )
                LinkChip("fructus on GitHub ↗", FRUCTUS_REPO_URL, "The code and the data", dark = true)
            }
        }
    }
}
