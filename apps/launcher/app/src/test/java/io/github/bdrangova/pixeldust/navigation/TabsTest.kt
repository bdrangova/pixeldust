package io.github.bdrangova.pixeldust.navigation

import io.github.bdrangova.pixeldust.library.*
import io.github.bdrangova.pixeldust.sources.Document
import io.github.bdrangova.pixeldust.sources.GameFile
import io.github.bdrangova.pixeldust.sources.Source
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

class TabsTest {
    private val app = Entry("app", "Moon Clock", Role.App)
    private val game = Entry("game", "Moon Quest", Role.Game)
    private val titles = listOf(app, game)
    private val store = MemoryStore()
    private val launches = mutableListOf<String>()
    private fun session() = Session(store, {}, {}, { launches.add(it.id) }, {}).apply { replace(titles) }
    private fun Session.option(label: String) {
        val index = options().indexOfFirst { it.label == label }
        assertTrue("Missing option $label", index >= 0)
        choose(index)
    }

    @Test fun shouldersAndTouchReachTheSameTabsIncludingWrap() = with(session()) {
        val order = listOf(Section.Games, Section.Systems, Section.Collections, Section.Favorites, Section.Apps)
        assertEquals(order, nav.headerActions(0, true).mapNotNull { it.tab })
        repeat(3) {
            for (section in order) {
                switchSection(1)
                assertEquals(section, nav.cursors[0].section)
                assertNull(nav.header)
            }
            for (section in order.dropLast(1).reversed() + Section.Apps) {
                switchSection(-1)
                assertEquals(section, nav.cursors[0].section)
            }
        }
        headerAction(0, HeaderAction.Collections)
        assertEquals(Section.Collections, nav.cursors[0].section)
        move(0, -1)
        assertEquals(HeaderAction.Collections, nav.header)
        switchSection(-1)
        assertEquals(Section.Systems, nav.cursors[0].section)
        assertNull(nav.header)
    }

    @Test fun linkedShouldersReturnToBrowserButIndependentShouldersStayOnTheirPane() = with(session()) {
        displays(true)
        transfer()
        switchSection()
        assertEquals(0, nav.owner)
        assertEquals(Section.Games, nav.cursors[0].section)
        settings().first().run()
        transfer()
        switchSection(-1)
        assertEquals(1, nav.owner)
        assertEquals(Section.Collections, nav.cursors[1].section)
        displays(false)
        switchSection(-1)
        assertEquals(Section.Systems, nav.cursors[1].section)
        assertEquals(Section.Games, nav.cursors[0].section)
    }

    @Test fun directoriesNeverReachAndroidOrFavoritesAndBackRestoresPosition() = with(session()) {
        headerAction(0, HeaderAction.Systems)
        val system = active()!!
        assertEquals("Android", system.title)
        assertEquals(1, system.directory?.count)
        act(Action.Favorite)
        assertTrue(favorites.isEmpty())
        scroll(0, Section.Systems, 0, 7)
        act(Action.Open)
        assertTrue(launches.isEmpty())
        assertEquals(listOf(game), items(0))
        paused()
        val restored = session()
        assertEquals(game, restored.active())
        restored.back()
        assertEquals(Position(system.id, 0, 7), restored.nav.cursors[0].position)
        restored.act(Action.Open)
        restored.switchSection(1)
        assertEquals(Section.Collections, restored.nav.cursors[0].section)
    }

    @Test fun savedSearchOnGamesDoesNotPickUpMatchingApps() = with(session()) {
        headerAction(0, HeaderAction.Games)
        menus.prompt = { label, _, reply -> reply(if (label == "Search titles") "Moon" else "Weekend") }
        headerAction(0, HeaderAction.Search)
        option("Search titles")
        option("Save smart collection")
        assertEquals(Section.Collections, nav.cursors[0].section)
        assertEquals("Weekend", active()?.title)
        assertEquals(1, active()?.directory?.count)
        act(Action.Open)
        assertEquals(listOf(game), items(0))
        replace(titles + game.copy(id = "new", title = "Moon River") + game.copy(id = "other", title = "Day"))
        assertEquals(2, items(0).size)
        menus.prompt = { _, _, reply -> reply("River") }
        menus.search()
        option("Search titles")
        option("Show results")
        assertEquals("new", active()?.id)
        menus.search()
        option("Reset")
        option("Show results")
        assertEquals(2, items(0).size)
        back()
        assertEquals(2, active()?.directory?.count)
    }

