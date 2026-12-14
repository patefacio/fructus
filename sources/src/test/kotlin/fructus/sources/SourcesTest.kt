package fructus.sources

import fructus.model.Component
import fructus.model.Method
import fructus.model.Segment
import fructus.model.Series
import fructus.model.SeriesDescriptor
import fructus.model.Source
import java.nio.file.Files
import kotlin.io.path.exists
import kotlin.io.path.readText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SourcesTest {
    private fun seriesFrom(id: String, sourceId: String) = Series(
        descriptor = SeriesDescriptor(
            id = id, components = listOf(Component.COMPONENT_TOTAL_RETURN),
            segments = listOf(Segment(start = year(2000), end = year(2000), source_id = sourceId, method = Method.METHOD_AS_PUBLISHED)),
        ),
        observations = listOf(fructus.observation(year(2000), mapOf(Component.COMPONENT_TOTAL_RETURN to 0.01))),
    )

    @Test
    fun `a series from a source with unknown terms never goes to the repository`() {
        val open = seriesFrom("open", Sources.fedH15.id)
        val restricted = seriesFrom("restricted", Sources.french.id)
        val (public, local) = CatalogWriter.partition(listOf(open, restricted), Sources.all)
        assertEquals(listOf("open"), public.map { it.descriptor!!.id })
        assertEquals(listOf("restricted"), local.map { it.descriptor!!.id })
    }

    @Test
    fun `a series with one restricted segment stays local`() {
        val mixed = seriesFrom("mixed", Sources.fedH15.id).let { s ->
            s.copy(descriptor = s.descriptor!!.copy(segments = s.descriptor!!.segments + Segment(source_id = Sources.shiller.id)))
        }
        assertTrue(CatalogWriter.partition(listOf(mixed), Sources.all).first.isEmpty())
    }

    @Test
    fun `an unknown source is not publishable`() {
        assertTrue(CatalogWriter.partition(listOf(seriesFrom("x", "nobody")), Sources.all).first.isEmpty())
    }

    @Test
    fun `the catalog is written in the documented layout, with only the sources it uses`() {
        val dir = Files.createTempDirectory("fructus-catalog")
        CatalogWriter.write(dir, "0.0.1", listOf(seriesFrom("open", Sources.fedH15.id)), Sources.all)
        assertTrue(dir.resolve("catalog.json").exists())
        assertTrue(dir.resolve("sources/fed-h15.json").exists())
        assertFalse(dir.resolve("sources/french-data-library.json").exists())
        assertEquals("period,total_return,status,note\n2000,0.01,,\n", dir.resolve("series/open.csv").readText())
        val descriptor = CatalogWriter.fromJson(SeriesDescriptor::class.java, dir.resolve("series/open.json").readText())
        assertEquals("open", descriptor.id)
        val source = CatalogWriter.fromJson(Source::class.java, dir.resolve("sources/fed-h15.json").readText())
        assertEquals(Sources.fedH15, source)
    }

    @Test
    fun `FRED CSV skips blank values and averages days into months`() {
        val csv = "observation_date,X\n2003-01-02,2.0\n2003-01-03,4.0\n2003-02-03,\n2003-02-04,.\n2003-02-05,3.5\n2003-02-28,3.5\n"
        val monthly = Fred.monthly(Fred.parse(csv))
        assertEquals(listOf(3.0, 3.5), monthly.map { it.value })
        assertEquals(listOf(1, 2), monthly.map { it.month })
    }

    @Test
    fun `a source with written permission is publishable`() {
        val granted = seriesFrom("granted", Sources.damodaran.id)
        assertEquals(listOf("granted"), CatalogWriter.partition(listOf(granted), Sources.all).first.map { it.descriptor!!.id })
    }

    @Test
    fun `month-end values are each month's last published day`() {
        val csv = "observation_date,X\n2003-01-02,2.0\n2003-01-31,4.0\n2003-02-03,3.0\n2003-02-27,3.5\n2003-02-28,\n"
        assertEquals(listOf(4.0, 3.5), Fred.monthEnd(Fred.parse(csv)).map { it.value })
    }

    @Test
    fun `a French library CSV splits into titled sections`() {
        val csv = """
            |This file was created using the 202610 CRSP database.
            |
            |,Mkt-RF,SMB,HML,RF
            |192607,   2.89,  -2.42,  -2.75,   0.22
            |
            | Annual Factors: January-December
            |,Mkt-RF,SMB,HML,RF
            |  1927,  29.44,  -3.05,  -3.36,   3.12
            |  1928,  35.56,   3.73,  -5.26,   3.56
            |
            |Copyright 2026 Eugene F. Fama and Kenneth R. French
        """.trimMargin()
        val sections = FrenchRecipe().parse(csv)
        assertEquals(2, sections.size)
        val annual = sections.single { it.title == "Annual Factors: January-December" }
        assertEquals(mapOf(1927 to "29.44", 1928 to "35.56"), annual.column("Mkt-RF"))
        assertEquals(mapOf(1927 to "3.12", 1928 to "3.56"), annual.column("RF"))
    }

    @Test
    fun `a daily series' unfinished last month is left out`() {
        val csv = "observation_date,X\n2003-01-02,2.0\n2003-01-31,4.0\n2003-02-03,3.0\n2003-02-10,3.5\n"
        assertEquals(listOf(1), Fred.monthly(Fred.parse(csv)).map { it.month })
    }

    @Test
    fun `published percents keep their digits`() {
        assertEquals(0.4381, percentToFraction("43.81%"))
        assertEquals(-0.083, percentToFraction("-8.30%"))
        assertEquals(0.0412, percentToFraction("4.12"))
    }

    @Test
    fun `the Damodaran table is read by its headers`() {
        // A made-up table in the page's shape; the values are not data.
        val headers = DamodaranRecipe().columns.map { it.header }
        val html = buildString {
            append("<table><tr><td></td><td>Annual Returns on Investments in</td></tr>")
            append("<tr><td>Year</td>")
            headers.forEach { append("<td>${it.replace("&", "&amp;")}</td>") }
            append("<td>S&amp;P 500 (includes dividends)3</td></tr>")
            append("<tr><td>1990</td>")
            headers.indices.forEach { append("<td>${it + 1}.50%</td>") }
            append("<td>$ 143.81</td></tr>")
            append("<tr><td>1991</td>")
            headers.indices.forEach { append("<td>-${it + 1}.25%</td>") }
            append("<td>$ 131.88</td></tr></table>")
        }
        val table = DamodaranRecipe().parse(html)
        assertEquals(listOf(1990 to 0.015, 1991 to -0.0125), table.getValue("S&P 500 (includes dividends)"))
        assertEquals(listOf(1990 to 0.075, 1991 to -0.0725), table.getValue("Gold*"))
    }
}
