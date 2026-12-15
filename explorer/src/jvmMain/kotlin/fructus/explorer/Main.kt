package fructus.explorer

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import java.io.File

/**
 * The desktop explorer: the repository's public `data/` and your own `~/.fructus/data`
 * (or `$FRUCTUS_HOME/data`), so local-only series are offered too. Run from the repository root.
 */
fun main() = application {
    var library by remember { mutableStateOf<Library?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        runCatching { Library.load(FileSource, dataFolders()) }.onSuccess { library = it }.onFailure { error = it.message }
    }
    Window(onCloseRequest = ::exitApplication, title = "fructus explorer", state = rememberWindowState(width = 1280.dp, height = 960.dp)) {
        ExplorerApp(library, error)
    }
}

/** The public data, then your own. */
fun dataFolders(): List<String> {
    val home = System.getenv("FRUCTUS_HOME") ?: (System.getProperty("user.home") + "/.fructus")
    return listOf(File("data").absolutePath, "$home/data")
}

/** Reads files from disk; the paths are absolute folders plus a relative file. */
object FileSource : TextSource {
    override suspend fun text(path: String): String? = File(path).takeIf { it.isFile }?.readText()
}
