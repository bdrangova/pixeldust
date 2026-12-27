package io.github.bdrangova.pixeldust.library

import androidx.compose.runtime.*
import io.github.bdrangova.pixeldust.launch.GAME_NATIVE_PACKAGE
import io.github.bdrangova.pixeldust.launch.Choices
import io.github.bdrangova.pixeldust.launch.Runner
import io.github.bdrangova.pixeldust.sources.GameFile
import io.github.bdrangova.pixeldust.sources.Source
import io.github.bdrangova.pixeldust.sources.Preview
import kotlinx.serialization.Serializable

enum class Section {
    Apps, Favorites, Library, Games, Systems, Collections;

    companion object {
        val tabs = listOf(Games, Systems, Collections, Favorites, Apps)
    }
}
@Serializable enum class Role { App, Game, System, Utility }

data class Entry(
    val id: String,
    val title: String,
    val role: Role,
    val available: Boolean = true,
    val revision: Long = 0,
    val file: GameFile? = null,
    val source: String? = null,
    val runner: Runner? = null,
    val excluded: Boolean = false,
    val lastSource: String? = null,
    val directory: Directory? = null,
    val gameNative: PcClient? = null,
    val steam: SteamLink? = null,
    val gameHub: PcClient? = null,
) {
    val component get() = id.substringBefore('@')
    val iconKey get() = id to revision
    val androidApp get() = file == null && steam == null && directory == null
    val system get() = steam?.system ?: file?.system ?: "Android"
    val subtitle get() = directory?.description ?: if (steam != null) source.orEmpty() else if (file == null) {
        if (available) component else "Unavailable · Reinstall the original app"
    } else listOfNotNull(system, source, file.main.path,
        if (!available) "Unavailable · Check folder and tracks" else null).joinToString(" · ")
}

fun identity(component: String, signer: String) = "$component@$signer"

fun collection(entries: List<Entry>, favorites: Set<String>, section: Section) =
    if (section == Section.Apps) entries.filter { it.available && it.androidApp }
    else entries.filter { it.id in favorites }

fun List<Entry>.selection(id: String?) = firstOrNull { it.id == id } ?: firstOrNull()

class Library(private val store: LibraryStore) {
    private var starred by mutableStateOf(store.favorites())
    var shelves by mutableStateOf(store.shelves())
        private set
    var choices by mutableStateOf(store.choices())
        private set
    private val sourceOrder = compareBy<Source>({ it.name.lowercase() }, { it.tree })
    var sources by mutableStateOf(store.sources().sortedWith(sourceOrder))
        private set
    val favorites by derivedStateOf { starred.map(shelves::rootId).toSet() }
    var loaded by mutableStateOf(false)
        private set
    private var installed by mutableStateOf(listOf<Entry>())
    // Allocate once, so adding a similarly named folder cannot renumber an existing one.
    private fun number(source: Source): Int {
        sources.find { it.tree == source.tree }?.let { return it.ordinal }
        return 1 + (sources.filter { it.name == source.name }.maxOfOrNull { it.ordinal } ?: 0)
    }

    fun sourceLabel(source: Source): String {
        val ordinal = number(source)
        return if (ordinal == 1) source.name else "${source.name} · $ordinal"
    }

    private val files by derivedStateOf {
        sources.flatMap { source ->
            val label = sourceLabel(source)
            source.files.map { game ->
                val excluded = game.system in source.excluded || !shelves.included(game.system, source.tree)
                Entry(game.main.id, game.main.stem, Role.Game,
                    !source.offline && game.present && game.missing.isEmpty() && !excluded,
                    file = game, source = label, excluded = excluded)
            }
        }
    }
    val gameHubApp by derivedStateOf { installed.firstOrNull { it.gameHub != null } }
    fun clientFor(link: SteamLink) = if (link.viaHub) gameHubApp?.gameHub else gameNativeApp?.gameNative
    val gameNativeApp by derivedStateOf { installed.firstOrNull { it.gameNative != null } }

    fun saveLink(link: SteamLink) {
        update(shelves.copy(steamLinks = shelves.steamLinks.filterNot { it.id == link.id } + link))
    }

    fun unlink(link: SteamLink) {
        val id = link.id
        if (link !in shelves.steamLinks) return
        if (id in starred) {
            starred = starred - id
            store.save(starred, link.entry(null))
        }
        update(shelves.copy(
            steamLinks = shelves.steamLinks - link,
            folders = shelves.folders.mapValues { it.value - id },
            parents = shelves.parents.filterNot { it.key == id || it.value == id },
            hidden = shelves.hidden - id, recent = shelves.recent - id,
        ))
        store.forgetTitles(setOf(id))
    }

