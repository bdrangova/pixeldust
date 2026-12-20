package io.github.bdrangova.pixeldust.navigation

import io.github.bdrangova.pixeldust.library.Section
import org.junit.Assert.*
import org.junit.Test

class NavigationTest {
    private val first = Position("one", 4, 55)
    private val second = Position("two", 12, 8)
    private val dual = Navigation(Mode.Independent)
        .edit(0) { it.update(first) }.edit(1) { it.update(second) }

    @Test fun headerCanReachSwitchOrSettingsWithoutLosingSelection() {
        val top = dual.moveHeader(true, 0, -1)
        assertEquals(HeaderAction.Apps, top.header)
        val favorites = top.moveHeader(true, -1, 0)
        assertEquals(HeaderAction.Favorites, favorites.header)
        val search = top.moveHeader(true, 1, 0)
        assertEquals(HeaderAction.Search, search.header)
        val switch = search.moveHeader(true, 1, 0)
        assertEquals(HeaderAction.Switch, switch.header)
        assertEquals(HeaderAction.Settings, switch.moveHeader(true, 1, 0).header)
        assertNull(switch.transfer().header)
        assertEquals(dual, switch.moveHeader(true, 0, 1))
        assertEquals(dual, switch.disconnect())
        assertEquals(HeaderAction.Settings, search.moveHeader(false, 1, 0).header)
    }

    @Test fun linkedDetailsCanReturnFocusWithOnlyTheDpadAndConfirm() {
        val linked = Navigation(owner = 1).moveHeader(true, 0, -1)
        assertEquals(HeaderAction.Switch, linked.header)
        assertEquals(0, linked.transfer().owner)
        assertNull(linked.show(Sheet.Settings).header)
    }

    @Test fun changingOwnerIsIndependentOfPhysicalSwap() {
        val transferred = dual.transfer()
        assertEquals(1, transferred.owner)
        assertEquals(0, transferred.pane(false, true))
        val swapped = transferred.copy(swapped = true)
        assertEquals(1, swapped.pane(false, true))
        assertEquals(0, swapped.pane(true, true))
        assertEquals(1, swapped.owner)
        assertEquals(dual.cursors, swapped.cursors)
    }

    @Test fun switchingToLinkedDoesNotOverwriteIndependentPosition() {
        val linked = dual.transfer().toggleMode(true)
        assertEquals(0, linked.browser(1))
        assertEquals(first, linked.cursors[linked.browser(1)].position)
        assertEquals(second, linked.toggleMode(true).cursors[1].position)
    }

    @Test fun independentWindowLossKeepsModalAndActiveSelection() {
        val remaining = dual.transfer().show(Sheet.Settings).disconnect()
        assertEquals(Sheet.Settings, remaining.sheet)
        assertEquals(1, remaining.pane(false, false))
        assertEquals(second, remaining.cursors[remaining.owner].position)
        assertEquals(remaining, remaining.transfer())
    }

    @Test fun linkedLossReturnsControlToBrowserWithoutDiscardingTheDialog() {
        val remaining = dual.toggleMode(true).transfer().show(Sheet.Details).disconnect()
        assertEquals(0, remaining.owner)
        assertEquals(first, remaining.cursors[0].position)
        assertEquals(Sheet.Details, remaining.sheet)
    }

    @Test fun switchingToLinkedWithOnePanelNeverStrandsTheDetailsView() {
        val single = dual.transfer().show(Sheet.Settings).disconnect().toggleMode(false)
        assertEquals(0, single.owner)
        assertFalse(single.details(single.pane(false, false)))
        assertEquals(Sheet.Settings, single.sheet)
        assertEquals(second, single.cursors[1].position)
    }

    @Test fun sectionsHaveDifferentScrollAndSelection() {
        val cursor = Cursor().update(first).copy(section = Section.Favorites).update(second)
        assertEquals(second, cursor.position)
        assertEquals(first, cursor.copy(section = Section.Apps).position)
    }

    @Test fun directionsRespectEdgesAndPartialRows() {
        assertEquals(0, nextTile(0, 0, 3, 0, 1))
        assertEquals(2, nextTile(2, 8, 3, 1, 0))
        assertEquals(3, nextTile(3, 8, 3, -1, 0))
        assertEquals(7, nextTile(5, 8, 3, 0, 1))
        assertEquals(7, nextTile(7, 8, 3, 0, 1))
        assertEquals(4, nextTile(7, 8, 3, 0, -1))
    }
}
