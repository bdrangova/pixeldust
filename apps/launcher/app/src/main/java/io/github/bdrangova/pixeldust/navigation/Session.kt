package io.github.bdrangova.pixeldust.navigation

import androidx.compose.runtime.*
import io.github.bdrangova.pixeldust.launch.LaunchGate
import io.github.bdrangova.pixeldust.library.Entry
import io.github.bdrangova.pixeldust.library.Library
import io.github.bdrangova.pixeldust.library.Role
import io.github.bdrangova.pixeldust.library.Section
import io.github.bdrangova.pixeldust.library.selection

data class Option(val label: String, val value: String = "", val run: () -> Unit)

class Session(
    private val prefs: SessionStore,
    private val androidSettings: () -> Unit,
    private val chooseHome: () -> Unit,
    private val open: (Entry) -> Unit,
    private val exit: () -> Unit,
) {
    var nav by mutableStateOf(prefs.navigation())
        private set
    var dual by mutableStateOf(false)
        private set
    var appearance by mutableStateOf(prefs.appearance())
        private set
    private val library = Library(prefs)
    private val gate = LaunchGate()
    val launching get() = gate.busy
    val favorites get() = library.favorites
    val loaded get() = library.loaded
    var mapping by mutableStateOf(prefs.mapping())
        private set
    var offeredHome by mutableStateOf(prefs.hasReturned)
        private set
    private var failedEntry: Entry? = null
    val columns = intArrayOf(1, 1)
    var error by mutableStateOf("")
        private set

    fun displays(connected: Boolean) {
        dual = connected
        if (!dual) nav = nav.disconnect()
    }

    fun replace(found: List<Entry>) {
        // A pre-launch scan can finish after Play. The next resume starts a fresh scan.
        if (launching) return
        val old = active()
        library.replace(found)
        reconcile(old)
    }

    // Materialize the initial selection too. A rename can move the first item.
    private fun reconcile(previous: Entry?) {
        for (pane in nav.cursors.indices) {
            for (section in Section.entries) {
                val cursor = nav.cursors[pane].copy(section = section)
                val id = library.items(section).selection(cursor.position.id)?.id
                if (id != cursor.position.id) {
                    nav = nav.edit(pane) {
                        cursor.update(Position(id)).copy(section = it.section)
                    }
                }
            }
        }
        if (previous != null && previous.id != active()?.id) {
            when {
                nav.sheet == Sheet.Details || (nav.sheet == null && nav.details(nav.owner)) ->
                    fail("This entry is no longer available. Reinstall the original app, then retry.", previous)
                nav.sheet == null -> nav = nav.copy(row = 0)
            }
        }
    }

    fun save() = prefs.save(nav)
    fun items(index: Int) = library.items(nav.cursors[index].section)
    fun current(index: Int) = items(index).selection(nav.cursors[index].position.id)
    fun active() = current(nav.browser(nav.owner))
    fun focus(pane: Int) { if (!launching) nav = nav.focus(pane) }
    fun transfer() { if (dual && !launching) nav = nav.transfer() }
    fun show(sheet: Sheet?) { nav = nav.show(sheet) }
    fun fail(reason: String, entry: Entry? = null) {
        gate.reset()
        failedEntry = entry
        error = reason
        show(Sheet.Error)
    }

    fun paused() {
        gate.paused()
        save()
    }

    fun resumed() {
        if (gate.returned() == null) return
        prefs.hasReturned = true
        offeredHome = true
    }

    fun play(entry: Entry) {
        if (!gate.begin(entry.id)) return
        val browser = nav.browser(nav.owner)
        select(browser, entry)
        show(null)
        save()
        open(entry)
    }

    fun section(index: Int, section: Section) {
        nav = nav.edit(index) { it.copy(section = section) }
    }

    fun scroll(index: Int, section: Section, first: Int, offset: Int) {
        if (launching) return
        nav = nav.edit(index) {
            if (section == it.section) it.update(it.position.copy(first = first, offset = offset)) else it
        }
    }

    fun settleViewport(pane: Int, section: Section, visible: List<String>) {
        val cursor = nav.cursors[pane]
        if (launching || cursor.section != section || cursor.position.id in visible) return
        if (nav.sheet != null && nav.browser(nav.owner) == pane) return
        val list = items(pane)
        val old = list.indexOfFirst { it.id == cursor.position.id }
        val closest = list.indices.filter { list[it].id in visible }.minByOrNull { kotlin.math.abs(it - old) }
        if (closest != null) select(pane, list[closest])
    }

    fun select(index: Int, entry: Entry) {
        nav = nav.edit(index) { it.update(it.position.copy(id = entry.id)) }
    }

    fun toggle(entry: Entry) {
        val old = active()
        library.toggle(entry)
        if (old?.id == entry.id && nav.cursors[nav.browser(nav.owner)].section == Section.Favorites) {
            // The chosen item left this collection. Never reuse its action on the next item.
            val fromActions = nav.sheet == Sheet.Details || nav.details(nav.owner)
            show(null)
            focus(nav.browser(nav.owner))
            if (fromActions && favorites.isNotEmpty()) nav = nav.copy(header = HeaderAction.Favorites)
        }
        reconcile(null)
    }

    fun settings() = listOfNotNull(
        Option("Second screen", nav.mode.name) {
            nav = nav.toggleMode(dual)
            save()
        },
        Option("Swap screens", if (nav.swapped) "Swapped" else "Standard") {
            nav = nav.copy(swapped = !nav.swapped)
            save()
        },
        Option("Appearance", appearance.name) {
            appearance = Appearance.entries[(appearance.ordinal + 1) % Appearance.entries.size]
            prefs.save(appearance)
        },
        Option("Confirm / Back", "${mapping.confirm} / ${mapping.back}") {
            mapping = mapping.copy(reverseConfirm = !mapping.reverseConfirm)
            prefs.save(mapping)
        },
        Option("Favorite / Details", "${mapping.star} / ${mapping.info}") {
            mapping = mapping.copy(reverseDetails = !mapping.reverseDetails)
            prefs.save(mapping)
        },
        Option("Android settings", run = androidSettings),
        if (offeredHome) Option("Choose Home app", "Android picker", chooseHome) else null,
        Option("Back to library") { show(null) },
    )

    fun details(entry: Entry) = buildList {
        val action = when {
            !entry.available -> "Retry opening"
            entry.role == Role.Game -> "Play"
            else -> "Open app"
        }
        add(Option(action) { play(entry) })
        add(Option(if (entry.id in favorites) "Remove from Favorites" else "Add to Favorites") { toggle(entry) })
        add(Option("Role", entry.role.name) { library.changeRole(entry) })
        add(Option("Back to library") { back() })
    }

    fun entryOptions(entry: Entry?) = entry?.let(::details) ?: listOf(
        Option("Browse Apps") { show(null); focus(0); section(0, Section.Apps) },
    )

    fun options(): List<Option> = when (nav.sheet) {
        Sheet.Settings -> settings()
        Sheet.Error -> listOfNotNull(
            failedEntry?.let { entry -> Option("Retry") { play(entry) } },
            Option("Back to library") { show(null) },
        )
        else -> entryOptions(active())
    }

    fun choose(i: Int) {
        if (launching) return
        val option = options().getOrNull(i) ?: return
        nav = nav.copy(row = i)
        option.run()
    }

    fun back() {
        if (launching) return
        when {
            nav.header != null -> focus(nav.owner)
            nav.sheet != null -> show(null)
            nav.owner == 1 && dual -> focus(0)
            nav.cursors[nav.owner].section != Section.Apps -> section(nav.owner, Section.Apps)
            else -> exit()
        }
    }

    fun move(dx: Int, dy: Int) {
        if (launching) return
        val i = nav.owner
        val list = items(i)
        val index = list.indexOfFirst { it.id == nav.cursors[i].position.id }.coerceAtLeast(0)
        val atTop = if (nav.details(i)) nav.row == 0 else index < columns[i]
        if (nav.header != null || (nav.sheet == null && dy < 0 && atTop)) {
            nav = nav.moveHeader(dual, dx, dy)
        } else if (nav.sheet != null || nav.details(i)) {
            nav = nav.copy(row = (nav.row + dx + dy).coerceIn(0, options().lastIndex.coerceAtLeast(0)))
        } else {
            list.getOrNull(nextTile(index, list.size, columns[i], dx, dy))?.let { select(i, it) }
        }
    }

    fun headerAction(pane: Int, action: HeaderAction) {
        if (launching || nav.sheet != null) return
        if (action == HeaderAction.Switch) {
            transfer()
            return
        }
        focus(pane)
        when (action) {
            HeaderAction.Apps -> section(pane, Section.Apps)
            HeaderAction.Favorites -> section(pane, Section.Favorites)
            HeaderAction.Settings -> show(Sheet.Settings)
            HeaderAction.Switch -> Unit
        }
    }

    fun switchSection() {
        if (nav.sheet != null) return
        val i = nav.browser(nav.owner)
        focus(i)
        section(i, if (nav.cursors[i].section == Section.Apps) Section.Favorites else Section.Apps)
    }

    fun act(action: Action) {
        if (launching) return
        val entry = active()
        when {
            action == Action.Back -> back()
            nav.header != null -> if (action == Action.Open) nav.header?.let { headerAction(nav.owner, it) }
            action == Action.Open && (nav.sheet != null || nav.details(nav.owner)) -> choose(nav.row)
            nav.sheet != null -> return
            action == Action.Favorite -> entry?.let(::toggle)
            action == Action.Open && entry?.available == true -> play(entry)
            entry != null -> show(Sheet.Details)
            nav.cursors[nav.owner].section == Section.Favorites -> switchSection()
            else -> show(Sheet.Settings)
        }
    }
}
