package io.github.bdrangova.pixeldust.launch

import kotlinx.serialization.Serializable

@Serializable
data class Runner(val id: String, val label: String, val mime: String? = null, val companion: Boolean = false)

@Serializable
data class Choices(
    val copies: Map<String, Runner> = emptyMap(),
    val systems: Map<String, Runner> = emptyMap(),
) {
    fun resolve(copy: String, system: String, once: Runner? = null) = once ?: copies[copy] ?: systems[system]
}
