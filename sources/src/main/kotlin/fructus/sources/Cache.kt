package fructus.sources

import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.nio.file.Files
import java.nio.file.Path
import java.security.MessageDigest
import java.time.Duration
import java.time.LocalDate
import java.util.Properties
import kotlin.io.path.createDirectories
import kotlin.io.path.exists
import kotlin.io.path.inputStream
import kotlin.io.path.outputStream
import kotlin.io.path.readBytes

/**
 * Where fructus keeps what it downloads and what it may not publish: `~/.fructus`, or the folder
 * named by `FRUCTUS_HOME`. Nothing under it belongs in a repository.
 *
 * - `cache/<source-id>/<file>`: each downloaded file as fetched, with a `.meta` file beside it
 *   recording the URL, the day it was fetched and its SHA-256.
 * - `data/`: the catalog of series whose sources do not permit redistribution, in the same
 *   layout as the repository's `data/`.
 */
class FructusHome(val root: Path) {
    val cache: Path get() = root.resolve("cache")
    val data: Path get() = root.resolve("data")

    companion object {
        fun default(): FructusHome =
            FructusHome(Path.of(System.getenv("FRUCTUS_HOME") ?: (System.getProperty("user.home") + "/.fructus")))
    }
}

/** A downloaded file and when it was fetched. */
data class Fetched(val path: Path, val url: String, val retrievedOn: String, val sha256: String) {
    fun text(): String = String(path.readBytes(), Charsets.UTF_8)
}

/**
 * Downloads each file once and reuses it, so a rebuild works offline and a source's
 * `retrieved_on` changes only when the file is fetched again. `refresh` fetches everything anew.
 */
class Cache(private val home: FructusHome, private val refresh: Boolean = false) {
    private val client = HttpClient.newBuilder()
        .version(HttpClient.Version.HTTP_1_1)
        .followRedirects(HttpClient.Redirect.NORMAL)
        .connectTimeout(Duration.ofSeconds(30))
        .build()

    fun fetch(sourceId: String, fileName: String, url: String): Fetched {
        val dir = home.cache.resolve(sourceId).createDirectories()
        val file = dir.resolve(fileName)
        val meta = dir.resolve("$fileName.meta")
        if (!refresh && file.exists() && meta.exists()) {
            val props = Properties().apply { meta.inputStream().use { load(it) } }
            if (props.getProperty("url") == url) {
                return Fetched(file, url, props.getProperty("retrieved_on"), props.getProperty("sha256"))
            }
        }
        val request = HttpRequest.newBuilder(URI.create(url))
            .timeout(Duration.ofSeconds(60))
            .header("User-Agent", "fructus/0.1 (+https://github.com/patefacio/fructus)")
            .GET()
            .build()
        val bytes = withRetries(url) {
            val response = client.send(request, HttpResponse.BodyHandlers.ofByteArray())
            check(response.statusCode() == 200) { "GET $url returned ${response.statusCode()}" }
            response.body()
        }
        Files.write(file, bytes)
        val fetched = Fetched(file, url, LocalDate.now().toString(), sha256(bytes))
        Properties().apply {
            setProperty("url", url)
            setProperty("retrieved_on", fetched.retrievedOn)
            setProperty("sha256", fetched.sha256)
        }.also { props -> meta.outputStream().use { props.store(it, null) } }
        return fetched
    }

    private fun <T> withRetries(url: String, attempts: Int = 4, fetch: () -> T): T {
        var last: Exception? = null
        repeat(attempts) { attempt ->
            try {
                return fetch()
            } catch (e: java.io.IOException) {
                last = e
                Thread.sleep(1000L * (attempt + 1))
            }
        }
        throw java.io.IOException("GET $url failed after $attempts attempts", last)
    }

    private fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
}
