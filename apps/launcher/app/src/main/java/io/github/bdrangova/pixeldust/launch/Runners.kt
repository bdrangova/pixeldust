package io.github.bdrangova.pixeldust.launch

import kotlinx.serialization.Serializable

@Serializable
data class Runner(
    val id: String,
    val label: String,
    val mime: String? = null,
    val companion: Boolean = false,
    val route: Route? = null,
    val core: String? = null,
    // Snapshot the formats the player approved when setting a system default.
    val extensions: List<String>? = null,
) {
    val component get() = id.substringBefore('@')
    fun covers(extension: String) = extensions == null || extension.lowercase() in extensions
    val summary get() = if (core == null) label else "$label · $core"
}

@Serializable
data class Choices(
    val copies: Map<String, Runner> = emptyMap(),
    val systems: Map<String, Runner> = emptyMap(),
    val custom: List<EmulatorProfile> = emptyList(),
) {
    fun resolve(copy: String, system: String, once: Runner? = null, extension: String? = null) =
        once ?: copies[copy] ?: systems[system]?.takeIf { extension == null || it.covers(extension) }
}
