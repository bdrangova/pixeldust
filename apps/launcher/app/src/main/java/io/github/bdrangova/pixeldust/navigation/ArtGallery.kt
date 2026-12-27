package io.github.bdrangova.pixeldust.navigation

internal class ArtGallery(val tabs: Int, val selected: Int, val images: Int) {
    var columns = 1

    fun move(row: Int, dx: Int, dy: Int): Int {
        if (row < tabs) {
            if (dy > 0 && images > 0) return tabs
            return (row + dx + tabs) % tabs
        }
        val index = row - tabs
        if (dy < 0 && index < columns) return selected
        if (dy > 0 && (index / columns + 1) * columns >= images) return row
        return (row + dx + dy * columns).coerceIn(tabs, tabs + images - 1)
    }
}
