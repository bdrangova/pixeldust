package io.github.bdrangova.pixeldust.navigation

import io.github.bdrangova.pixeldust.library.*
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

class GameHubTest {
    private val store = MemoryStore()
    private val hub = Entry("$GAME_HUB_PACKAGE/Main@hub", GAME_HUB, Role.Utility,
        gameHub = PcClient("hub", "1", false))
    private val native = Entry("app.gamenative/Icon@native", GAME_NATIVE, Role.Utility,
        gameNative = PcClient("native", "2", true))
    private val link = SteamLink(456, "Sky Harbor", "hub", viaHub = true)
    private val opened = mutableListOf<Entry>()
    private fun start() = Session(store, {}, {}, { opened.add(it) }, {}).apply {
        replace(listOf(hub, native))
    }

    @Test fun oldLinksStayOnGameNative() {
        val old = Json.decodeFromString<SteamLink>("""{"appId":456,"title":"Sky Harbor","publisher":"native"}""")
        assertEquals(GAME_NATIVE, old.system)
        assertFalse(old.viaHub)
    }

    @Test fun stockOnlyHasASeparateSystemAndNoTitleLaunch() = with(start()) {
        replace(listOf(hub))
        play(library.items(Section.Systems).single())
        assertTrue(nav.cursors[0].inGameHub)
        assertEquals("Link Steam game", emptyOption(0).label)
        library.saveLink(link)
        gameHub.manage(link)
        assertFalse(options().any { it.label.contains("launch", ignoreCase = true) })
        play(library.items(Section.Games).single())
        assertEquals(hub, opened.single())
        dispatched()
        paused()
        resumed()
        assertTrue(hub.id in library.shelves.recent)
        assertFalse(link.id in library.shelves.recent)
    }

    @Test fun explicitChoiceIsPerGameAndSurvivesRestart() = with(start()) {
        val first = link.copy(viaHub = false, publisher = "native")
        val second = first.copy(appId = 789, title = "Moon Lake")
        library.saveLink(first)
        toggle(library.items(Section.Games).single())
        library.update(library.shelves.folder("Keep", first.id))
        library.saveLink(second)
        gameNative.manage(first)
        options().single { it.label == "Use GameHub" }.run()
        assertTrue(menus.page!!.hint.contains("Open GameHub only"))
        assertTrue(first in library.shelves.steamLinks)
        options().single { it.label == "Save link" }.run()
        val restored = start()
        val saved = restored.library
        val switched = link.copy(otherPublisher = "native")
        assertEquals(setOf(switched, second), saved.shelves.steamLinks.toSet())
        assertEquals(switched, saved.items(Section.Favorites).single().steam)
        assertEquals(switched, saved.items(Section.Library, ViewSpec(folder = "Keep")).single().steam)
        restored.gameHub.manage(switched)
        restored.options().single { it.label == "Use GameNative" }.run()
        restored.options().single { it.label == "Save link" }.run()
        assertEquals(first.copy(otherPublisher = "hub"), saved.items(Section.Favorites).single().steam)
        assertTrue(opened.isEmpty())
    }

    @Test fun missingOrReplacedClientNeverFallsThroughToGameNative() = with(start()) {
        library.saveLink(link)
        val old = library.items(Section.Games).single()
        replace(listOf(native))
        playCopy(old)
        assertTrue(menus.page!!.hint.contains("Install or enable GameHub"))
        replace(listOf(native, hub.copy(id = "other/Main@other", gameHub = PcClient("other", "2", false))))
        assertTrue(menus.page!!.hint.contains("publisher changed"))
        assertFalse(options().any { it.label == "Open GameHub" })
        options().single { it.label == "Review changed publisher" }.run()
        assertEquals("Cancel", options().first().label)
        assertTrue(opened.isEmpty())
        replace(listOf(native, hub.copy(revision = 2, gameHub = PcClient("hub", "2", false))))
        playCopy(library.items(Section.Games).single())
        assertEquals(2L, opened.single().revision)
    }

    @Test fun favoritingBothClientAndTitleKeepsFocusOnTheTitle() = with(start()) {
        library.saveLink(link)
        val title = library.items(Section.Games).single()
        toggle(hub)
        toggle(title)
        section(0, Section.Favorites)
        select(0, title)
        play(title)
        dispatched()
        paused()
        resumed()
        assertEquals(link.id, active()?.id)
        assertEquals(hub.id, library.shelves.recent.single())
    }

    private fun Session.starBoth(): Entry {
        library.saveLink(link)
        val title = library.items(Section.Games).single()
        toggle(hub)
        toggle(title)
        section(0, Section.Favorites)
        select(0, title)
        return title
    }

    @Test fun manageOpensClientWithoutSelectingIt() = with(start()) {
        val title = starBoth()
        details(title).single { it.label == "Manage Steam link" }.run()
        options().single { it.label == "Open GameHub" }.run()
        assertEquals(hub, opened.single())
        assertEquals(title.id, active()?.id)
    }

    @Test fun retryKeepsFocusAndRevalidatesTheLink() = with(start()) {
        val title = starBoth()
        play(title)
        fail("blocked", opened.single())
        options().single { it.label == "Retry" }.run()
        assertEquals(title.id, active()?.id)
        fail("blocked again", opened.last())
        library.saveLink(link.copy(viaHub = false, publisher = "native"))
        options().single { it.label == "Retry" }.run()
        assertEquals(2, opened.size)
        assertTrue(error.contains("Steam link changed"))
    }

    private fun verifySwitchBack(fromHub: Boolean) = with(start()) {
        val original = if (fromHub) link else link.copy(viaHub = false, publisher = "native")
        library.saveLink(original)
        steamMenus(fromHub).manage(original)
        options().single { it.label.startsWith("Use ") }.run()
        options().single { it.label == "Save link" }.run()
        val saved = Json.decodeFromString<Shelves>(Json.encodeToString(library.shelves))
        with(start()) {
            library.update(saved)
            val replacement = PcClient("replacement", "3", !fromHub)
            replace(if (fromHub) listOf(native, hub.copy(gameHub = replacement))
                else listOf(hub, native.copy(gameNative = replacement)))
            steamMenus(!fromHub).manage(saved.steamLinks.single())
            options().single { it.label == "Use ${original.system}" }.run()
            assertEquals("Cancel", options()[nav.row].label)
            assertTrue(menus.page!!.hint.contains("Publisher changed"))
            assertTrue(opened.isEmpty())
        }
    }

    @Test fun remembersHubPublisherAcrossSwitch() = verifySwitchBack(true)
    @Test fun remembersNativePublisherAcrossSwitch() = verifySwitchBack(false)

    @Test fun groupedShortcutAdvertisesChooserWhenOnlyOtherCopyIsAvailable() = with(start()) {
        val other = Entry("pkg/Icon@other", "Other", Role.Game)
        replace(listOf(other))
        library.saveLink(link)
        library.update(library.shelves.group(link.id, other.id))
        val group = library.items(Section.Games).single()
        assertTrue(group.available)
        assertEquals("Choose copy", primaryAction(group, compact = true))
        assertEquals("Choose copy", details(group).first().label)
        play(group)
        assertTrue(menus.choosingSteamCopy)
        assertTrue(opened.isEmpty())
    }
}
