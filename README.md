# fructus

Historical financial return data, and routines over it, for financial planning. A Kotlin
Multiplatform library (jvm, iOS, wasm).

*Fructus* is Latin for what an asset yields over time.

**Status:** early. The data model is drafted in protobuf
([core/src/commonMain/proto/fructus/v1/](core/src/commonMain/proto/fructus/v1/)); its reasons are
in [doc/design/data-model.md](doc/design/data-model.md), and the survey it started from is in
[doc/design/prior-art.md](doc/design/prior-art.md).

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
