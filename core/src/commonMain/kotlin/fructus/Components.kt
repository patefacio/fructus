package fructus

import fructus.model.Component
import fructus.model.Observation
import fructus.model.ObservationStatus
import fructus.model.Period

/** The value an observation holds for `component`, or null when it holds none. */
fun Observation.valueOf(component: Component): Double? = when (component) {
    Component.COMPONENT_TOTAL_RETURN -> total_return
    Component.COMPONENT_PRICE_RETURN -> price_return
    Component.COMPONENT_INCOME_RETURN -> income_return
    Component.COMPONENT_DIVIDEND_RETURN -> dividend_return
    Component.COMPONENT_INTEREST_RETURN -> interest_return
    Component.COMPONENT_CAPITAL_GAIN_DISTRIBUTION_RETURN -> capital_gain_distribution_return
    Component.COMPONENT_LEVEL -> level
    Component.COMPONENT_YIELD -> yield_
    Component.COMPONENT_INFLATION -> inflation
    Component.COMPONENT_UNSPECIFIED -> null
}

/** An observation holding `values`, one per component. */
fun observation(
    period: Period,
    values: Map<Component, Double?>,
    status: ObservationStatus = ObservationStatus.OBSERVATION_STATUS_REPORTED,
    note: String = "",
): Observation = Observation(
    period = period,
    total_return = values[Component.COMPONENT_TOTAL_RETURN],
    price_return = values[Component.COMPONENT_PRICE_RETURN],
    income_return = values[Component.COMPONENT_INCOME_RETURN],
    dividend_return = values[Component.COMPONENT_DIVIDEND_RETURN],
    interest_return = values[Component.COMPONENT_INTEREST_RETURN],
    capital_gain_distribution_return = values[Component.COMPONENT_CAPITAL_GAIN_DISTRIBUTION_RETURN],
    level = values[Component.COMPONENT_LEVEL],
    yield_ = values[Component.COMPONENT_YIELD],
    inflation = values[Component.COMPONENT_INFLATION],
    status = status,
    note = note,
)

/** The CSV column name of a component: `COMPONENT_TOTAL_RETURN` is `total_return`. */
val Component.columnName: String get() = name.removePrefix("COMPONENT_").lowercase()

/** `1954`, `1954-03` or `1954-Q2`. */
fun Period.text(): String = when {
    month != 0 -> "$year-${month.toString().padStart(2, '0')}"
    quarter != 0 -> "$year-Q$quarter"
    else -> "$year"
}

fun parsePeriod(text: String): Period {
    val parts = text.split("-")
    return when {
        parts.size == 1 -> Period(year = parts[0].toInt())
        parts[1].startsWith("Q") -> Period(year = parts[0].toInt(), quarter = parts[1].drop(1).toInt())
        else -> Period(year = parts[0].toInt(), month = parts[1].toInt())
    }
}
