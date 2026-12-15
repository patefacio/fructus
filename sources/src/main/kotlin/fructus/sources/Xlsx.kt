package fructus.sources

import java.nio.file.Path
import java.util.zip.ZipFile
import javax.xml.stream.XMLInputFactory
import javax.xml.stream.XMLStreamConstants
import javax.xml.stream.XMLStreamReader

/**
 * The stored values of an `.xlsx` workbook's cells, read with the JDK alone: a workbook is a zip
 * of XML files, and a spreadsheet program saves each formula's last result beside it. Formulas are
 * not evaluated, so the values are those of the last save.
 *
 * The XML parser refuses DTDs and external entities, since the file comes from outside.
 */
class Xlsx(path: Path) : AutoCloseable {
    private val zip = ZipFile(path.toFile())
    private val sharedStrings: List<String> by lazy { readSharedStrings() }
    private val sheetPaths: Map<String, String> by lazy { readSheetPaths() }

    val sheetNames: List<String> get() = sheetPaths.keys.toList()

    /** A sheet's cells by reference (`B12`): a number as a Double, anything else as a String. */
    fun sheet(name: String): Sheet {
        val entry = sheetPaths[name] ?: error("No sheet named $name; the sheets are $sheetNames")
        val cells = HashMap<String, Any>()
        parse(entry) { r ->
            if (r.eventType == XMLStreamConstants.START_ELEMENT && r.localName == "c") {
                val ref = r.getAttributeValue(null, "r")
                val type = r.getAttributeValue(null, "t")
                var value: String? = null
                var inline = StringBuilder()
                while (r.hasNext()) {
                    val e = r.next()
                    if (e == XMLStreamConstants.START_ELEMENT && r.localName == "v") value = r.elementText
                    else if (e == XMLStreamConstants.START_ELEMENT && r.localName == "t") inline.append(r.elementText)
                    else if (e == XMLStreamConstants.END_ELEMENT && r.localName == "c") break
                }
                val cell: Any? = when (type) {
                    "s" -> value?.let { sharedStrings[it.toInt()] }
                    "inlineStr" -> inline.toString()
                    "str", "e" -> value
                    "b" -> value
                    else -> value?.takeIf { it.isNotEmpty() }?.toDouble()
                }
                if (ref != null && cell != null) cells[ref] = cell
            }
        }
        return Sheet(name, cells)
    }

    override fun close() = zip.close()

    private fun readSharedStrings(): List<String> {
        val out = mutableListOf<String>()
        if (zip.getEntry("xl/sharedStrings.xml") == null) return out
        var current: StringBuilder? = null
        parse("xl/sharedStrings.xml") { r ->
            when {
                r.eventType == XMLStreamConstants.START_ELEMENT && r.localName == "si" -> current = StringBuilder()
                r.eventType == XMLStreamConstants.START_ELEMENT && r.localName == "t" -> current?.append(r.elementText)
                r.eventType == XMLStreamConstants.END_ELEMENT && r.localName == "si" -> { out += current.toString(); current = null }
            }
        }
        return out
    }

    private fun readSheetPaths(): Map<String, String> {
        val targets = HashMap<String, String>()
        parse("xl/_rels/workbook.xml.rels") { r ->
            if (r.eventType == XMLStreamConstants.START_ELEMENT && r.localName == "Relationship") {
                targets[r.getAttributeValue(null, "Id")] = r.getAttributeValue(null, "Target")
            }
        }
        val sheets = LinkedHashMap<String, String>()
        parse("xl/workbook.xml") { r ->
            if (r.eventType == XMLStreamConstants.START_ELEMENT && r.localName == "sheet") {
                val id = (0 until r.attributeCount).first { r.getAttributeLocalName(it) == "id" }.let { r.getAttributeValue(it) }
                val target = targets.getValue(id).removePrefix("/").removePrefix("xl/")
                sheets[r.getAttributeValue(null, "name")] = "xl/$target"
            }
        }
        return sheets
    }

    private fun parse(entry: String, onEvent: (XMLStreamReader) -> Unit) {
        val factory = XMLInputFactory.newFactory().apply {
            setProperty(XMLInputFactory.SUPPORT_DTD, false)
            setProperty(XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES, false)
        }
        zip.getInputStream(zip.getEntry(entry) ?: error("No $entry in the workbook")).use { input ->
            val r = factory.createXMLStreamReader(input)
            try {
                while (r.hasNext()) {
                    r.next()
                    onEvent(r)
                }
            } finally {
                r.close()
            }
        }
    }

    /** One sheet's stored values. */
    class Sheet(val name: String, private val cells: Map<String, Any>) {
        operator fun get(ref: String): Any? = cells[ref]
        fun number(ref: String): Double? = cells[ref] as? Double
        fun text(ref: String): String? = cells[ref]?.let { if (it is Double) ObservationNumber.text(it) else it as String }
        fun number(column: String, row: Int): Double? = number("$column$row")
        fun text(column: String, row: Int): String? = text("$column$row")
    }
}

/** Column letters for a 1-based column number: 1 is A, 27 is AA. */
fun columnLetters(number: Int): String {
    var n = number
    val out = StringBuilder()
    while (n > 0) {
        val r = (n - 1) % 26
        out.insert(0, 'A' + r)
        n = (n - 1) / 26
    }
    return out.toString()
}

private object ObservationNumber {
    fun text(d: Double): String = if (d == kotlin.math.floor(d) && kotlin.math.abs(d) < 1e15) d.toLong().toString() else d.toString()
}
