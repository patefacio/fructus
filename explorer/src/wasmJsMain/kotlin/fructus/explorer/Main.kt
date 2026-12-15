package fructus.explorer

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.window.ComposeViewport
import kotlinx.browser.document
import kotlinx.browser.window
import kotlinx.coroutines.await
import org.w3c.fetch.Response

/** The web explorer: the public series, served beside the page under `data/`. */
@OptIn(ExperimentalComposeUiApi::class)
fun main() {
    ComposeViewport(document.body!!) {
        var library by remember { mutableStateOf<Library?>(null) }
        var error by remember { mutableStateOf<String?>(null) }
        LaunchedEffect(Unit) {
            runCatching { Library.load(FetchSource, listOf("data")) }.onSuccess { library = it }.onFailure { error = it.message }
        }
        ExplorerApp(library, error)
    }
}

object FetchSource : TextSource {
    override suspend fun text(path: String): String? {
        val response = window.fetch(path).await<Response>()
        return if (response.ok) response.text().await<JsString>().toString() else null
    }
}
