package fructus.math

/** A monthly value: the month is 1 to 12. */
data class MonthValue(val year: Int, val month: Int, val value: Double)

object Compounding {
    /**
     * Compounds monthly returns into calendar-year returns. A year is produced only when all
     * twelve of its months are present, so a partial first or last year is left out.
     */
    fun annualFromMonthly(monthly: List<MonthValue>): Map<Int, Double> =
        monthly.groupBy { it.year }
            .filterValues { months -> months.map { it.month }.toSet() == (1..12).toSet() }
            .mapValues { (_, months) -> months.fold(1.0) { growth, m -> growth * (1.0 + m.value) } - 1.0 }
            .toList().sortedBy { it.first }.toMap()

    /** The change from each value to the next, keyed by the later key: `level[k] / level[k-1] - 1`. */
    fun changes(levels: Map<Int, Double>): Map<Int, Double> {
        val keys = levels.keys.sorted()
        return keys.zipWithNext().associate { (before, after) -> after to levels.getValue(after) / levels.getValue(before) - 1.0 }
    }
}
