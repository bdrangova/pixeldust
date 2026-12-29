package io.github.bdrangova.pixeldust.backup

import io.github.bdrangova.pixeldust.art.ArtFormat
import io.github.bdrangova.pixeldust.launch.Choices
import io.github.bdrangova.pixeldust.library.*
import io.github.bdrangova.pixeldust.navigation.Mode
import io.github.bdrangova.pixeldust.personalization.*
import io.github.bdrangova.pixeldust.sources.Source
import io.github.bdrangova.pixeldust.sources.systems
import java.io.*
import java.util.zip.*
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

// Folder rules only. Never accept a document list, file URI or grant from an archive.
@Serializable
internal data class FolderRule(val name: String, val mapping: String?, val excluded: Set<String>) {
    fun applyTo(source: Source) = source.copy(mapping = mapping, excluded = excluded)
}

@Serializable
internal data class Backup(
    val mode: Mode, val swapped: Boolean, val reverseConfirm: Boolean, val reverseDetails: Boolean,
    val format: ArtFormat, val look: Look, val shelves: Shelves, val choices: Choices,
    val favorites: Set<String>, val roles: Map<String, Role>, val titles: Map<String, String>,
    val folders: Map<String, FolderRule>, val history: List<String>?,
    val localArtwork: Set<String>,
) {
    fun validate() {
        require(shelves.recent.isEmpty())
        require(shelves.parents.values.none { it in shelves.parents })
        require(shelves.steamLinks.all { it.appId > 0 && it.title.isNotBlank() })
        require(shelves.steamLinks.distinctBy { it.id }.size == shelves.steamLinks.size)
        require(folders.values.all { it.mapping == null || it.mapping in systems })
        require(choices.custom.distinctBy { it.packageName }.size == choices.custom.size)
        // Personal tab names can contain joined emoji. The public theme format is stricter.
        require(look.layout.labels.all { (tab, text) ->
            tab in Section.tabs && text.isNotBlank() && text.length <= 20 && text.none { it.isISOControl() }
        })
        val layout = look.layout.copy(labels = emptyMap())
        Theme(1, "Backup", "Pixeldust", 1,
            look = look.copy(layout = layout, walls = emptyMap(), systemImages = emptyMap())).validate()
        require(look.walls.values.all { it in listOf("Plain", "Sunset", "Aurora") || wallpaperName.matches(it) })
        require(look.systemImages.values.all { wallpaperName.matches(it) })
        require(images.size <= 256)
    }

    // A title referenced only by imported history is private when that history is declined.
    fun titlesForRestore(includeHistory: Boolean): Map<String, String> {
        val retained = favorites + shelves.retainedIds() + if (includeHistory) history.orEmpty() else emptyList()
        return titles.filterKeys { it in retained }
    }

    fun changesFrom(old: Backup): Map<String, String> {
        fun change(same: Boolean) = if (same) "Same" else "Replace"
        return linkedMapOf(
            "Favorites" to "+${(favorites - old.favorites).size} / −${(old.favorites - favorites).size}",
            "Collections" to change(shelves.folders == old.shelves.folders && shelves.rules == old.shelves.rules),
            "Grouped copies" to change(shelves.parents == old.shelves.parents),
            "Roles" to change(roles == old.roles && shelves.extraRoles == old.shelves.extraRoles),
            "Role undo" to change(shelves.previousRoles == old.shelves.previousRoles),
            "Catalog actions" to change(shelves.catalogs == old.shelves.catalogs),
            "Hidden items" to change(shelves.hidden == old.shelves.hidden),
            "Remember opened items" to if (shelves.tracking == old.shelves.tracking) "Same"
                else if (shelves.tracking) "Off → On" else "On → Off",
            "Preferred artwork" to change(format == old.format),
            "Exclusive folders" to change(shelves.exclusive == old.shelves.exclusive),
            "Steam links" to change(shelves.steamLinks == old.shelves.steamLinks),
            "Runners and profiles" to change(choices == old.choices),
            "Folder rules" to change(folders.all { (key, rule) -> old.folders[key] == rule }),
            "Buttons" to change(reverseConfirm == old.reverseConfirm && reverseDetails == old.reverseDetails),
            "Screens" to change(mode == old.mode && swapped == old.swapped),
            "Appearance" to change(images.isEmpty() && look == old.look),
        )
    }

    val images get() = Looks(look).files().sorted()

    fun renamed(names: Map<String, String>) = copy(look = look.copy(
        walls = look.walls.mapValues { names[it.value] ?: it.value },
        systemImages = look.systemImages.mapValues { names.getValue(it.value) },
    ))
}

internal class UnsupportedBackup(val version: Int) : Exception()

// Length-framed, in sorted reference order. No archive path is used for extraction.
internal object Archive {
    private const val MAGIC = 0x50445842
    private const val VERSION = 1
    private const val META = 4 * 1024 * 1024
    private const val IMAGE = 20 * 1024 * 1024
    private const val TOTAL = 128 * 1024 * 1024

    fun write(output: OutputStream, backup: Backup, image: (String) -> ByteArray) {
        backup.validate()
        val crc = CRC32()
        val stream = DataOutputStream(CheckedOutputStream(output, crc))
        stream.writeInt(MAGIC)
        stream.writeInt(VERSION)
        var remaining = TOTAL
        fun block(bytes: ByteArray, limit: Int) {
            require(bytes.size in 1..minOf(limit, remaining))
            remaining -= bytes.size
            stream.writeInt(bytes.size)
            stream.write(bytes)
        }
        block(Json.encodeToString(backup).encodeToByteArray(), META)
        backup.images.forEach { block(image(it), IMAGE) }
        stream.writeLong(crc.value)
        stream.flush()
    }

    fun read(input: InputStream, stage: (ByteArray) -> String): Backup {
        val crc = CRC32()
        val stream = DataInputStream(CheckedInputStream(input, crc))
        require(stream.readInt() == MAGIC)
        val version = stream.readInt()
        if (version != VERSION) throw UnsupportedBackup(version)
        var remaining = TOTAL
        fun block(limit: Int): ByteArray {
            val size = stream.readInt()
            require(size in 1..minOf(limit, remaining))
            remaining -= size
            return ByteArray(size).also { stream.readFully(it) }
        }
        val backup = Json.decodeFromString<Backup>(block(META).decodeToString(throwOnInvalidSequence = true))
        backup.validate()
        val names = backup.images.associateWith { stage(block(IMAGE)) }
        require(crc.value == stream.readLong() && stream.read() == -1)
        return backup.renamed(names)
    }
}
