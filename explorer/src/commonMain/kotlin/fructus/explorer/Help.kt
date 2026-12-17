package fructus.explorer

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import plusauri.ui.FadingScrollColumn
import plusauri.ui.InfoChip
import plusauri.ui.InfoChipKind
import plusauri.ui.ResizableDialog

/** One piece of a help page. */
sealed interface HelpBlock {
    data class Para(val text: String) : HelpBlock
    data class Steps(val items: List<String>) : HelpBlock
    data class Bullets(val items: List<String>) : HelpBlock
    data class Heading(val text: String) : HelpBlock
    data class Grid(val header: List<String>, val rows: List<List<String>>) : HelpBlock
}

/** A help page: what a part of the explorer shows and how it is worked out. */
class HelpTopic(val chip: String, val title: String, val blocks: List<HelpBlock>)

/**
 * The explanation behind a part of the page, kept out of the way: a chip beside the part's title
 * that opens the page in a modal when clicked.
 */
@Composable
fun HelpChip(topic: HelpTopic, modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    InfoChip(
        text = AnnotatedString(topic.chip),
        kind = InfoChipKind.Detail,
        modifier = modifier.pointerHoverIcon(PointerIcon.Hand).clickable { open = true },
    )
    if (open) HelpDialog(topic) { open = false }
}

@Composable
fun HelpDialog(topic: HelpTopic, onDismiss: () -> Unit) {
    ResizableDialog(title = topic.title, onDismiss = onDismiss, closeLabel = "Close", defaultWidth = 680.dp) {
        FadingScrollColumn(Modifier.weight(1f, fill = false), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            for (b in topic.blocks) HelpBlockView(b)
        }
    }
}

@Composable
private fun HelpBlockView(b: HelpBlock) {
    val body = MaterialTheme.typography.bodyMedium
    when (b) {
        is HelpBlock.Para -> Text(b.text, style = body)
        is HelpBlock.Heading -> Text(b.text, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 4.dp))
        is HelpBlock.Steps -> Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            b.items.forEachIndexed { i, s -> Row { Text("${i + 1}.", style = body, modifier = Modifier.width(24.dp)); Text(s, style = body) } }
        }
        is HelpBlock.Bullets -> Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            b.items.forEach { s -> Row { Text("•", style = body, modifier = Modifier.width(16.dp)); Text(s, style = body) } }
        }
        is HelpBlock.Grid -> Column {
            Row { b.header.forEachIndexed { i, h -> Text(h, style = body, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(if (i == 0) 1f else 2f).padding(4.dp)) } }
            HorizontalDivider()
            for (r in b.rows) Row { r.forEachIndexed { i, c -> Text(c, style = body, modifier = Modifier.weight(if (i == 0) 1f else 2f).padding(4.dp)) } }
        }
    }
}

/** Every help page in the explorer. Plain sentences; the figures on the page itself are the user's. */
object Help {
    private fun p(t: String) = HelpBlock.Para(t)
    private fun h(t: String) = HelpBlock.Heading(t)
    private fun steps(vararg s: String) = HelpBlock.Steps(s.toList())
    private fun bullets(vararg s: String) = HelpBlock.Bullets(s.toList())

    val about = HelpTopic(
        "About", "About the explorer",
        listOf(
            p("The explorer asks how a portfolio would have done over the past century, using each year's published returns. Pick the holdings and their weights, then choose a question."),
            p("A withdrawal here is a fixed amount that rises with inflation each year, set as a share of the starting balance. A 4% withdrawal from $1,000,000 is $40,000 in the first year, then $40,000 adjusted for each year's inflation."),
            p("Every figure is after inflation unless it says otherwise, using the US Consumer Price Index."),
            p("The returns are annual. A fall that recovered within a calendar year does not show, so the real experience of living through a crash was usually worse than these figures."),
            p("The web page carries only series that may be shared publicly. The desktop explorer also reads series you have imported yourself, marked \"your data\"."),
            p("History is one path among many that could have happened. It shows what a mix has been through, not what it will do."),
        ),
    )

    val settings = HelpTopic(
        "About these settings", "The settings",
        listOf(
            h("Retirement years"),
            p("How long each retirement lasts. A retirement \"lasts\" when the money runs out no sooner than its final year. Bengen's classic study used 30 years."),
            h("From and To"),
            p("Limit the history to these years. Left blank, the explorer uses every year all your holdings and the inflation series share."),
            h("Withdraw at the start of each year, or the end"),
            p("When each year's withdrawal comes out. Taking it at the start means that money never earns the year's return, which is the more cautious choice. Taking it at the end gives slightly higher rates."),
        ),
    )

