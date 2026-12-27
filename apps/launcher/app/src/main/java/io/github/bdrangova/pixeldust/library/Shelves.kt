package io.github.bdrangova.pixeldust.library

import kotlinx.serialization.Serializable

@Serializable
enum class Order { Alphabetical, Reverse, Recent }

@Serializable
data class ViewSpec(
    val query: String = "",
    val within: String = "",
    val folder: String? = null,
    val role: Role? = null,
    val system: String? = null,
    val installed: Boolean? = null,
    val recent: Boolean = false,
    val manageHidden: Boolean = false,
    val order: Order = Order.Alphabetical,
) {
    val label get() = listOfNotNull(
        within.takeIf { it.isNotBlank() }?.let { "“$it”" },
        if (manageHidden) "Hidden" else null, folder, system, role?.name,
        installed?.let { if (it) "Available" else "Unavailable" },
        if (recent) "Recently opened" else null,
        order.name.takeIf { order != Order.Alphabetical },
        query.takeIf { it.isNotBlank() }?.let { "“$it”" },
    ).joinToString(" · ").ifBlank { "All titles" }
}

// Grouping is a reversible view over copy IDs. Never rewrite a copy, its runner or its history.
@Serializable
data class Shelves(
    val folders: Map<String, Set<String>> = emptyMap(),
    val rules: Map<String, ViewSpec> = emptyMap(),
    val parents: Map<String, String> = emptyMap(),
    val hidden: Set<String> = emptySet(),
    val recent: List<String> = emptyList(),
    val tracking: Boolean = true,
    val exclusive: Map<String, String> = emptyMap(),
    val extraRoles: Map<String, Set<Role>> = emptyMap(),
    val catalogs: Map<String, String> = emptyMap(),
    val steamLinks: List<SteamLink> = emptyList(),
    val previousRoles: Map<String, Role> = emptyMap(),
) {
    fun included(system: String, tree: String) = exclusive[system]?.let { it == tree } ?: true
    fun retainedIds() = folders.values.flatten().toSet() + parents.keys + parents.values + hidden + recent
    fun roles(entry: Entry) = extraRoles[entry.id].orEmpty() + entry.role
    fun catalog(entry: Entry) = catalogs[entry.id]?.takeIf { Role.System in roles(entry) }

    fun rootId(id: String) = parents[id] ?: id
    fun members(root: String) = parents.filterValues { it == root }.keys + root
    fun group(root: String, other: String): Shelves {
        require(root != other && root !in parents && other !in parents)
        return copy(parents = parents + members(other).associateWith { root })
    }
    fun split(root: String) = copy(parents = parents.filterValues { it != root })
    fun folder(name: String, id: String): Shelves {
        val old = folders[name].orEmpty()
        val next = if (old.any { rootId(it) == id }) old - members(id) else old + id
        return copy(folders = folders + (name to next))
    }
    fun opened(id: String) = if (!tracking) this else copy(recent = listOf(id) + (recent - id))
    fun browse(copies: List<Entry>, spec: ViewSpec): List<Entry> {
        val ranks = recent.map(::rootId).distinct().withIndex().associate { it.value to it.index }
        val grouped = copies.groupBy { rootId(it.id) }
        val inFolder = spec.folder?.let { folders[it].orEmpty().map(::rootId).toSet() }
        val lastOpened = if (spec.recent) recent.asReversed().associateBy(::rootId) else emptyMap()
        val visible = copies.mapNotNull { root ->
            val id = root.id
            if (id in parents || (id in hidden) != spec.manageHidden ||
                (inFolder != null && id !in inFolder) || (spec.recent && id !in ranks) ||
                (spec.role != null && spec.role !in roles(root))) return@mapNotNull null
            val group = grouped.getValue(id)
            val matching = group.filter {
                (!it.excluded || spec.manageHidden) && it.title.contains(spec.query, ignoreCase = true) &&
                    it.title.contains(spec.within, ignoreCase = true) &&
                    (spec.system == null || it.system == spec.system)
            }
            if (matching.isEmpty()) return@mapNotNull null
            val available = matching.any { it.available }
            if (spec.installed != null && available != spec.installed) return@mapNotNull null
            val last = group.find { it.id == lastOpened[id] }
            val source = if (group.size > 1 && last != null) last.source ?: last.title else null
            root.copy(available = available, lastSource = source)
        }
        val names = compareBy<Entry>({ it.title.lowercase() }, { it.id })
        return when {
            spec.recent || spec.order == Order.Recent -> visible.sortedBy { ranks[it.id] ?: Int.MAX_VALUE }
            spec.order == Order.Reverse -> visible.sortedWith(names.reversed())
            else -> visible.sortedWith(names)
        }
    }
}
