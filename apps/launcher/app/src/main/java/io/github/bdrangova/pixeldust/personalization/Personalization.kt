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

    fun targets(pane: Int, layout: Layout = visible.layout): List<Scope> {
        val browser = session.nav.browser(pane)
        return wallpaperTargets(session.displayNav.cursors[browser], session.current(browser), session.library.shelves, layout)
    }

    private fun choices(): List<Scope> {
        val pane = when (screen) {
            Screen.Both -> session.nav.owner
            else -> session.nav.pane(screen == Screen.Companion, session.dual)
        }
        return targets(pane, draft.layout)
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
        session.applyTabs(value.current.layout)
        session.save()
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
        scope = choices().firstOrNull { it.key == scope.key } ?: scope
        val slot = scope.slot(screen)
        val wall = draft.walls[slot]
        val name = when (wall) {
            null -> "Inherit"
            "Aurora", "Sunset", "Plain" -> wall
            else -> "Local image"
        }
        showPage("Personalize", note.ifEmpty { "Layout and palette apply to both screens. Screen and scope set the wallpaper." }, buildList {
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
                        pick(slot)
                    }) { editor() }
            })
            add(Option("Navigation", draft.layout.edge.name) { navigation() })
            add(Option("Grid", draft.layout.paging.name) { grid() })
            add(Option("Visual style", draft.styling.font.name) { styling() })
            val system = targets(session.nav.owner).firstOrNull { it.key.startsWith("system:") }?.key?.removePrefix("system:")
            add(Option("System image", system ?: "Select a system first") {
                if (system == null) editor("Select a card in Systems before opening Personalize.")
                else showPage("System image", "$system · Pinned covers stay visible until you unpin in Details → Artwork. Use default reveals the underlying artwork.", listOf(
                    Option("Choose local image") { pick("icon:$system") },
                    Option("Use default") { updateDraft(draft.systemImage(system, null)); editor() },
                )) { editor() }
            })
            if (saved.previous != null) add(Option("Undo last save") {
                persist(saved.undo())
                session.show(null)
            })
            add(Option("Import theme", "ZIP") { pick("theme") })
            add(Option("Reset to defaults", "Preview") { updateDraft(Look()); preview() })
            add(Option("Discard changes") { discard() })
        }) { discard() }
    }

    private fun pick(slot: String) {
        pending = slot
        try { picker.launch(arrayOf(if (slot == "theme") "application/zip" else "image/*")) }
        catch (_: android.content.ActivityNotFoundException) {
            pending = null
            editor(if (slot == "theme") "Theme picker unavailable" else "Image picker unavailable")
        }
    }

    private fun styling() {
        val s = draft.styling
        fun change(value: Styling) {
            draft = draft.copy(styling = value)
            styling()
        }
        fun visibility(show: Boolean) = if (show) "Shown" else "Hidden"
        showPage("Visual style", "Both displays. The touch shortcut changes the grid footer. Start always opens Settings while browsing.", listOf(
            Option("Font", s.font.name) { change(s.copy(font = next(s.font))) },
            Option("Focus", s.focus.name) { change(s.copy(focus = next(s.focus))) },
            Option("Panel spacing", s.spacing.name) { change(s.copy(spacing = next(s.spacing))) },
            Option("Header", s.header.name) { change(s.copy(header = next(s.header))) },
            Option("Wallpaper panels", s.panels.name) { change(s.copy(panels = next(s.panels))) },
            Option("Frame", s.frame.name) { change(s.copy(frame = next(s.frame))) },
            Option("Button art", s.buttons.name) { change(s.copy(buttons = next(s.buttons))) },
            Option("Touch shortcut", s.shortcut.name) { change(s.copy(shortcut = next(s.shortcut))) },
            Option("Selection details", visibility(s.details)) { change(s.copy(details = !s.details)) },
            Option("Button hints", visibility(s.hints)) { change(s.copy(hints = !s.hints)) },
        )) { editor() }
    }

    private fun grid() {
        val l = draft.layout
        fun change(value: Layout) {
            draft = draft.copy(layout = value)
            grid()
        }
        fun cycle(value: Int, vararg choices: Int) = choices[(choices.indexOf(value) + 1) % choices.size]
        fun size(value: Int) = if (value == 0) "Auto" else "$value dp"
        showPage("Grid", "Automatic shows page buttons only when needed. Tile width sets automatic columns. Artwork shrinks to fit.", listOf(
            Option("Scrolling", l.paging.name) { change(l.copy(paging = next(l.paging))) },
            Option("Columns", if (l.columns == 0) "Auto" else l.columns.toString()) {
                change(l.copy(columns = cycle(l.columns, 0, 2, 3, 4, 5, 6, 7, 8)))
            },
            Option("Tile width", size(l.width)) { change(l.copy(width = cycle(l.width, 0, 96, 128, 160, 192), columns = 0)) },
            Option("Artwork height", size(l.height)) { change(l.copy(height = cycle(l.height, 0, 48, 64, 84, 112, 144))) },
            Option("Artwork shape", l.shape.name) { change(l.copy(shape = next(l.shape))) },
            Option("Spacing", "${l.gap} dp") { change(l.copy(gap = cycle(l.gap, 0, 4, 8, 12, 16))) },
            Option("Artwork", if (l.crop) "Crop" else "Fit") { change(l.copy(crop = !l.crop)) },
            Option("Captions", l.caption.name) { change(l.copy(caption = next(l.caption))) },
            Option("Alignment", l.align.name) { change(l.copy(align = next(l.align))) },
            Option("Preview") { preview() },
        )) { editor() }
    }

    private fun navigation() {
        val l = draft.layout
        showPage("Navigation", "Choose a section to rename, move or hide. Settings stays available.", buildList {
            add(Option("Position", l.edge.name) {
                draft = draft.copy(layout = l.copy(edge = next(l.edge)))
                navigation()
            })
            l.order.forEach { tab ->
                add(Option(tab.name, if (tab in l.hidden) "Hidden" else l.label(tab)) { section(tab) })
            }
            add(Option("Preview") { preview() })
        }) { editor() }
    }

    private fun section(tab: io.github.bdrangova.pixeldust.library.Section) {
        val l = draft.layout
        fun change(value: Layout) {
            draft = draft.copy(layout = value)
            navigation()
        }
        showPage(tab.name, "Leave the name blank to restore its original label. Keep at least one section visible.", buildList {
            add(Option("Rename", l.label(tab)) {
                menus.prompt("Section name", l.label(tab)) { input ->
                    val name = input.trim().take(20).trimEnd { it.isHighSurrogate() }
                    change(l.copy(labels = if (name.isBlank()) l.labels - tab else l.labels + (tab to name)))
                }
            })
            add(Option("Move earlier") { change(l.move(tab, -1)) })
            add(Option("Move later") { change(l.move(tab, 1)) })
            if (tab in l.hidden || l.tabs.size > 1) {
                add(Option(if (tab in l.hidden) "Show" else "Hide") { change(l.toggle(tab)) })
            }
        }) { navigation() }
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

    private fun importTheme(uri: android.net.Uri) {
        showPage("Import theme", "Checking package…", emptyList()) { editor() }
        val page = menus.page
        activity.lifecycleScope.launch {
            val files = mutableListOf<File>()
            var delivered = false
            try {
                val theme = withContext(Dispatchers.IO) {
                    require(uri.scheme == "content")
                    activity.contentResolver.openInputStream(uri)!!.use { input ->
                        readTheme(input, activity.cacheDir) { bytes ->
                            ensureActive()
                            decode(bytes, ThemeLimits.renderEdge).recycle()
                            folder.mkdirs()
                            val file = File.createTempFile("theme", ".img", folder)
                            files.add(file)
                            file.writeBytes(bytes)
                            file.name
                        }
                    }
                }
                if (menus.page !== page || session.nav.sheet != Sheet.Menu) return@launch
                fun finish(value: Look?) {
                    if (value != null) updateDraft(value)
                    val keep = saved.files(draft)
                    files.filterNot { it.name in keep }.forEach { it.delete() }
                    if (value == null) editor() else preview()
                }
                val owner = draft
                val groups = buildList {
                    if (owner.palette != Look().palette) add("palette")
                    if (owner.density != Density.Standard) add("density")
                    if (owner.layout != Layout()) add("layout")
                    if (owner.styling != Styling()) add("style")
                    if (owner.walls.isNotEmpty()) add("walls")
                    if (owner.systemImages.isNotEmpty()) add("icons")
                }
                showPage(theme.name, "${theme.author} · r${theme.revision}. ${theme.fallbackNotice}Save keeps one Undo.", buildList {
                    add(Option("Preview theme", "Replace look") { finish(theme.look) })
                    if (groups.isNotEmpty()) add(Option("Keep overrides", groups.joinToString()) {
                        finish(theme.look.keepOverrides(owner))
                    })
                    add(Option("Cancel") { finish(null) })
                }) { finish(null) }
                delivered = true
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                if (menus.page === page && session.nav.sheet == Sheet.Menu) {
                    editor((error as? ThemeError)?.message ?: "Invalid theme ZIP, layout or image. No changes applied.")
                }
            } finally {
                if (!delivered) {
                    withContext(NonCancellable + Dispatchers.IO) { files.forEach { it.delete() } }
                }
            }
        }
    }

    private val picker = activity.registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val slot = pending ?: return@registerForActivityResult
        pending = null
        if (uri == null) return@registerForActivityResult editor()
        if (slot == "theme") return@registerForActivityResult importTheme(uri)
        showPage("Image", "Reading image…", emptyList()) { editor() }
        val page = menus.page
        activity.lifecycleScope.launch {
            var temporary: File? = null
            try {
                val file = withContext(Dispatchers.IO) {
                    require(uri.scheme == "content")
                    val data = activity.contentResolver.openInputStream(uri)!!.use { it.limited() }
                    decode(data, ThemeLimits.renderEdge)
                    folder.mkdirs()
                    File.createTempFile("wall", ".img", folder).also {
                        temporary = it
                        it.writeBytes(data)
                    }
                }
                if (menus.page !== page || session.nav.sheet != Sheet.Menu) return@launch
                updateDraft(if (slot.startsWith("icon:")) draft.systemImage(slot.removePrefix("icon:"), file.name)
                    else draft.set(slot, file.name))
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
        session.applyTabs(saved.current.layout)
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

    fun load(name: String, maxEdge: Int = ThemeLimits.renderEdge) = runCatching {
        require(name.matches(wallpaperName))
        decode(File(folder, name).readBytes(), maxEdge)
    }.onFailure {
        if (name.startsWith("theme")) activity.lifecycleScope.launch {
            if (name in saved.current.walls.values) {
                persist(saved.recoverImage(name))
                editor("Theme image unavailable. Recovered your appearance.")
            } else if (name in draft.walls.values) {
                updateDraft(saved.current)
                editor("Theme image unavailable. Preview cancelled.")
            }
        }
    }.getOrNull()
}