    val portfolio = HelpTopic(
        "About the portfolio", "The portfolio",
        listOf(
            h("Holdings"),
            p("Each row is one series of yearly returns: an index, a fund, or a research portfolio. The list is grouped by kind: stocks, bonds, cash and real assets."),
            h("Weight"),
            p("The share of the portfolio in this holding. The weights must add up to 100%. When they do not, Scale to 100% keeps their proportions and scales them to 100%."),
            h("Yearly cost"),
            p("An expense ratio or fee, taken from this holding's return every year: the year's return less the cost. It applies only to its own holding."),
            p("Use it on index series, which have no costs, to model a fund that tracks the index or an advisory fee. Leave it blank on series that are already the returns of a real fund, which are net of its costs, or the cost is counted twice."),
            h("Rebalance"),
            p("Yearly puts the weights back to their targets at the start of each year. Never lets each holding grow on its own from the first year, so the mix drifts toward whatever grew fastest."),
        ),
    )

    val comparisons = HelpTopic(
        "Where these come from", "Bengen and Simba's spreadsheet",
        listOf(
            p("William Bengen's 1994 study, \"Determining Withdrawal Rates Using Historical Data\" (Journal of Financial Planning), found that half stocks and half intermediate Treasuries would have sustained 4.15% of the starting balance, rising with inflation, through every 30-year retirement from 1926. His examples and later charts withdraw at the end of each year. His 2025 book, A Richer Retirement, raises the figure to 4.7% with more asset classes."),
            p("The figures here are found as How it's found describes, from the series under Data sources: the S&P 500 and the 10-year bond from Damodaran's table, the 5-year Treasury rebuilt from Federal Reserve yields, and CPI-U for inflation. They are computed when the page loads, so they move only when the data does."),
            p("Simba's backtesting spreadsheet is a free workbook maintained by the Bogleheads community, with about 120 spliced series of yearly returns from 1871. fructus rebuilds its calculations, not its data: SimbaCheckTest, in the fructus repository, reads a copy of the workbook (Rev25c) and recomputes every result on its Analyze_Series and Compare_Portfolios tabs: 4,441 figures, every one agreeing to about 4e-15. The 24 left out are beta, alpha and two internal rates of return, which the spreadsheet defines its own way."),
            p("The cross-check and the reader for your own copy are described in the fructus README: https://github.com/plusauri/fructus"),
        ),
    )

    val safemax = HelpTopic(
        "How it's found", "How SAFEMAX is found",
        listOf(
            p("SAFEMAX is the highest withdrawal rate that would have lasted through every retirement in the history. It comes from William Bengen's 1994 study."),
            steps(
                "Find the years all your holdings and the inflation series cover.",
                "For each year, combine the holdings' returns by their weights, after subtracting each holding's yearly cost. With yearly rebalancing, the weights are reset at the start of each year.",
                "Take out that year's inflation: (1 + return) ÷ (1 + inflation) − 1.",
                "Cut the history into every retirement of the chosen length: the first starts in the first year, the next a year later, and so on to the last one that fits.",
                "For each retirement, find the most it could have paid: the yearly withdrawal, rising with inflation, that leaves exactly nothing after its final year.",
                "SAFEMAX is the lowest of those. The year shown is when that worst retirement began.",
            ),
            p("Bengen withdraws at the end of each year, after a year of returns; this page starts at the start of each year, as Simba's spreadsheet does, which reads a little lower for the same mix. Change it under Years and retirements."),
            p("The 5th percentile is a rate that 95% of the retirements would have sustained. Some studies use it as the \"safe\" rate, since SAFEMAX rests on a single worst case. The median is the rate half of them would have sustained."),
        ),
    )

    val mix = HelpTopic(
        "How it's made", "What if you had held more or less?",
        listOf(
            p("The chart repeats the SAFEMAX calculation for different mixes of your own holdings, from 0% to 100% in the ones you choose, in steps of 10."),
            p("Choose under Scale up which holdings grow. They rise together, keeping their proportions to each other, and the rest shrink together the same way. With S&P 500 chosen in a 65/20/15 mix, the 10-year Treasury and gold keep their 20 to 15 ratio as they shrink."),
            p("At least one holding must grow and at least one must shrink, or there is nothing to compare, so the control will not let you choose none or all of them."),
            p("The dashed line marks your current mix. Your portfolio's own figures above the chart do not depend on this choice."),
            bullets(
                "SAFEMAX: the worst retirement at each mix.",
                "5th percentile: a rate 95% of retirements would have sustained.",
                "Median: a rate half of them would have sustained.",
            ),
        ),
    )

