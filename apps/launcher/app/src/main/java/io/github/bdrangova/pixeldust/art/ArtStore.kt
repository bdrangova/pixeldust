package io.github.bdrangova.pixeldust.art

import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.security.MessageDigest

internal enum class Layer { Pinned, Local, SteamGridDB }

internal data class ArtState(val layers: List<Layer>, val match: Int?) {
    val source get() = layers.firstOrNull()

    fun <T : Any> resolve(systemImage: () -> T?, read: (Layer) -> T?): T? {
        if (Layer.Pinned in layers) read(Layer.Pinned)?.let { return it }
        systemImage()?.let { return it }
        return layers.firstNotNullOfOrNull { if (it == Layer.Pinned) null else read(it) }
    }
}

// A cache record contains a provider ID followed by the validated image.
// Clearing the cache retains the ID so manual corrections survive a refill.
internal class ArtStore(private val root: File) {
    private fun file(id: String, layer: Layer): File {
        val hash = MessageDigest.getInstance("SHA-256").digest(id.toByteArray())
        return File(root, java.util.Base64.getUrlEncoder().encodeToString(hash) + "." + layer.name)
    }

    private fun File.match() = if (length() >= 4) DataInputStream(inputStream()).use { it.readInt() }
        .takeIf { it > 0 } else null

    fun state(id: String) = ArtState(Layer.entries.filter { file(id, it).length() > 4 },
        file(id, Layer.SteamGridDB).match())

    fun read(id: String, layer: Layer): ByteArray = DataInputStream(file(id, layer).inputStream()).use {
        it.readInt()
        it.limited()
    }

    fun save(id: String, layer: Layer, bytes: ByteArray, match: Int? = null) {
        require(bytes.isNotEmpty())
        write(file(id, layer), bytes, match)
    }

    // Keep the original file as the active tile, including on upgrades from the first cache.
    private fun variant(id: String, format: ArtFormat) =
        File(root, format.name + "." + file(id, Layer.SteamGridDB).name)

    fun saved(id: String, match: Int) = ArtFormat.entries.filter {
        val record = variant(id, it)
        record.length() > 4 && record.match() == match
    }

    fun savedImage(id: String, format: ArtFormat, match: Int): ByteArray =
        DataInputStream(variant(id, format).inputStream()).use {
            require(it.readInt() == match)
            it.limited()
        }

    fun keep(id: String, format: ArtFormat, match: Int, bytes: ByteArray) {
        require(bytes.isNotEmpty())
        write(variant(id, format), bytes, match)
    }

    fun select(id: String, format: ArtFormat, match: Int, bytes: ByteArray) {
        keep(id, format, match, bytes)
        save(id, Layer.SteamGridDB, bytes, match)
    }

    private fun write(dest: File, bytes: ByteArray, match: Int?) {
        root.mkdirs()
        val tmp = File.createTempFile("cover", ".tmp", root)
        try {
            DataOutputStream(tmp.outputStream()).use {
                it.writeInt(match ?: 0)
                it.write(bytes)
            }
            Files.move(tmp.toPath(), dest.toPath(), ATOMIC_MOVE)
        } finally {
            tmp.delete()
        }
    }

    fun remove(id: String, layer: Layer) {
        if (layer == Layer.SteamGridDB) ArtFormat.entries.forEach {
            Files.deleteIfExists(variant(id, it).toPath())
        }
        Files.deleteIfExists(file(id, layer).toPath())
    }

    private fun cached() = root.listFiles().orEmpty().filter { it.extension == Layer.SteamGridDB.name && it.length() > 4 }
    fun cacheBytes() = cached().sumOf { it.length() - 4 }
    fun clear() = cached().forEach { write(it, byteArrayOf(), it.match()) }
}
