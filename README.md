# fructus

Historical financial return data, and routines over it, for financial planning. A Kotlin
Multiplatform library (jvm, iOS, wasm).

*Fructus* is Latin for what an asset yields over time.

**Status:** early. The first open series are in [data/](data/) (see below), and the first
analysis routines are in [analysis/](analysis/) (see Analysis). The data model is
drafted in protobuf
([core/src/commonMain/proto/fructus/v1/](core/src/commonMain/proto/fructus/v1/)); its reasons are
in [doc/design/data-model.md](doc/design/data-model.md), and the survey it started from is in
[doc/design/prior-art.md](doc/design/prior-art.md).

## Why fructus

Many retirement-planning questions that look to history need only plain yearly returns for common
asset classes: stocks, bonds, bills, inflation, gold. Yet the long series most studies rest on are
licensed, and many are not cheap. Simba's backtesting spreadsheet, kept up by the Bogleheads
community, meets the same wall: most of its series are licensed index data, so its terms allow
personal, non-commercial use only.

fructus collects what may be shared: series built from public sources (the Federal Reserve, the
Bureau of Labor Statistics) or published with their author's permission, each with its source,
license and method, free to download and use under Apache 2.0. Sources that may not be shared are
recipes that fetch and build them on your own machine. The methods are checked against Bengen's
study and, figure by figure, against Simba's spreadsheet (below).

Plusauri built fructus for its planner, Tutilis, which replays a household's whole plan through
these same years, and publishes it so anyone can use the same history.

## Goals

- Curated, well-sourced annual (and where available monthly) return and inflation series, with
  provenance on every series: original source, how it was compiled, its license or terms, the date
  retrieved, and a revision history.
- Routines to backtest portfolios and to study historical withdrawal rates over those series.

## Data