    val retirements = HelpTopic(
        "How to read it", "Every retirement by the year it started",
        listOf(
            p("Each bar is one retirement, placed at the year it began. Its height is the most it could have withdrawn each year, rising with inflation, and still lasted to its final year."),
            p("The red line is SAFEMAX, the lowest bar. Look for runs of low bars: they show which starting years were hard, usually those just before a long fall or a stretch of high inflation."),
        ),
    )

    val falls = HelpTopic(
        "How falls are found", "Could I have stood it?",
        listOf(
            p("This question follows one dollar invested at the start of the history through every year, with no withdrawals, and asks how bad the falls along the way were."),
            steps(
                "Build the portfolio's yearly returns after inflation, as for SAFEMAX.",
                "Grow one dollar through them, year by year.",
                "A fall starts at the last year-end at a new high. Its trough is the lowest year-end before the dollar is back at that high, and it recovers at the first year-end at or above it.",
                "The falls are sorted deepest first. The headline is the deepest.",
            ),
            h("Keep in mind"),
            bullets(
                "Only year-ends are seen. A crash that recovered within the year does not show, and the worst point of a crash rarely falls on December 31.",
                "Everything is after inflation. Falling prices in the early 1930s made the Depression milder in real terms than in dollars; rising prices in the 1970s made that decade worse.",
            ),
        ),
    )

    val growth = HelpTopic(
        "How to read it", "Growth of 1",
        listOf(
            p("What one dollar invested at the start became, year by year. The solid line is after inflation, the dashed line before it. The gap between them is inflation."),
            p("The scale is logarithmic: each step up the axis is the same multiple, not the same amount. So equal slopes are equal rates of growth, and a 30% fall looks the same size in 1931 as in 2008. On an ordinary scale, everything before about 1980 would be a flat line near zero."),
        ),
    )

    val underwater = HelpTopic(
        "How to read it", "How far below its high, each year",
        listOf(
            p("For each year-end, how far the portfolio stood below its highest level so far, after inflation. It is 0% at a new high and negative while below one."),
            p("The depth of each dip is how much was lost. Its width is how long the wait to get back was, which many people find harder to bear than the loss itself."),
        ),
    )

    val fallsTable = HelpTopic(
        "What the columns mean", "The deepest falls",
        listOf(
            HelpBlock.Grid(
                listOf("Column", "Meaning"),
                listOf(
                    listOf("Peak", "The last year-end at the high before the fall."),
                    listOf("Trough", "The lowest year-end of the fall."),
                    listOf("Fall", "From the peak to the trough, after inflation."),
                    listOf("Recovered", "The first year-end back at or above the peak, or \"not yet\"."),
                    listOf("Years below the high", "From the peak to the recovery: how long the wait was."),
                ),
            ),
        ),
    )

    val tilt = HelpTopic(
        "How they're compared", "Does my tilt matter?",
        listOf(
            p("A tilt is a lean toward something: small companies, value stocks, gold, longer bonds. This question sets two portfolios side by side so you can see whether the lean changed anything that matters to you."),
            p("Both are measured over the years both cover, so neither gets a head start, and with the same settings and the same inflation series."),
            p("Differences that come from one or two periods, such as one decade when small companies did very well, are worth noticing in the telltale chart: a tilt that helped only once is weaker evidence than one that helped steadily."),
        ),
    )

