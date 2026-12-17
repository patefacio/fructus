package fructus.explorer

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import fructus.explorer.resources.Res
import fructus.explorer.resources.plusauri_logo
import fructus.explorer.resources.tutilis_logo
import org.jetbrains.compose.resources.painterResource

const val FRUCTUS_REPO_URL = "https://github.com/plusauri/fructus"

/** The study SAFEMAX and the 4% rule come from, credited in the footer whatever the question. */
private val BengenCredit: AnnotatedString = buildAnnotatedString {
    append("William P. Bengen, whose study found SAFEMAX and the 4% rule: ")
    withLink(
        LinkAnnotation.Url(
            "https://www.financialplanningassociation.org/sites/default/files/2021-04/MAR04%20Determining%20Withdrawal%20Rates%20Using%20Historical%20Data.pdf",
            TextLinkStyles(SpanStyle(color = Palette.a, textDecoration = TextDecoration.Underline)),
        ),
    ) { append("Determining Withdrawal Rates Using Historical Data") }
    append(", Journal of Financial Planning, October 1994.")
}

/** The spreadsheet whose calculations this page is checked against, credited beside Bengen. */
private val SimbaCredit: AnnotatedString = buildAnnotatedString {
    withLink(
        LinkAnnotation.Url(
            "https://www.bogleheads.org/wiki/Simba%27s_backtesting_spreadsheet",
            TextLinkStyles(SpanStyle(color = Palette.a, textDecoration = TextDecoration.Underline)),
        ),
    ) { append("Simba's backtesting spreadsheet") }
    append(", kept up by the Bogleheads community for years, whose results this page is checked against: ${grouped(SIMBA_FIGURES)} of them, every one matched.")
}

/** GitHub's own near-black, so the chip reads as GitHub at a glance. */
private val GitHubInk = Color(0xFF24292F)

/**
 * A pill that opens a page in a new tab, with an optional [mark] before its label. [dark] fills it,
 * for the link that should stand out (the code on GitHub).
 */
@Composable
internal fun LinkChip(label: String, url: String, tip: String, dark: Boolean = false, mark: (@Composable () -> Unit)? = null) {
    val uri = LocalUriHandler.current
    PillChip(label, tip, dark, mark) { uri.openUri(url) }
}

/** The pill [LinkChip] draws, for any action: a white pill with a primary label, or a dark one. */
@Composable
internal fun PillChip(label: String, tip: String, dark: Boolean = false, mark: (@Composable () -> Unit)? = null, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    HoverTooltip(tip) {
        Surface(
            onClick = onClick,
            shape = RoundedCornerShape(50),
            color = if (dark) GitHubInk else Color.White,
            border = if (dark) null else BorderStroke(1.dp, scheme.outlineVariant),
            modifier = Modifier.pointerHoverIcon(PointerIcon.Hand),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(start = if (mark != null) 10.dp else 14.dp, end = 14.dp, top = 6.dp, bottom = 6.dp),
            ) {
                mark?.invoke()
                Text(label, style = MaterialTheme.typography.labelLarge, color = if (dark) Color.White else scheme.primary)
            }
        }
    }
}

/**
 * GitHub's mark, drawn from its path (Octicons "mark-github", MIT) rather than set as a character:
 * no font on the web page carries a GitHub glyph, and an arrow character showed as an empty box.
 */
private val GitHubMark: ImageVector by lazy {
    ImageVector.Builder("GitHub", 16.dp, 16.dp, 16f, 16f).addPath(
        PathParser().parsePathString(
            "M8 0C3.58 0 0 3.58 0 8c0 3.54 2.29 6.53 5.47 7.59.4.07.55-.17.55-.38 0-.19-.01-.82-.01-1.49-2.01.37-2.53-.49-2.69-.94" +
                "-.09-.23-.48-.94-.82-1.13-.28-.15-.68-.52-.01-.53.63-.01 1.08.58 1.23.82.72 1.21 1.87.87 2.33.66.07-.52.28-.87.51-1.07" +
                "-1.78-.2-3.64-.89-3.64-3.95 0-.87.31-1.59.82-2.15-.08-.2-.36-1.02.08-2.12 0 0 .67-.21 2.2.82.64-.18 1.32-.27 2-.27" +
                ".68 0 1.36.09 2 .27 1.53-1.04 2.2-.82 2.2-.82.44 1.1.16 1.92.08 2.12.51.56.82 1.27.82 2.15 0 3.07-1.87 3.75-3.65 3.95" +
                ".29.25.54.73.54 1.48 0 1.07-.01 1.93-.01 2.2 0 .21.15.46.55.38A8.013 8.013 0 0016 8c0-4.42-3.58-8-8-8z",
        ).toNodes(),
        fill = SolidColor(Color.White),
    ).build()
}

