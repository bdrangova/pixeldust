package io.github.bdrangova.pixeldust.backup

import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.lifecycleScope
import io.github.bdrangova.pixeldust.art.decode
import io.github.bdrangova.pixeldust.navigation.*
import io.github.bdrangova.pixeldust.library.Section
import io.github.bdrangova.pixeldust.library.Library
import java.io.File
import kotlinx.coroutines.*

internal fun Library.artworkEntries() = entries + items(Section.Systems) + items(Section.Collections)

internal class BackupMenus(
    private val host: ComponentActivity,
    private val session: Session,
    private val store: BackupStore,
    state: Bundle?,
) {
    private val menus get() = session.menus
    private var history = state?.getBoolean("backupHistory") == true
    private val staged = mutableListOf<File>()
    private var busy = false
    private var pendingExport: Uri? = null
    val blockingSettings get() = busy || staged.isNotEmpty()
    private val export = host.registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        pendingExport = uri
        deliverExport()
    }

    // A picker result can arrive before the first scan after Activity recreation.
    fun deliverExport() {
        val uri = pendingExport ?: return
        if (!session.library.loaded) return
        pendingExport = null
        val look = requireNotNull(session.personal).visible
        val entries = session.library.artworkEntries()
        val include = history
        task("Saving backup", {
            val data = store.snapshot(look, include, entries)
            require(uri.scheme == "content")
            store.export(data) { requireNotNull(host.contentResolver.openOutputStream(uri, "wt")) }
        }) { open("Backup saved.") }
    }
    private val picker = host.registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) read(uri)
    }

    fun saveState(out: Bundle) = out.putBoolean("backupHistory", history)

    private fun clear() {
        staged.forEach { it.delete() }
        staged.clear()
    }

    fun open(note: String = "") {
        if (busy) return
        clear()
        menus.menu("Backup and restore", note.ifEmpty { "Version 1 · Keep backups private. Only restore files you trust." },
            listOf(
                Option("Back up", "Preview") { previewExport() },
                Option("Restore", "Choose file") { pick { picker.launch(arrayOf("*/*")) } },
                Option("Back") { session.show(Sheet.Settings) },
            )) { session.show(Sheet.Settings) }
    }

    private fun pick(block: () -> Unit) {
        try {
            block()
        } catch (_: android.content.ActivityNotFoundException) {
            open("Android’s file picker is unavailable.")
        }
    }

    private fun quantity(count: Int, unit: String) = if (count == 1) "1 $unit" else "$count ${unit}s"

    private fun previewExport() {
        val library = session.library
        menus.menu("Back up · v1", "Settings, roles, collections, mappings and current theme. Excludes keys, clients, game files, saves and cover art.",
            listOf(
                Option("Include history", if (history) "Yes" else "No") {
                    history = !history
                    previewExport()
                },
                Option("Reconnect list", "Folders and artwork") {
                    val look = requireNotNull(session.personal).visible
                    val entries = session.library.artworkEntries()
                    task("Checking artwork", { store.snapshot(look, history, entries) }) {
                        reconnect(it, ::previewExport)
                    }
                },
                Option("Save backup", quantity(library.favorites.size, "favorite")) {
                    pick { export.launch("Pixeldust.pdxb") }
                },
                Option("Cancel") { open() },
            )) { open() }
    }

    private fun reconnect(data: Backup, back: () -> Unit) {
        menus.menu("Reconnect", "Use Game folders to grant access and rescan. Reapply local or pinned covers in Artwork.",
            buildList {
                add(Option("Back", run = back))
                data.folders.values.forEach { add(Option(it.name, "Folder", back)) }
                data.localArtwork.sorted().forEach { add(Option(it, "Cover", back)) }
            }, back)
    }

    private fun read(uri: Uri) {
        clear()
        val look = requireNotNull(session.personal).visible
        task("Checking backup", {
            require(uri.scheme == "content")
            val incoming = requireNotNull(host.contentResolver.openInputStream(uri)).buffered().use { input ->
                Archive.read(input) { bytes ->
                    decode(bytes, 1920).recycle()
                    store.images.mkdirs()
                    File.createTempFile("wall", ".img", store.images).also { file ->
                        staged.add(file)
                        file.outputStream().use { it.write(bytes); it.fd.sync() }
                    }.name
                }
            }
            incoming to incoming.changesFrom(store.snapshot(look, false, emptyList()))
        }) { (data, changes) -> preview(data, changes, false) }
    }

    private fun preview(data: Backup, differences: Map<String, String>, replaceHistory: Boolean) {
        val library = session.library
        val before = library.shelves
        fun back() = preview(data, differences, replaceHistory)
        fun changes() {
            menus.menu("Changes", "Added and removed favorites. Theme images are copied into private storage.",
                listOf(Option("Back", run = ::back)) + differences.map { (label, value) ->
                    Option(label, value, ::back)
                }, ::back)
        }
        val tracking = if (data.shelves.tracking) "on" else "off"
        menus.menu("Restore · v1", "Replaces settings, roles, groups, mappings and theme. Clears Undo. Recording after restore is $tracking.",
            buildList {
                add(Option("Cancel") { open() })
                add(Option("Review changes", "${library.favorites.size} → ${quantity(data.favorites.size, "favorite")}", ::changes))
                add(Option("Collections", "${before.folders.size + before.rules.size} → ${data.shelves.folders.size + data.shelves.rules.size}", ::changes))
                add(Option("Theme", "${session.personal?.visible?.palette} → ${data.look.palette}", ::changes))
                add(Option("Reconnect list", "${quantity(data.folders.size, "folder")} · ${quantity(data.localArtwork.size, "cover")}") {
                    reconnect(data, ::back)
                })
                if (data.history != null) add(Option("Opened titles", if (replaceHistory) "Replace" else "Keep local") {
                    preview(data, differences, !replaceHistory)
                }) else add(Option("Opened titles", "Keep local", ::back))
                add(Option("Replace and restart") {
                    task("Preparing restore", { store.prepare(data, replaceHistory) }) {
                        store.activate()
                        staged.clear()
                        host.recreate()
                    }
                })
            }) { open() }
    }

    private fun <T> task(title: String, work: () -> T, done: (T) -> Unit) {
        if (busy) return
        busy = true
        menus.menu(title, "Please wait", listOf(Option("Working…") {})) {}
        val page = menus.page
        host.lifecycleScope.launch {
            try {
                val result = withContext(Dispatchers.IO) { work() }
                busy = false
                if (menus.page === page && session.nav.sheet == Sheet.Menu) done(result) else clear()
            } catch (e: CancellationException) {
                clear()
                throw e
            } catch (e: Exception) {
                busy = false
                open(if (e is UnsupportedBackup) "Unsupported backup v${e.version}. Original file unchanged."
                    else "Could not finish. Check the file, permissions and free space.")
            }
        }
    }
}
