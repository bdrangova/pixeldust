package io.github.bdrangova.pixeldust.personalization

import io.github.bdrangova.pixeldust.navigation.Appearance
import io.github.bdrangova.pixeldust.library.Entry
import io.github.bdrangova.pixeldust.library.Role
import io.github.bdrangova.pixeldust.library.Shelves
import io.github.bdrangova.pixeldust.navigation.Cursor
import kotlinx.serialization.Serializable

internal enum class Screen { Both, Main, Companion }
internal enum class Density(val width: Int, val icon: Int) {
    Standard(124, 64), Compact(100, 48), Spacious(158, 84)
}

internal data class Scope(val key: String, val label: String) {
    fun slot(screen: Screen) = "${screen.name}:$key"
}

internal fun wallpaperTargets(cursor: Cursor, entry: Entry?, shelves: Shelves, layout: Layout = Layout()): List<Scope> {
    val game = entry?.takeIf { it.directory == null && Role.Game in shelves.roles(it) }
    // A group can be displayed under a system belonging to a different copy.
    val system = cursor.view.system ?: entry?.directory?.view?.system ?: game?.system
    return scopes(cursor.tab.name, system, game?.id, game?.title, layout.label(cursor.tab))
}

internal val wallpaperName = Regex("(wall|theme)-?[0-9]+[.]img")

internal fun scopes(section: String, system: String?, game: String?, title: String?, sectionLabel: String = section) = buildList {
    add(Scope("global", "Everywhere"))
    add(Scope("tab:$section", sectionLabel))
    if (system != null) add(Scope("system:$system", "System · $system"))
    if (game != null) add(Scope("game:$game", "Game · $title"))
}

@Serializable
internal data class Look(
    val palette: Appearance = Appearance.System,
    val density: Density = Density.Standard,
    val walls: Map<String, String> = emptyMap(),
    val layout: Layout = Layout(),
    val styling: Styling = Styling(),
    val systemImages: Map<String, String> = emptyMap(),
) {
    fun imageFor(entry: Entry): String? =
        entry.directory?.takeIf { it.kind == "System" }?.view?.system?.let(systemImages::get)

    fun systemImage(system: String, file: String?) = copy(
        systemImages = if (file == null) systemImages - system else systemImages + (system to file),
    )

    fun wall(scopes: List<Scope>, screen: Screen): String? =
        scopes.asReversed().firstNotNullOfOrNull { walls[it.slot(screen)] ?: walls[it.slot(Screen.Both)] }

    fun set(slot: String, value: String?) =
        copy(walls = if (value == null) walls - slot else walls + (slot to value))
}

@Serializable
internal data class Looks(val current: Look, val previous: Look? = null) {
    fun files(draft: Look = current) = listOfNotNull(current, previous, draft)
        .flatMap { it.walls.values + it.systemImages.values }.filter(wallpaperName::matches).toSet()

    fun apply(next: Look) = if (current == next) this else Looks(next, current)
    fun recoverImage(name: String): Looks {
        if (name !in current.walls.values) return this
        if (previous != null && name !in previous.walls.values) return undo()
        // A later edit can leave both snapshots pointing at the same lost image.
        fun Look.repaired() = copy(walls = walls.filterValues { it != name })
        return Looks(current.repaired(), previous?.repaired())
    }

    fun undo() = previous?.let { Looks(it) } ?: this
}
