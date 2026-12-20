package io.github.bdrangova.pixeldust.navigation

data class DisplayInfo(val id: Int, val width: Int, val height: Int)

// Android can enumerate the displays in either order. The primary panel goes first.
fun List<DisplayInfo>.primaryFirst(primaryId: Int) =
    sortedWith(compareBy<DisplayInfo> { it.id != primaryId }.thenBy { it.id })