    private val roleEdits = mutableStateMapOf<String, Role>()
    val entries by derivedStateOf {
        val found = installed + files + shelves.steamLinks.map { it.entry(clientFor(it)) }
        val known = starred + shelves.retainedIds()
        val missing = known - found.map { it.id }.toSet()
        (found + missing.map(store::missing)).map { it.copy(role = roleEdits[it.id] ?: store.role(it)) }
    }
    private val visible by derivedStateOf {
        shelves.browse(entries, ViewSpec())
    }
    private val systems by derivedStateOf {
        // Retained launcher aliases lose their detection metadata on removal or icon changes.
        val clients = visible.filter {
            it.androidApp && Role.System in shelves.roles(it) && it.gameNative == null &&
                it.component.substringBefore('/') !in setOf(GAME_NATIVE_PACKAGE, GAME_HUB_PACKAGE)
        }
        val cards = shelves.systems(entries).toMutableList()
        if ((gameNativeApp != null || shelves.steamLinks.any { !it.viaHub }) && cards.none { it.isGameNativeCatalog() }) {
            cards.add(gameNativeCard())
        }
        if ((gameHubApp != null || shelves.steamLinks.any { it.viaHub }) &&
            cards.none { it.directory?.view?.system == GAME_HUB }) cards.add(gameHubCard())
        (cards + clients).sortedBy { it.title.lowercase() }
    }
    private val collections by derivedStateOf { shelves.collections(entries) }

    fun items(section: Section, view: ViewSpec = ViewSpec()): List<Entry> {
        if (section == Section.Systems || section == Section.Collections) {
            val cards = if (section == Section.Systems) systems else collections
            val matches = cards.filter { it.title.contains(view.query, ignoreCase = true) }
            return if (view.order == Order.Reverse) matches.reversed() else matches
        }
        val spec = if (section == Section.Games) view.copy(role = Role.Game) else view
        val results = if (spec == ViewSpec()) visible else shelves.browse(entries, spec)
        return when (section) {
            Section.Apps, Section.Favorites -> collection(results, favorites, section)
            else -> results
        }
    }

    fun replace(found: List<Entry>) {
        store.refreshTitles(found.filter { it.id in starred || it.id in shelves.recent })
        installed = found
        loaded = true
    }

    fun toggle(entry: Entry) {
        val remove = entry.id in favorites
        val members = if (remove) shelves.members(entry.id) else setOf(entry.id)
        starred = if (remove) starred - members else starred + entry.id
        store.save(starred, entry)
        if (remove) store.forgetTitles(members - shelves.retainedIds())
    }

    fun changeRole(entry: Entry, undo: Boolean = false) {
        val previous = shelves.previousRoles
        val role = if (undo) previous[entry.id] ?: return else Role.entries[(entry.role.ordinal + 1) % Role.entries.size]
        update(shelves.copy(previousRoles = if (undo) previous - entry.id else previous + (entry.id to entry.role)))
        store.saveRole(entry.copy(role = role))
        roleEdits[entry.id] = role
    }

    fun opened(id: String) = update(shelves.opened(id))
    fun update(next: Shelves) {
        if (next == shelves) return
        val retained = next.retainedIds() + starred
        store.forgetTitles(shelves.retainedIds() - retained)
        shelves = next
        store.refreshTitles(installed.filter { it.id in retained })
        store.save(next)
    }
    fun update(next: Choices) {
        choices = next
        store.save(next)
    }
    fun latest(source: Source) = sources.find { it.tree == source.tree } ?: source

    fun accept(source: Source, result: Preview) {
        val current = latest(source)
        val updated = current.accept(result)
        if (current.mapping != result.mapping) {
            val systems = result.games.map { it.system }.toSet()
            update(shelves.copy(exclusive = shelves.exclusive.filterNot { (system, tree) ->
                tree == source.tree && system !in systems
            }))
        }
        update(updated)
    }

    fun update(source: Source) {
        val numbered = source.copy(ordinal = number(source))
        sources = (sources.filterNot { it.tree == source.tree } + numbered).sortedWith(sourceOrder)
        store.save(numbered)
    }
}

interface LibraryStore {
    fun favorites(): Set<String>
    fun save(favorites: Set<String>, entry: Entry)
    fun forgetTitles(ids: Set<String>)
    fun refreshTitles(installed: List<Entry>)
    fun role(entry: Entry): Role
    fun saveRole(entry: Entry)
    fun missing(id: String): Entry
    fun shelves(): Shelves
    fun save(shelves: Shelves)
    fun choices(): Choices
    fun save(choices: Choices)
    fun sources(): List<Source>
    fun save(source: Source)
}
