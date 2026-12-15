package fructus.explorer

import fructus.analysis.ReturnSeries
import fructus.io.ObservationCsv
import fructus.model.Component

/** Reads a file under a data folder (`catalog.json`, `series/<id>.csv`), or null when there is none. */
fun interface TextSource {
    suspend fun text(path: String): String?
}

/** What a series is, as far as the explorer needs to know. */
enum class Kind(val label: String) {
    STOCKS("Stocks"),
    BONDS("Bonds"),
    CASH("Cash"),
    REAL_ASSETS("Real assets"),
    INFLATION("Inflation"),
    OTHER("Other"),
}

/** A series and its returns. `local` when it came from the user's own `~/.fructus/data`. */
class SeriesInfo(
    val id: String,
    val title: String,
    val kind: Kind,
    val returns: ReturnSeries,
    val attribution: String,
    val local: Boolean,
    /** Everything its description records, for the data sources table; null when it could not be read. */
    val meta: SeriesMeta? = null,
)

/**
 * Every series the explorer can use, loaded once: each data folder's `catalog.json`, then each
 * series' CSV and description, then its source's attribution. The first folder that has a series
 * wins, so the public copy is used when both have it.
 */
class Library(val series: List<SeriesInfo>, val sources: Map<String, SourceMeta> = emptyMap()) {
    private val byId = series.associateBy { it.id }

    operator fun get(id: String): SeriesInfo? = byId[id]

    val holdable: List<SeriesInfo> get() = series.filter { it.kind != Kind.INFLATION }

    /** The inflation series to deflate with, preferring the official CPI. */
    fun inflationFor(years: IntRange): SeriesInfo? =
        listOf("us-cpi-u", "shiller-us-cpi", "simba-inflation-us").mapNotNull { byId[it] }
            .firstOrNull { it.returns.firstYear <= years.first && it.returns.lastYear >= years.last }
            ?: series.filter { it.kind == Kind.INFLATION }.maxByOrNull { it.returns.size }

    /** Bills that cover the years, for the Sharpe and Sortino ratios. */
    fun riskFreeFor(years: IntRange): SeriesInfo? =
        listOf("damodaran-us-treasury-bills", "us-treasury-bills-3m", "simba-t-bill").mapNotNull { byId[it] }
            .firstOrNull { it.returns.firstYear <= years.first && it.returns.lastYear >= years.last }

    companion object {
        /** `folders` are read in order; a folder index of 1 or more marks local data. */
        suspend fun load(source: TextSource, folders: List<String>): Library {
            val seen = HashSet<String>()
            val out = mutableListOf<SeriesInfo>()
            val attributions = HashMap<String, String>()
            val sources = HashMap<String, SourceMeta>()
            for ((index, folder) in folders.withIndex()) {
                val catalog = source.text("$folder/catalog.json") ?: continue
                for (m in Regex(""""id":\s*"([^"]+)",\s*"title":\s*"((?:[^"\\]|\\.)*)"""").findAll(catalog)) {
                    val id = m.groupValues[1]
                    if (!seen.add(id)) continue
                    val csv = source.text("$folder/series/$id.csv") ?: continue
                    val json = source.text("$folder/series/$id.json").orEmpty()
                    val returns = runCatching { parse(csv) }.getOrNull() ?: continue
                    val sourceId = Regex(""""sourceId":\s*"([^"]+)"""").find(json)?.groupValues?.get(1)
                    val meta = Metadata.series(json)
                    // Every source the series draws on is read once, for the sources table.
                    for (sid in meta?.segments.orEmpty().map { it.sourceId }.filter { it.isNotEmpty() } + listOfNotNull(sourceId)) {
                        if (sid !in sources) source.text("$folder/sources/$sid.json")?.let(Metadata::source)?.let { sources[sid] = it }
                    }
                    val attribution = sourceId?.let { sid ->
                        attributions.getOrPut(sid) { sources[sid]?.attribution?.takeIf { it.isNotEmpty() } ?: sid }
                    }.orEmpty()
                    out += SeriesInfo(id, unescape(m.groupValues[2]), kindOf(json), returns, attribution, local = index > 0, meta = meta)
                }
            }
            return Library(out, sources)
        }

        private fun parse(csv: String): ReturnSeries {
            val (components, observations) = ObservationCsv.read(csv)
            val component = if (Component.COMPONENT_TOTAL_RETURN in components) Component.COMPONENT_TOTAL_RETURN else Component.COMPONENT_INFLATION
            return ReturnSeries.from(observations, component)
        }

        /** The asset class from the series description; a series with none is Other. */
        fun kindOf(json: String): Kind = when {
            "\"priceIndex\"" in json -> Kind.INFLATION
            "\"equity\"" in json -> Kind.STOCKS
            "\"fixedIncome\"" in json -> Kind.BONDS
            "\"cash\"" in json -> Kind.CASH
            "\"commodity\"" in json || "\"realEstate\"" in json -> Kind.REAL_ASSETS
            "COMPONENT_INFLATION" in json -> Kind.INFLATION
            else -> Kind.OTHER
        }

        private fun unescape(s: String) = s.replace("\\\"", "\"").replace("\\u0026", "&").replace("\\\\", "\\")
    }
}
