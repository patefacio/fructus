# The fructus data model

Draft, 2026-12-13. The model is defined in protobuf, in
[`core/src/commonMain/proto/fructus/v1/`](../../core/src/commonMain/proto/fructus/v1/), and Wire
generates its Kotlin on every build. The `.proto` comments are the reference. This note gives the
reasons for the shape, and lists what is still undecided.

The survey that led here: [prior-art.md](prior-art.md).

## Shape

| File | Holds |
|---|---|
| `period.proto` | `Frequency`, `Period`, and `Measurement` (point to point, or average to average). |
| `taxonomy.proto` | `Subject`: an `AssetClass` (geography plus the facets of one kind of asset) or a `PriceIndex`. |
| `provenance.proto` | `Source` with its `Terms`, the `Segment`s a series is spliced from, and `Revision`s. |
| `series.proto` | `SeriesDescriptor`, `Observation`, `Series`, and the `Catalog` of a data release. |

## Decisions

1. **Fructus is its own model, and it knows nothing about its consumers.** It describes what the
   data *is*: dividends, interest, capital gain distributions. It never says how income is
   taxed, which depends on the account and the tax code. Tutilis maps fructus series onto its own
   types (`DistributionSpec`, its return factors) on its side of the seam.
2. **A series declares its components, and a consumer reads its capabilities there.** A series
   with only total return cannot say how much of that return was income. One that also carries
   income return, or income split into dividends and interest, can feed a tax model year by year.
   The declared list is the contract; an `Observation` sets exactly the components declared.
3. **Facets classify a series; they do not define it.** Two series can share every facet (the S&P
   500 and the CRSP US Large Cap index) and still differ. A series is identified by its id and
   defined by its description and provenance. The facets exist so that Simba's categories and
   Bengen's can both be found and mapped.
4. **Provenance is per segment, not per series.** Long histories are spliced: an index before a
   fund existed, one source before 1972 and another after. Each segment names its source, where
   in the source, and the method (as published, converted, derived, reconstructed, or proxy).
5. **Terms decide what ships.** A source whose `Redistribution` is unknown or not permitted ships
   as a recipe for fetching it, with its values left out of the repository. Unknown counts as not
   permitted until someone checks.
6. **Corrections are revisions.** Each series keeps its revision history, and a data release is
   a semver `Catalog`. This is a light version of ALFRED's vintages: enough to trace a change,
   without storing every past value.
7. **Inflation is a series like any other.** A price index is a `Subject`, its rate is
   `COMPONENT_INFLATION`, and `Measurement` records whether it is December to December or annual
   average to annual average. Real series name the price index they were deflated by.
8. **Costs are explicit.** `Vehicle` says whether costs are already out of the returns (a fund) or
   not (an index or a research portfolio).
9. **Units are fixed.** Returns, yields and rates are decimal fractions, never percents. A return
   covers one period of its series: monthly series hold monthly returns.

## On disk

```
data/
  catalog.json                    Catalog version and the list of series ids
  sources/<source-id>.json        Source, as proto3 JSON
  series/<series-id>.json         SeriesDescriptor, as proto3 JSON
  series/<series-id>.csv          period, one column per declared component, status, note
```

The repository's `data/` holds only series whose every source permits redistribution. The same
layout under `~/.fructus/data/` holds the rest, built on the user's machine by each source's recipe
(`sources/`), so a restricted source never needs deleting from the repository if its owner says
no; if the owner says yes, its terms change and its series move into `data/`.

Descriptors are proto3 JSON, so they are typed by the schema and still diff cleanly in git. The
observations are CSV, so that anyone in Python, R or a spreadsheet can open them without fructus.
A Frictionless `datapackage.json` can be generated from the descriptors for tools that read that
format.

## Settled in review (2026-12-13)

- **Facets stay enums**, and a new component is a new `Observation` field. Both are schema changes
  on purpose.
- **CSV keeps the source's own digits.** A value is written exactly as its source gives it (after a
  percent-to-fraction conversion, which only moves the decimal point), so re-importing an
  unchanged source produces no diff.
- **Series ids are readable names, never parsed.** `simba-us-total-stock-market`, not a code built
  from facets. What a series is lives in its descriptor, so correcting a facet never forces a
  rename.
- **Total versus price plus income** may differ by `additivity_tolerance`, default 0.005 per
  period, before validation flags the observation. Reinvesting within the period opens a gap of
  roughly income times price return over two, about 0.003 in a year with a 30% price gain and 2%
  income.
- **Annual series are stored even when monthly exists**, so the figures a source publishes stay
  checkable. Validation compounds the monthly series and compares.
- **Currency is recorded, not converted.** Every series names its ISO 4217 currency and whether it
  is hedged. Converting between currencies is the client's job.
- **Corporate action events wait.** At annual and monthly grain, asset-class returns already
  include them. If fructus later stores raw fund prices, an event table (dividends, splits) is
  added beside the observations, on the CRSP principle: store raw values and events, and derive
  adjusted values.
