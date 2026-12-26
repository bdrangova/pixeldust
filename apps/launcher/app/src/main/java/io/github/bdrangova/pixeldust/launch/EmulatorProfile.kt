package io.github.bdrangova.pixeldust.launch

import io.github.bdrangova.pixeldust.sources.formats
import io.github.bdrangova.pixeldust.sources.systems
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
enum class Method { View, UriExtra, MainUriExtra, PathExtra, RetroArch }

@Serializable
data class Route(val method: Method = Method.View, val extra: String? = null) {
    val description get() = when (method) {
        Method.View -> "Open file"
        Method.UriExtra -> "File URI · $extra"
        Method.MainUriExtra -> "Main · File URI · $extra"
        Method.PathExtra -> "Storage path · $extra"
        Method.RetroArch -> "RetroArch · Core required"
    }
}

private val identifier = Regex("[a-zA-Z][a-zA-Z0-9_]*(?:[.][a-zA-Z][a-zA-Z0-9_]*)+")
private val argument = Regex("[A-Za-z][A-Za-z0-9_]{0,63}")

@Serializable
data class EmulatorProfile(
    val name: String,
    val packageName: String,
    val activity: String,
    val games: Map<String, List<String>>,
    val route: Route = Route(),
) {
    init {
        require(name.length in 1..60 && name == name.trim() && name.none {
            it.isISOControl() || it.category == CharCategory.FORMAT
        }) { "Use a short, single-line emulator name." }
        require(packageName.length <= 180 && identifier.matches(packageName)) { "Invalid package name." }
        require(activity.length <= 240 && identifier.matches(activity)) { "Use the full Android activity name." }
        require(games.isNotEmpty()) { "Choose at least one system." }
        games.forEach { (system, extensions) ->
            require(system in systems) { "Unknown system." }
            require(extensions.isNotEmpty() && extensions.distinct().size == extensions.size &&
                extensions.all { it in formats }) { "Use distinct, supported file extensions." }
        }
        when (route.method) {
            Method.View, Method.RetroArch -> require(route.extra == null) { "This method takes no extra key." }
            else -> require(argument.matches(route.extra.orEmpty())) { "Enter a valid argument name." }
        }
        if (route.method == Method.RetroArch) {
            require(games.keys.all { it in coreOptions }) { "No core choices for this system." }
        }
    }

    fun supports(system: String, extension: String) = extension.lowercase() in games[system].orEmpty()

    companion object {
        const val MAX_BYTES = 16 * 1024
        fun parse(bytes: ByteArray): EmulatorProfile {
            require(bytes.size <= MAX_BYTES) { "Profile exceeds 16 KiB." }
            return Json.decodeFromString(bytes.decodeToString(throwOnInvalidSequence = true))
        }
    }
}

// These are suggested library names. Only RetroArch can see which cores are installed.
internal val coreOptions = mapOf(
    "Game Boy" to listOf("gambatte", "mgba"),
    "Game Boy Color" to listOf("gambatte", "mgba"),
    "Game Boy Advance" to listOf("mgba", "gpsp", "vba_next"),
    "Nintendo DS" to listOf("melonds", "desmume"),
    "Nintendo 64" to listOf("mupen64plus_next", "parallel_n64"),
    "NES" to listOf("fceumm", "nestopia"),
    "SNES" to listOf("snes9x", "snes9x2010"),
    "Mega Drive" to listOf("genesis_plus_gx", "picodrive"),
    "Master System" to listOf("genesis_plus_gx"),
    "Game Gear" to listOf("genesis_plus_gx"),
    "PlayStation" to listOf("pcsx_rearmed", "mednafen_psx_hw"),
    "Dreamcast" to listOf("flycast"),
    "PSP" to listOf("ppsspp"),
)

internal fun EmulatorProfile.accepts(runner: Runner, system: String, extension: String): Boolean {
    if (!supports(system, extension) || route != runner.route) return false
    return if (route.method == Method.RetroArch) runner.core in coreOptions[system].orEmpty()
        else runner.core == null
}

internal fun availableFor(profiles: List<EmulatorProfile>, system: String, extension: String) =
    profiles.filter { it.supports(system, extension) }
        .sortedWith(compareBy({ it.route.method == Method.RetroArch }, { it.name.lowercase() }))

// Only Android's external storage documents map to filesystem paths. Never guess from a display name.
internal fun sharedPath(documentId: String, primary: String): String? {
    val volume = documentId.substringBefore(':')
    val relative = documentId.substringAfter(':', "")
    if (relative.split('/').any { it.isEmpty() || it == "." || it == ".." } ||
        relative.any { it.isISOControl() }) return null
    val root = when {
        volume == "primary" -> primary
        volume.matches(Regex("[A-Fa-f0-9]{4}-[A-Fa-f0-9]{4}")) -> "/storage/$volume"
        else -> return null
    }
    return "$root/$relative"
}
