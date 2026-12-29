package io.github.bdrangova.pixeldust.personalization

import io.github.bdrangova.pixeldust.library.Section
import io.github.bdrangova.pixeldust.navigation.Navigation
import io.github.bdrangova.pixeldust.library.ViewSpec
import io.github.bdrangova.pixeldust.navigation.Cursor
import kotlinx.serialization.Serializable

enum class Edge(val x: Int, val y: Int) {
    Top(0, -1), Right(1, 0), Bottom(0, 1), Left(-1, 0);

    val vertical get() = x != 0
    fun toward(dx: Int, dy: Int) = x == dx && y == dy
}

internal enum class Paging { Continuous, Automatic, Paged }
internal enum class Caption { Bottom, Top, Off }
internal enum class Align { Center, Start, End }
internal enum class Shape(val ratio: Float) { Square(1f), Portrait(2f / 3), Landscape(16f / 9) }

@Serializable
internal data class Layout(
    val edge: Edge = Edge.Top,
    val order: List<Section> = Section.tabs,
    val hidden: Set<Section> = emptySet(),
    val labels: Map<Section, String> = emptyMap(),
    val paging: Paging = Paging.Continuous,
    val columns: Int = 0,
    val width: Int = 0,
    val height: Int = 0,
    val shape: Shape = Shape.Square,
    val gap: Int = 4,
    val crop: Boolean = false,
    val caption: Caption = Caption.Bottom,
    val align: Align = Align.Center,
) {
    val tabs get() = order.filterNot { it in hidden }
    val home get() = if (Section.Apps in tabs) Section.Apps else tabs.first()
    fun label(tab: Section) = labels[tab] ?: tab.name

    // Preview and save use the same fallback without mutating either live cursor during preview.
    fun project(nav: Navigation) = nav.copy(cursors = nav.cursors.map {
        if (it.tab in hidden) it.copy(section = home) else it
    })

    fun browse(cursor: Cursor, view: ViewSpec, title: String?, parent: Section?): Cursor {
        val catalog = parent ?: cursor.tab
        val fallback = if (catalog in hidden) cursor.tab.takeIf { it in tabs } ?: home else null
        return cursor.copy(section = Section.Library, parent = catalog, returnTab = fallback,
            title = title, base = view).filter(view)
    }

    fun toggle(tab: Section) = when {
        tab in hidden -> copy(hidden = hidden - tab)
        tabs.size > 1 -> copy(hidden = hidden + tab)
        else -> this
    }

    fun move(tab: Section, delta: Int): Layout {
        val index = order.indexOf(tab)
        val moved = order.toMutableList()
        moved.removeAt(index)
        moved.add((index + delta + order.size) % order.size, tab)
        return copy(order = moved)
    }

    fun measure(w: Float, h: Float, scale: Float, density: Density, directory: Boolean, count: Int): Grid {
        val preferred = when {
            width > 0 -> width
            directory -> 164
            else -> density.width
        }
        val requested = if (columns > 0) columns else (w / (preferred * scale.coerceAtLeast(1f))).toInt()
        val cols = requested.coerceIn(1, ((w + gap) / (72 + gap)).toInt().coerceAtLeast(1))
        val available = ((w + gap) / cols - gap - 24).coerceAtLeast(1f)
        val desired = when {
            height > 0 -> height
            directory -> 48
            else -> density.icon
        }
        val text = if (caption == Caption.Off) 0f else 5 + scale * (if (directory) 37 else 19)
        val chrome = 24 + text
        val image = minOf(desired.toFloat(), available / shape.ratio)
        // Reserve room for pixel rounding on both displays.
        fun rows(space: Float) = ((space + gap) / (chrome + image + gap + 1)).toInt().coerceAtLeast(1)
        val controls = paging == Paging.Paged || (paging == Paging.Automatic && count > rows(h) * cols)
        val space = h - if (controls) 50 else 0
        val artwork = minOf(image, (space - chrome - 1).coerceAtLeast(24f))
        return Grid(cols, artwork, chrome + artwork, if (controls) rows(space) * cols else 0)
    }
}

internal data class Grid(val columns: Int, val image: Float, val tile: Float, val pageSize: Int) {
    fun start(index: Int) = if (pageSize == 0) 0 else index / pageSize * pageSize
}
