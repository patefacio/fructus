package fructus.explorer

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject

/**
 * What a series' description says about it, read from its `series/<id>.json` (proto3 JSON of
 * `SeriesDescriptor`) as a plain JSON tree, so it works the same in the browser and on the desktop.
 * Enum values are turned into words here ("REGION_GLOBAL" under `region` reads "Global").
 */
class SeriesMeta(
    val description: String,
    /** The subject's facets, such as "Region" to "Global" and "Kind" to "Gold", in the order written. */
    val facets: List<Pair<String, String>>,
    val frequency: String,
    val basis: String,
    val currency: String,
    val vehicle: String,
    val fund: List<Pair<String, String>>,
    val measures: List<String>,
    val segments: List<SegmentMeta>,
    val revisions: List<String>,
    val tags: List<String>,
    val notes: String,
)

class SegmentMeta(val years: String, val sourceId: String, val location: String, val method: String, val methodNotes: String, val inputs: List<String>)

/** A source's own description, from `sources/<id>.json`. */
class SourceMeta(
    val id: String,
    val title: String,
    val authors: List<String>,
    val url: String,
    val citation: String,
    val edition: String,
    val retrievedOn: String,
    val notes: String,
    val license: String,
    val termsUrl: String,
    val termsSummary: String,
    val redistribution: String,
    val attribution: String,
)

object Metadata {
    private val json = Json { ignoreUnknownKeys = true }

    fun series(text: String): SeriesMeta? = runCatching { series(json.parseToJsonElement(text).jsonObject) }.getOrNull()

    fun source(text: String): SourceMeta? = runCatching { source(json.parseToJsonElement(text).jsonObject) }.getOrNull()

    private fun series(o: JsonObject): SeriesMeta = SeriesMeta(
        description = o.str("description"),
        facets = (o["subject"] as? JsonObject)?.let { facets(it, emptyList()) }.orEmpty(),
        frequency = readable(o.str("frequency"), "frequency"),
        basis = readable(o.str("basis"), "basis"),
        currency = o.str("currency") + if (o.bool("currencyHedged")) " (hedged)" else "",
        vehicle = readable(o.str("vehicle"), "vehicle"),
        fund = (o["fund"] as? JsonObject)?.let { facets(it, emptyList()) }.orEmpty(),
        measures = o.arr("components").map { readable(it, "component") },
        segments = (o["segments"] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }.map { s ->
            SegmentMeta(
                years = "${year(s["start"])}–${year(s["end"])}",
                sourceId = s.str("sourceId"),
                location = s.str("sourceLocation"),
                method = readable(s.str("method"), "method"),
                methodNotes = s.str("methodNotes"),
                inputs = s.arr("inputSeriesIds"),
            )
        },
        revisions = (o["revisions"] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }.map { r ->
            listOf(r.str("date"), r.str("summary")).filter { it.isNotEmpty() }.joinToString(": ")
        },
        tags = o.arr("tags"),
        notes = o.str("notes"),
    )

    private fun source(o: JsonObject): SourceMeta {
        val t = o["terms"] as? JsonObject ?: JsonObject(emptyMap())
        return SourceMeta(
            id = o.str("id"), title = o.str("title"), authors = o.arr("authors"), url = o.str("url"),
            citation = o.str("citation"), edition = o.str("edition"), retrievedOn = o.str("retrievedOn"), notes = o.str("notes"),
            license = t.str("license"), termsUrl = t.str("termsUrl"), termsSummary = t.str("summary"),
            redistribution = readable(t.str("redistribution"), "redistribution"), attribution = t.str("attribution"),
        )
    }

    /** Leaf values of a facet tree as label to words, the label being the leaf's own key. */
    private fun facets(o: JsonObject, path: List<String>): List<Pair<String, String>> = o.entries.flatMap { (k, v) ->
        when (v) {
            is JsonObject -> facets(v, path + k)
            // A leaf named "kind" is labeled by what it is a kind of: "Commodity: Gold".
            is JsonPrimitive -> listOf(
                label(if (k == "kind" && path.isNotEmpty()) path.last() else k) to when {
                    v.isString -> readable(v.content, *(path + k).toTypedArray())
                    v.content == "true" -> "Yes"
                    v.content == "false" -> "No"
                    else -> v.content
                },
            )
            is JsonArray -> listOf(label(k) to v.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }.joinToString(", "))
        }
    }.filter { it.second.isNotEmpty() && it.second != "Unspecified" }

    /**
     * An enum value in words: the leading words it shares with the field's path are dropped, so
     * `COMMODITY_KIND_GOLD` under `commodity.kind` is "Gold". Anything else is left as written.
     */
    fun readable(value: String, vararg path: String): String {
        if (value.isEmpty() || value.any { it.isLowerCase() }) return value
        // A bare code such as a country (US) or currency stays as written.
        if ('_' !in value && value.length <= 3) return value
        val known = path.flatMap { words(it) }.toSet() + enumTypeWords
        val parts = value.split('_')
        val rest = parts.dropWhile { it in known }.ifEmpty { parts.takeLast(1) }
        return rest.joinToString(" ").lowercase().replaceFirstChar { it.uppercase() }
    }

    /** Words an enum's type adds to its values' prefix beyond the field name, as `MATURITY_BUCKET_` under `maturity`. */
    private val enumTypeWords = setOf("BUCKET", "KIND", "TYPE")

    private fun words(camel: String): List<String> = camel.split(Regex("(?=[A-Z])")).filter { it.isNotEmpty() }.map { it.uppercase() }

    private fun label(key: String): String = words(key).joinToString(" ").lowercase().replaceFirstChar { it.uppercase() }

    private fun year(e: JsonElement?): String = ((e as? JsonObject)?.get("year") as? JsonPrimitive)?.contentOrNull ?: "?"

    private fun JsonObject.str(key: String): String = (this[key] as? JsonPrimitive)?.contentOrNull.orEmpty()

    private fun JsonObject.bool(key: String): Boolean = (this[key] as? JsonPrimitive)?.contentOrNull == "true"

    private fun JsonObject.arr(key: String): List<String> = (this[key] as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
}
