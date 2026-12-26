package io.github.bdrangova.pixeldust.navigation

import io.github.bdrangova.pixeldust.launch.Choices
import io.github.bdrangova.pixeldust.launch.Runner
import io.github.bdrangova.pixeldust.library.Entry
import io.github.bdrangova.pixeldust.library.Role
import io.github.bdrangova.pixeldust.library.Section
import io.github.bdrangova.pixeldust.library.Shelves
import io.github.bdrangova.pixeldust.library.ViewSpec
import io.github.bdrangova.pixeldust.sources.Document
import io.github.bdrangova.pixeldust.sources.GameFile
import io.github.bdrangova.pixeldust.sources.Source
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

    private fun games(tree: String) = Source(tree, "ROMs", listOf(GameFile(
        Document("file:$tree", "Moon.gba", "$tree/Moon.gba", "test"), "GBA")))

    @Test fun restoredLinkedDetailsWaitForTheSelectedApp() = with(session) {
        toggle(a)
        library.update(games("card"))
        browse(ViewSpec())
        select(0, b)
        displays(true)
        transfer()
        paused()
        val restored = Session(store, {}, {}, { opened.add(it.id) }, {})
        restored.displays(true)
        assertNull(restored.active())
        restored.replace(listOf(a, b))
        assertEquals(b, restored.active())
        assertNull(restored.nav.sheet)
        restored.act(Action.Open)
        assertEquals(listOf(b.id), opened)
    }

    @Test fun aCatalogStillAllowsOpeningTheAppOrChoosingGroupedCopies() = with(session) {
        library.update(library.shelves.copy(extraRoles = mapOf(a.id to setOf(Role.System)),
            catalogs = mapOf(a.id to "Android")).group(a.id, b.id))
        assertEquals(a, library.items(Section.Library, ViewSpec(role = Role.System)).single())
        assertEquals(a, library.items(Section.Library, ViewSpec(role = Role.App)).single())
        show(Sheet.Details)
        assertEquals("Browse Android", options().first().label)
        assertTrue(options().any { it.label == "Open app" })
        choose(options().indexOfFirst { it.label == "Choose copy" })
        assertEquals(listOf("Alpha", "Beta"), options().map { it.label })
        choose(1)
        assertEquals(listOf(b.id), opened)
    }

    @Test fun clearingRecentItemsForgetsOnlyUnreferencedNames() = with(session) {
        toggle(b)
        library.opened(a.id)
        library.opened(b.id)
        library.update(library.shelves.copy(recent = emptyList()))
        assertEquals(setOf(b.id), store.savedTitles())
    }

    @Test fun remappingAnExclusiveSourceReleasesThePreviousSystem() = with(session) {
        val card = games("card")
        library.update(card)
        library.update(games("internal"))
        library.update(library.shelves.copy(exclusive = mapOf("GBA" to card.tree)))
        library.accept(card, io.github.bdrangova.pixeldust.sources.Preview(card.tree,
            card.files.map { it.copy(system = "NES") }, emptyList(), "NES"))
        assertTrue(library.entries.single { it.system == "GBA" }.available)
    }

    @Test fun addingAnotherSourceNeverRenumbersExistingCopies() = with(session) {
        library.update(games("z"))
        library.update(games("y"))
        val before = library.entries.associate { it.id to it.source }
        library.update(games("a"))
        for (entry in library.entries.filter { it.id in before }) assertEquals(before[entry.id], entry.source)
    }

    @Test fun losingAccessInFilteredDetailsCannotOpenTheNextCopy() = with(session) {
        val card = games("card")
        library.update(games("internal"))
        library.update(card)
        browse(ViewSpec(system = "GBA", installed = true))
        select(0, items(0).single { it.id == "file:card" })
        show(Sheet.Details)
        val requested = mutableListOf<String>()
        menus.runner = { entry, _ -> requested.add(entry.id) }
        updateSource(card.copy(offline = true))
        act(Action.Open)
        assertEquals(listOf("file:card"), requested)
    }

    @Test fun equalFolderNamesStillIdentifySeparateCopiesAfterRestart() = with(session) {
        library.update(games("internal"))
        library.update(games("card"))
        val before = library.entries.filter { it.file != null }.associate { it.id to it.source }
        assertEquals(2, before.values.distinct().size)
        val after = Session(store, {}, {}, {}, {})
        assertEquals(before, after.library.entries.associate { it.id to it.source })
    }

    @Test fun retryingAnOldScanKeepsNewerExclusions() = with(session) {
        val stale = games("card")
        library.update(stale.copy(excluded = setOf("GBA")))
        library.accept(stale, io.github.bdrangova.pixeldust.sources.Preview(stale.tree, stale.files, emptyList()))
        assertFalse(library.entries.single { it.file != null }.available)
    }

    @Test fun roleChangeCanBeUndoneAfterLeavingFilteredResults() = with(session) {
        browse(ViewSpec(role = Role.Game))
        show(Sheet.Details)
        choose(2)
        assertTrue(items(0).isEmpty())
        choose(options().indexOfFirst { it.label == "Undo role change" })
        assertEquals(b, active())
    }

    @Test fun retryPreservesOneTimeDisplayAndCopyEvenWithASavedDefault() = with(session) {
        val once = Runner("temporary", "Once", companion = true)
        val file = GameFile(Document("sd", "Moon.gba", "uri", "test"), "GBA")
        val request = Entry("sd", "Moon", Role.Game, file = file, runner = once)
        val choices = Choices(systems = mapOf("GBA" to Runner("default", "Main")))
        var next: Runner? = null
        menus.runner = { entry, launch ->
            assertTrue(launch)
            assertEquals(file, entry.file)
            next = choices.resolve(entry.id, entry.system, entry.runner)
        }
        fail("Missing display", request)
        choose(0)
        assertEquals(once, next)
        assertTrue(opened.isEmpty())
    }

    @Test fun undoRoleRestoresTheControllerToAValidAction() = with(session) {
        toggle(a)
        show(Sheet.Details)
        choose(2)
        assertEquals(Role.Game, active()?.role)
        choose(options().indexOfFirst { it.label == "Undo role change" })
        assertEquals(Role.App, active()?.role)
        assertEquals("Role", options()[nav.row].label)
        assertEquals(setOf("a"), favorites)
    }

    @Test fun filteredViewSurvivesSwapDisconnectAndRestart() = with(session) {
        displays(true)
        browse(ViewSpec(query = "eta"))
        show(Sheet.Settings)
        choose(1)
        back()
        displays(false)
        paused()
        val restored = Session(store, {}, {}, {}, {})
        restored.replace(listOf(a,b))
        assertEquals(listOf(b), restored.items(0))
        assertEquals(b, restored.active())
    }

    @Test fun twoCollectionsAndRoleUndoKeepOneFavoriteAndRecentAcrossRestart() = with(session) {
        toggle(b)
        library.update(library.shelves.folder("Family", b.id).folder("Weekend", b.id))
        repeat(2) {
            play(b)
            paused()
            resumed()
        }
        library.changeRole(b)
        val restored = Session(store, {}, {}, {}, {})
        restored.replace(listOf(a, b))
        restored.library.changeRole(restored.active()!!, undo = true)
        assertEquals(setOf(b.id), restored.favorites)
        for (name in listOf("Family", "Weekend")) {
            restored.browse(ViewSpec(folder = name))
            assertEquals(listOf(b), restored.items(0))
        }
        assertEquals(listOf(b.id), restored.library.shelves.recent)
    }

    @Test fun offlineSourceRetainsFavoriteAndRunnerWithoutDisablingLocalCopy() = with(session) {
        fun source(tree: String) = Source(tree, tree, listOf(GameFile(
            Document("file:$tree", "Moon.gba", "$tree/Moon.gba", "test"), "GBA")))
        val card = source("removable")
        library.update(source("internal"))
        library.update(card)
        val game = library.entries.single { it.source == card.name }
        val handler = Runner("specific", "External")
        library.update(Choices(copies = mapOf(game.id to handler)))
        toggle(game)
        library.update(card.copy(offline = true))
        val restored = Session(store, {}, {}, {}, {})
        restored.replace(emptyList())
        restored.browse(ViewSpec(installed = true))
        assertEquals("internal", restored.items(0).single().source)
        assertFalse(restored.library.items(Section.Favorites).single().available)
        restored.library.update(card)
        assertEquals(2, restored.items(0).size)
        assertEquals(game, restored.library.items(Section.Favorites).single())
        assertEquals(handler, restored.library.choices.resolve(game.id, game.system))
    }

    @Test fun splittingRestoresTheOriginalFavorite() = with(session) {
        toggle(b)
        library.update(library.shelves.group(a.id, b.id))
        assertEquals(listOf(a), library.items(Section.Favorites))
        library.update(library.shelves.split(a.id))
        assertEquals(listOf(b), library.items(Section.Favorites))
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

internal class MemoryStore : SessionStore {
    private var shelves = Shelves()
    private var choices = Choices()
    private val sources = mutableMapOf<String, Source>()
    override fun shelves() = shelves
    override fun save(shelves: Shelves) { this.shelves = shelves }
    override fun choices() = choices
    override fun save(choices: Choices) { this.choices = choices }
    override fun sources() = sources.values.toList()
    override fun save(source: Source) { sources[source.tree] = source }
    var saved = Navigation()
    private val roles = mutableMapOf<String, Role>()
    private val titles = mutableMapOf<String, String>()
    override fun navigation() = saved
    override fun save(nav: Navigation) { saved = nav }
    override fun mapping() = Mapping()
    override fun save(mapping: Mapping) {}
    override var hasReturned = false
    override fun appearance() = Appearance.System
    override fun save(appearance: Appearance) {}
    private var starred = emptySet<String>()
    override fun favorites() = starred
    override fun save(favorites: Set<String>, entry: Entry) {
        starred = favorites
        titles[entry.id] = entry.title
    }
    fun savedTitles() = titles.keys.toSet()
    override fun forgetTitles(ids: Set<String>) { ids.forEach { titles.remove(it) } }
    override fun refreshTitles(installed: List<Entry>) { installed.forEach { titles[it.id] = it.title } }
    override fun role(entry: Entry) = roles[entry.id] ?: entry.role
    override fun saveRole(entry: Entry) { roles[entry.id] = entry.role }
    override fun missing(id: String) = Entry(id, titles.getValue(id), Role.App, available = false)
}
