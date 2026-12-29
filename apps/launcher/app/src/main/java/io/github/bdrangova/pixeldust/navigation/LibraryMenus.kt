package io.github.bdrangova.pixeldust.navigation

import androidx.compose.runtime.*
import io.github.bdrangova.pixeldust.library.*

data class Menu(val title: String, val hint: String, val options: List<Option>, val cancel: () -> Unit) {
    internal var gallery: ArtGallery? = null
}

class LibraryMenus(private val session: Session, private val library: Library) {
    var page by mutableStateOf<Menu?>(null)
        private set
    internal var choosingSteamCopy = false
        private set
    lateinit var prompt: (String, String, (String) -> Unit) -> Unit
    lateinit var emulators: () -> Unit
    lateinit var sources: () -> Unit
    lateinit var runner: (Entry, Boolean) -> Unit
    private val shelves get() = library.shelves
    private val pane get() = session.nav.browser(session.nav.owner)
    private val view get() = session.nav.cursors[pane].view

    fun menu(title: String, hint: String, options: List<Option>, cancel: () -> Unit = { session.show(null) }) {
        val row = session.nav.row
        val keep = session.nav.sheet == Sheet.Menu && page?.title == title &&
            page?.options?.getOrNull(row)?.label == options.getOrNull(row)?.label
        choosingSteamCopy = false
        page = Menu(title, hint, options, cancel)
        session.show(Sheet.Menu, if (keep && row in options.indices) row else 0)
    }

    fun settings() {
        menu("Library settings", "Visibility and history", buildList {
            add(Option("All titles") { session.browse(ViewSpec(), "All titles") })
            add(Option("Recently opened") { session.browse(ViewSpec(recent = true)) })
            add(Option("Manage hidden", "${shelves.hidden.size}") { session.browse(ViewSpec(manageHidden = true)) })
            add(Option("Remember opened items", if (shelves.tracking) "On" else "Off") {
                library.update(shelves.copy(tracking = !shelves.tracking))
                settings()
            })
            add(Option("Clear recent items") {
                menu("Clear history?", "Remove the list of recently opened items. Favorites stay in place.",
                    listOf(Option("Cancel", run = ::settings), Option("Clear history") {
                        library.update(shelves.copy(recent = emptyList()))
                        session.refresh()
                        settings()
                    }), ::settings)
            })
        }) { session.show(Sheet.Settings) }
    }

    fun search() = filters(view)

    private fun filters(spec: ViewSpec, creating: Boolean = false) {
        val cursor = session.nav.cursors[pane]
        val section = if (creating) Section.Library else cursor.section
        val directory = section == Section.Systems || section == Section.Collections
        val base = if (section == Section.Library && !creating) cursor.base else ViewSpec()
        val platforms = listOf(null) + library.entries.map { it.system }.distinct().sorted()
        val roles = listOf(null) + Role.entries
        val order = if (directory) listOf(Order.Alphabetical, Order.Reverse) else Order.entries
        fun change(next: ViewSpec) = filters(next, creating)
        val count = library.items(section, spec).size
        val scope = when {
            creating -> "All titles"
            section == Section.Library -> cursor.scope
            else -> session.layout.label(section)
        }
        menu(if (creating) "New smart collection" else "Search & filter", "$scope  ·  $count results", buildList {
            val query = if (base.query.isEmpty()) spec.query else spec.within
            val label = if (directory) "Search " + (session.layout.labels[section] ?: section.name.lowercase()) else "Search titles"
            add(Option(label, query.ifBlank { "Any" }) {
                prompt(label, query) {
                    change(if (base.query.isEmpty()) spec.copy(query = it.trim()) else spec.copy(within = it.trim()))
                }
            })
            if (!directory && section != Section.Games && base.role == null) add(Option("Role", spec.role?.name ?: "Any") {
                change(spec.copy(role = roles[(roles.indexOf(spec.role) + 1) % roles.size]))
            })
            if (!directory && section != Section.Apps && base.system == null) add(Option("System", spec.system ?: "Any") {
                change(spec.copy(system = platforms[(platforms.indexOf(spec.system) + 1) % platforms.size]))
            })
            if (!directory && section != Section.Apps && base.installed == null) {
                add(Option("Availability", spec.installed?.let { if (it) "Available" else "Unavailable" } ?: "Any") {
                    change(spec.copy(installed = when (spec.installed) { null -> true; true -> false; false -> null }))
                })
            }
            if (!base.recent) add(Option("Sort", spec.order.name) {
                change(spec.copy(order = order[(order.indexOf(spec.order) + 1) % order.size]))
            })
            if (!creating) add(Option("Show results", count.toString()) { session.results(section, spec) })
            if (creating || section == Section.Games || (section == Section.Library && base == ViewSpec())) {
                add(Option("Save smart collection") { name { name ->
                    val rule = if (section == Section.Games) spec.copy(role = Role.Game) else spec
                    library.update(shelves.copy(rules = shelves.rules + (name to rule)))
                    showCollection(name)
                } })
            }
            add(Option("Reset") { change(base) })
        }) { if (creating) createCollection() else session.show(null) }
    }