@Composable
private fun Mark(painter: androidx.compose.ui.graphics.painter.Painter, size: androidx.compose.ui.unit.Dp = 22.dp) =
    Image(painter, contentDescription = null, modifier = Modifier.size(size))

/**
 * The repository's chip, in the title band and the footer: straight to the code. Plusauri's other
 * open-source projects are one click up, on the organization's page.
 */
@Composable
internal fun GitHubChip(label: String = "GitHub") = LinkChip(
    label, FRUCTUS_REPO_URL, "fructus on GitHub: the code and the data, free and open source (Apache 2.0), from Plusauri", dark = true,
    mark = { Mark(rememberVectorPainter(GitHubMark), 16.dp) },
)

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

/** A white card on the paper page, titled; the footer's and the comparison's. [overline] sits above the title, small. */
@Composable
internal fun PaperCard(title: String, modifier: Modifier = Modifier, overline: String? = null, titleColor: Color = Color.Unspecified, content: @Composable () -> Unit) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = Color.White,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            overline?.let { Text(it.uppercase(), style = MaterialTheme.typography.labelSmall, color = muted(), fontWeight = FontWeight.SemiBold) }
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = titleColor)
            content()
        }
    }
}

/** A line of a list, after a dot in the brand blue. */
@Composable
internal fun BulletLine(text: AnnotatedString, style: androidx.compose.ui.text.TextStyle = MaterialTheme.typography.bodySmall) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("•", color = Palette.a, style = style)
        Text(text, style = style)
    }
}

/**
 * The foot of the page: who the data comes from, with thanks, and where the explorer comes from,
 * with the way to the planner that replays a whole plan through the same years.
 */
@Composable
internal fun Footer(library: Library, portfolios: List<PortfolioSpec>) {
    val used = portfolios.flatMap { p -> p.holdings.mapNotNull { library[it.id] } } +
        listOfNotNull(library["us-cpi-u"], library["damodaran-us-treasury-bills"])
    // A bullet already says "this is a source", so the attribution's own "Data:" or "Source:" goes.
    val credits = used.map { it.attribution.removePrefix("Data: ").removePrefix("Source: ") }.filter { it.isNotEmpty() }.distinct()
    Row(horizontalArrangement = Arrangement.spacedBy(InnerGap), verticalAlignment = Alignment.Top, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.weight(1f)) {
            PaperCard("Credits") {
                Text("The yearly returns on this page come from these sources, with thanks to the people who publish them.", style = MaterialTheme.typography.bodyMedium, color = muted())
                credits.forEach { c -> BulletLine(linked(c)) }
                Text("And for the method, with thanks:", style = MaterialTheme.typography.bodyMedium, color = muted())
                BulletLine(BengenCredit)
                BulletLine(SimbaCredit)
                Text("Every series, with its license and source, is listed on the Studies and data tab.", style = MaterialTheme.typography.bodySmall, color = muted())
            }
        }
        Column(Modifier.weight(1f)) {
            PaperCard("Replay your whole plan") {
                Text(
                    "This explorer shows a portfolio's history. Tutilis replays a whole household plan through these same years, with its taxes, income and spending.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    LinkChip("Tutilis", TUTILIS_URL, "Tutilis, by Plusauri: the household financial planner that shows its work", mark = { Mark(painterResource(Res.drawable.tutilis_logo)) })
                    LinkChip("Learning Center", "$TUTILIS_URL/learn", "Free lessons from Plusauri, each with a plan you can open", mark = { Mark(painterResource(Res.drawable.plusauri_logo)) })
                }
                Text(
                    "The explorer is part of fructus, free and open source under the Apache 2.0 license.",
                    style = MaterialTheme.typography.bodySmall,
                    color = muted(),
                )
                GitHubChip("fructus on GitHub")
            }
        }
    }
}
