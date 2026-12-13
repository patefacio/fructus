# fructus

Historical financial return data, and routines over it, for financial planning. A Kotlin
Multiplatform library (jvm, iOS, wasm).

*Fructus* is Latin for what an asset yields over time.

**Status:** early. The data model is being designed; see
[doc/design/prior-art.md](doc/design/prior-art.md) for the survey it starts from.

## Goals

- Curated, well-sourced annual (and where available monthly) return and inflation series, with
  provenance on every series: original source, how it was compiled, its license or terms, the date
  retrieved, and a revision history.
- Routines to backtest portfolios and to study historical withdrawal rates over those series.

## Build

```
./gradlew :core:jvmTest
./gradlew build
```

## License

Code: Apache-2.0 (see [LICENSE](LICENSE)). Each data series carries its own source terms.
