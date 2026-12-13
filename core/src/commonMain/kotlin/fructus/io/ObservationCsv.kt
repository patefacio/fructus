package fructus.io

import fructus.columnName
import fructus.model.Component
import fructus.model.Observation
import fructus.model.ObservationStatus
import fructus.observation
import fructus.parsePeriod
import fructus.text
import fructus.valueOf

/**
 * A series' observations as CSV: `period`, one column per declared component in the declared
 * order, then `status` and `note`. A reported observation leaves `status` blank; a missing value
 * is an empty cell. Numbers are plain decimals, never exponents, so any tool reads them.
 */
object ObservationCsv {
    fun write(components: List<Component>, observations: List<Observation>): String = buildString {
        append((listOf("period") + components.map { it.columnName } + listOf("status", "note")).joinToString(","))
        append('\n')
        for (o in observations) {
            val cells = listOf(o.period!!.text()) +
                components.map { c -> o.valueOf(c)?.let(::plainDecimal) ?: "" } +
                listOf(statusText(o.status), quote(o.note))
            append(cells.joinToString(","))
            append('\n')
        }
    }

    fun read(csv: String): Pair<List<Component>, List<Observation>> {
        val lines = csv.lines().filter { it.isNotEmpty() }
        val header = splitLine(lines.first())
        require(header.first() == "period" && header.takeLast(2) == listOf("status", "note")) { "Unexpected CSV header: $header" }
        val components = header.drop(1).dropLast(2).map { name ->
            Component.entries.firstOrNull { it.columnName == name } ?: error("Unknown component column: $name")
        }
        val observations = lines.drop(1).map { line ->
            val cells = splitLine(line)
            observation(
                period = parsePeriod(cells[0]),
                values = components.withIndex().associate { (i, c) -> c to cells[i + 1].takeIf { it.isNotEmpty() }?.toDouble() },
                status = parseStatus(cells[components.size + 1]),
                note = cells[components.size + 2],
            )
        }
        return components to observations
    }

    /** A double as a plain decimal, with no exponent: `1.0E-4` is written `0.0001`. */
    fun plainDecimal(value: Double): String {
        val text = value.toString()
        val e = text.indexOfFirst { it == 'E' || it == 'e' }
        if (e < 0) return text.removeSuffix(".0").let { if (it == "-0") "0" else it }
        val negative = text.startsWith("-")
        val mantissa = text.substring(if (negative) 1 else 0, e)
        val exponent = text.substring(e + 1).toInt()
        val point = mantissa.indexOf('.').let { if (it < 0) mantissa.length else it }
        val digits = mantissa.replace(".", "")
        val newPoint = point + exponent
        val plain = when {
            newPoint <= 0 -> "0." + "0".repeat(-newPoint) + digits
            newPoint >= digits.length -> digits + "0".repeat(newPoint - digits.length)
            else -> digits.substring(0, newPoint) + "." + digits.substring(newPoint)
        }
        val trimmed = if ('.' in plain) plain.trimEnd('0').trimEnd('.') else plain
        return if (negative) "-$trimmed" else trimmed
    }

    private fun statusText(status: ObservationStatus): String =
        if (status == ObservationStatus.OBSERVATION_STATUS_REPORTED) "" else status.name.removePrefix("OBSERVATION_STATUS_").lowercase()

    private fun parseStatus(text: String): ObservationStatus =
        if (text.isEmpty()) ObservationStatus.OBSERVATION_STATUS_REPORTED
        else ObservationStatus.valueOf("OBSERVATION_STATUS_" + text.uppercase())

    private fun quote(text: String): String =
        if (text.any { it == ',' || it == '"' || it == '\n' }) "\"" + text.replace("\"", "\"\"") + "\"" else text

    private fun splitLine(line: String): List<String> {
        val cells = mutableListOf<String>()
        val cell = StringBuilder()
        var quoted = false
        var i = 0
        while (i < line.length) {
            val ch = line[i]
            when {
                quoted && ch == '"' && i + 1 < line.length && line[i + 1] == '"' -> { cell.append('"'); i++ }
                ch == '"' -> quoted = !quoted
                ch == ',' && !quoted -> { cells += cell.toString(); cell.clear() }
                else -> cell.append(ch)
            }
            i++
        }
        cells += cell.toString()
        return cells
    }
}
