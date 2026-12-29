package io.github.bdrangova.pixeldust.backup

import android.content.Context
import io.github.bdrangova.pixeldust.art.*
import io.github.bdrangova.pixeldust.library.*
import io.github.bdrangova.pixeldust.personalization.*
import io.github.bdrangova.pixeldust.sources.*
import io.github.bdrangova.pixeldust.storage.Preferences
import java.io.File
import java.io.OutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import kotlinx.serialization.json.Json

// Original installs use the unsuffixed files. Each activity stays bound to its
// starting bank, including any final onPause writes after a restore.
private fun bankMarker(context: Context) = File(context.noBackupFilesDir, "active-bank")

internal class BackupStore private constructor(private val context: Context, private val alternate: Boolean) {
    constructor(context: Context) : this(context, bankMarker(context).let { it.exists() && it.readText() == "1" })

    private val marker = bankMarker(context)
    fun inactiveBank() = BackupStore(context, !alternate)
    private fun prefs(name: String, second: Boolean = alternate) =
        context.getSharedPreferences(if (second) "${name}_second" else name, 0)
    val library = prefs("library")
    val personal = prefs("personalization")
    val preferences = Preferences(library, prefs("folder_index"))
    val images = File(context.noBackupFilesDir, "wallpapers")
    private val rules by lazy {
        library.getString("folderRules", null)?.let { Json.decodeFromString<Map<String, FolderRule>>(it) }.orEmpty()
    }

    fun reconnect(source: Source) = rules[source.tree]?.applyTo(source) ?: source

    fun snapshot(look: Look, history: Boolean, entries: List<Entry>): Backup {
        val nav = preferences.navigation()
        val mapping = preferences.mapping()
        val shelves = preferences.shelves()
        val favorites = preferences.favorites()
        val portable = shelves.copy(recent = emptyList())
        val recent = shelves.recent.takeIf { history }
        val retained = favorites + portable.retainedIds() + recent.orEmpty()
        val values = library.all
        val art = ArtStore(File(context.noBackupFilesDir, "covers"))
        return Backup(nav.mode, nav.swapped, mapping.reverseConfirm, mapping.reverseDetails,
            ArtFormat.preferred(library.getString("format", prefs("artwork").getString("format", null))),
            look, portable, preferences.choices(), favorites,
            values.filterKeys { it.startsWith("role-") }.mapKeys { it.key.removePrefix("role-") }
                .mapValues { Role.valueOf(it.value as String) },
            retained.mapNotNull { id -> (values["title-$id"] as? String)?.let { id to it } }.toMap(),
            rules + preferences.sources().associate { it.tree to FolderRule(it.name, it.mapping, it.excluded) },
            recent, coverReminders(entries, art))
    }

    private fun coverReminders(entries: List<Entry>, art: ArtStore): Set<String> {
        val covered = entries.distinctBy { it.id }.filter { entry ->
            art.state(entry.id).layers.any { it != Layer.SteamGridDB }
        }
        val labels = linkedSetOf<String>()
        for (entry in covered.sortedBy { it.id }) {
            val label = "${entry.title} · ${entry.directory?.kind ?: entry.system}"
            var ordinal = 1
            while (!labels.add(if (ordinal == 1) label else "$label ($ordinal)")) ordinal++
        }
        return labels
    }

    fun export(data: Backup, destination: () -> OutputStream) {
        // Keep both handles open and unlink immediately. Even a process death
        // during validation or provider I/O cannot leave a private archive.
        val temp = File.createTempFile("export", ".tmp", context.noBackupFilesDir)
        try {
            temp.inputStream().use { input ->
                temp.outputStream().buffered().use { output ->
                    check(temp.delete())
                    Archive.write(output, data) { name ->
                        File(images, name).readBytes().also { decode(it, ThemeLimits.renderEdge).recycle() }
                    }
                }
                destination().buffered().use { input.copyTo(it) }
            }
        } finally {
            temp.delete()
        }
    }

    fun prepare(data: Backup, history: Boolean) {
        data.validate()
        // Drain any pending apply() writes before staging. An interruption must
        // leave even the most recent edits durable in the original bank.
        for (current in listOf(library, prefs("folder_index"), personal)) {
            check(current.edit().commit())
        }
        val recent = if (history) requireNotNull(data.history) else preferences.shelves().recent
        val shelves = data.shelves.copy(recent = recent)
        val edit = prefs("library", !alternate).edit().clear()
            .putString("mode", data.mode.name).putBoolean("swapped", data.swapped)
            .putBoolean("reverseConfirm", data.reverseConfirm).putBoolean("reverseDetails", data.reverseDetails)
            .putString("format", data.format.name).putBoolean("returned", preferences.hasReturned)
            .putString("shelves", Json.encodeToString(shelves))
            .putString("choices", Json.encodeToString(data.choices))
            .putString("folderRules", Json.encodeToString(rules + data.folders))
            .putStringSet("favorites", data.favorites)
        data.roles.forEach { (id, role) -> edit.putString("role-$id", role.name) }
        if (!history) recent.forEach { id -> edit.putString("title-$id", library.getString("title-$id", null)) }
        data.titlesForRestore(history).forEach { (id, title) -> edit.putString("title-$id", title) }
        check(edit.commit())
        val index = prefs("folder_index", !alternate).edit().clear()
        for (local in preferences.sources()) {
            val updated = data.folders[local.tree]?.applyTo(local) ?: local
            val mapped = if (updated.mapping == local.mapping) updated else updated.copy(
                files = local.files.map { it.copy(system = updated.mapping ?: formats.getValue(it.main.ext)) })
            index.putString("tree-${local.tree}", Json.encodeToString(mapped))
        }
        check(index.commit())
        check(prefs("personalization", !alternate).edit().clear()
            .putString("looks", Json.encodeToString(Looks(data.look))).commit())
    }

    fun activate() {
        val temp = File(marker.parentFile, "next-bank")
        temp.outputStream().use {
            it.write(if (alternate) 48 else 49)
            it.fd.sync()
        }
        Files.move(temp.toPath(), marker.toPath(), ATOMIC_MOVE)
    }
}
