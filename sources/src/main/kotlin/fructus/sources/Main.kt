package fructus.sources

import java.nio.file.Path

/** The catalog version written by this build. */
const val CATALOG_VERSION = "0.1.0"

val recipes: List<Recipe> = listOf(TreasuryRecipe(), CpiRecipe(), GoldRecipe(), DamodaranRecipe(), FrenchRecipe(), ShillerRecipe())

/** `build ...` builds the series; `analyze ...` back-tests a portfolio of them (see [Analyze]). */
fun main(args: Array<String>) {
    when (args.firstOrNull()) {
        "build" -> build(args)
        "analyze" -> try {
            print(Analyze.run(args.drop(1)))
        } catch (e: IllegalArgumentException) {
            System.err.println(e.message)
            kotlin.system.exitProcess(2)
        }
        else -> error("usage: build [--refresh] [--data <dir>] [--home <dir>]\n   or: ${Analyze.USAGE.removePrefix("usage: ")}")
    }
}

/**
 * `build [--refresh] [--data <dir>] [--home <dir>]`
 *
 * Runs every recipe, then writes the series whose sources permit redistribution to the
 * repository's `data/` and every other series to `~/.fructus/data/`. When a copy of Simba's
 * spreadsheet is in `~/.fructus/inputs/simba/`, its series join the local ones.
 */
fun build(args: Array<String>) {
    fun option(name: String) = args.indexOf(name).takeIf { it >= 0 }?.let { args[it + 1] }
    val home = option("--home")?.let { FructusHome(Path.of(it)) } ?: FructusHome.default()
    val repoData = Path.of(option("--data") ?: "data")
    val cache = Cache(home, refresh = "--refresh" in args)

    val fetched = recipes.flatMap { recipe -> recipe.build(cache).also { println("${recipe.source.id}: ${it.size} series") } }
    val simba = SimbaWorkbook.find(home)?.let { path ->
        SimbaImport.series(path).also { println("${Sources.simba.id}: ${it.size} series from ${path.fileName}") }
    } ?: emptyList<fructus.model.Series>().also { println("${Sources.simba.id}: no workbook in ${SimbaWorkbook.folder(home)}") }
    val built = fetched + simba
    val (public, local) = CatalogWriter.partition(built, Sources.all)
    CatalogWriter.write(repoData, CATALOG_VERSION, public, Sources.all)
    CatalogWriter.write(home.data, CATALOG_VERSION, local, Sources.all)
    println("public: ${public.size} series -> ${repoData.toAbsolutePath()}")
    println("local only: ${local.size} series -> ${home.data}")
    for (s in built.sortedBy { it.descriptor!!.id }) {
        val d = s.descriptor!!
        println("  ${d.id}: ${d.first!!.year}-${d.last!!.year}")
    }
}
