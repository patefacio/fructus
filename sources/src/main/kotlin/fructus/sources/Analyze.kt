package fructus.sources

import fructus.analysis.Backtest
import fructus.analysis.FlowTiming
import fructus.analysis.Metrics
import fructus.analysis.PeriodResult
import fructus.analysis.Periods
import fructus.analysis.Portfolio
import fructus.analysis.Rebalancing
import fructus.analysis.ReturnSeries
import fructus.analysis.Withdrawals
import fructus.analysis.commonYears

/**
 * `analyze <id>=<weight>... [options]`: back-tests a portfolio of built series and prints its
 * metrics, its withdrawal rates and the analysis across every N-year period, Bengen's SAFEMAX
 * among them. Weights and rates may be written as fractions (0.6) or percents (60%).
 */
object Analyze {
    const val USAGE = """usage: analyze <series-id>=<weight> ... [options]
  --er <series-id>=<rate>      yearly expense ratio taken off that holding (0.0004 or 0.04%)
  --from <year> --to <year>    years to use (default: every year all series cover)
  --years <n>                  period length for withdrawal rates (default 30)
  --rebalance annual|never     (default annual)
  --timing start|end           when withdrawals are made in each year (default start)
  --inflation <series-id>      (default us-cpi-u, else shiller-us-cpi or simba-inflation-us)
  --risk-free <series-id>      for Sharpe, Sortino, downside deviation (default: bills that cover the years)
  --worst <k>                  how many of the worst periods to list (default 5)
example: analyze damodaran-sp500=50% us-treasury-5y=50%"""

    private val inflationCandidates = listOf("us-cpi-u", "shiller-us-cpi", "simba-inflation-us")
    private val riskFreeCandidates = listOf("damodaran-us-treasury-bills", "us-treasury-bills-3m", "simba-t-bill")

    fun run(args: List<String>, store: SeriesStore = SeriesStore.default()): String {
        val options = HashMap<String, MutableList<String>>()
        val holdings = LinkedHashMap<String, Double>()
        var i = 0
        while (i < args.size) {
            val a = args[i]
            if (a.startsWith("--")) {
                require(i + 1 < args.size) { "$a needs a value\n$USAGE" }
                options.getOrPut(a) { mutableListOf() } += args[i + 1]
                i += 2
            } else {
                val (id, w) = pair(a)
                holdings[id] = w
                i++
            }
        }
        require(holdings.isNotEmpty()) { USAGE }
        fun one(name: String) = options[name]?.last()
        val expenseRatios = options["--er"].orEmpty().associate { pair(it) }
        val rebalancing = when (one("--rebalance") ?: "annual") {
            "annual" -> Rebalancing.ANNUAL
            "never" -> Rebalancing.NEVER
            else -> error("--rebalance is annual or never")
        }
        val timing = when (one("--timing") ?: "start") {
            "start" -> FlowTiming.START_OF_YEAR
            "end" -> FlowTiming.END_OF_YEAR
            else -> error("--timing is start or end")
        }
        val length = one("--years")?.toInt() ?: 30
        val worstCount = one("--worst")?.toInt() ?: 5

        val portfolio = Portfolio(holdings, rebalancing, expenseRatios)
        val series = holdings.keys.associateWith { store.returns(it) }
        var span = commonYears(series.values) ?: error("The series share no years: ${series.mapValues { it.value.years }}")
        one("--from")?.toInt()?.let { span = maxOf(it, span.first)..span.last }
        one("--to")?.toInt()?.let { span = span.first..minOf(it, span.last) }
        fun covering(candidates: List<String>, chosen: String?): Pair<String, ReturnSeries>? {
            if (chosen != null) return chosen to store.returns(chosen)
            return candidates.filter { store.has(it) }.map { it to store.returns(it) }
                .firstOrNull { (_, s) -> s.firstYear <= span.first && s.lastYear >= span.last }
        }
        val (inflationId, inflation) = covering(inflationCandidates, one("--inflation"))
            ?: error("No inflation series covers $span; pass --inflation")
        span = maxOf(span.first, inflation.firstYear)..minOf(span.last, inflation.lastYear)
        require(span.first <= span.last) { "No years left once inflation is required." }
        val riskFree = covering(riskFreeCandidates, one("--risk-free"))

        val nominal = Backtest.returns(portfolio, series, span)
        val real = nominal.real(inflation)
        val periods = Periods.all(real, length, timing)
        return report(portfolio, span, inflationId, riskFree, nominal, real, length, timing, periods, worstCount)
    }

