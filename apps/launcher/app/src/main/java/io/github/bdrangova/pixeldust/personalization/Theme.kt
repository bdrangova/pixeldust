package io.github.bdrangova.pixeldust.personalization

import io.github.bdrangova.pixeldust.library.Section
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.io.InputStream
import java.util.zip.CRC32
import java.util.zip.ZipFile

private val asset = Regex("assets/[a-zA-Z0-9_-]{1,48}[.]png")
private val slots = Screen.entries.flatMap { screen ->
    (listOf("global") + Section.tabs.map { "tab:$it" }).map { "$screen:$it" }
}

internal class ThemeError(message: String) : Exception(message)

@Serializable
internal data class Theme(
    val version: Int,
    val name: String,
    val author: String,
    val revision: Int,
    val required: List<String> = emptyList(),
    val optional: List<String> = emptyList(),
    val look: Look,
) {
    private val supported get() = setOf("grid", "style", "wallpapers")
    val fallback get() = (optional - supported).distinct()
    val fallbackNotice: String get() {
        val missing = fallback
        if (missing.isEmpty()) return ""
        val extra = if (missing.size > 3) " and ${missing.size - 3} more" else ""
        return "Using fallback for ${missing.take(3).joinToString()}$extra. "
    }

    fun validate() {
        if (version != 1) throw ThemeError("This launcher supports theme version 1 only.")
        fun label(value: String) = value.length in 1..40 && value.isNotBlank() &&
            value.none { it.isISOControl() || it.category == CharCategory.FORMAT }
        require(label(name) && label(author) && revision > 0)
        require((required + optional).all { it.matches(Regex("[a-z][a-z0-9-]{0,31}")) })
        if (!supported.containsAll(required)) throw ThemeError("Unsupported required feature: ${(required - supported).first()}")
        require(look.systemImages.isEmpty())
        require(look.walls.all { (key, value) ->
            key in slots && (value in listOf("Plain", "Sunset", "Aurora") || asset.matches(value))
        })
        with(look.layout) {
            require(order.size == Section.tabs.size && order.containsAll(Section.tabs))
            require(order.containsAll(hidden) && tabs.isNotEmpty())
            require(labels.all { (key, text) -> key in order && label(text) && text.length <= 20 })
            require(columns == 0 || columns in 2..8)
            require(width in listOf(0, 96, 128, 160, 192) && height in listOf(0, 48, 64, 84, 112, 144))
            require(gap in listOf(0, 4, 8, 12, 16))
        }
    }
}

internal fun Look.keepOverrides(owner: Look) = copy(
    palette = owner.palette.takeUnless { it == Look().palette } ?: palette,
    density = owner.density.takeUnless { it == Density.Standard } ?: density,
    layout = owner.layout.takeUnless { it == Layout() } ?: layout,
    styling = owner.styling.takeUnless { it == Styling() } ?: styling,
    // A personal Both choice also covers theme-specific screens at this scope.
    walls = walls.filterKeys { "Both:${it.substringAfter(':')}" !in owner.walls } + owner.walls,
    systemImages = owner.systemImages,
)

// Never extract archive paths. The caller owns staged files even if cancellation interrupts delivery.
internal fun readTheme(input: InputStream, cache: File, stage: (ByteArray) -> String): Theme {
    val archive = File.createTempFile("theme", ".zip", cache)
    try {
        archive.outputStream().use { out ->
            val buffer = ByteArray(8192)
            var remaining = ThemeLimits.archiveBytes
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                remaining -= count
                require(remaining >= 0)
                out.write(buffer, 0, count)
            }
        }
        return ZipFile(archive).use { zip ->
            require(zip.size() in 1..(ThemeLimits.images + 1))
            val entries = zip.entries().asSequence().associateBy { it.name }
            require(entries.size == zip.size())
            // Reject oversized packages before decoding or staging the first wallpaper.
            for ((path, entry) in entries) {
                val limit = if (path == "theme.json") ThemeLimits.manifestBytes else ThemeLimits.imageBytes
                require(entry.size in 1..limit.toLong())
            }
            require(entries.values.sumOf { it.size } <= ThemeLimits.expandedBytes)
            fun bytes(path: String): ByteArray {
                val entry = entries.getValue(path)
                val data = ByteArray(entry.size.toInt())
                zip.getInputStream(entry).use { stream ->
                    var offset = 0
                    while (offset < data.size) {
                        val count = stream.read(data, offset, data.size - offset)
                        require(count > 0)
                        offset += count
                    }
                    require(stream.read() == -1)
                }
                require(CRC32().apply { update(data) }.value == entry.crc)
                return data
            }
            val manifest = bytes("theme.json").decodeToString(throwOnInvalidSequence = true)
            val theme = Json.decodeFromString<Theme>(manifest)
            theme.validate()
            val paths = theme.look.walls.values.filter(asset::matches).toSet()
            require(entries.keys == paths + "theme.json")
            var decoded = 0L
            val local = paths.associateWith { path ->
                val data = bytes(path)
                decoded += ThemeLimits.cost(data)
                if (decoded > ThemeLimits.decodedBytes)
                    throw ThemeError("Theme exceeds 32 MiB decoded. Use fewer or smaller wallpapers.")
                stage(data)
            }
            theme.copy(look = theme.look.copy(walls = theme.look.walls.mapValues { local[it.value] ?: it.value }))
        }
    } finally {
        archive.delete()
    }
}
