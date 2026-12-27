package io.github.bdrangova.pixeldust.library

data class Directory(val kind: String, val view: ViewSpec, val count: Int) {
    val quantity get() = "$count " + if (count == 1) "title" else "titles"
    val description get() = "$kind  ·  $quantity"
}

private fun card(name: String, kind: String, spec: ViewSpec, count: Int) =
    Entry("directory:$kind:$name", name, Role.System, directory = Directory(kind, spec, count))

internal fun Entry.isGameNativeCatalog() = directory?.view?.system == GAME_NATIVE && directory.kind == "System"

internal fun gameHubCard() = card(GAME_HUB, "System", ViewSpec(system = GAME_HUB, role = Role.Game), 0)

internal fun gameNativeCard() = card(GAME_NATIVE, "System", ViewSpec(system = GAME_NATIVE, role = Role.Game), 0)

fun Shelves.systems(entries: List<Entry>): List<Entry> {
    // Count each group once per platform, including groups spanning multiple platforms.
    val games = entries.filter { it.id !in parents && it.id !in hidden && Role.Game in roles(it) }
        .mapTo(mutableSetOf()) { it.id }
    val counts = entries.filter { !it.excluded && rootId(it.id) in games }
        .groupBy({ it.system }, { rootId(it.id) })
    return counts.map { (system, ids) ->
        card(system, "System", ViewSpec(system = system, role = Role.Game), ids.distinct().size)
    }
}

fun Shelves.collections(entries: List<Entry>): List<Entry> {
    val visible = browse(entries, ViewSpec()).mapTo(mutableSetOf()) { it.id }
    val manual = folders.map { (name, members) ->
        val count = members.map(::rootId).distinct().count { it in visible }
        card(name, "Manual", ViewSpec(folder = name), count)
    }
    val smart = rules.map { (name, rule) -> card(name, "Smart", rule, browse(entries, rule).size) }
    return (manual + smart).sortedBy { it.title.lowercase() }
}
