package io.github.bdrangova.pixeldust.navigation

import io.github.bdrangova.pixeldust.library.Entry
import io.github.bdrangova.pixeldust.library.Role
import io.github.bdrangova.pixeldust.library.Section
import org.junit.Assert.*
import org.junit.Test

class SessionTest {
    private val a = Entry("a", "Alpha", Role.App)
    private val b = Entry("b", "Beta", Role.Game)
    private val store = MemoryStore()
    private val opened = mutableListOf<String>()
    private val session = Session(store, {}, {}, { opened.add(it.id) }, {}).apply {
        replace(listOf(a, b))
    }

    @Test fun removingDetailsTargetNeverRebindsItsActionToAnotherApp() = with(session) {
        select(0, b)
        act(Action.Details)
        replace(listOf(a))
        act(Action.Open)
        assertEquals(listOf(b.id), opened)
    }

    @Test fun unavailableFavoriteDoesNotPutRemoveUnderConfirm() = with(session) {
        toggle(a)
        section(0, Section.Favorites)
        replace(listOf(b))
        act(Action.Open)
        act(Action.Open)
        assertTrue(a.id in favorites)
        assertEquals(listOf(a.id), opened)
    }

    @Test fun losingAnInstalledFavoriteKeepsBackInTheSameRow() = with(session) {
        toggle(a)
        section(0, Section.Favorites)
        show(Sheet.Details)
        repeat(3) { move(0, 1) }
        replace(listOf(b))
        act(Action.Open)
        assertNull(nav.sheet)
        assertTrue(a.id in favorites)
    }

    @Test fun removingFavoriteFromDetailsClosesTheOriginalAction() = with(session) {
        toggle(a)
        toggle(b)
        section(0, Section.Favorites)
        show(Sheet.Details)
        choose(1)
        assertNull(nav.sheet)
        assertEquals(setOf(b.id), favorites)
        assertEquals(b, active())
        act(Action.Open)
        assertTrue(opened.isEmpty())
        assertEquals(setOf(b.id), favorites)
    }

    @Test fun backDuringLaunchDoesNotChangeTheSavedSection() = with(session) {
        toggle(a)
        section(0, Section.Favorites)
        play(a)
        back()
        paused()
        resumed()
        assertEquals(Section.Favorites, store.saved.cursors[0].section)
    }

    @Test fun staleScanCannotReleaseAnAcceptedLinkedLaunch() = with(session) {
        displays(true)
        select(0, b)
        transfer()
        play(b)
        replace(listOf(a))
        play(a)
        assertTrue(launching)
        assertEquals(listOf(b.id), opened)
        paused()
        resumed()
        assertTrue(offeredHome)
        replace(listOf(a))
        assertEquals(Sheet.Error, nav.sheet)
    }

    @Test fun finishingAnEarlierFlingOnInactivePanePreservesVisibleFocus() = with(session) {
        displays(true)
        settings().first().run()
        section(1, Section.Apps)
        show(Sheet.Settings)
        settleViewport(1, Section.Apps, listOf(b.id))
        assertEquals(0, nav.owner)
        assertEquals(Sheet.Settings, nav.sheet)
        back()
        transfer()
        assertEquals(b, active())
    }

    @Test fun secondRequestCannotReplaceAcceptedLaunchOrStoredOwner() = with(session) {
        displays(true)
        settings().first().run()
        toggle(b)
        play(a)
        transfer()
        play(b)
        move(0, 1)
        paused()
        resumed()
        assertTrue(offeredHome)
        assertFalse(launching)
        assertEquals(listOf(a.id), opened)
        assertEquals(0, store.saved.owner)
        assertEquals(a.id, store.saved.cursors[0].position.id)
    }

    @Test fun staleLinkedActionRetriesOnlyItsOriginalId() = with(session) {
        displays(true)
        select(0, b)
        transfer()
        replace(listOf(a))
        assertEquals(Sheet.Error, nav.sheet)
        act(Action.Open)
        assertEquals(listOf(b.id), opened)
        fail("Missing", b)
        assertFalse(offeredHome)
        replace(listOf(a, b))
        act(Action.Open)
        assertEquals(listOf(b.id, b.id), opened)
    }

    @Test fun viewportSettlesOnNearestVisibleItemAndSurvivesRestart() = with(session) {
        val list = (0..35).map { Entry("id$it", "Item $it", Role.App) }
        replace(list)
        scroll(0, Section.Apps, 12, 17)
        settleViewport(0, Section.Apps, list.slice(18..23).map { it.id })
        assertEquals(list[18], active())
        displays(true)
        transfer()
        transfer()
        show(Sheet.Settings)
        back()
        paused()
        val restored = Session(store, {}, {}, {}, {})
        restored.replace(list)
        assertEquals(list[18], restored.active())
        assertEquals(Position("id18", 12, 17), restored.nav.cursors[0].position)
    }

    @Test fun swipeInOtherSectionCannotStealSelection() = with(session) {
        select(0, b)
        settleViewport(0, Section.Favorites, listOf(a.id))
        assertEquals(b, active())
        settleViewport(0, Section.Apps, listOf(a.id, b.id))
        assertEquals(b, active())
        settleViewport(0, Section.Apps, listOf(a.id))
        assertEquals(a, active())
    }

    @Test fun settingsAreModalAndDoNotChangeTheInactivePane() = with(session) {
        displays(true)
        show(Sheet.Settings)
        val before = nav
        switchSection()
        transfer()
        assertEquals(before, nav)
        act(Action.Back)
        assertNull(nav.sheet)
    }

    @Test fun initialSelectionStaysOnTheSameIdWhenSortedOrderChanges() = with(session) {
        val renamed = a.copy(title = "Zebra")
        replace(listOf(b, renamed))
        assertEquals(renamed, active())
    }
}

private class MemoryStore : SessionStore {
    var saved = Navigation()
    private val titles = mutableMapOf<String, String>()
    override fun navigation() = saved
    override fun save(nav: Navigation) { saved = nav }
    override fun mapping() = Mapping()
    override fun save(mapping: Mapping) {}
    override var hasReturned = false
    override fun appearance() = Appearance.System
    override fun save(appearance: Appearance) {}
    override fun favorites() = emptySet<String>()
    override fun save(favorites: Set<String>, entry: Entry) { titles[entry.id] = entry.title }
    override fun refreshTitles(installed: List<Entry>) { installed.forEach { titles[it.id] = it.title } }
    override fun role(entry: Entry) = entry.role
    override fun saveRole(entry: Entry) {}
    override fun missing(id: String) = Entry(id, titles.getValue(id), Role.App, available = false)
}
