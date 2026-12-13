# Prior art: data models for historical return series

Survey done 2026-12-13, before designing the fructus data model. The question: is there an existing
open model for annual and monthly financial time series (returns, inflation, corporate actions,
provenance) worth adopting instead of inventing one?

**Short answer: no single model fits, but five of them each solve one part well.** Fructus should
borrow those parts rather than adopt any model whole.

## What each one offers

| Source | What it is | Take | Leave |
|---|---|---|---|
| **SDMX** (BIS, ECB, IMF, OECD, Eurostat) | The ISO standard for statistical time series. A series is identified by a *key* of coded dimensions (one of which is `FREQ`). *Attributes* (unit, unit multiplier, observation status such as estimated or provisional) attach at the dataset, series or observation level. | The split between identity and description: a series key made of dimensions (asset class, return kind, real/nominal, currency, frequency), plus attributes. An observation-status flag (estimated, spliced, backfilled). | The XML/registry machinery. |
| **Frictionless Data Package v2** | An open spec (2024) for publishing a data set as CSV files plus a `datapackage.json` descriptor. It has `sources`, `licenses` (per package *and* per resource), a semver `version`, temporal coverage, and a Table Schema typing each column. | **The on-disk format.** It fits small data exactly: the files diff cleanly in git, Python and R read them with existing tools (the Bogleheads audience), and license and source information are first-class fields. `datahub.io/core/us-asset-returns` (annual US stocks, bills and bonds, 1928–2025) is already published in this form. | Nothing important. |
| **CRSP** (licensed, but the data model is documented) | Each security stores raw prices and a distribution history (dividends, splits, special events), and derives `RET` (total return), `RETX` (return without dividends) and `CFACPR` (cumulative factor to adjust price) from them. | **The corporate-actions rule: store raw values and events, and derive adjusted values.** Never store only adjusted prices, because they change retroactively with each new event. Also keep total return and price return as two distinct measures. | The security-master depth. |
| **QuantConnect LEAN** (open source) | Per-symbol *factor files*: rows of date, price factor (dividends) and split factor. *Map files* record ticker renames and delistings. | A compact, proven shape for an event table, if we ever store fund prices. | Daily and intraday concerns. |
| **ALFRED** (St. Louis Fed) | Vintage data. Each observation carries a `realtime_start`/`realtime_end` window, so every past revision of a value can be queried. | The idea of revision: a correction is a new vintage, never an overwrite. A light version is enough for us: a semver data set plus a per-series revision log. | A full bitemporal store. It's overkill for this data. |

**Also read, and useful for framing:**

- **OpenBB standard models.** Each data set has one standard model, and each provider gets a
  subclass with a field-alias map. This is the right pattern for importers: one canonical series
  per concept, and a per-source mapping onto it (Simba's columns and Bengen's categories both map
  to the same canonical series).
- **Gram et al., "An Extensible Model for Historical Financial Data" (EURHISFIRM).** Their key
  point: "there is no invariance of standards in historical data, there is an invariance of
  sources." That argues for provenance on every series, and for treating the source, not the
  schema, as the fixed point.
- **FIBO, the CAE domain** (EDM Council, MIT license). An OWL ontology of corporate actions. It's
  useful as vocabulary for naming event types, but far too heavy to adopt as a model.

## Data sources noted along the way (terms to be checked before any ships)

| Source | Coverage | Terms as found |
|---|---|---|
| Swinkels (2019), Treasury returns | Monthly from 1962 | CC-BY. Documents its yield-to-return formulas. |
| datahub `core/us-asset-returns` | Annual, 1928–2025: stocks, bills, bonds | Carries attribution and terms in its repo; to check. |
| Jordà–Schularick–Taylor Macrohistory / "Rate of Return on Everything" | Annual from 1870, 16–17 economies: equity, housing, bonds, bills | Free, but **forbids commercial data providers from integrating it**. Probably a fetch-from-source recipe, not shipped. |
| AQR Data Library | Factor and asset-class returns | Asks for citation. Notes that vendor corrections change history, an argument for vintages. |
| Open Source Asset Pricing (Chen–Zimmermann) | Factor returns | To check. |
| Kenneth French Data Library | Size and value portfolios, monthly from 1926 | To check. A likely candidate for Bengen's small-cap and micro-cap classes. |

## What this implies for the fructus model

1. **Corporate actions mostly fall away at our grain.** Simba's and Bengen's series are annual (or
   monthly) *asset-class total returns*: dividends and splits are already inside the number. The
   model needs total return, and ideally its split into price return and income return. A
   corporate-action event table (CRSP/LEAN style) matters only if we later store raw fund prices.
   Design the seam for it now, but don't build it.
2. **Store returns, not prices.** A series is a list of periodic returns (or index levels) with an
   explicit measure (`TOTAL`, `PRICE`, `INCOME`), basis (`NOMINAL`, `REAL`), currency and frequency.
   Inflation is just another series under the same model.
3. **The series key follows SDMX-style dimensions.** Attributes cover unit and observation status.
4. **On disk it's a Frictionless Data Package:** CSV plus `datapackage.json`, with sources and
   license per resource and a semver version. A per-series revision log records corrections.
5. **One canonical series per concept, with source mappings onto it** (OpenBB style). Provenance
   stays with the source.
