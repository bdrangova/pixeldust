package io.github.bdrangova.pixeldust.personalization

import android.os.Bundle
import androidx.core.content.edit
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.lifecycle.lifecycleScope
import io.github.bdrangova.pixeldust.art.*
import io.github.bdrangova.pixeldust.navigation.*
import java.io.File
import kotlinx.coroutines.*
import kotlinx.serialization.json.Json

internal class Personalization(
    private val activity: ComponentActivity,
    private val session: Session,
    state: Bundle?,
) {
    private val prefs = activity.getSharedPreferences("personalization", 0)
    private val folder = File(activity.noBackupFilesDir, "wallpapers")
    private val menus get() = session.menus
    private var saved by mutableStateOf(runCatching {
        Json.decodeFromString<Looks>(prefs.getString("looks", null)!!)
    }.getOrElse { Looks(Look(session.appearance)) })
    private var draft = saved.current
    private var screen = Screen.Both
    private var scope = Scope("global", "Everywhere")
    private var pending = state?.getString("wallSlot")
    private var restorePage = state?.getString("lookPage")
    private var previewPage by mutableStateOf<Menu?>(null, referentialEqualityPolicy())
    val previewing get() = session.nav.sheet == Sheet.Menu && previewPage != null && menus.page === previewPage
    val visible get() = if (previewing) draft else saved.current

    fun targets(pane: Int): List<Scope> {
        val browser = session.nav.browser(pane)
        return wallpaperTargets(session.nav.cursors[browser], session.current(browser), session.library.shelves)
    }

    private fun choices(): List<Scope> {
        val pane = when (screen) {
            Screen.Both -> session.nav.owner
            else -> session.nav.pane(screen == Screen.Companion, session.dual)
        }
        return targets(pane)
    }

    private var activePage: Menu? = null
    val editing get() = session.nav.sheet == Sheet.Menu && activePage != null && menus.page === activePage

    private fun showPage(title: String, hint: String, options: List<Option>, cancel: () -> Unit) {
        menus.menu(title, hint, options, cancel)
        activePage = menus.page
    }

    fun open() {
        updateDraft(saved.current)
        screen = Screen.Both
        scope = choices().first()
        editor()
    }

    fun cyclePalette() {
        val old = saved.current
        persist(saved.apply(old.copy(palette = next(old.palette))))
    }

    private inline fun <reified T : Enum<T>> next(value: T): T {
        val all = enumValues<T>()
        return all[(value.ordinal + 1) % all.size]
    }

    private fun persist(value: Looks) {
        prefs.edit { putString("looks", Json.encodeToString(value)) }
        updateDraft(value.current, value)
    }

    private fun updateDraft(next: Look, history: Looks = saved) {
        val removed = saved.files(draft) - history.files(next)
        saved = history
        draft = next
        if (removed.isNotEmpty()) activity.lifecycleScope.launch(Dispatchers.IO) {
            removed.forEach { File(folder, it).delete() }
        }
    }

    private fun discard() {
        updateDraft(saved.current)
        session.show(Sheet.Settings)
    }

    private fun editor(note: String = "") {
        previewPage = null
        val slot = scope.slot(screen)
        val wall = draft.walls[slot]
        val name = when (wall) {
            null -> "Inherit"
            "Aurora", "Sunset", "Plain" -> wall
            else -> "Local image"
        }
        showPage("Personalize", note.ifEmpty { "Palette and density apply to both screens. Screen and scope set the wallpaper." }, buildList {
            add(Option("Preview", if (session.dual) "Both screens" else "Main screen") { preview() })
            add(Option("Palette", draft.palette.name) { draft = draft.copy(palette = next(draft.palette)); editor() })
            add(Option("Grid density", draft.density.name) { draft = draft.copy(density = next(draft.density)); editor() })
            add(Option("Wallpaper screen", screen.name) {
                screen = if (session.dual) next(screen) else if (screen == Screen.Both) Screen.Main else Screen.Both
                scope = choices().firstOrNull { it.key == scope.key } ?: choices().first()
                editor()
            })
            add(Option("Wallpaper scope", scope.label) {
                val list = choices()
                scope = list[(list.indexOf(scope) + 1) % list.size]
                editor()
            })
            add(Option("Wallpaper", name) {
                val options = listOf("Aurora", "Sunset", "Plain", "Inherit").map { label ->
                    Option(label) { updateDraft(draft.set(slot, label.takeUnless { it == "Inherit" })); editor() }
                }
                showPage("Wallpaper", "Plain blocks a wider wallpaper. Inherit removes this override.",
                    options + Option("Choose local image") {
                        pending = slot
                        try { picker.launch(arrayOf("image/*")) }
                        catch (_: android.content.ActivityNotFoundException) {
                            pending = null
                            editor("Image picker unavailable")
                        }
                    }) { editor() }
            })
            if (saved.previous != null) add(Option("Undo last save") {
                persist(saved.undo())
                session.show(null)
            })
            add(Option("Reset to defaults", "Preview") { updateDraft(Look()); preview() })
            add(Option("Discard changes") { discard() })
        }) { discard() }
    }

    private fun preview() {
        showPage("Preview", "", listOf(Option("Save") { savePreview() })) { editor() }
        previewPage = menus.page
    }

    fun savePreview() {
        if (!previewing || session.launching) return
        previewPage = null
        persist(saved.apply(draft))
        session.show(null)
    }

    fun saveState(out: Bundle) {
        if (editing || pending != null) {
            out.putString("wallSlot", pending)
            out.putString("lookTarget", scope.slot(screen))
            out.putString("lookPage", if (previewing) "preview" else "editor")
            out.putString("wallDraft", Json.encodeToString(draft))
            out.putString("wallLabel", scope.label)
        }
    }

    // Wait until Android has connected the displays before rebuilding the menu.
    fun restoreEditor() {
        val page = restorePage ?: return
        restorePage = null
        if (pending == null) {
            if (page == "preview") preview() else editor()
        }
    }

    private val picker = activity.registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val slot = pending ?: return@registerForActivityResult
        pending = null
        if (uri == null) return@registerForActivityResult editor()
        showPage("Wallpaper", "Reading image…", emptyList()) { editor() }
        val page = menus.page
        activity.lifecycleScope.launch {
            var temporary: File? = null
            try {
                val file = withContext(Dispatchers.IO) {
                    require(uri.scheme == "content")
                    val data = activity.contentResolver.openInputStream(uri)!!.use { it.limited() }
                    decode(data, 1920)
                    folder.mkdirs()
                    File.createTempFile("wall", ".img", folder).also {
                        temporary = it
                        it.writeBytes(data)
                    }
                }
                if (menus.page !== page || session.nav.sheet != Sheet.Menu) return@launch
                updateDraft(draft.set(slot, file.name))
                temporary = null
                editor("Image ready for preview")
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                if (menus.page === page && session.nav.sheet == Sheet.Menu) {
                    editor("Choose a still image up to 8 MB, 24 megapixels and 8192 pixels per side.")
                }
            } finally {
                temporary?.let { withContext(NonCancellable + Dispatchers.IO) { it.delete() } }
            }
        }
    }

    init {
        (state?.getString("lookTarget") ?: pending)?.let {
            draft = Json.decodeFromString(state!!.getString("wallDraft")!!)
            screen = Screen.valueOf(it.substringBefore(':'))
            scope = Scope(it.substringAfter(':'), state.getString("wallLabel").orEmpty())
        }
        val keep = saved.files(draft)
        val before = System.currentTimeMillis()
        activity.lifecycleScope.launch(Dispatchers.IO) {
            folder.listFiles()?.filter { it.name !in keep && it.lastModified() < before }?.forEach { it.delete() }
        }
    }

    fun load(name: String) = runCatching {
        require(name.matches(wallpaperName))
        decode(File(folder, name).readBytes(), 1920)
    }.getOrNull()
}
