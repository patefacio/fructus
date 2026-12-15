package fructus.sources

import fructus.model.Basis
import fructus.model.Component
import fructus.model.Frequency
import fructus.model.Measurement
import fructus.model.Method
import fructus.model.Segment
import fructus.model.Series
import fructus.model.SeriesDescriptor
import fructus.model.Vehicle
import fructus.observation
import java.nio.file.Path
import kotlin.io.path.name

/**
 * Turns the Data_Series sheet of your own copy of Simba's spreadsheet into fructus series, one per
 * column, with ids such as `simba-tsm-us`. Funds are marked as funds, since their returns are net
 * of expense ratios; the index columns as indexes; the inflation column as a statistic. They are
 * written to `~/.fructus/data` only (see [Sources.simba]).
 */
object SimbaImport {
    fun series(workbook: Path): List<Series> = Xlsx(workbook).use { xlsx ->
        val sheet = SimbaWorkbook(xlsx)
        sheet.columns.map { column -> series(column, workbook.name) }
    }

    fun id(column: SimbaWorkbook.Column): String =
        "simba-" + column.name.lowercase().replace("&", " and ").replace(Regex("[^a-z0-9]+"), "-").trim('-')

    private fun series(column: SimbaWorkbook.Column, fileName: String): Series {
        val inflation = column.name.startsWith("Inflation", ignoreCase = true)
        val component = if (inflation) Component.COMPONENT_INFLATION else Component.COMPONENT_TOTAL_RETURN
        val fund = Regex("^[A-Z]{4,5}X$").matches(column.shortName)
        val observations = column.nominal.toSortedMap().map { (y, r) -> observation(year(y), mapOf(component to round6(r))) }
        val spliced = column.firstRealYear?.let { it > observations.first().period!!.year } == true
        return series(
            SeriesDescriptor(
                id = id(column),
                title = "${column.name} (Simba's spreadsheet${if (column.shortName.isNotEmpty() && column.shortName != column.name) ", ${column.shortName}" else ""})",
                description = "Annual nominal returns from the Data_Series sheet of the user's own copy of Simba's backtesting spreadsheet ($fileName), column ${column.letters}." +
                    (if (spliced) " Years before ${column.firstRealYear} are the workbook's splice of indexes and models." else ""),
                frequency = Frequency.FREQUENCY_ANNUAL,
                basis = Basis.BASIS_NOMINAL,
                currency = "USD",
                components = listOf(component),
                measurement = Measurement.MEASUREMENT_POINT_TO_POINT,
                vehicle = when {
                    inflation -> Vehicle.VEHICLE_STATISTIC
                    fund -> Vehicle.VEHICLE_FUND
                    else -> Vehicle.VEHICLE_INDEX
                },
                segments = listOf(
                    Segment(
                        start = observations.first().period, end = observations.last().period,
                        source_id = Sources.simba.id, source_location = "$fileName, Data_Series column ${column.letters} (\"${column.name}\")",
                        method = Method.METHOD_CONVERTED, method_notes = "Percent to decimal fraction, six places.",
                    ),
                ),
                tags = listOf("restricted", "bring-your-own"),
            ),
            observations,
        )
    }
}
