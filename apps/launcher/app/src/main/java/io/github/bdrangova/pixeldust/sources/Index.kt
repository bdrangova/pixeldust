package io.github.bdrangova.pixeldust.sources

import kotlinx.serialization.Serializable

@Serializable
data class Document(val id: String, val path: String, val uri: String, val mime: String) {
    val name get() = path.substringAfterLast('/')
    val ext get() = name.substringAfterLast('.', "").lowercase()
    val stem get() = name.substringBeforeLast('.')
    fun sibling(name: String) = path.dropLast(this.name.length) + name
}

@Serializable
data class GameFile(
    val main: Document,
    val system: String,
    val companions: List<Document> = emptyList(),
    val missing: List<String> = emptyList(),
    val present: Boolean = true,
)

@Serializable
data class Source(
    val tree: String,
    val name: String,
    val files: List<GameFile> = emptyList(),
    val offline: Boolean = false,
    val excluded: Set<String> = emptySet(),
    val mapping: String? = null,
    val ordinal: Int = 1,
) {
    fun accept(scan: Preview): Source {
        require(tree == scan.tree)
        val seen = scan.games.map { it.main.id }.toSet()
        val absent = files.filterNot { it.main.id in seen }.map { it.copy(present = false) }
        return copy(files = scan.games + absent, offline = false, mapping = scan.mapping)
    }
}

data class Preview(
    val tree: String, val games: List<GameFile>, val unsupported: List<String>,
    val mapping: String? = null,
)

data class ScanChanges(val added: Int, val known: Int, val offline: Int, val conflicts: Set<String>)

fun Preview.changes(sources: List<Source>): ScanChanges {
    val existing = sources.find { it.tree == tree }?.files.orEmpty().map { it.main.id }.toSet()
    val others = sources.filterNot { it.tree == tree }.flatMap { it.files }.map { it.main.id }.toSet()
    val known = games.count { it.main.id in existing }
    return ScanChanges(games.size - known, known, existing.size - known,
        games.map { it.main.id }.filter { it in others }.toSet())
}

fun Preview.remap(platform: String?) = copy(mapping = platform, games = games.map {
    it.copy(system = platform ?: formats.getValue(it.main.ext))
})

// Re-resolve the actual descriptor graph against only the accepted documents.
fun GameFile.matches(current: List<Candidate>): Boolean {
    val checked = index("", current, system).games.singleOrNull() ?: return false
    return checked == this && checked.missing.isEmpty()
}

val formats = mapOf(
    "nes" to "NES", "sfc" to "SNES", "smc" to "SNES", "gb" to "Game Boy",
    "gbc" to "Game Boy Color", "gba" to "Game Boy Advance", "nds" to "Nintendo DS",
    "3ds" to "Nintendo 3DS", "n64" to "Nintendo 64", "v64" to "Nintendo 64", "z64" to "Nintendo 64",
    "md" to "Mega Drive", "gen" to "Mega Drive", "sms" to "Master System", "gg" to "Game Gear",
    "gcm" to "GameCube", "wbfs" to "Wii", "cso" to "PSP", "pbp" to "PSP",
    "iso" to "Disc", "chd" to "Disc", "cue" to "Disc", "m3u" to "Disc", "gdi" to "Dreamcast",
    "rvz" to "GameCube / Wii", "zip" to "Archive", "7z" to "Archive",
)
val systems = (formats.values + listOf("PlayStation", "PlayStation 2", "Saturn", "Arcade")).distinct().sorted()

data class Candidate(val doc: Document, val references: List<String> = emptyList())

enum class Descriptor { CUE, GDI, M3U }
val Document.descriptor get() = Descriptor.entries.find { it.name.equals(ext, ignoreCase = true) }

private val trackFormats = setOf("bin", "raw", "wav", "flac", "ogg", "mp3", "aiff", "iso", "img")
private val discFormats = trackFormats + setOf("cue", "chd", "gdi", "cso", "pbp", "rvz")
private val cueFile = Regex("""^FILE\s+(?:"([^"]+)"|(\S+))\s+\S+""", RegexOption.IGNORE_CASE)

private val gdiTrack = Regex("""^(\d+)\s+\d+\s+\d+\s+\d+\s+("[^"]+"|\S+)\s+\d+$""")

fun references(ext: String, lines: List<String>): List<String> {
    val type = Descriptor.entries.find { it.name.equals(ext, ignoreCase = true) } ?: return emptyList()
    val records = lines.map { it.trim().removePrefix("\uFEFF") }.filter { it.isNotBlank() }
    if (type == Descriptor.GDI) {
        val count = records.firstOrNull()?.toIntOrNull() ?: return emptyList()
        if (count < 1 || count != records.size - 1) return emptyList()
        return records.drop(1).mapIndexed { i, line ->
            val match = gdiTrack.matchEntire(line) ?: return emptyList()
            if (match.groupValues[1].toIntOrNull() != i + 1) return emptyList()
            match.groupValues[2].trim('"').replace('\\', '/')
        }
    }
    return records.mapNotNull { line ->
        val name = if (type == Descriptor.M3U) line.takeUnless { it.startsWith('#') }
        else if (line.substringBefore(' ').equals("FILE", true) || line.startsWith("FILE\t", true)) {
            val match = cueFile.find(line) ?: return emptyList()
            match.groupValues[1].ifBlank { match.groupValues[2] }
        } else null
        name?.replace('\\', '/')
    }
}

// Only resolve names from the enumerated tree. A playlist is not permission to read an arbitrary URI.
fun index(tree: String, documents: List<Candidate>, mapping: String? = null): Preview {
    val paths = documents.groupBy { it.doc.path }
    val children = mutableSetOf<String>()
    val games = documents.mapNotNull { candidate ->
        val main = candidate.doc
        val system = formats[main.ext] ?: return@mapNotNull null
        val parts = linkedMapOf<String, Document>()
        val missing = mutableSetOf<String>()
        fun collect(parent: Candidate, depth: Int) {
            if (parent.doc.descriptor != null && parent.references.isEmpty())
                missing.add("No tracks listed in ${parent.doc.name}")
            for (relative in parent.references) {
                val path = parent.doc.sibling(relative.removePrefix("./"))
                val child = paths[path]?.singleOrNull()
                when {
                    child == null || depth >= 3 || child.doc.id == main.id ||
                        child.doc.ext !in (if (parent.doc.descriptor == Descriptor.M3U) discFormats else trackFormats) ->
                        missing.add(relative)
                    child.doc.id !in parts -> {
                        parts[child.doc.id] = child.doc
                        children.add(child.doc.id)
                        collect(child, depth + 1)
                    }
                }
            }
        }
        collect(candidate, 0)
        GameFile(main, mapping ?: system, parts.values.toList(), missing.toList())
    }
    val unknown = documents.map { it.doc }.filter { it.ext !in formats && it.id !in children }
    return Preview(tree, games.filterNot { it.main.id in children }, unknown.map { it.path }, mapping)
}
