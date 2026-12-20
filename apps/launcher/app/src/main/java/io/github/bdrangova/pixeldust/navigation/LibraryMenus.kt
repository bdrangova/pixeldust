package io.github.bdrangova.pixeldust.navigation

import androidx.compose.runtime.*
import io.github.bdrangova.pixeldust.library.*

data class Menu(val title: String, val hint: String, val options: List<Option>, val cancel: () -> Unit)

class LibraryMenus(private val session: Session, private val library: Library) {
    var page by mutableStateOf<Menu?>(null)
        private set
    lateinit var prompt: (String, String, (String) -> Unit) -> Unit
    lateinit var sources: () -> Unit
    lateinit var runner: (Entry, Boolean) -> Unit
    private val shelves get() = library.shelves
    private val pane get() = session.nav.browser(session.nav.owner)
    private val view get() = session.nav.cursors[pane].view

    fun menu(title: String, hint: String, options: List<Option>, cancel: () -> Unit = { session.show(null) }) {
        val row = session.nav.row
        val keep = session.nav.sheet == Sheet.Menu && page?.title == title &&
            page?.options?.getOrNull(row)?.label == options.getOrNull(row)?.label
        page = Menu(title, hint, options, cancel)
        session.show(Sheet.Menu, if (keep && row in options.indices) row else 0)
    }

    fun browse() {
        val spec = view
        menu("Library", "Last view · ${spec.label}", buildList {
            if (session.nav.cursors[pane].section != Section.Library && spec != ViewSpec())
                add(Option("Resume view", spec.label) { session.browse(spec) })
            add(Option("All titles") { session.browse(ViewSpec()) })
            add(Option("Search & filter", spec.query) { filters(spec) })
            add(Option("All games") { session.browse(ViewSpec(role = Role.Game)) })
            add(Option("Systems") {
                menu("Systems", "Browse by platform", library.entries.map { it.system }.distinct().sorted().map {
                    Option(it) { session.browse(ViewSpec(system = it)) }
                }, ::browse)
            })
            add(Option("Collections", "${shelves.folders.size + shelves.rules.size}") { collections() })
            add(Option("Recently opened") { session.browse(ViewSpec(recent = true)) })
            add(Option("Game folders", "${library.sources.size}") { sources() })
            add(Option("Manage hidden", "${shelves.hidden.size}") { session.browse(ViewSpec(manageHidden = true)) })
            add(Option("Remember opened items", if (shelves.tracking) "On" else "Off") {
                library.update(shelves.copy(tracking = !shelves.tracking))
                browse()
            })
            add(Option("Clear recent items") {
                menu("Clear history?", "Remove the list of recently opened items. Favorites stay in place.",
                    listOf(Option("Cancel", run = ::browse), Option("Clear history") {
                        library.update(shelves.copy(recent = emptyList()))
                        session.refresh()
                        browse()
                    }), ::browse)
            })
        })
    }

    private fun filters(spec: ViewSpec) {
        val platforms = listOf(null) + library.entries.map { it.system }.distinct().sorted()
        val roles = listOf(null) + Role.entries
        val order = Order.entries
        menu("Search & filter", spec.label, listOf(
            Option("Search titles", spec.query.ifBlank { "Any" }) {
                prompt("Search titles", spec.query) { filters(spec.copy(query = it.trim())) }
            },
            Option("Role", spec.role?.name ?: "Any") {
                filters(spec.copy(role = roles[(roles.indexOf(spec.role) + 1) % roles.size]))
            },
            Option("System", spec.system ?: "Any") {
                filters(spec.copy(system = platforms[(platforms.indexOf(spec.system) + 1) % platforms.size]))
            },
            Option("Availability", spec.installed?.let { if (it) "Available" else "Unavailable" } ?: "Any") {
                filters(spec.copy(installed = when (spec.installed) { null -> true; true -> false; false -> null }))
            },
            Option("Sort", spec.order.name) {
                filters(spec.copy(order = order[(spec.order.ordinal + 1) % order.size], recent = false))
            },
            Option("Show results", library.items(Section.Library, spec).size.toString()) { session.browse(spec) },
            Option("Save smart collection") { name { name ->
                library.update(shelves.copy(rules = shelves.rules + (name to spec)))
                session.browse(spec)
            } },
            Option("Reset") { filters(ViewSpec()) },
        ), ::browse)
    }

    private fun name(create: (String) -> Unit) {
        prompt("Collection name", "") { text ->
            val name = text.trim()
            if (name.isNotEmpty() && name !in shelves.folders && name !in shelves.rules) create(name)
            else session.fail("Choose a unique, nonempty collection name.")
        }
    }

    private fun collections(entry: Entry? = null) {
        menu("Collections", entry?.title ?: "Manual collections hold shortcuts. Smart collections follow saved filters.",
            buildList {
                if (entry != null) add(Option("New collection") {
                    name { library.update(shelves.folder(it, entry.id)); collections(entry) }
                }) else add(Option("New smart collection") { filters(ViewSpec()) })
                shelves.folders.forEach { (name, ids) ->
                    val member = entry != null && ids.any { shelves.rootId(it) == entry.id }
                    add(Option(name, if (entry == null) "Manual" else if (member) "Remove" else "Add") {
                        if (entry == null) session.browse(ViewSpec(folder = name))
                        else {
                            library.update(shelves.folder(name, entry.id))
                            session.refresh()
                            collections(entry)
                        }
                    })
                }
                if (entry == null) shelves.rules.forEach { (name, rule) ->
                    add(Option(name, rule.label) { session.browse(rule) })
                }
            }) { if (entry == null) browse() else session.show(null) }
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
            add(Option("Collections") { collections(entry) })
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
            if (entry.file == null) add(Option("Roles & action") { roles(entry) })
            if (grouped) add(Option("Split copies") {
                library.update(shelves.split(entry.id))
                session.refresh()
            })
        })
    }

    fun copies(entry: Entry) {
        val members = shelves.members(entry.id)
        menu("Choose a copy", entry.title, library.entries.filter { it.id in members }.map { copy ->
            Option(copy.title, copy.subtitle) {
                if (copy.file == null) session.playCopy(copy)
                else menu(copy.title, copy.subtitle, listOf(
                    Option("Play") { session.playCopy(copy) },
                    Option("Emulator") { runner(copy, false) },
                )) { copies(entry) }
            }
        })
    }
}