| Series | Years | Built from |
|---|---|---|
| `us-treasury-1y`, `us-treasury-5y`, `us-treasury-10y` | 1954– | Federal Reserve H.15 constant-maturity yields, rebuilt as par-bond returns |
| `us-treasury-long` | 1954– | H.15 20-year yields (30-year for 1987–1993) |
| `us-treasury-bills-3m` | 1934– | H.15 3-month bill rate |
| `us-tips-10y` | 2004– | H.15 10-year TIPS real yields (a real return) |
| `us-cpi-u` | 1914– | BLS CPI-U, December to December |
| `gold-usd` / `gold-usd-december` | 1834– / 1961– | DataHub gold prices (public domain) |
| `damodaran-sp500`, `-us-small-cap`, `-us-treasury-bills`, `-us-treasury-10y`, `-us-corporate-baa`, `-us-real-estate`, `-gold` | 1928– | [Aswath Damodaran's annual returns table](https://pages.stern.nyu.edu/~adamodar/New_Home_Page/datafile/histretSP.html) (NYU Stern), used with his permission |

Each series is a descriptor (`data/series/<id>.json`, proto3 JSON) and its observations
(`data/series/<id>.csv`); its sources and their terms are in `data/sources/`.

**Only data whose source permits redistribution is published here.** Every other source is a
*recipe*: the code to fetch it from its owner and read it is public, and the build writes its
series to `~/.fructus/data/` on your own machine, never to this repository:

| Local series | Years | Built from |
|---|---|---|
| `french-us-market`, `-us-micro-cap`, `-us-small-cap`, `-us-mid-cap`, `-us-large-cap`, `-us-value`, `-us-growth` | 1927– | [Kenneth French's data library](https://mba.tuck.dartmouth.edu/pages/faculty/ken.french/data_library.html) (CRSP), value weighted |
| `french-developed-ex-us-market` / `french-emerging-market` | 1991– / 1990– | the same library (Bloomberg), in US dollars |
| `shiller-us-stocks`, `shiller-us-treasury-10y`, `shiller-us-cpi` | 1872– | [Robert Shiller's monthly data](https://shillerdata.com/) |

Permission has been asked for both; a source that grants it moves to the table above.
Damodaran's table did on 2026-12-13. He updates it each January 1, so rebuild with `--refresh`
each January.

The Treasuries run from month-end daily yields from 1963 and from monthly averages before, when
nothing else exists. Averages smooth the largest moves: in 2022 the rebuilt 10-year returns −16.4%
from month-end yields and would return −14.9% from averages. Damodaran's figure, −17.8%, reprices a
10-year bond once a year from year-end yields.

## Analysis

The `:analysis` module works on annual returns, in common code on every target. It depends only
on `:core`, so an app can take the data without it.

| What | Where |
|---|---|
| A portfolio's yearly returns, rebalanced each year or left to drift | `Backtest.returns` |
| Expense ratios, to hold an index through a fund (`Portfolio.expenseRatios`) | `Backtest.returns` |
| Balances with a contribution or withdrawal each year, fixed or changing, at the start or end of the year; the investor's money-weighted return | `Backtest.balances`, `Backtest.moneyWeightedReturn` |
| Growth rate, mean, volatility, downside and upside deviation, drawdowns, Ulcer index, Sharpe, Sortino, Ulcer performance, correlation, beta, internal rate of return, percentiles | `Metrics` |
| Maximum withdrawal rate (spends the balance to zero) and perpetual withdrawal rate (keeps it), both exact | `Withdrawals` |
| Every N-year period of a history, Bengen's SAFEMAX (the lowest maximum rate) and its percentiles | `Periods` |

Withdrawal rates are a fixed real amount, as a fraction of the starting balance, so pass real
returns (`ReturnSeries.real(cpi)`). Everything is computed from annual returns: what happens
inside a year is not seen.

**Bengen, rerun.** His classic case: half the S&P 500 and half intermediate Treasuries, rebalanced
yearly, over every 30-year retirement. His 1994 study withdraws at the end of each year, after a
year of returns; the explorer and Simba's spreadsheet withdraw at the start, which reads lower.

| | End of year | Start of year | Worst start |
|---|---:|---:|---:|
| Bengen, 1994 (Ibbotson series, from 1926) | **4.15%** | | mid-1960s |
| fructus: S&P 500 + 5-year Treasury (from 1954) | **4.10%** | 3.98% | 1966 |
| fructus: S&P 500 + 10-year Treasury bond (from 1928) | 3.76% | 3.67% | 1966 |

The 0.05 points left are the data: his Ibbotson (SBBI) series against a 5-year Treasury rebuilt
from Federal Reserve yields. His later 4.5% and 4.7% add asset classes (small companies,
international stocks) that need series not yet public. See
[BengenTest](analysis/src/jvmTest/kotlin/fructus/analysis/BengenTest.kt); the explorer shows the
same comparison under "For readers of Bengen and Simba's spreadsheet", computed from its own data.

**From the command line.** Back-test any built series, public or local:

```
./gradlew -q :sources:run --args="analyze damodaran-sp500=50% us-treasury-5y=50%"
./gradlew -q :sources:run --args="analyze damodaran-sp500=60% us-treasury-10y=40% --er damodaran-sp500=0.04% --years 40 --timing end"
```

It prints the holdings, the metrics in nominal and real terms, and every N-year period:
SAFEMAX, the percentiles of the withdrawal rates and growth rates, and the worst periods.
`analyze` alone prints the options.

**Checked against Simba's spreadsheet.** With your own copy of the Bogleheads backtesting
spreadsheet in `~/.fructus/inputs/simba/`, `SimbaCheckTest` recomputes its figures from the same
returns: each series' growth rate, volatility and Sharpe ratio, and every portfolio on
Compare_Portfolios (growth rates, volatility, downside and upside deviation, drawdown, Ulcer index,
Sharpe, Sortino, Ulcer performance, both withdrawal rates and their percentiles across 30-year
periods), and every other result table on those two tabs: each series from 1970 and from 1985,
every pairwise correlation, decade, five-year and fixed-start returns, correlations with the
markets, and the portfolio totals. On Rev25c that is 4,441 figures, every one agreeing to about
4e-15 (relative), which also shows the spreadsheet withdraws at the start of each year. Left out:
24 figures the spreadsheet defines its own way (its beta divides by the portfolio's variance, not
the market's; alpha builds on it; and two internal rates of return). The workings under the
results are not compared. The test is skipped without a copy.

## Explorer

A page that answers questions about a portfolio's history, built on the analysis module:

1. **How much could I have spent?** SAFEMAX and its percentiles; SAFEMAX as the holdings you
   choose scale up from 0% to 100%; every retirement by the year it started.
2. **Could I have stood it?** Growth of 1 after inflation, how far below its high each year, and
   the deepest falls with the years each took to recover.
3. **Does my tilt matter?** Two portfolios over the years both cover: the metrics side by side,
   the telltale chart, and each retirement's maximum withdrawal rate.

4. **Was there a better mix?** A historical efficient frontier of the holdings listed, found by
   running every mix on a lattice (1% steps for two holdings, coarser for more, about 2,000 mixes)
   through the history, so reward can be real growth or SAFEMAX and risk the standard deviation,
   the deepest fall or the Ulcer index. Then its known weakness: the best mix over each half of
   the history and with each decade left out, which swings with the years.

Each holding can carry a yearly cost (expense ratio). The lattice and the efficient set are in the
analysis module (`Frontier`), for any measure of risk and reward.

```
./gradlew :explorer:wasmJsBrowserDevelopmentRun   # in the browser, public series: http://localhost:8080
./gradlew :explorer:run                           # on the desktop, public and your local series
```

The web build carries a copy of `data/` and nothing from `~/.fructus`. The desktop build also
offers your local series (French, Shiller, your copy of Simba's spreadsheet), marked "your data".
`ExplorerTest` renders each question to `explorer/build/screenshots/`.

The explorer is published at **https://plusauri.github.io/fructus/** by
`.github/workflows/explorer-pages.yml`, only when a tag named `explorer-v*` is pushed (or the
workflow is started by hand); a push to `main` publishes nothing. The workflow runs the tests,
builds the page, and fails if any data file in it is not one this repository publishes under
`data/`. To publish, look at the page locally first, then:

```
git tag explorer-v0.1.0 && git push origin explorer-v0.1.0
```

## Your own copy of Simba's spreadsheet

The spreadsheet's terms allow personal, non-commercial, educational use, so fructus never
downloads or publishes it. Put your copy (`.xlsx`) in `~/.fructus/inputs/simba/` and `build` reads
its Data_Series sheet into 62 local series, `simba-tsm-us`, `simba-tbm-us` and so on, under
`~/.fructus/data` only. Each fund's history is the workbook's own splice, net of expense ratios.

## Build

```
./gradlew :core:jvmTest :analysis:jvmTest :sources:test
./gradlew :sources:run --args="build"            # fetch every source; write data/ and ~/.fructus/data/
./gradlew :sources:run --args="build --refresh"  # fetch again even if cached
```

Downloads are cached in `~/.fructus/cache/` (or `$FRUCTUS_HOME`), so a rebuild works offline. The
cross-checks between sources read each series from `data/` or `~/.fructus/data/`, and skip a
check whose series is not built on this machine.

## License

Code: Apache-2.0 (see [LICENSE](LICENSE)). Each data series carries its own source terms.
The Tutilis and Plusauri marks in `explorer/src/commonMain/composeResources/drawable/` are trademarks
of Plusauri, used here to link to its pages; the Apache license does not cover them.
