# fructus

Historical financial return data, and routines over it, for financial planning. A Kotlin
Multiplatform library (jvm, iOS, wasm).

*Fructus* is Latin for what an asset yields over time.

**Status:** early. The first open series are in [data/](data/) (see below). The data model is
drafted in protobuf
([core/src/commonMain/proto/fructus/v1/](core/src/commonMain/proto/fructus/v1/)); its reasons are
in [doc/design/data-model.md](doc/design/data-model.md), and the survey it started from is in
[doc/design/prior-art.md](doc/design/prior-art.md).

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

Each series is a descriptor (`data/series/<id>.json`, proto3 JSON) and its observations
(`data/series/<id>.csv`); its sources and their terms are in `data/sources/`.

**Only data whose source permits redistribution is published here.** Every other source is a
*recipe*: the code to fetch it from its owner and read it is public, and the build writes its
series to `~/.fructus/data/` on your own machine, never to this repository. Damodaran's annual
returns table is the first such recipe.

The yields are monthly averages, which smooth the largest moves: in 2022 the rebuilt 10-year
Treasury returned −14.9% where year-end yields give about −17.8%. Rebuilding from month-end daily
yields is planned.

## Build

```
./gradlew :core:jvmTest :sources:test
./gradlew :sources:run --args="build"            # fetch every source; write data/ and ~/.fructus/data/
./gradlew :sources:run --args="build --refresh"  # fetch again even if cached
```

Downloads are cached in `~/.fructus/cache/` (or `$FRUCTUS_HOME`), so a rebuild works offline. The
tests that compare the open series with Damodaran's run only where both catalogs have been built.

## License

Code: Apache-2.0 (see [LICENSE](LICENSE)). Each data series carries its own source terms.
