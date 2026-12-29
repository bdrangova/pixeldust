package io.github.bdrangova.pixeldust.personalization

import kotlinx.serialization.Serializable

internal enum class Lettering { System, Serif, Mono }
internal enum class FocusStyle { Standard, Bold, Square }
internal enum class Insets(val horizontal: Int) { Normal(12), Tight(4), Wide(24) }
internal enum class HeaderStyle { Standard, Minimal, Panel }
internal enum class Opacity(val alpha: Float) { Standard(0.83f), Solid(1f), Glass(0.62f) }
internal enum class Frame { None, Console, Pixel }
internal enum class ButtonArt { Standard, Keycap, Pill }
internal enum class Shortcut { Details, Search, Settings }

@Serializable
internal data class Styling(
    val font: Lettering = Lettering.System,
    val focus: FocusStyle = FocusStyle.Standard,
    val spacing: Insets = Insets.Normal,
    val header: HeaderStyle = HeaderStyle.Standard,
    val panels: Opacity = Opacity.Standard,
    val frame: Frame = Frame.None,
    val buttons: ButtonArt = ButtonArt.Standard,
    val shortcut: Shortcut = Shortcut.Details,
    val details: Boolean = true,
    val hints: Boolean = true,
) {
    // Tapping a directory browses immediately, so it needs an explicit Details action.
    fun shortcuts(directory: Boolean) = if (directory && shortcut != Shortcut.Details)
        listOf(Shortcut.Details, shortcut) else listOf(shortcut)

    val footerSummary get() = "${shortcut.name} shortcut · Summary ${if (details) "on" else "off"} · Hints ${if (hints) "on" else "off"}"

    fun label(key: String, action: String) = if (hints) "$key  $action" else action
}
