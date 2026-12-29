package io.github.bdrangova.pixeldust.navigation

import io.github.bdrangova.pixeldust.library.GAME_NATIVE
import io.github.bdrangova.pixeldust.library.GAME_HUB
import io.github.bdrangova.pixeldust.library.Section
import io.github.bdrangova.pixeldust.library.ViewSpec
import io.github.bdrangova.pixeldust.personalization.Edge
import kotlinx.serialization.Serializable

enum class Mode { Linked, Independent }
enum class Appearance { System, Night, Frost }
enum class HeaderAction(val tab: Section? = null) {
    Games(Section.Games), Systems(Section.Systems), Collections(Section.Collections),
    Favorites(Section.Favorites), Apps(Section.Apps), New, Search, Switch, Settings,
}
enum class Sheet { Settings, Details, Error, Menu }
enum class Action { Open, Favorite, Details, Back }

@Serializable
data class Position(val id: String? = null, val first: Int = 0, val offset: Int = 0)

@Serializable
data class Cursor(
    val section: Section = Section.Apps,
    val positions: Map<Section, Position> = emptyMap(),
    val filters: Map<Section, ViewSpec> = emptyMap(),
    val parent: Section = Section.Games,
    val title: String? = null,
    val base: ViewSpec = ViewSpec(),
    // Direct links still need the catalog identity when its tab is hidden.
    val returnTab: Section? = null,
) {
    val inGameHub get() = section == Section.Library && parent == Section.Systems && base.system == GAME_HUB
    val inGameNative get() = section == Section.Library && parent == Section.Systems && base.system == GAME_NATIVE
    val tab get() = if (section == Section.Library) returnTab ?: parent else section
    val scope get() = if (section == Section.Library) title ?: base.label else section.name
    val position get() = positions[section] ?: Position()
    val view get() = filters[section] ?: ViewSpec()
    fun update(next: Position) = copy(positions = positions + (section to next))
    fun filter(spec: ViewSpec): Cursor = if (view == spec) this
        else copy(filters = filters + (section to spec)).update(Position())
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

    fun headerActions(pane: Int, dual: Boolean, tabs: List<Section> = Section.tabs) = HeaderAction.entries.filter {
        when (it) {
            HeaderAction.Settings -> true
            HeaderAction.Switch -> dual
            HeaderAction.New -> !details(pane) && (cursors[pane].section == Section.Collections || cursors[pane].inGameNative || cursors[pane].inGameHub)
            else -> !details(pane) && (it.tab == null || it.tab in tabs)
        }
    }.sortedBy { it.tab?.let(tabs::indexOf) ?: tabs.size }

    fun moveHeader(dual: Boolean, dx: Int, dy: Int, edge: Edge = Edge.Top, tabs: List<Section> = Section.tabs): Navigation {
        if (sheet != null || edge.toward(-dx, -dy)) return copy(header = null)
        val actions = headerActions(owner, dual, tabs)
        val current = header ?: actions.firstOrNull { it.tab == cursors[owner].tab } ?: actions.first()
        val index = (actions.indexOf(current) + (if (edge.vertical) dy else dx)).coerceIn(0, actions.lastIndex)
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
