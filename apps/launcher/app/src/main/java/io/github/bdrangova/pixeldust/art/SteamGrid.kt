package io.github.bdrangova.pixeldust.art

import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URI
import java.net.URLEncoder
import java.time.Instant
import java.time.ZoneOffset
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

internal class BadImage(reason: String) : ArtError(reason)
internal open class ArtError(val reason: String) : IOException(reason)

internal fun InputStream.limited(limit: Int = 8 * 1024 * 1024): ByteArray =
    readNBytes(limit + 1).also { if (it.size > limit) throw BadImage("Image or response too large") }

@Serializable
internal data class Match(val id: Int, val name: String, val release_date: Long? = null) {
    val year get() = release_date?.takeIf { it in 1..4102444800L }
        ?.let { Instant.ofEpochSecond(it).atZone(ZoneOffset.UTC).year.toString() }.orEmpty()
}

@Serializable
internal data class Cover(val url: String, val width: Int, val height: Int, val thumb: String? = null)

@Serializable
private data class Response<T>(val data: T)

internal fun statusError(code: Int) = when (code) {
    401, 403 -> "Invalid SteamGridDB key"
    404 -> "No match"
    429 -> "Rate limited. Try again later"
    else -> "Service unavailable ($code)"
}

private fun request(url: String, key: String?): ByteArray {
    val connection = URI(url).toURL().openConnection() as HttpURLConnection
    try {
        connection.instanceFollowRedirects = false
        connection.connectTimeout = 5000
        connection.readTimeout = 8000
        connection.useCaches = false
        if (key != null) connection.setRequestProperty("Authorization", "Bearer $key")
        val code = connection.responseCode
        if (key == null && code in listOf(403, 404, 410)) throw BadImage("Cover unavailable")
        if (code != 200) throw ArtError(statusError(code))
        val data = connection.inputStream.use { it.limited(if (key == null) 8388608 else 524288) }
        if (connection.contentEncoding == null && connection.contentLength >= 0 &&
            data.size != connection.contentLength) throw BadImage("Incomplete download")
        return data
    } finally {
        connection.disconnect()
    }
}

internal class SteamGrid(private val key: String, private val fetch: (String, String?) -> ByteArray = ::request) {
    private val json = Json { ignoreUnknownKeys = true }

    private fun download(url: String, token: String?): ByteArray {
        if (Thread.currentThread().isInterrupted) throw InterruptedException()
        return try {
            fetch(url, token)
        } catch (e: java.net.SocketTimeoutException) {
            if (Thread.currentThread().isInterrupted) throw e
            fetch(url, token)
        }
    }

    private inline fun <reified T> get(path: String): T {
        if (key.isBlank()) throw ArtError("Add a SteamGridDB key in Settings → Artwork")
        val data = download("https://www.steamgriddb.com/api/v2/$path", key)
        return json.decodeFromString<Response<T>>(data.decodeToString()).data
    }

    fun search(name: String): List<Match> {
        val term = URLEncoder.encode(name.trim(), "UTF-8").replace("+", "%20").replace(".", "%2E")
        return get<List<Match>>("search/autocomplete/$term").filter { it.id > 0 }
    }

    fun resolve(saved: Int?, steam: Int?, title: String): Int {
        saved?.let { return it }
        if (steam != null) return get<Match>("games/steam/$steam").id.takeIf { it > 0 }
            ?: throw ArtError("No match")
        val found = search(title)
        if (found.isEmpty()) throw ArtError("No match")
        return found.singleOrNull { it.name.trim().equals(title.trim(), ignoreCase = true) }?.id
            ?: throw ArtError("Choose a match in Details")
    }

    fun covers(id: Int, format: ArtFormat = ArtFormat.Square): List<Cover> {
        val results = try {
            get<List<Cover>>(format.request(id))
        } catch (e: ArtError) {
            if (e.reason == "No match") emptyList() else throw e
        }
        return results.filter(format::accepts).ifEmpty { throw ArtError("No cover available") }
    }

    // A bad asset should not starve the next title. Network and account
    // failures still stop the queue instead of multiplying requests.
    fun firstUsable(id: Int, format: ArtFormat, normalize: (ByteArray) -> ByteArray): ByteArray {
        for (cover in covers(id, format).take(3)) {
            try {
                return normalize(image(cover))
            } catch (_: BadImage) {
                continue
            }
        }
        throw ArtError("No cover available")
    }

    fun thumbnail(cover: Cover): ByteArray {
        val small = cover.thumb?.takeIf {
            it.startsWith("https://cdn2.steamgriddb.com/") || it.startsWith("https://cdn.steamgriddb.com/")
        }
        return if (small == null) image(cover) else image(cover.copy(url = small))
    }

    fun image(cover: Cover): ByteArray {
        val uri = try {
            URI(cover.url)
        } catch (_: java.net.URISyntaxException) {
            throw BadImage("Malformed image address")
        }
        require(uri.scheme == "https" && uri.rawAuthority in setOf("cdn2.steamgriddb.com", "cdn.steamgriddb.com"))
        return download(cover.url, null)
    }
}