    private fun report(
        portfolio: Portfolio,
        span: IntRange,
        inflationId: String,
        riskFree: Pair<String, ReturnSeries>?,
        nominal: ReturnSeries,
        real: ReturnSeries,
        length: Int,
        timing: FlowTiming,
        periods: List<PeriodResult>,
        worstCount: Int,
    ): String = buildString {
        appendLine("## Portfolio, ${span.first}–${span.last} (${nominal.size} years)")
        appendLine()
        appendLine("| Series | Weight | Expense ratio |")
        appendLine("|---|---:|---:|")
        for ((id, w) in portfolio.weights) appendLine("| $id | ${pct(w, 1)} | ${portfolio.expenseRatios[id]?.let { pct(it, 2) } ?: "—"} |")
        appendLine()
        appendLine("Rebalanced: ${portfolio.rebalancing.name.lowercase()}. Inflation: $inflationId. Risk-free: ${riskFree?.first ?: "none covers these years"}.")
        appendLine()
        appendLine("## Metrics")
        appendLine()
        appendLine("| Metric | Nominal | Real |")
        appendLine("|---|---:|---:|")
        appendLine("| Growth rate per year | ${pct(Metrics.cagr(nominal))} | ${pct(Metrics.cagr(real))} |")
        appendLine("| Average return | ${pct(Metrics.mean(nominal))} | ${pct(Metrics.mean(real))} |")
        appendLine("| Standard deviation | ${pct(Metrics.stdDev(nominal))} | ${pct(Metrics.stdDev(real))} |")
        appendLine("| Deepest drawdown | ${pct(Metrics.maxDrawdown(nominal))} | ${pct(Metrics.maxDrawdown(real))} |")
        appendLine("| Ulcer index | ${pct(Metrics.ulcerIndex(nominal))} | ${pct(Metrics.ulcerIndex(real))} |")
        appendLine("| Growth of 1 | ${num(nominal.growth())} | ${num(real.growth())} |")
        if (riskFree != null) {
            val rf = riskFree.second.slice(span)
            appendLine("| Downside deviation (vs risk-free) | ${pct(Metrics.downsideDeviation(nominal, rf))} | |")
            appendLine("| Sharpe ratio | ${num(Metrics.sharpe(nominal, rf))} | |")
            appendLine("| Sortino ratio | ${num(Metrics.sortino(nominal, rf))} | |")
            appendLine("| Ulcer performance | ${num(Metrics.ulcerPerformance(nominal, rf))} | |")
        }
        appendLine("| Maximum withdrawal rate, whole span | | ${pct(Withdrawals.maximumRate(real, timing))} |")
        appendLine("| Perpetual withdrawal rate, whole span | | ${pct(Withdrawals.perpetualRate(real, timing))} |")
        appendLine()
        appendLine("## Every $length-year period (withdrawals at the ${if (timing == FlowTiming.START_OF_YEAR) "start" else "end"} of each year)")
        appendLine()
        if (periods.isEmpty()) {
            appendLine("None: the span is shorter than $length years.")
            return@buildString
        }
        val worst = Periods.safemax(periods)
        appendLine("${periods.size} periods, starting ${periods.first().startYear}–${periods.last().startYear}.")
        appendLine("**SAFEMAX ${pct(worst.maximumWithdrawalRate)}**, the period starting ${worst.startYear}.")
        appendLine()
        appendLine("| Percentile | Maximum withdrawal rate | Perpetual withdrawal rate | Real growth rate |")
        appendLine("|---:|---:|---:|---:|")
        for (p in listOf(0.0, 0.05, 0.10, 0.25, 0.50, 0.75, 1.0)) {
            fun of(f: (PeriodResult) -> Double) = pct(Metrics.percentile(periods.map(f).toDoubleArray(), p))
            appendLine("| ${(p * 100).toInt()} | ${of { it.maximumWithdrawalRate }} | ${of { it.perpetualWithdrawalRate }} | ${of { it.realCagr }} |")
        }
        appendLine()
        appendLine("Worst periods by maximum withdrawal rate:")
        appendLine()
        appendLine("| Start | End | Maximum withdrawal rate | Real growth rate |")
        appendLine("|---|---|---:|---:|")
        for (p in periods.sortedBy { it.maximumWithdrawalRate }.take(worstCount)) {
            appendLine("| ${p.startYear} | ${p.endYear} | ${pct(p.maximumWithdrawalRate)} | ${pct(p.realCagr)} |")
        }
    }

    /** `id=0.6` or `id=60%`. */
    private fun pair(text: String): Pair<String, Double> {
        val at = text.lastIndexOf('=')
        require(at > 0) { "Expected <series-id>=<value>, got $text\n$USAGE" }
        val value = text.substring(at + 1)
        val number = if (value.endsWith("%")) value.removeSuffix("%").toDouble() / 100.0 else value.toDouble()
        return text.substring(0, at) to number
    }

    private fun pct(x: Double, places: Int = 2) = "%.${places}f%%".format(x * 100)

    private fun num(x: Double) = "%.3f".format(x)
}
