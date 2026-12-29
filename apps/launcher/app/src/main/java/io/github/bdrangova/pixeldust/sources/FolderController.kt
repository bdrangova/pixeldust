package io.github.bdrangova.pixeldust.sources

import android.content.Intent
import android.provider.DocumentsContract
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.net.toUri
import androidx.lifecycle.lifecycleScope
import io.github.bdrangova.pixeldust.library.Section
import io.github.bdrangova.pixeldust.navigation.*
import kotlinx.coroutines.*

class FolderController(private val host: ComponentActivity, private val session: Session,
                       private val recover: (Source) -> Source) {
    private val reader = TreeReader(host.contentResolver)
    private val library = session.library
    private val menus = session.menus
    private var scan: Job? = null
    private var pending: Pair<Source, Preview>? = null
    private var failure: Source? = null
    private var reconnect: Source? = null
    private val picker = host.registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val uri = result.data?.data
        val expected = reconnect
        reconnect = null
        if (result.resultCode != android.app.Activity.RESULT_OK || uri == null) return@registerForActivityResult
        if (expected != null && expected.tree != uri.toString()) {
            session.fail("Select the original folder. Add a different folder as a new source instead.")
            return@registerForActivityResult
        }
        val existing = library.sources.find { it.tree == uri.toString() }
        val path = DocumentsContract.getTreeDocumentId(uri)
        start(existing ?: recover(Source(uri.toString(), path.substringAfterLast('/').substringAfterLast(':').ifBlank { path })))
    }

    private fun pick(source: Source? = null) {
        reconnect = source
        try {
            picker.launch(Intent(Intent.ACTION_OPEN_DOCUMENT_TREE)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
                .putExtra(DocumentsContract.EXTRA_INITIAL_URI, source?.let { it.tree.toUri() }))
        } catch (_: android.content.ActivityNotFoundException) {
            session.fail("Android’s folder picker is unavailable.")
        }
    }

    private fun hasGrant(tree: String) = host.contentResolver.persistedUriPermissions.any {
        it.isReadPermission && it.uri.toString() == tree
    }

    suspend fun checkAccess() {
        for (source in library.sources) {
            val offline = withContext(Dispatchers.IO) {
                !hasGrant(source.tree) ||
                    !reader.readable(source.tree)
            }
            if (offline != source.offline && source in library.sources) session.updateSource(source.copy(offline = offline))
        }
    }

    fun folders() {
        val ready = pending
        val error = failure
        val hint = if (error == null) "Read-only access · Scans never move or delete files."
            else "Scan incomplete. Reconnect storage or grant access again. Previous records were kept."
        menus.menu("Game folders", hint, buildList {
            when {
                scan?.isActive == true -> {
                    add(Option("Continue browsing", "Scanning…") { session.show(null) })
                    add(Option("Cancel scan") { scan?.cancel(); scan = null; folders() })
                }
                ready != null -> {
                    add(Option("Preview scan", ready.first.name) { preview(ready.first, ready.second) })
                    add(Option("Discard preview") { pending = null; folders() })
                }
                else -> {
                    if (error != null) {
                        add(Option("Retry scan", error.name) { start(library.latest(error)) })
                        add(Option("Grant access again") { pick(error) })
                    }
                    add(Option("Add folder", "Internal or SD") { pick() })
                    library.sources.forEach { source ->
                        val count = source.files.count { it.present }
                        val label = when {
                            source.offline -> "Offline"
                            count == 1 -> "1 copy"
                            else -> "$count copies"
                        }
                        add(Option(library.sourceLabel(source), label) {
                            manage(source)
                        })
                    }
                }
            }
        }) { session.show(Sheet.Settings) }
    }

    private fun manage(source: Source) {
        menus.menu(library.sourceLabel(source), "Excluded systems keep all personal data.", buildList {
            add(Option("Rescan") { start(source) })
            add(Option("Grant access again") { pick(source) })
            if (hasGrant(source.tree)) add(Option("Disconnect folder") {
                menus.menu("Disconnect?", "Release read access and keep all library records. Files stay untouched.",
                    listOf(Option("Cancel") { manage(source) }, Option("Disconnect") {
                        try {
                            host.contentResolver.releasePersistableUriPermission(source.tree.toUri(),
                                Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            session.updateSource(source.copy(offline = true))
                            folders()
                        } catch (_: SecurityException) {
                            session.fail("Access already changed. Reopen Game folders to refresh.")
                        }
                    })) { manage(source) }
            })
            source.files.map { it.system }.distinct().sorted().forEach { system ->
                val exclusive = library.shelves.exclusive[system]
                val excluded = system in source.excluded
                add(Option(system, if (excluded) "Excluded" else "Included") {
                    val updated = source.copy(excluded = if (excluded) source.excluded - system else source.excluded + system)
                    session.updateSource(updated)
                    if (exclusive == source.tree && !excluded) {
                        val shelves = library.shelves
                        library.update(shelves.copy(exclusive = shelves.exclusive - system))
                    }
                    manage(updated)
                })
                if (!excluded) add(Option("Only source for $system", if (exclusive == source.tree) "Yes" else "No") {
                    val shelves = library.shelves
                    val next = if (exclusive == source.tree) shelves.exclusive - system
                        else shelves.exclusive + (system to source.tree)
                    library.update(shelves.copy(exclusive = next))
                    manage(source)
                })
            }
        }, ::folders)
    }

    private fun start(source: Source) {
        scan?.cancel()
        failure = null
        pending = null
        scan = host.lifecycleScope.launch {
            val result = try {
                withContext(Dispatchers.IO) {
                    index(source.tree, reader.read(source.tree.toUri()), source.mapping)
                }
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { null }
            scan = null
            if (result == null) {
                failure = source
                if (source in library.sources) session.updateSource(source.copy(offline = true))
            } else pending = source to result
            if (session.nav.sheet != Sheet.Menu || menus.page?.title != "Game folders") return@launch
            folders()
        }
        folders()
    }

    private fun preview(source: Source, result: Preview) {
        val (added, known, offline, conflicts) = result.changes(library.sources)
        val hint = "$added new · $known known · $offline offline · " +
            "${conflicts.size} overlapping · ${result.unsupported.size} unsupported"
        menus.menu("Review folder", hint, buildList {
            if (conflicts.isEmpty()) add(Option("Import library", library.sourceLabel(source)) {
                try {
                    host.contentResolver.takePersistableUriPermission(source.tree.toUri(), Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    library.accept(source, result)
                    pending = null
                    session.results(Section.Games)
                } catch (_: SecurityException) {
                    pending = null
                    failure = source
                    folders()
                }
            })
            add(Option("System", source.mapping ?: "Detect by extension") {
                menus.menu("System", "Apply to this folder", (listOf(null) + systems).map { platform ->
                    Option(platform ?: "Detect by extension") {
                        val mapped = result.remap(platform)
                        preview(source.copy(mapping = platform), mapped)
                    }
                }) { preview(source, result) }
            })
            add(Option("Discard preview") { pending = null; folders() })
            result.games.forEach { game ->
                val status = when {
                    game.main.id in conflicts -> "Already in another folder"
                    game.missing.isNotEmpty() -> "Missing ${game.missing.joinToString()}"
                    game.companions.size == 1 -> "${game.system} · 1 part"
                    else -> game.system + if (game.companions.isEmpty()) "" else " · ${game.companions.size} parts"
                }
                add(Option(game.main.path, status) {})
            }
            result.unsupported.forEach { add(Option(it, "Unsupported") {}) }
        }, ::folders)
    }
}
