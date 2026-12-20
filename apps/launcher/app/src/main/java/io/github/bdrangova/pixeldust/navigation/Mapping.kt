package io.github.bdrangova.pixeldust.navigation

enum class Button { A, B, X, Y }

data class Mapping(val reverseConfirm: Boolean = false, val reverseDetails: Boolean = false) {
    val confirm get() = if (reverseConfirm) Button.B else Button.A
    val back get() = if (reverseConfirm) Button.A else Button.B
    val star get() = if (reverseDetails) Button.Y else Button.X
    val info get() = if (reverseDetails) Button.X else Button.Y

    fun action(key: Button) = when (key) {
        confirm -> Action.Open
        back -> Action.Back
        star -> Action.Favorite
        else -> Action.Details
    }
}