    val metrics = HelpTopic(
        "What these measure", "The figures compared",
        listOf(
            HelpBlock.Grid(
                listOf("Figure", "What it measures"),
                listOf(
                    listOf("Years", "The span both portfolios are measured over."),
                    listOf("Growth rate per year, real, geometric mean", "The steady yearly rate that would have grown the same amount, after inflation: the geometric mean of the yearly returns, also called the compound annual growth rate. It is lower than the arithmetic mean (the plain average year) by roughly half the variance."),
                    listOf("Growth rate per year, nominal, geometric mean", "The same, before inflation."),
                    listOf("Standard deviation", "How much the yearly returns varied around their average: the usual measure of volatility."),
                    listOf("Deepest drawdown, real", "The largest fall from a year-end high to a later low, after inflation."),
                    listOf("Ulcer index, real", "The typical depth of time spent below a previous high: the root mean square of every year's distance below its high. It counts both how deep falls were and how long they lasted."),
                    listOf("Sharpe ratio", "The average return above Treasury bills, divided by how much that extra return varied. Higher means more reward for each unit of volatility."),
                    listOf("Sortino ratio", "Like Sharpe, but it counts only years below the Treasury-bill return as risk, so gains that vary a lot are not penalized."),
                    listOf("SAFEMAX", "The highest withdrawal rate that lasted every retirement of the chosen length, and the year the worst one began."),
                    listOf("Maximum withdrawal rate, 5th percentile", "A rate 95% of those retirements would have sustained."),
                    listOf("Maximum withdrawal rate, whole span", "Treating the whole span as one long retirement, the most it could have paid each year."),
                ),
            ),
        ),
    )

    val telltale = HelpTopic(
        "How to read it", "Telltale",
        listOf(
            p("The growth of the first portfolio divided by the growth of the second, after inflation, starting at 1. Rising means the first is pulling ahead; falling means the second is."),
            p("The name comes from the telltale ribbon on a sail. A steady slope means one portfolio led steadily. A line that is flat for decades and then jumps means the difference came from a single stretch of history."),
        ),
    )

    val tiltRetirements = HelpTopic(
        "How to read it", "The most each retirement could have withdrawn",
        listOf(
            p("For each starting year, the most each portfolio could have withdrawn every year, rising with inflation, and lasted the chosen number of years. Where one line sits above the other, that portfolio would have supported more spending for a retirement starting then."),
            p("The lowest point of each line is that portfolio's SAFEMAX."),
        ),
    )

    val frontier = HelpTopic(
        "How it's found", "Was there a better mix?",
        listOf(
            p("An efficient frontier is the set of mixes that gave the most reward for their risk: for each level of risk, no other mix of the same holdings did better. This question finds it from the history itself."),
            steps(
                "Take every holding you listed, including any at 0%. Adding one at 0% asks whether it would have helped.",
                "Try every mix of them in even steps, such as 0%, 1%, 2% and so on up to 100% for two holdings. With more holdings the steps are coarser, so the number of mixes stays a few thousand.",
                "Run each mix through the same years as your portfolio, with your rebalancing choice and each holding's yearly cost, and measure its reward and its risk.",
                "Keep the mixes that no other mix beats: none had at least as much reward with no more risk. Joined up, they are the frontier.",
                "Of the mixes with no more risk than yours, the one with the most reward is the best at your risk.",
            ),
            p("There is no borrowing and no short selling: every weight is between 0% and 100%."),
            h("Why this is hindsight"),
            p("The frontier is found from the very years it is measured on, so it always looks better than any mix chosen in advance could have. It tells you what would have worked, not what will. The table of years below the chart shows how much the answer depends on which years you look at."),
            p("The usual frontier is solved from each holding's average return, volatility and correlations. Trying mixes instead lets the explorer use any measure, such as SAFEMAX or the deepest fall, and needs no assumption that returns follow a bell curve."),
        ),
    )

    val frontierMeasures = HelpTopic(
        "What these measure", "Reward and risk",
        listOf(
            HelpBlock.Grid(
                listOf("Choice", "What it measures"),
                listOf(
                    listOf("Growth after inflation, geometric mean", "The steady yearly rate that would have grown the same amount, after inflation, over the whole span: the geometric mean of the yearly returns, or compound annual growth rate. The arithmetic mean, the plain average year, is higher by roughly half the variance (the square of the standard deviation), because swings cost compound growth: down 20% then up 20% averages 0% but leaves you 4% poorer. Hover cards show both."),
                    listOf("Average year after inflation, arithmetic mean", "The plain average of the yearly returns after inflation. It is what the textbook (mean-variance) efficient frontier uses, with ups and downs as the risk. It is higher than the geometric mean because it ignores what swings cost compound growth, so no one earns it over many years; it is the honest top of a ratio to the standard deviation, since the divisor already counts the swings."),
                    listOf("SAFEMAX", "The highest withdrawal rate that lasted every retirement of the chosen length in the span. It needs a span at least one retirement long."),
                    listOf("Ups and downs", "The sample standard deviation of the yearly returns after inflation: how far a typical year strayed from the arithmetic mean. The usual measure on a frontier."),
                    listOf("Per unit of risk", "Reward divided by risk, such as 5.11% ÷ 11.30% = 0.452: the reward for each point of risk. With the arithmetic mean and ups and downs it is a Sharpe-style ratio measured from 0% after inflation (a Sharpe ratio proper measures from Treasury bills). With the geometric mean on top, swings count against a mix twice: once in its compound growth and once in the divisor. With growth and the deepest fall it is the Calmar ratio."),
                    listOf("Deepest fall", "The largest fall from a year-end high to a later low, after inflation."),
                    listOf("Ulcer index", "The root mean square of every year's distance below its previous high. It counts both how deep falls were and how long they lasted."),
                ),
            ),
            p("Every figure uses year-end values, so a fall that recovered within a year does not show."),
        ),
    )

