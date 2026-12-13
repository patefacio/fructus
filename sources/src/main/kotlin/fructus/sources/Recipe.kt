package fructus.sources

import fructus.model.Observation
import fructus.model.Period
import fructus.model.Series
import fructus.model.SeriesDescriptor
import fructus.model.Source
import java.math.BigDecimal
import java.math.RoundingMode

/** Fetches one source's files and turns them into series. */
interface Recipe {
    val source: Source
    fun build(cache: Cache): List<Series>
}

/** A series with `first`, `last` and the source's retrieval day filled in from its observations. */
fun series(descriptor: SeriesDescriptor, observations: List<Observation>): Series {
    require(observations.isNotEmpty()) { "${descriptor.id} has no observations" }
    return Series(
        descriptor = descriptor.copy(first = observations.first().period, last = observations.last().period),
        observations = observations,
    )
}

/** Values computed by fructus keep six decimal places: a millionth of a return. */
fun round6(value: Double): Double = BigDecimal.valueOf(value).setScale(6, RoundingMode.HALF_EVEN).toDouble()

/** A published percent, such as "43.81%" or "4.12", as a decimal fraction with the same digits. */
fun percentToFraction(text: String): Double =
    BigDecimal(text.trim().removeSuffix("%").replace(",", "")).movePointLeft(2).toDouble()

fun year(y: Int) = Period(year = y)
