package io.github.bdrangova.pixeldust.navigation

import io.github.bdrangova.pixeldust.personalization.Edge
import io.github.bdrangova.pixeldust.personalization.Layout
import androidx.compose.runtime.*
import io.github.bdrangova.pixeldust.launch.LaunchGate
import io.github.bdrangova.pixeldust.sources.Source
import io.github.bdrangova.pixeldust.library.Entry
import io.github.bdrangova.pixeldust.library.GAME_NATIVE
import io.github.bdrangova.pixeldust.library.GAME_HUB
import io.github.bdrangova.pixeldust.library.isGameNativeCatalog
import io.github.bdrangova.pixeldust.library.Library
import io.github.bdrangova.pixeldust.library.Role
import io.github.bdrangova.pixeldust.library.Section
import io.github.bdrangova.pixeldust.library.ViewSpec
import io.github.bdrangova.pixeldust.library.selection

data class Option(val label: String, val value: String = "", val run: () -> Unit) {
    internal var thumbnail: (suspend () -> android.graphics.Bitmap)? = null
}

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
    val library = Library(prefs)
    internal var personal: io.github.bdrangova.pixeldust.personalization.Personalization? = null
    internal var artwork: io.github.bdrangova.pixeldust.art.Artwork? = null
    internal var backups: io.github.bdrangova.pixeldust.backup.BackupMenus? = null
    val menus = LibraryMenus(this, library)
    internal val gameNative = SteamMenus(this, false)
    internal val gameHub = SteamMenus(this, true)
    internal fun steamMenus(hub: Boolean) = if (hub) gameHub else gameNative
    private val gate = LaunchGate()
    val launching get() = gate.busy
    val favorites get() = library.favorites
    val loaded get() = library.loaded
    var mapping by mutableStateOf(prefs.mapping())
        private set
    var offeredHome by mutableStateOf(prefs.hasReturned)
        private set
    private var pendingShortcut: Entry? = null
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
        val old = if (loaded) active() else null
        val onDetails = nav.sheet == Sheet.Details || (nav.sheet == null && nav.details(nav.owner))
        val focused = if (onDetails && old?.steam != null) options().getOrNull(nav.row) else null
        val previousHub = library.gameHubApp
        val previousClient = library.gameNativeApp
        library.replace(found)
        reconcile(old)
        // The chooser captures individual copies, even if the group stays visible.
        if (nav.sheet == Sheet.Menu && menus.choosingSteamCopy &&
            (previousClient != library.gameNativeApp || previousHub != library.gameHubApp)) {
            if (previousHub != library.gameHubApp) return fail("GameHub changed. Choose the game again.")
            return fail("GameNative changed. Choose the game again.")
        }
        if (focused != null && old?.id == active()?.id) {
            // A reinstall must not turn a focused repair action into a launch.
            val actions = options()
            val same = actions.indexOfFirst { it.label == focused.label }
            val manage = actions.indexOfFirst { it.label == "Manage Steam link" }
            nav = nav.copy(row = if (same >= 0) same else manage.coerceAtLeast(0))
        }
        gameNative.refresh()
        gameHub.refresh()
    }

    fun updateSource(source: Source) {
        val previous = active()
        library.update(source)
        if (loaded && !launching) reconcile(previous)
    }

    // Materialize the initial selection too. A rename can move the first item.
    private fun reconcile(previous: Entry?) {
        for (pane in nav.cursors.indices) {
            for (section in Section.entries) {
                val cursor = nav.cursors[pane].copy(section = section)
                val id = library.items(section, cursor.view).selection(cursor.position.id)?.id
                if (id != cursor.position.id) {
                    nav = nav.edit(pane) {
                        cursor.update(Position(id)).copy(section = it.section)
                    }
                }
            }
        }
        if (previous != null && previous.id != active()?.id) {
            when {
                nav.sheet == Sheet.Details || (nav.sheet == null && nav.details(nav.owner)) -> {
                    // Retry launches a specific copy. Never bypass a chooser, catalog or link repair.
                    val direct = previous.directory == null && previous.steam == null &&
                        library.shelves.catalog(previous) == null && library.shelves.members(previous.id).size == 1
                    if (direct) fail("This entry left the current view. Check its availability before retrying.", previous)
                    else fail("This entry left the current view. Check your library filters.")
                }
                nav.sheet == null -> nav = nav.copy(row = 0)
            }
        }
    }

    fun browse(view: ViewSpec, title: String? = null, parent: Section? = null) {
        val i = nav.browser(nav.owner)
        show(null)
        focus(i)
        nav = nav.edit(i) {
            layout.browse(it, view, title, parent)
        }
        reconcile(null)
        save()
    }

    fun results(section: Section, view: ViewSpec = ViewSpec(), selectId: String? = null) {
        if (section == Section.Games && section in layout.hidden) {
            return browse(view.copy(role = Role.Game), layout.label(section), section)
        }
        val i = nav.browser(nav.owner)
        show(null)
        focus(i)
        nav = nav.edit(i) { it.copy(section = section).filter(view) }
        reconcile(null)
        if (selectId != null) items(i).find { it.id == selectId }?.let { select(i, it) }
        save()
    }

    fun refresh() {
        show(null)
        focus(nav.browser(nav.owner))
        reconcile(null)
        save()
    }

    fun save() = prefs.save(nav)
    // Scrolling only changes the cursor, never rebuild the search index for each pixel.
    private val panes = List(2) { index ->
        val filter = derivedStateOf(structuralEqualityPolicy()) { displayNav.cursors[index].let { it.section to it.view } }
        derivedStateOf { library.items(filter.value.first, filter.value.second) }
    }
    // A cached favorite or file must never stand in for an installed app still being scanned.
    fun items(index: Int) = if (loaded) panes[index].value else emptyList()
    fun current(index: Int) = items(index).selection(displayNav.cursors[index].position.id)
    fun active() = current(nav.browser(nav.owner))
    fun focus(pane: Int) { if (!launching) nav = nav.focus(pane) }
    fun transfer() { if (dual && !launching) nav = nav.transfer() }
    fun show(sheet: Sheet?, row: Int = 0) { nav = nav.show(sheet).copy(row = row) }
    fun fail(reason: String, entry: Entry? = null) {
        gate.reset()
        failedEntry = if (entry?.gameHub != null) pendingShortcut ?: entry else entry
        pendingShortcut = null
        error = reason
        show(Sheet.Error)
    }

    fun dispatched() { gate.dispatched() }

    fun paused() {
        gate.paused()
        save()
    }

    fun resumed() {
        val id = gate.returned() ?: return
        pendingShortcut = null
        library.opened(id)
        prefs.hasReturned = true
        offeredHome = true
    }

    fun play(entry: Entry) {
        entry.directory?.let {
            return browse(it.view, entry.title, if (it.kind == "System") Section.Systems else Section.Collections)
        }
        library.shelves.catalog(entry)?.let { return browse(ViewSpec(system = it, role = Role.Game)) }
        if (library.shelves.members(entry.id).size > 1) return menus.copies(entry)
        playCopy(entry)
    }

    // A retry is still the same request, including an unsaved handler and display.
    fun retry(entry: Entry) {
        if (entry.file == null) playCopy(entry) else menus.runner(entry, true)
    }

    fun playCopy(entry: Entry) {
        entry.steam?.let {
            if (it !in library.shelves.steamLinks) return fail("Steam link changed. Choose the game again.")
            if (!entry.available || it.problem(library.clientFor(it)) != null) return steamMenus(it.viaHub).manage(it)
        }
        // Keep focus on the shortcut, but only record the actual client handoff.
        val target = if (entry.steam?.viaHub == true) {
            library.gameHubApp ?: return gameHub.manage(entry.steam)
        } else entry
        if (entry.file != null && entry.runner == null) return menus.runner(entry, true)
        if (!gate.begin(target.id, preparing = entry.file != null)) return
        pendingShortcut = entry.takeIf { it.steam?.viaHub == true }
        val browser = nav.browser(nav.owner)
        val root = library.shelves.rootId(entry.id)
        items(browser).find { it.id == root }?.let { select(browser, it) }
        show(null)
        save()
        open(target)
    }

    internal val layout get() = personal?.visible?.layout ?: Layout()

    internal val displayNav get() = if (personal?.previewing == true) layout.project(nav) else nav

    internal fun applyTabs(layout: Layout) {
        nav = layout.project(nav)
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
        if (entry.directory != null) return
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
        Option("Appearance", (personal?.visible?.palette ?: appearance).name) {
            personal?.let { return@Option it.cyclePalette() }
            appearance = Appearance.entries[(appearance.ordinal + 1) % Appearance.entries.size]
            prefs.save(appearance)
        },
        personal?.let { Option("Personalize", it.visible.density.name) { it.open() } },
        Option("Confirm / Back", "${mapping.confirm} / ${mapping.back}") {
            mapping = mapping.copy(reverseConfirm = !mapping.reverseConfirm)
            prefs.save(mapping)
        },
        Option("Favorite / Details", "${mapping.star} / ${mapping.info}") {
            mapping = mapping.copy(reverseDetails = !mapping.reverseDetails)
            prefs.save(mapping)
        },
        Option("Game folders", library.sources.size.toString()) { menus.sources() },
        Option(GAME_HUB, library.gameHubApp?.gameHub?.version ?: "Setup") { gameHub.show() },
        Option(GAME_NATIVE, library.gameNativeApp?.gameNative?.version ?: "Setup") { gameNative.show() },
        Option("Emulators") { menus.emulators() },
        artwork?.let { Option("Artwork", "SteamGridDB") { it.settings() } },
        Option("Library settings") { menus.settings() },
        backups?.let { Option("Backup and restore") { it.open() } },
        Option("Android settings", run = androidSettings),
        if (offeredHome) Option("Choose Home app", "Android picker", chooseHome) else null,
        Option("Back to library") { show(null) },
    )

    // A filtered group can be unavailable even while its Android parent is installed.
    fun detailSubtitle(entry: Entry) =
        if (!entry.available && library.shelves.members(entry.id).size > 1)
            "No matching copy is available · Choose copy to check each version"
        else entry.subtitle

    internal fun primaryAction(entry: Entry, compact: Boolean = false): String {
        val catalog = library.shelves.catalog(entry)
        return when {
            entry.directory != null || (compact && catalog != null) -> "Browse"
            catalog != null -> "Browse $catalog"
            library.shelves.members(entry.id).size > 1 -> "Choose copy"
            entry.steam != null && !entry.available -> "Repair Steam link"
            !entry.available -> "Retry opening"
            entry.steam?.viaHub == true -> "Open GameHub"
            entry.role == Role.Game -> "Play"
            else -> if (compact) "Open" else "Open app"
        }
    }

    fun details(entry: Entry) = buildList {
        entry.directory?.let {
            add(Option("Browse", it.description) { play(entry) })
            if (it.kind == "System" && it.view.system == GAME_HUB) add(Option("Manage GameHub") { gameHub.show() })
            if (entry.isGameNativeCatalog()) add(Option("Manage GameNative") { gameNative.show() })
            artwork?.let { add(Option("Artwork") { it.open(entry) }) }
            add(Option("Back to library") { back() })
            return@buildList
        }
        val catalog = library.shelves.catalog(entry)
        add(Option(primaryAction(entry)) { play(entry) })
        add(Option(if (entry.id in favorites) "Remove from Favorites" else "Add to Favorites") { toggle(entry) })
        if (entry.steam == null) add(Option("Role", entry.role.name) { changeRole(entry) })
        else add(Option("Manage Steam link") { steamMenus(entry.steam.viaHub).manage(entry.steam) })
        if (entry.gameNative != null) add(Option("GameNative links") { gameNative.show() })
        add(Option("Back to library") { back() })
        if (catalog != null) {
            add(Option("Open app") { playCopy(entry) })
            if (library.shelves.members(entry.id).size > 1) add(Option("Choose copy") { menus.copies(entry) })
        }
        artwork?.let { add(Option("Artwork") { it.open(entry) }) }
        add(Option("Collections") { menus.collections(entry) })
        add(Option("Organize") { menus.organize(entry) })
        if (entry.file != null) add(Option("Emulator", library.choices.resolve(entry.id, entry.system, extension = entry.file.main.ext)?.summary ?: "Ask") {
            menus.runner(entry, false)
        })
        library.shelves.previousRoles[entry.id]?.let { previous ->
            add(Option("Undo role change", previous.name) { changeRole(entry, true) })
        }
    }

    private fun changeRole(entry: Entry, undo: Boolean = false) {
        library.changeRole(entry, undo)
        if (undo) nav = nav.copy(row = 2)
        if (active()?.id != entry.id) {
            refresh()
            if (!undo) menus.menu("Role changed", "${entry.title} no longer matches the filter.",
                listOf(Option("Return to results") { show(null) }, Option("Undo role change") {
                    library.changeRole(entry, true)
                    refresh()
                    select(nav.browser(nav.owner), entry)
                }))
        }
    }

    fun emptyOption(pane: Int): Option {
        val cursor = displayNav.cursors[pane]
        return when {
            cursor.inGameHub -> Option(if (library.gameHubApp != null) "Link Steam game" else "GameHub setup") { gameHub.add() }
            cursor.inGameNative -> Option(if (library.gameNativeApp?.gameNative?.supportsLaunch == true)
                "Link Steam game" else "GameNative setup") { gameNative.add() }
            cursor.section == Section.Library -> Option("Back to " + layout.label(cursor.tab)) { results(cursor.tab, cursor.filters[cursor.tab] ?: ViewSpec()) }
            cursor.view != ViewSpec() -> Option("Clear filters") { results(cursor.section) }
            cursor.section == Section.Collections -> Option("New collection") { menus.createCollection() }
            cursor.section == Section.Favorites && Section.Apps in layout.tabs -> Option("Browse " + layout.label(Section.Apps)) { results(Section.Apps) }
            cursor.section == Section.Apps -> Option("Settings") { show(Sheet.Settings) }
            else -> Option("Game folders") { menus.sources() }
        }
    }

    fun entryOptions(entry: Entry?) = entry?.let(::details) ?: listOf(emptyOption(nav.browser(nav.owner)))

    fun options(): List<Option> = when (nav.sheet) {
        Sheet.Menu -> menus.page?.options.orEmpty()
        Sheet.Settings -> settings()
        Sheet.Error -> listOfNotNull(
            failedEntry?.let { entry -> Option("Retry") { retry(entry) } },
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
            nav.sheet == Sheet.Menu -> menus.page?.cancel?.invoke()
            nav.sheet != null -> show(null)
            nav.details(nav.owner) -> focus(0)
            nav.cursors[nav.owner].section == Section.Library -> section(nav.owner, nav.cursors[nav.owner].tab)
            nav.owner == 1 && dual -> focus(0)
            nav.cursors[nav.owner].section != layout.home -> section(nav.owner, layout.home)
            else -> exit()
        }
    }

    fun move(dx: Int, dy: Int) {
        if (launching) return
        if (personal?.previewing == true) return
        if (nav.sheet == Sheet.Menu) menus.page?.gallery?.let {
            nav = nav.copy(row = it.move(nav.row, dx, dy))
            return
        }
        val i = nav.owner
        val list = items(i)
        val index = list.indexOfFirst { it.id == nav.cursors[i].position.id }.coerceAtLeast(0)
        val edge = if (nav.details(i)) Edge.Top else layout.edge
        val next = nextTile(index, list.size, columns[i], dx, dy)
        val boundary = if (nav.details(i)) nav.row == 0 else next == index
        if (nav.header != null || (nav.sheet == null && edge.toward(dx, dy) && boundary)) {
            nav = nav.moveHeader(dual, dx, dy, edge, layout.tabs)
        } else if (nav.sheet != null || nav.details(i)) {
            nav = nav.copy(row = (nav.row + dx + dy).coerceIn(0, options().lastIndex.coerceAtLeast(0)))
        } else {
            list.getOrNull(next)?.let { select(i, it) }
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
            HeaderAction.New -> when {
                nav.cursors[pane].inGameHub -> gameHub.add()
                nav.cursors[pane].inGameNative -> gameNative.add()
                else -> menus.createCollection()
            }
            HeaderAction.Search -> menus.search()
            HeaderAction.Settings -> show(Sheet.Settings)
            HeaderAction.Switch -> Unit
            else -> section(pane, requireNotNull(action.tab))
        }
    }

    fun switchSection(direction: Int = 1) {
        if (nav.sheet == Sheet.Menu) menus.page?.gallery?.let {
            choose((it.selected + direction + it.tabs) % it.tabs)
            return
        }
        if (launching || nav.sheet != null) return
        val i = nav.browser(nav.owner)
        focus(i)
        val tabs = layout.tabs
        val current = tabs.indexOf(nav.cursors[i].tab)
        section(i, tabs[(current + direction + tabs.size) % tabs.size])
    }

    fun act(action: Action) {
        if (launching) return
        val entry = active()
        when {
            action == Action.Back -> back()
            nav.header != null -> if (action == Action.Open) nav.header?.let { headerAction(nav.owner, it) }
            action == Action.Open && (nav.sheet != null || nav.details(nav.owner)) -> choose(nav.row)
            nav.sheet != null || !loaded -> return
            action == Action.Favorite -> entry?.let(::toggle)
            action == Action.Open && entry?.available == true -> play(entry)
            entry != null -> show(Sheet.Details)
            else -> emptyOption(nav.owner).run()
        }
    }
}