    @Test fun emptyManualCollectionAcceptsAndLosesAMemberWithoutLosingItsCard() = with(session()) {
        headerAction(0, HeaderAction.Collections)
        menus.prompt = { _, _, reply -> reply("Weekend") }
        act(Action.Open)
        option("New manual collection")
        assertEquals(0, active()?.directory?.count)
        act(Action.Open)
        assertNull(active())
        act(Action.Open)
        assertEquals("Weekend", active()?.title)
        headerAction(0, HeaderAction.Apps)
        act(Action.Details)
        option("Collections")
        option("Weekend")
        back()
        headerAction(0, HeaderAction.Collections)
        assertEquals(1, active()?.directory?.count)
        act(Action.Open)
        assertEquals(app, active())
        act(Action.Details)
        option("Collections")
        option("Weekend")
        back()
        assertTrue(items(0).isEmpty())
        back()
        assertEquals(0, active()?.directory?.count)
    }

    @Test fun filtersAndScrollAreLocalToEachTabAndSurviveSerialization() = with(session()) {
        results(Section.Apps, ViewSpec(query = "Clock"))
        scroll(0, Section.Apps, 0, 9)
        switchSection(1)
        assertEquals(game, active())
        results(Section.Games, ViewSpec(query = "Absent"))
        assertNull(active())
        val cursor = Json.decodeFromString<Cursor>(Json.encodeToString(nav.cursors[0]))
        assertEquals(nav.cursors[0], cursor)
        act(Action.Open)
        assertEquals(game, active())
        switchSection(-1)
        assertEquals(listOf(app), items(0))
        assertEquals(Position("app", 0, 9), nav.cursors[0].position)
    }

    @Test fun systemCountsMatchResultsAcrossDuplicatesHiddenAndExcludedCopies() = with(session()) {
        fun copy(id: String, system: String) = GameFile(Document(id, "Moon.gba", id, "test"), system)
        updateSource(Source("roms", "Games", listOf(copy("a", "GBA"), copy("b", "GBA"),
            copy("c", "SNES"), copy("d", "NES")), excluded = setOf("NES")))
        library.update(library.shelves.group("a", "b").group("a", "c"))
        assertEquals(listOf("Android", "GBA", "SNES"), library.items(Section.Systems).map { it.title })
        for (entry in library.items(Section.Systems)) {
            val card = entry.directory!!
            assertEquals(1, card.count)
            assertEquals(card.count, library.items(Section.Library, card.view).size)
        }
        library.update(library.shelves.copy(hidden = setOf("a")))
        assertEquals("Android", library.items(Section.Systems).single().title)
    }

    @Test fun ordinaryAppLaunchLocksShouldersUntilReturn() = with(session()) {
        play(app)
        switchSection(-1)
        assertEquals(Section.Apps, nav.cursors[0].section)
        paused()
        resumed()
        switchSection(-1)
        assertEquals(Section.Favorites, nav.cursors[0].section)
        assertEquals(listOf(app.id), launches)
    }

    @Test fun leavingASystemCannotMislabelTheNextSearch() = with(session()) {
        headerAction(0, HeaderAction.Systems)
        act(Action.Open)
        menus.search()
        assertTrue(menus.page!!.hint.startsWith("Android "))
        back()
        back()
        switchSection(-1)
        menus.search()
        assertTrue(menus.page!!.hint.startsWith("Games "))
    }

    @Test fun disappearingSystemCannotBeRetriedAsAnAndroidApp() = with(session()) {
        headerAction(0, HeaderAction.Systems)
        act(Action.Details)
        replace(listOf(app))
        assertEquals(Sheet.Error, nav.sheet)
        assertFalse(options().any { it.label == "Retry" })
        act(Action.Open)
        assertTrue(launches.isEmpty())
    }

    @Test fun assignedSystemAppsOfferBothConfiguredCatalogAndNormalLaunch() = with(session()) {
        library.update(library.shelves.copy(extraRoles = mapOf(app.id to setOf(Role.System)),
            catalogs = mapOf(app.id to "Android")))
        headerAction(0, HeaderAction.Systems)
        assertEquals(listOf("Android", "Moon Clock"), items(0).map { it.title })
        select(0, app)
        act(Action.Open)
        assertEquals(listOf(game), items(0))
        back()
        assertEquals(app, active())
        act(Action.Details)
        option("Open app")
        assertEquals(listOf(app.id), launches)
    }
}
