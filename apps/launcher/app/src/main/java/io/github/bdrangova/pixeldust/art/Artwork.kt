package io.github.bdrangova.pixeldust.art

import android.graphics.Bitmap
import android.text.InputType
import android.widget.EditText
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.lifecycle.lifecycleScope
import io.github.bdrangova.pixeldust.library.Entry
import io.github.bdrangova.pixeldust.library.Section
import io.github.bdrangova.pixeldust.navigation.*
import java.io.File
import java.io.IOException
import kotlinx.coroutines.*

internal class Artwork(private val activity: ComponentActivity, private val session: Session,
                       private val settings: android.content.SharedPreferences, target: String?,
                       fromBatch: Boolean) {
    var reviewingBatch = fromBatch
        private set

    private companion object {
        val disk = ArtDisk()
    }
    private val store = ArtStore(File(activity.noBackupFilesDir, "covers"))
    private val prefs = activity.getSharedPreferences("artwork", 0)
    private val menus get() = session.menus
    private val key get() = prefs.getString("token", "").orEmpty()
    private val preferred get() = ArtFormat.preferred(settings.getString("format", prefs.getString("format", null)))
    private val api get() = SteamGrid(key)
    var picking: String? = target
        private set
    private var pendingImage: android.net.Uri? = null
    private val picker = activity.registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) picking = null
        pendingImage = uri
        deliverImage()
    }

    // Activity results can arrive before the first catalog scan after recreation.
    fun deliverImage() {
        val id = picking ?: return
        val uri = pendingImage ?: return
        if (!session.loaded) return
        pendingImage = null
        picking = null
        val entry = session.library.entries.find { it.id == id }
            ?: session.library.items(Section.Systems).find { it.id == id }
            ?: session.library.items(Section.Collections).find { it.id == id }
            ?: return session.fail("The selected artwork target is no longer available.")
        task(entry, "Reading image", {
            if (uri.scheme != "content") throw ArtError("Choose a local image")
            decode(activity.contentResolver.openInputStream(uri)!!.use { it.limited() })
        }) { preview(entry, it, null) }
    }

    val revision get() = disk.revision
    var preview by mutableStateOf<Bitmap?>(null)
        private set

    fun load(id: String, systemImage: () -> Bitmap? = { null }): Bitmap? =
        store.state(id).resolve(systemImage) { layer ->
            runCatching { decode(store.read(id, layer)) }.getOrNull()
        }

    private fun message(e: Exception) = when (e) {
        is ArtError -> e.reason
        is android.graphics.ImageDecoder.DecodeException -> "Invalid or incomplete image"
        is java.net.UnknownHostException, is java.net.SocketException, is java.net.SocketTimeoutException ->
            "Offline or connection timed out"
        is IOException -> "Could not read or save artwork"
        else -> "Artwork unavailable"
    }

    private fun <T> task(entry: Entry?, title: String, work: () -> T, done: (T) -> Unit) {
        fun back(note: String) = if (entry == null) settings(note) else edit(entry, note)
        var job: Job? = null
        val cancel = { job?.cancel(); back("Cancelled") }
        menus.menu(title, entry?.title.orEmpty(), listOf(Option("Cancel", run = cancel)), cancel)
        val page = menus.page
        job = activity.lifecycleScope.launch {
            try {
                val result = runInterruptible(Dispatchers.IO) { work() }
                if (session.nav.sheet == Sheet.Menu && menus.page === page) done(result)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (session.nav.sheet == Sheet.Menu && menus.page === page) back(message(e))
            }
        }
    }

    private fun change(entry: Entry?, work: () -> Unit) {
        val title = if (entry == null) "Clearing downloads" else "Saving artwork"
        menus.menu(title, "Finishing changes…", emptyList()) { session.show(null) }
        val page = menus.page
        activity.lifecycleScope.launch {
            val result = try {
                disk.write(work)
                if (entry == null) "Cache cleared" else "Saved"
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                message(e)
            }
            if (session.nav.sheet == Sheet.Menu && menus.page === page) {
                if (entry == null) settings(result) else edit(entry, result)
            }
        }
    }

    private fun <T> inspect(load: suspend () -> T, back: () -> Unit, show: (T) -> Unit) {
        menus.menu("Artwork", "Loading…", emptyList(), back)
        val page = menus.page
        activity.lifecycleScope.launch {
            try {
                val result = load()
                if (session.nav.sheet == Sheet.Menu && menus.page === page) show(result)
            } catch (e: IOException) {
                if (session.nav.sheet == Sheet.Menu && menus.page === page) session.fail(message(e))
            }
        }
    }

    fun open(entry: Entry, review: Boolean = false) {
        reviewingBatch = review
        edit(entry)
    }

    private fun leaveEditor(entry: Entry) {
        if (reviewingBatch) missingArtwork(entry.id)
        else session.show(if (session.active()?.id == entry.id) Sheet.Details else null)
    }

    private fun edit(entry: Entry, note: String = "") {
        preview = null
        inspect({
            disk.read {
                val state = store.state(entry.id)
                state to state.match?.let { store.saved(entry.id, it) }.orEmpty()
            }
        }, { leaveEditor(entry) }) { (state, formats) -> editMenu(entry, note, state, formats) }
    }

    private fun editMenu(entry: Entry, note: String, state: ArtState, formats: List<ArtFormat>) {
        val source = state.source?.name ?: "Default"
        val pinned = state.source == Layer.Pinned
        val custom = session.personal?.visible?.imageFor(entry) != null
        val status = when {
            !custom -> source
            pinned -> "Pinned · Unpin to show your system image"
            else -> "System image · Select Use default in Personalize → System image to edit artwork"
        }
        menus.menu("Artwork", listOf(entry.title, status, note).filter(String::isNotEmpty).joinToString(" · "), buildList {
            if (pinned) add(Option("Unpin cover") { change(entry) { store.remove(entry.id, Layer.Pinned) } })
            else if (!custom) {
                state.source?.let { layer ->
                    add(Option("Pin cover", layer.name) {
                        change(entry) { store.save(entry.id, Layer.Pinned, store.read(entry.id, layer)) }
                    })
                }
                add(Option("Choose local image") {
                    picking = entry.id
                    try { picker.launch(arrayOf("image/*")) }
                    catch (_: android.content.ActivityNotFoundException) { picking = null; edit(entry, "No image picker available") }
                })
                if (Layer.Local in state.layers) {
                    add(Option("Remove local image") { change(entry) { store.remove(entry.id, Layer.Local) } })
                } else if (entry.directory == null) {
                    if (entry.steam != null || state.match != null) {
                        add(Option("Find artwork", state.match?.let { "Match #$it" } ?: "Steam ID") {
                            task(entry, "Finding artwork", {
                                api.resolve(state.match, entry.steam?.appId, entry.title)
                            }) { variants(entry, it) }
                        })
                    }
                    add(Option("Search SteamGridDB", "Change match") {
                        if (key.isEmpty()) edit(entry, "Add a SteamGridDB key in Settings → Artwork")
                        else menus.prompt("Search SteamGridDB", entry.title) { query ->
                            if (query.isNotBlank()) search(entry, query)
                        }
                    })
                    state.match?.let { match ->
                        if (formats.isNotEmpty()) add(Option("Saved artwork", formats.size.toString()) {
                            menus.menu("Saved artwork", "Available offline", formats.map { format ->
                                Option(format.name) {
                                    task(entry, "Loading artwork", {
                                        decode(store.savedImage(entry.id, format, match))
                                    }) { preview(entry, it, match, format) }
                                }
                            }) { edit(entry) }
                        })
                    }
                    if (state.match != null) add(Option("Forget match and cached artwork") {
                        change(entry) { store.remove(entry.id, Layer.SteamGridDB) }
                    })
                }
            }
            add(Option(if (reviewingBatch) "Back to missing artwork" else "Back to details") { leaveEditor(entry) })
        }) { leaveEditor(entry) }
    }

    private fun search(entry: Entry, query: String) {
        task(entry, "Searching SteamGridDB", { api.search(query) }) { matches ->
            if (matches.isEmpty()) edit(entry, "No match")
            else menus.menu("Choose game", "Only the artwork match changes", matches.map { match ->
                Option(match.name, "${match.year}  #${match.id}") { variants(entry, match.id) }
            }) { edit(entry) }
        }
    }

    private fun variants(entry: Entry, id: Int, format: ArtFormat = preferred) {
        val client = api
        task(entry, "Finding ${format.name.lowercase()} artwork", {
            try {
                client.covers(id, format)
            } catch (e: ArtError) {
                if (e.reason == "No cover available") emptyList() else throw e
            }
        }) { covers ->
            val thumbnails = android.util.LruCache<String, Bitmap>(12)
            val tabs = ArtFormat.entries.map { category ->
                Option(category.name) { variants(entry, id, category) }
            }
            fun list(selected: Int = 0) {
                val choices = covers.mapIndexed { i, cover ->
                    val size = if (cover.width > 0 && cover.height > 0) "${cover.width} × ${cover.height}"
                        else "${format.name} ${i + 1}"
                    Option("${format.name} ${i + 1}", size) {
                        task(entry, "Loading artwork", { decode(client.image(cover)) }) {
                            preview(entry, it, id, format) { list(i) }
                        }
                    }.apply {
                        thumbnail = {
                            thumbnails.get(cover.url) ?: runInterruptible(Dispatchers.IO) {
                                val bitmap = try {
                                    decode(client.thumbnail(cover))
                                } catch (e: IOException) {
                                    if (cover.thumb == null || Thread.currentThread().isInterrupted) throw e
                                    decode(client.image(cover))
                                }
                                thumbnails.put(cover.url, bitmap)
                                bitmap
                            }
                        }
                    }
                }
                val hint = "No ${format.name.lowercase()} artwork. Try another tab or crop a different image."
                menus.menu("Choose artwork", hint, tabs + choices) { edit(entry) }
                menus.page?.gallery = ArtGallery(tabs.size, format.ordinal, choices.size)
                session.show(Sheet.Menu, if (choices.isEmpty()) format.ordinal else tabs.size + selected)
            }
            list()
        }
    }

    private fun preview(entry: Entry, image: Bitmap, id: Int?, format: ArtFormat? = null,
                        back: () -> Unit = { edit(entry) }) {
        fun display(crop: Int?) {
            val side = minOf(image.width, image.height)
            val tile = if (crop == null) image else Bitmap.createBitmap(image,
                (image.width - side) * crop / 2, (image.height - side) * crop / 2, side, side)
            preview = tile
            val cancel = { preview = null; back() }
            menus.menu("Preview artwork", entry.title, buildList {
                add(Option("Use artwork", if (crop == null) format?.name ?: "Local" else "Square crop") {
                    preview = null
                    change(entry) {
                        if (id == null) store.save(entry.id, Layer.Local, tile.png())
                        else {
                            val original = requireNotNull(format)
                            if (crop != null) store.keep(entry.id, original, id, image.png())
                            store.select(entry.id, if (crop == null) original else ArtFormat.Square, id, tile.png())
                        }
                    }
                })
                if (image.width != image.height) {
                    if (crop == null) add(Option("Crop to square") { display(1) })
                    else {
                        val positions = if (image.width > image.height) listOf("Left", "Center", "Right")
                            else listOf("Top", "Center", "Bottom")
                        add(Option("Crop position", positions[crop]) { display((crop + 1) % 3) })
                        add(Option("Restore full image") { display(null) })
                    }
                }
                add(Option("Cancel", run = cancel))
            }, cancel)
            session.show(Sheet.Menu)
        }
        display(null)
    }

    fun settings(note: String = "") {
        reviewingBatch = false
        inspect({ disk.cacheBytes(store::cacheBytes) }, { session.show(Sheet.Settings) }) { bytes ->
            settingsMenu(note, (bytes + 1023) / 1024)
        }
    }

    private fun settingsMenu(note: String, kb: Long) {
        menus.menu("Artwork", note.ifEmpty { "SteamGridDB receives game names or Steam IDs only on request." }, buildList {
            add(Option(if (key.isBlank()) "Add SteamGridDB key" else "Replace SteamGridDB key") { enterKey() })
            if (key.isNotEmpty()) add(Option("Remove key") {
                prefs.edit().remove("token").apply()
                settings("Key removed")
            })
            add(Option("Preferred artwork", preferred.name) {
                menus.menu("Preferred artwork", "First tab and automatic downloads", ArtFormat.entries.map { format ->
                    Option(format.name, if (format == preferred) "Selected" else "") {
                        settings.edit().putString("format", format.name).apply()
                        settings()
                    }
                }) { settings() }
            })
            add(Option("Fill missing artwork", preferred.name) { missingArtwork() })
            add(Option("Clear downloaded artwork", "$kb KB") {
                menus.menu("Clear downloads?", "Pins, local images and matches stay on this device.", listOf(
                    Option("Cancel") { settings() },
                    Option("Clear cache") { change(null, store::clear) },
                )) { settings() }
            })
        }) { session.show(Sheet.Settings) }
    }

    private fun enterKey() {
        val input = EditText(activity).apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            importantForAutofill = android.view.View.IMPORTANT_FOR_AUTOFILL_NO
            isSaveEnabled = false
        }
        val dialog = android.app.AlertDialog.Builder(activity).setTitle("SteamGridDB API key")
            .setMessage("Get your personal key at steamgriddb.com/profile/preferences/api. Stored on this device.")
            .setView(input).setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(android.R.string.ok) { _, _ ->
                val token = input.text.toString().trim()
                if (token.isEmpty() || token.any { it.code !in 33..126 }) settings("Enter a valid key")
                else {
                    prefs.edit().putString("token", token).apply()
                    settings("Key saved")
                }
            }.create()
        dialog.window?.addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
        dialog.show()
    }

    private fun missingArtwork(previous: String? = null) {
        reviewingBatch = false
        if (key.isBlank()) return settings("Add a SteamGridDB key first")
        val games = session.library.items(Section.Games)
        task(null, "Checking covers", { games.filter { store.state(it.id).source == null } }) { missing ->
            if (missing.isEmpty()) settings("No missing game covers")
            else batchPreview(missing, previous)
        }
    }

    private fun batchPreview(games: List<Entry>, previous: String?) {
        menus.menu("Fill missing artwork", "Fill ${preferred.name.lowercase()} artwork only. Send these game names or Steam IDs to SteamGridDB. Ambiguous results need review.", buildList {
            add(Option("Start", "${games.size} missing") { batch(games) })
            add(Option("Cancel") { settings() })
            games.forEach { entry -> add(Option(entry.title, "Review") { open(entry, review = true) }) }
        }) { settings() }
        if (previous != null) {
            val index = games.indexOfFirst { it.id == previous }.coerceAtLeast(0)
            session.show(Sheet.Menu, index + 2)
        }
    }

    private fun batch(games: List<Entry>) {
        var paused = false
        var committing = false
        var stopRequested = false
        var completed = 0
        var saved = 0
        var last = ""
        var job: Job? = null
        var page: Menu? = null
        val client = api
        val format = preferred
        fun active() = session.nav.sheet == Sheet.Menu && menus.page === page
        fun summary() = "$completed/${games.size} · $saved saved · ${completed - saved} skipped $last"
        fun progress() {
            val stop = {
                if (committing) {
                    stopRequested = true
                    menus.menu("Stopping", "Finishing this image…", emptyList()) { session.show(null) }
                    page = menus.page
                } else {
                    job?.cancel()
                    settings("Stopped · " + summary())
                }
            }
            menus.menu("Downloading artwork", summary(), listOf(
                Option(if (paused) "Resume" else "Pause after this game") { paused = !paused; progress() },
                Option("Cancel", run = stop),
            ), stop)
            page = menus.page
        }
        progress()
        job = activity.lifecycleScope.launch {
            for (game in games) {
                while (paused && active()) delay(100)
                if (!active()) return@launch
                try {
                    val (id, bytes) = runInterruptible(Dispatchers.IO) {
                        val match = client.resolve(store.state(game.id).match, game.steam?.appId, game.title)
                        match to client.firstUsable(match, format) { bytes ->
                            try {
                                decode(bytes).png()
                            } catch (_: android.graphics.ImageDecoder.DecodeException) {
                                throw BadImage("Invalid image")
                            }
                        }
                    }
                    if (!active()) return@launch
                    committing = true
                    disk.write { store.select(game.id, format, id, bytes) }
                    saved++
                    committing = false
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    if (!active()) return@launch
                    last = "· ${game.title}: ${message(e)}"
                    if (e !is ArtError || e.reason !in listOf("No match", "Choose a match in Details", "No cover available")) {
                        settings("Stopped · " + summary())
                        return@launch
                    }
                }
                completed++
                if (!active()) return@launch
                if (stopRequested) {
                    settings("Stopped · " + summary())
                    return@launch
                }
                progress()
                delay(350)
            }
            if (active()) settings(summary())
        }
    }
}
