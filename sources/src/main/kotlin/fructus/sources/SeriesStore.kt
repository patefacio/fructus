package fructus.sources

import fructus.analysis.ReturnSeries
import fructus.io.ObservationCsv
import fructus.model.Component
import java.nio.file.Path
import kotlin.io.path.exists
import kotlin.io.path.readText

/**
 * Reads built series by id: from the repository's `data/` first, then from `~/.fructus/data`,
 * where the local-only series are. A price index is read as its inflation, anything else as its
 * total return.
 */
class SeriesStore(private val folders: List<Path>) {
    fun file(id: String): Path? = folders.map { it.resolve("series/$id.csv") }.firstOrNull { it.exists() }

    fun has(id: String): Boolean = file(id) != null

    fun returns(id: String): ReturnSeries {
        val path = file(id) ?: error("No series $id in ${folders.joinToString(" or ")}. Run build first.")
        val (components, observations) = ObservationCsv.read(path.readText())
        val component = when {
            Component.COMPONENT_TOTAL_RETURN in components -> Component.COMPONENT_TOTAL_RETURN
            Component.COMPONENT_INFLATION in components -> Component.COMPONENT_INFLATION
            else -> error("$id has neither a total return nor an inflation column: $components")
        }
        return ReturnSeries.from(observations, component)
    }

    companion object {
        fun default(repoData: Path = Path.of("data"), home: FructusHome = FructusHome.default()) = SeriesStore(listOf(repoData, home.data))
    }
}
