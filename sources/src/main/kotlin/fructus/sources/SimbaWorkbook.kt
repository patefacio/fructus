package fructus.sources

import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.extension
import kotlin.io.path.getLastModifiedTime
import kotlin.io.path.isRegularFile
import kotlin.io.path.name

/**
 * Your own copy of Simba's backtesting spreadsheet (the Bogleheads community workbook), read for
 * its annual returns. Its terms allow personal, non-commercial, educational use, so nothing read
 * from it is published: series built from it go to `~/.fructus/data` only.
 *
 * The `Data_Series` sheet holds the returns the rest of the workbook uses: one column per series,
 * with its long name in row 1, its short name or ticker in row 2, the year of its first real
 * return in row 4, and the years from row 8 down, first nominal and then, in a second block, real.
 * Values are in percent. Each fund's column is already extended back before the fund existed and
 * adjusted for its expense ratio, as the workbook's Raw_Data sheet splices it.
 */
class SimbaWorkbook(private val xlsx: Xlsx) {
    /** One column of Data_Series. */
    data class Column(
        val letters: String,
        val name: String,
        val shortName: String,
        val firstRealYear: Int?,
        /** Year to nominal return, as a fraction. */
        val nominal: Map<Int, Double>,
        /** Year to real return, as a fraction, from the second block. */
        val real: Map<Int, Double>,
    )

    private val data by lazy { xlsx.sheet("Data_Series") }

    /** The year rows of the nominal block (from row 8) and of the real block, found by their labels. */
    private val nominalRows: Map<Int, Int> by lazy { yearRows(8) }
    private val realRows: Map<Int, Int> by lazy {
        val label = (nominalRows.values.max() + 1..nominalRows.values.max() + 40)
            .first { data.text("A", it)?.startsWith("Real returns", ignoreCase = true) == true }
        yearRows(label + 1)
    }

    private fun yearRows(from: Int): Map<Int, Int> {
        val rows = LinkedHashMap<Int, Int>()
        var r = from
        while (true) {
            val y = data.number("A", r)?.takeIf { it == kotlin.math.floor(it) && it in 1800.0..2200.0 } ?: break
            rows[y.toInt()] = r
            r++
        }
        require(rows.size > 50) { "Data_Series: expected year rows from row $from, found ${rows.size}" }
        return rows
    }

    /** Every column with a name in row 1 and at least one return. */
    val columns: List<Column> by lazy {
        (2..200).mapNotNull { n ->
            val col = columnLetters(n)
            val name = data.text(col, 1)?.trim()?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            if (name.startsWith("Rows in", ignoreCase = true)) return@mapNotNull null
            val nominal = nominalRows.mapNotNull { (y, r) -> data.number(col, r)?.let { y to it / 100.0 } }.toMap()
            if (nominal.isEmpty()) return@mapNotNull null
            val real = realRows.mapNotNull { (y, r) -> data.number(col, r)?.let { y to it / 100.0 } }.toMap()
            Column(col, name, data.text(col, 2)?.trim().orEmpty(), data.number(col, 4)?.toInt(), nominal, real)
        }
    }

    fun column(name: String): Column = columns.firstOrNull { it.name == name } ?: error("No Data_Series column named $name")

    companion object {
        /** Where a copy of the workbook is looked for: `~/.fructus/inputs/simba/`. */
        fun folder(home: FructusHome): Path = home.root.resolve("inputs/simba")

        /** The newest `.xlsx` in [folder], or null when there is none. */
        fun find(home: FructusHome = FructusHome.default()): Path? {
            val dir = folder(home)
            if (!Files.isDirectory(dir)) return null
            return Files.list(dir).use { files ->
                files.filter { it.isRegularFile() && it.extension == "xlsx" && !it.name.startsWith("~$") }
                    .max(compareBy { it.getLastModifiedTime() }).orElse(null)
            }
        }
    }
}
