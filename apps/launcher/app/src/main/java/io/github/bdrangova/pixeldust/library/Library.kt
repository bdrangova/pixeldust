package io.github.bdrangova.pixeldust.library

import androidx.compose.runtime.*

enum class Section { Apps, Favorites }
enum class Role { App, Game, System, Utility }

data class Entry(
    val id: String,
    val title: String,
    val role: Role,
    val available: Boolean = true,
    val revision: Long = 0,
) {
    val component get() = id.substringBefore('@')
    val iconKey get() = id to revision
}

fun identity(component: String, signer: String) = "$component@$signer"

fun collection(entries: List<Entry>, favorites: Set<String>, section: Section) =
    if (section == Section.Apps) entries.filter { it.available } else entries.filter { it.id in favorites }

fun List<Entry>.selection(id: String?) = firstOrNull { it.id == id } ?: firstOrNull()

// A scan owns installation data. The owner keeps personal choices through absence.
class Library(private val store: LibraryStore) {
    var favorites by mutableStateOf(store.favorites())
        private set
    var loaded by mutableStateOf(false)
        private set
    private var entries by mutableStateOf(listOf<Entry>())
    private val apps by derivedStateOf { collection(entries, favorites, Section.Apps) }
    private val starred by derivedStateOf { collection(entries, favorites, Section.Favorites) }

    fun items(section: Section) = if (section == Section.Apps) apps else starred

    fun replace(found: List<Entry>) {
        store.refreshTitles(found.filter { it.id in favorites })
        val missing = favorites - found.map { it.id }.toSet()
        entries = (found + missing.map(store::missing)).map { it.copy(role = store.role(it)) }
        loaded = true
    }

    fun toggle(entry: Entry) {
        favorites = if (entry.id in favorites) favorites - entry.id else favorites + entry.id
        store.save(favorites, entry)
        if (entry.id !in favorites && !entry.available) entries = entries.filterNot { it.id == entry.id }
    }

    fun changeRole(entry: Entry) {
        val next = entry.copy(role = Role.entries[(entry.role.ordinal + 1) % Role.entries.size])
        store.saveRole(next)
        entries = entries.map { if (it.id == entry.id) next else it }
    }
}

interface LibraryStore {
    fun favorites(): Set<String>
    fun save(favorites: Set<String>, entry: Entry)
    fun refreshTitles(installed: List<Entry>)
    fun role(entry: Entry): Role
    fun saveRole(entry: Entry)
    fun missing(id: String): Entry
}
