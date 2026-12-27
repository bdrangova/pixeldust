package io.github.bdrangova.pixeldust.art

internal enum class ArtFormat(val path: String, val dimensions: String? = null) {
    Square("grid", "512x512,1024x1024"),
    Portrait("grid", "600x900,342x482,660x930"),
    Landscape("grid", "460x215,920x430"),
    Icon("icon"),
    Hero("hero"),
    Logo("logo");

    private val endpoint get() = if (this == Hero) "heroes" else "${path}s"

    fun request(id: Int) = "$endpoint/game/$id?types=static&nsfw=false&humor=false&epilepsy=false&limit=50" +
        (dimensions?.let { "&dimensions=$it" } ?: "")

    fun accepts(cover: Cover): Boolean {
        if (listOf("cdn2", "cdn").none { cover.url.startsWith("https://$it.steamgriddb.com/$path/") }) return false
        return when (this) {
            Square -> cover.width == cover.height && cover.width > 0
            Portrait -> cover.width in 1 until cover.height
            Landscape -> cover.height in 1 until cover.width
            else -> true
        }
    }

    companion object {
        fun preferred(name: String?) = entries.find { it.name == name } ?: Square
    }
}
