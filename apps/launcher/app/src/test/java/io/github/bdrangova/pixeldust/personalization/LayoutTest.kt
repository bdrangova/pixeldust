package io.github.bdrangova.pixeldust.personalization

import io.github.bdrangova.pixeldust.library.*
import io.github.bdrangova.pixeldust.navigation.Cursor
import io.github.bdrangova.pixeldust.navigation.HeaderAction
import io.github.bdrangova.pixeldust.navigation.Navigation
import io.github.bdrangova.pixeldust.navigation.nextTile
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

class LayoutTest {
    @Test fun oldLooksGetDefaultsAndNewLayoutsRoundTripAndUndo() {
        val history = Json.decodeFromString<Looks>("""{"current":{"density":"Compact"}}""")
        assertEquals(Layout(), history.current.layout)
        val layout = Layout(edge = Edge.Left, paging = Paging.Automatic, columns = 3,
            labels = mapOf(Section.Apps to "Tools"), hidden = setOf(Section.Systems),
            shape = Shape.Portrait, caption = Caption.Top, align = Align.End, crop = true)
        val saved = history.apply(history.current.copy(layout = layout))
        val restored = Json.decodeFromString<Looks>(Json.encodeToString(saved))
        assertEquals(saved, restored)
        assertEquals(history, restored.undo())
    }

    @Test fun hidingLastTabIsBlockedAndReorderingRetainsItsIdentity() {
        val layout = Layout().move(Section.Apps, 1).toggle(Section.Systems)
        assertEquals(Section.Apps, layout.tabs.first())
        assertEquals(Section.tabs, layout.toggle(Section.Systems).move(Section.Apps, -1).tabs)
        val only = layout.tabs.dropLast(1).fold(layout) { current, tab -> current.toggle(tab) }
        assertEquals(listOf(Section.Favorites), only.tabs)
        assertEquals(only, only.toggle(Section.Favorites))
        assertEquals(Section.Favorites, only.home)
    }

    @Test fun previewFallsBackOnBothPanesWithoutChangingTheLiveSelection() {
        val live = Navigation().edit(1) { it.copy(section = Section.Library, parent = Section.Favorites) }
        val layout = Layout(hidden = setOf(Section.Apps, Section.Favorites))
        val preview = layout.project(live)
        assertEquals(listOf(Section.Games, Section.Games), preview.cursors.map { it.section })
        assertEquals(listOf(Section.Apps, Section.Library), live.cursors.map { it.section })
        assertEquals(preview, layout.project(preview))
    }

    @Test fun everyEdgeReachesSettingsAndReturnsToTheGrid() {
        val tabs = listOf(Section.Apps, Section.Favorites)
        for (edge in Edge.entries) for (dual in listOf(false, true)) {
            val nav = Navigation()
            val actions = nav.headerActions(0, dual, tabs)
            assertEquals(tabs, actions.mapNotNull { it.tab })
            assertEquals(dual, HeaderAction.Switch in actions)
            var focus = nav.moveHeader(dual, edge.x, edge.y, edge, tabs)
            assertEquals(HeaderAction.Apps, focus.header)
            repeat(actions.lastIndex) {
                focus = focus.moveHeader(dual, if (edge.vertical) 0 else 1, if (edge.vertical) 1 else 0, edge, tabs)
            }
            assertEquals(HeaderAction.Settings, focus.header)
            assertEquals(nav, focus.moveHeader(dual, -edge.x, -edge.y, edge, tabs))
        }
    }

    @Test fun automaticPagingAppearsOnlyWhenContentOverflows() {
        fun grid(mode: Paging, count: Int) = Layout(columns = 2, paging = mode)
            .measure(500f, 300f, 1f, Density.Standard, false, count)
        assertEquals(0, grid(Paging.Continuous, 100).pageSize)
        assertEquals(0, grid(Paging.Automatic, 4).pageSize)
        val grid = grid(Paging.Automatic, 5)
        assertEquals(4, grid.pageSize)
        assertEquals(grid, grid(Paging.Paged, 1))
        assertEquals(4, grid.start(nextTile(3, 5, 2, 0, 1)))
        assertEquals(0, grid.start(nextTile(4, 5, 2, 0, -1)))
    }

    @Test fun hiddenCatalogShortcutsKeepTheVisibleReturnTabAfterRestart() {
        val hidden = setOf(Section.Systems, Section.Games, Section.Collections)
        val layout = Layout(hidden = hidden)
        for (parent in hidden) {
            val view = if (parent == Section.Systems) ViewSpec(system = GAME_NATIVE) else ViewSpec(role = Role.Game)
            val nested = layout.browse(Cursor(Section.Favorites), view, "Results", parent)
            val restored = Json.decodeFromString<Cursor>(Json.encodeToString(nested))
            assertEquals(Section.Favorites, restored.tab)
            assertEquals(view, restored.view)
            assertEquals(parent == Section.Systems, restored.inGameNative)
            assertEquals(restored, layout.project(Navigation().edit(0) { restored }).cursors.first())
            val visible = layout.browse(restored, ViewSpec(), "All titles", null)
            assertEquals(Section.Favorites, visible.tab)
            assertNull(visible.returnTab)
        }
    }

    @Test fun renameUpdatesWallpaperLabelWithoutChangingSavedSlot() {
        val layout = Layout(labels = mapOf(Section.Apps to "Tools"))
        val scope = wallpaperTargets(Cursor(), null, Shelves(), layout)[1]
        assertEquals("Tools", scope.label)
        assertEquals("Both:tab:Apps", scope.slot(Screen.Both))
    }

    @Test fun narrowDisplayBoundsColumnsAndArtwork() {
        for (shape in Shape.entries) {
            val grid = Layout(columns = 8, height = 144, gap = 16, shape = shape, paging = Paging.Paged)
                .measure(392f, 210f, 1.2f, Density.Spacious, true, 80)
            assertEquals(4, grid.columns)
            assertTrue(grid.image * shape.ratio <= 62.01f)
            assertTrue(grid.tile <= 160)
            assertEquals(4, grid.pageSize)
        }
    }
}
