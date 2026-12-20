package io.github.bdrangova.pixeldust.storage

import android.content.SharedPreferences
import androidx.core.content.edit
import io.github.bdrangova.pixeldust.library.Entry
import io.github.bdrangova.pixeldust.library.Role
import io.github.bdrangova.pixeldust.library.Section
import io.github.bdrangova.pixeldust.navigation.Appearance
import io.github.bdrangova.pixeldust.navigation.Cursor
import io.github.bdrangova.pixeldust.navigation.Mapping
import io.github.bdrangova.pixeldust.navigation.Mode
import io.github.bdrangova.pixeldust.navigation.Navigation
import io.github.bdrangova.pixeldust.navigation.Position
import io.github.bdrangova.pixeldust.navigation.SessionStore

class Preferences(private val prefs: SharedPreferences) : SessionStore {
    private fun readPosition(key: String) = Position(
        prefs.getString(key, null), prefs.getInt("$key-index", 0), prefs.getInt("$key-offset", 0),
    )

    override fun navigation() = Navigation(
        mode = Mode.valueOf(prefs.getString("mode", null) ?: Mode.Linked.name),
        swapped = prefs.getBoolean("swapped", false),
        owner = prefs.getInt("owner", 0),
        cursors = List(2) { i ->
            Cursor(
                Section.valueOf(prefs.getString("section$i", null) ?: Section.entries[i].name),
                readPosition("apps$i"), readPosition("favorites$i"),
            )
        },
    )

    override fun save(nav: Navigation) = prefs.edit {
        putString("mode", nav.mode.name)
        putBoolean("swapped", nav.swapped)
        putInt("owner", nav.owner)
        nav.cursors.forEachIndexed { index, cursor ->
            putString("section$index", cursor.section.name)
            writePosition("apps$index", cursor.apps)
            writePosition("favorites$index", cursor.favorites)
        }
    }

    private fun SharedPreferences.Editor.writePosition(key: String, p: Position) {
        putString(key, p.id)
        putInt("$key-index", p.first)
        putInt("$key-offset", p.offset)
    }

    override fun mapping() = Mapping(prefs.getBoolean("reverseConfirm", false), prefs.getBoolean("reverseDetails", false))
    override fun save(mapping: Mapping) = prefs.edit {
        putBoolean("reverseConfirm", mapping.reverseConfirm)
        putBoolean("reverseDetails", mapping.reverseDetails)
    }

    override var hasReturned: Boolean
        get() = prefs.getBoolean("returned", false)
        set(value) = prefs.edit { putBoolean("returned", value) }

    override fun appearance() = Appearance.valueOf(prefs.getString("appearance", null) ?: Appearance.System.name)
    override fun save(appearance: Appearance) = prefs.edit { putString("appearance", appearance.name) }
    override fun favorites() = prefs.getStringSet("favorites", emptySet()).orEmpty().toSet()
    override fun save(favorites: Set<String>, entry: Entry) = prefs.edit {
        putStringSet("favorites", favorites)
        if (entry.id in favorites) putString("title-${entry.id}", entry.title)
        else remove("title-${entry.id}")
    }

    override fun refreshTitles(installed: List<Entry>) = prefs.edit {
        for (entry in installed) putString("title-${entry.id}", entry.title)
    }

    override fun role(entry: Entry) = Role.valueOf(prefs.getString("role-${entry.id}", null) ?: entry.role.name)
    override fun saveRole(entry: Entry) = prefs.edit { putString("role-${entry.id}", entry.role.name) }
    override fun missing(id: String) = Entry(id, prefs.getString("title-$id", null) ?: "Unavailable", Role.App, false)
}