    val frontierChart = HelpTopic(
        "How to read it", "Every mix of your holdings",
        listOf(
            p("Each gray dot is one mix of your holdings. Further right is more risk, higher is more reward."),
            p("The blue line joins the efficient mixes along the top-left edge of the cloud. A mix below the line could have had more reward for the same risk, or the same reward for less."),
            p("The colored dots are each holding on its own, at 100%. The black dot is your mix. The green dot, when shown, is the best mix with no more risk than yours. The red dot is the best the table below is set to, when that is per unit of risk or the most reward."),
            p("Point at any dot to see its mix, its reward and its risk."),
            p("The lattice of mixes is coarser with more holdings: 1% steps for two, 2% for three, 12.5% for six. Each best mix is then refined, moving weight between pairs of holdings in 10%, 5%, 2% and 1% steps for as long as that helps, so a best is found to the whole percent whatever the lattice."),
            p("A cloud bulging up and to the left of the single holdings shows diversification at work: mixing things that do not move together gave a better trade than either one alone."),
        ),
    )

    val frontierSwing = HelpTopic(
        "Why it moves", "The best mix depends on the years",
        listOf(
            p("Each row asks the same question over different years: the whole span, each half of it, and the whole span less one decade. Leaving out a decade joins the years either side, as if it had not happened."),
            h("Which best"),
            bullets(
                "At your risk: the most reward with no more risk than your mix. Your own mix counts among those tried, so it is never worse than yours.",
                "Per unit of risk: the most reward for each unit of risk. This is the mix a mean-variance optimizer usually recommends.",
                "Most reward: the most reward, whatever the risk. For growth it is nearly always all stocks; for SAFEMAX it is more interesting.",
            ),
            h("What to look for"),
            p("Watch the bars. Leaving out a single decade can swing the best mix a long way, sometimes to a corner: all of one holding, or none of another. The frontier is very sensitive to its inputs, because it rewards whatever happened to do best in the years it was given."),
            p("This is the well-known weakness of the efficient frontier. Optimizing on the past mostly fits its accidents. It is one reason simple, broad mixes chosen in advance, such as the three-fund portfolio, have held up as well as they have: they do not depend on knowing which years come next."),
            p("Your mix's own reward moves with the years too. Compare the two columns to see how much of the best mix's lead is steady, and how much came from one stretch of history."),
        ),
    )

    val sources = HelpTopic(
        "What the columns mean", "Data sources",
        listOf(
            p("Every series the explorer can use, with where it came from. Hover over a row for everything recorded about it."),
            HelpBlock.Grid(
                listOf("Column", "Meaning"),
                listOf(
                    listOf("Series", "Its name, and the id it is stored under."),
                    listOf("Kind", "Stocks, bonds, cash, real assets or inflation."),
                    listOf("Years", "The first and last years it covers."),
                    listOf("Basis", "Nominal is in dollars of the day. Real has inflation already taken out."),
                    listOf("Vehicle", "Index: a market index, with no costs. Fund: a real fund's returns, net of its costs. Research portfolio: built from rules rather than bought, such as the smallest tenth of companies, or a bond rebuilt from its published yields. Statistic: a measure such as inflation."),
                    listOf("Measures", "What each yearly figure is. Total return includes dividends or interest reinvested."),
                    listOf("Source", "Who published it."),
                    listOf("Terms", "Whether it may be shared. Series that may not be shared are never part of the web page; they appear only in the desktop explorer, from your own copy."),
                ),
            ),
        ),
    )
}