    private fun showCollection(name: String) {
        val card = library.items(Section.Collections).first { it.title == name }
        if (Section.Collections in session.layout.hidden) {
            session.browse(requireNotNull(card.directory).view, card.title, Section.Collections)
        } else session.results(Section.Collections, selectId = card.id)
    }

    fun createCollection() {
        menu("New collection", "Manual collections hold shortcuts. Smart collections follow saved filters.", listOf(
            Option("New manual collection") {
                name { name ->
                    library.update(shelves.copy(folders = shelves.folders + (name to emptySet())))
                    showCollection(name)
                }
            },
            Option("New smart collection") { filters(ViewSpec(), creating = true) },
        ))
    }

    private fun name(create: (String) -> Unit) {
        prompt("Collection name", "") { text ->
            val name = text.trim()
            if (name.isNotEmpty() && name !in shelves.folders && name !in shelves.rules) create(name)
            else session.fail("Choose a unique, nonempty collection name.")
        }
    }

    fun collections(entry: Entry) {
        menu("Collections", entry.title, buildList {
            add(Option("New collection") {
                name {
                    library.update(shelves.folder(it, entry.id))
                    session.refresh()
                    collections(entry)
                }
            })
            shelves.folders.forEach { (name, ids) ->
                val member = ids.any { shelves.rootId(it) == entry.id }
                add(Option(name, if (member) "Remove" else "Add") {
                    library.update(shelves.folder(name, entry.id))
                    session.refresh()
                    collections(entry)
                })
            }
        })
    }

    private fun roles(entry: Entry) {
        val extra = shelves.extraRoles[entry.id].orEmpty()
        menu("Roles & action", "Primary role · ${entry.role}. Additional roles appear in filters.", buildList {
            Role.entries.filter { it != entry.role }.forEach { role ->
                add(Option(role.name, if (role in extra) "On" else "Off") {
                    val next = if (role in extra) extra - role else extra + role
                    library.update(shelves.copy(extraRoles = shelves.extraRoles + (entry.id to next)))
                    roles(entry)
                })
            }
            if (Role.System in shelves.roles(entry)) {
                add(Option("Primary action", shelves.catalog(entry)?.let { "Browse $it" } ?: "Open app") {
                    val platforms = library.entries.map { it.system }.distinct().sorted()
                    menu("Primary action", "Open the app or browse a game catalog", (listOf(null) + platforms).map { platform ->
                        Option(platform?.let { "Browse $it" } ?: "Open app") {
                            val next = if (platform == null) shelves.catalogs - entry.id
                                else shelves.catalogs + (entry.id to platform)
                            library.update(shelves.copy(catalogs = next))
                            roles(entry)
                        }
                    }) { roles(entry) }
                })
            }
        }) { session.refresh() }
    }

    fun organize(entry: Entry) {
        val hidden = entry.id in shelves.hidden
        val grouped = shelves.members(entry.id).size > 1
        menu("Organize", entry.title, buildList {
            add(Option(if (hidden) "Unhide" else "Hide from browsing") {
                library.update(shelves.copy(hidden = if (hidden) shelves.hidden - entry.id else shelves.hidden + entry.id))
                session.refresh()
            })
            add(Option("Group with another title") {
                val choices = library.items(Section.Library).filter { it.id != entry.id }
                menu("Group copies", "Keep ${entry.title} as the title. You can split it later.",
                    choices.map { other -> Option(other.title, other.subtitle) {
                        library.update(shelves.group(entry.id, other.id))
                        session.refresh()
                    } }) { organize(entry) }
            })
            if (entry.androidApp) add(Option("Roles & action") { roles(entry) })
            if (grouped) add(Option("Split copies") {
                library.update(shelves.split(entry.id))
                session.refresh()
            })
        })
    }

    fun copies(entry: Entry) {
        val members = shelves.members(entry.id)
        val copies = library.entries.filter { it.id in members }
        menu("Choose a copy", entry.title, copies.map { copy ->
            Option(copy.title, copy.subtitle) {
                if (copy.file == null) session.playCopy(copy)
                else menu(copy.title, copy.subtitle, listOf(
                    Option("Play") { session.playCopy(copy) },
                    Option("Emulator") { runner(copy, false) },
                )) { copies(entry) }
            }
        })
        choosingSteamCopy = copies.any { it.steam != null }
    }
}
