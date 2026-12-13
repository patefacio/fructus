package fructus.sources

import com.squareup.moshi.Moshi
import com.squareup.wire.WireJsonAdapterFactory
import fructus.io.ObservationCsv
import fructus.model.Catalog
import fructus.model.Series
import fructus.model.SeriesDescriptor
import fructus.model.Source
import java.nio.file.Path
import kotlin.io.path.createDirectories
import kotlin.io.path.deleteIfExists
import kotlin.io.path.exists
import kotlin.io.path.listDirectoryEntries
import kotlin.io.path.writeText

/**
 * Writes a catalog in the layout of doc/design/data-model.md, and decides where each series may go.
 *
 * A series is public when every source behind it permits redistribution; it is then written to the
 * repository's `data/`. Every other series goes to `~/.fructus/data/`, never to the repository.
 */
object CatalogWriter {
    private val moshi = Moshi.Builder().add(WireJsonAdapterFactory()).build()

    fun <T : Any> json(type: Class<T>, value: T): String = moshi.adapter(type).indent("  ").toJson(value) + "\n"
    fun <T : Any> fromJson(type: Class<T>, text: String): T = moshi.adapter(type).fromJson(text)!!

    /** Splits series into those the repository may hold and those that stay local. */
    fun partition(series: List<Series>, sources: List<Source>): Pair<List<Series>, List<Series>> {
        val byId = sources.associateBy { it.id }
        return series.partition { s ->
            s.descriptor!!.segments.all { seg -> byId[seg.source_id]?.publishable == true }
        }
    }

    /** Replaces the catalog at `dir` with `series` and the sources they use. */
    fun write(dir: Path, version: String, series: List<Series>, sources: List<Source>) {
        val used = series.flatMap { s -> s.descriptor!!.segments.map { it.source_id } }.toSet()
        val sourceDir = dir.resolve("sources").createDirectories()
        val seriesDir = dir.resolve("series").createDirectories()
        for (old in sourceDir.listDirectoryEntries("*.json") + seriesDir.listDirectoryEntries("*.{json,csv}")) old.deleteIfExists()

        for (source in sources.filter { it.id in used }) {
            sourceDir.resolve("${source.id}.json").writeText(json(Source::class.java, source))
        }
        for (s in series.sortedBy { it.descriptor!!.id }) {
            val d = s.descriptor!!
            seriesDir.resolve("${d.id}.json").writeText(json(SeriesDescriptor::class.java, d))
            seriesDir.resolve("${d.id}.csv").writeText(ObservationCsv.write(d.components, s.observations))
        }
        val catalog = Catalog(
            version = version,
            series = series.map { SeriesDescriptor(id = it.descriptor!!.id, title = it.descriptor!!.title) }.sortedBy { it.id },
        )
        dir.resolve("catalog.json").writeText(json(Catalog::class.java, catalog))
    }

    fun exists(dir: Path) = dir.resolve("catalog.json").exists()
}
