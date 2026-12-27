package io.github.bdrangova.pixeldust.library

import java.net.URI
import kotlinx.serialization.Serializable

const val GAME_NATIVE = "GameNative"

data class GameNativeClient(val publisher: String, val version: String, val supportsLaunch: Boolean)

@Serializable
data class SteamLink(val appId: Int, val title: String, val publisher: String) {
    val id get() = "steam:$appId"

    fun problem(client: GameNativeClient?): String? = when {
        appId <= 0 -> "Invalid Steam app ID"
        client == null -> "Install or enable GameNative"
        client.publisher != publisher -> "GameNative publisher changed"
        !client.supportsLaunch -> "GameNative cannot accept title links"
        else -> null
    }

    fun entry(client: GameNativeClient?) = Entry(
        id, title, Role.Game, available = problem(client) == null, steam = this,
        source = "GameNative · Steam $appId · " + (problem(client) ?: "Linked"),
    )
}

internal fun steamAppId(input: String): Int? {
    val value = input.trim()
    val digits = if (value.startsWith("https://", ignoreCase = true)) {
        val uri = runCatching { URI(value) }.getOrNull() ?: return null
        if (!uri.rawAuthority.equals("store.steampowered.com", ignoreCase = true)) return null
        val path = uri.rawPath ?: return null
        if (!path.startsWith("/app/")) return null
        path.removePrefix("/app/").substringBefore('/')
    } else value
    if (digits.isEmpty() || digits.any { it !in '0'..'9' }) return null
    return digits.toIntOrNull()?.takeIf { it > 0 }
}
