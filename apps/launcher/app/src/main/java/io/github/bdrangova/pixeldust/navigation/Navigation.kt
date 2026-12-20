package io.github.bdrangova.pixeldust.navigation

import io.github.bdrangova.pixeldust.library.Section
import io.github.bdrangova.pixeldust.library.ViewSpec

enum class Mode { Linked, Independent }
enum class Appearance { System, Night, Frost }
enum class HeaderAction { Library, Apps, Favorites, Switch, Settings }
enum class Sheet { Settings, Details, Error, Menu }
enum class Action { Open, Favorite, Details, Back }

data class Position(val id: String? = null, val first: Int = 0, val offset: Int = 0)
data class Cursor(
    val section: Section = Section.Apps,
    val apps: Position = Position(),
    val favorites: Position = Position(),
    val library: Position = Position(),
    val view: ViewSpec = ViewSpec(),
) {
    val position get() = when (section) {
        Section.Apps -> apps
        Section.Favorites -> favorites
        Section.Library -> library
    }
    fun update(next: Position) = when (section) {
        Section.Apps -> copy(apps = next)
        Section.Favorites -> copy(favorites = next)
        Section.Library -> copy(library = next)
    }
}

// Owner and cursors refer to logical panes. Only the mapping to physical windows changes on swap.
data class Navigation(
    val mode: Mode = Mode.Linked,
    val owner: Int = 0,
    val swapped: Boolean = false,
    val cursors: List<Cursor> = listOf(Cursor(), Cursor(Section.Favorites)),
    val header: HeaderAction? = null,
    val sheet: Sheet? = null,
    val row: Int = 0,
) {
    fun pane(secondary: Boolean, dual: Boolean): Int = when {
        !dual -> owner
        secondary xor swapped -> 1
        else -> 0
    }

    fun browser(pane: Int) = if (mode == Mode.Linked) 0 else pane
    fun details(pane: Int) = mode == Mode.Linked && pane == 1
    fun focus(pane: Int) = when {
        sheet != null -> this
        owner == pane -> copy(header = null)
        else -> copy(owner = pane, row = 0, header = null)
    }

    fun headerActions(pane: Int, dual: Boolean) = HeaderAction.entries.filter {
        when (it) {
            HeaderAction.Library, HeaderAction.Apps, HeaderAction.Favorites -> !details(pane)
            HeaderAction.Switch -> dual
            HeaderAction.Settings -> true
        }
    }

    fun moveHeader(dual: Boolean, dx: Int, dy: Int): Navigation {
        if (sheet != null || dy > 0) return copy(header = null)
        val actions = headerActions(owner, dual)
        val current = header ?: when {
            details(owner) -> actions.first()
            cursors[owner].section == Section.Favorites -> HeaderAction.Favorites
            cursors[owner].section == Section.Library -> HeaderAction.Library
            else -> HeaderAction.Apps
        }
        val index = (actions.indexOf(current) + dx).coerceIn(0, actions.lastIndex)
        return copy(header = actions[index])
    }

    fun transfer() = focus(1 - owner)
    fun toggleMode(dual: Boolean): Navigation {
        val next = copy(mode = if (mode == Mode.Linked) Mode.Independent else Mode.Linked)
        return if (dual) next else next.disconnect()
    }
    fun disconnect() = copy(owner = if (details(owner)) 0 else owner, header = null)
    fun show(next: Sheet?) = copy(sheet = next, row = 0, header = null)
    fun edit(index: Int, change: (Cursor) -> Cursor) =
        copy(cursors = cursors.mapIndexed { i, old -> if (i == index) change(old) else old })
}

fun nextTile(index: Int, size: Int, columns: Int, dx: Int, dy: Int): Int {
    if (size == 0) return 0
    val current = index.coerceIn(0, size - 1)
    val next = current + dx + dy * columns
    if (dx != 0 && (next < 0 || current / columns != next / columns)) return current
    if (dy > 0 && (current / columns + 1) * columns < size) return next.coerceAtMost(size - 1)
    return if (next in 0 until size) next else current
}
