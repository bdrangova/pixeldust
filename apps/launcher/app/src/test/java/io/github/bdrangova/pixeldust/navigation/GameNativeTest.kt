package io.github.bdrangova.pixeldust.navigation

import io.github.bdrangova.pixeldust.library.*
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

class GameNativeTest {
    private val store = MemoryStore()
    private val client = GameNativeClient("publisher", "1.4.2", true)
    private val app = Entry("pkg/Icon@publisher", GAME_NATIVE, Role.Utility, gameNative = client)
    private val link = SteamLink(456, "Sky Harbor", client.publisher)
    private val opened = mutableListOf<Entry>()
    private fun start() = Session(store, {}, {}, { opened.add(it) }, {}).apply { replace(listOf(app)) }

    @Test fun acceptsOnlyPositiveSteamIdsOrStoreAppUrls() {
        assertEquals(456, steamAppId(" 456 "))
        assertEquals(456, steamAppId("https://store.steampowered.com/app/456/Sky_Harbor/?l=en"))
        assertEquals(456, steamAppId("https://store.steampowered.com/app/456"))
        for (invalid in listOf("", "0", "-1", "+345", "1e2", "Steam 12", "2147483648", "１２",
            "https://store.steampowered.com/app/0", "https://store.steampowered.com/app/-7/",
            "https://store.steampowered.com/app/456oops", "https://store.steampowered.com/sub/456/",
            "https://store.steampowered.com@example.com/app/456", "https://example.com/app/456",
            "https://store.steampowered.com/app/4 5/", "https://store.steampowered.com/app//456")) {
            assertNull(invalid, steamAppId(invalid))
        }
    }

    @Test fun emptyGameNativeSystemWorksBeforeTheFirstLink() = with(start()) {
        val system = library.items(Section.Systems).single()
        assertTrue(system.isGameNativeCatalog())
        assertEquals(0, system.directory?.count)
        play(system)
        assertTrue(nav.cursors[0].inGameNative)
        assertEquals("Link Steam game", emptyOption(0).label)
        assertTrue(HeaderAction.New in nav.headerActions(0, false))
        assertTrue(opened.isEmpty())
    }

    @Test fun identityComesFromAppIdAndSurvivesRenamingAndRestart() = with(start()) {
        library.saveLink(link)
        val game = library.items(Section.Games).single()
        toggle(game)
        library.update(library.shelves.folder("Keep", game.id))
        library.opened(game.id)
        library.saveLink(link.copy(title = "Renamed"))
        library.saveLink(link.copy(appId = 789, title = "Renamed"))
        val restored = start().library
        assertEquals(2, restored.items(Section.Games).size)
        assertEquals(2, restored.items(Section.Systems).single().directory?.count)
        assertEquals(app, restored.items(Section.Apps).single())
        assertEquals("Renamed", restored.items(Section.Favorites).single().title)
        assertEquals(game.id, restored.items(Section.Library, ViewSpec(folder = "Keep")).single().id)
        assertEquals(game.id, restored.items(Section.Library, ViewSpec(recent = true)).single().id)
        assertEquals(2, restored.items(Section.Games, ViewSpec(query = "named", system = GAME_NATIVE)).size)
        assertEquals(restored.shelves, Json.decodeFromString<Shelves>(Json.encodeToString(restored.shelves)))
        assertTrue(Json.decodeFromString<Shelves>("""{"tracking":false}""").steamLinks.isEmpty())
    }

    @Test fun repairUpdatesInPlaceAndKeepsFocusOnTheSameAction() = with(start()) {
        library.saveLink(link)
        replace(emptyList())
        gameNative.manage(link)
        assertTrue(menus.page!!.hint.contains("Install or enable"))
        assertEquals("Rename link", options()[nav.row].label)
        replace(listOf(app))
        assertTrue(menus.page!!.hint.contains("Linked"))
        assertEquals("Test launch", options().first().label)
        assertEquals("Rename link", options()[nav.row].label)
        options().single { it.label == "Remove link" }.run()
        replace(emptyList())
        assertEquals("Remove Steam link?", menus.page?.title)
        assertEquals("Cancel", options()[nav.row].label)
        assertTrue(opened.isEmpty())
    }

    @Test fun previousGameNativeAliasStaysInFavoritesButNeverDuplicatesTheSystem() = with(start()) {
        val old = app.copy(id = "app.gamenative/Icon@publisher")
        val unrelated = Entry("app.gamenative.other/Launcher@other", "Other", Role.System)
        replace(listOf(old, unrelated))
        library.update(library.shelves.copy(extraRoles = mapOf(old.id to setOf(Role.System))))
        toggle(old)
        library.saveLink(link)
        replace(listOf(unrelated))
        assertEquals(2, library.items(Section.Systems).size)
        assertFalse(library.items(Section.Favorites).single().available)
        val new = old.copy(id = "app.gamenative/NewIcon@publisher")
        replace(listOf(new, unrelated))
        val systems = library.items(Section.Systems)
        assertEquals(2, systems.size)
        assertEquals(unrelated, systems.single { !it.isGameNativeCatalog() })
        assertTrue(library.items(Section.Games).single().available)
        assertEquals(old.id, library.items(Section.Favorites).single().id)
    }

    @Test fun smartCollectionFilteredToGameNativeKeepsCollectionNavigation() = with(start()) {
        library.saveLink(link)
        val filter = ViewSpec(query = "Moon", system = GAME_NATIVE, role = Role.Game)
        library.update(library.shelves.copy(rules = mapOf("Moon games" to filter)))
        results(Section.Collections)
        play(requireNotNull(active()))
        assertFalse(nav.cursors.first().inGameNative)
        assertFalse(HeaderAction.New in nav.headerActions(0, false))
        assertEquals("Back to Collections", emptyOption(0).label)
        emptyOption(0).run()
        assertEquals(Section.Collections, nav.cursors.first().section)
        gameNative.show()
        options().single { it.label == "Browse linked games" }.run()
        assertTrue(nav.cursors.first().inGameNative)
    }

    @Test fun reinstallCannotTurnFocusedRepairIntoPlay() {
        for (secondary in listOf(false, true)) with(start()) {
            library.saveLink(link)
            results(Section.Games)
            replace(emptyList())
            if (secondary) {
                displays(true)
                transfer()
            } else act(Action.Details)
            assertEquals("Repair Steam link", options()[nav.row].label)
            replace(listOf(app))
            act(Action.Open)
            assertTrue(opened.isEmpty())
            assertEquals(link.title, menus.page?.title)
        }
    }

    @Test fun changedPublisherNeedsReviewDuringLinkingAndForExistingLibraries() {
        val replacement = app.copy(gameNative = client.copy(publisher = "other"))
        for (duringPrompt in listOf(true, false)) with(start()) {
            library.saveLink(link)
            if (!duringPrompt) replace(listOf(replacement))
            val answers = ArrayDeque(listOf("Moon Lake", "789"))
            menus.prompt = { _, _, submit ->
                if (duringPrompt) replace(listOf(replacement))
                submit(answers.removeFirst())
            }
            gameNative.add()
            assertTrue(menus.page!!.hint.contains("Publisher changed"))
            assertEquals("Cancel", options()[nav.row].label)
            act(Action.Open)
            assertEquals(listOf(link), library.shelves.steamLinks)
            assertTrue(opened.isEmpty())
        }
    }

    @Test fun changedPublisherWithNoSavedGamesCannotBypassReviewViaRetry() = with(start()) {
        val answers = ArrayDeque(listOf("Moon Lake", "0", "789"))
        menus.prompt = { _, _, submit ->
            if (answers.size == 2) replace(listOf(app.copy(gameNative = client.copy(publisher = "other"))))
            submit(answers.removeFirst())
        }
        gameNative.add()
        act(Action.Open)
        assertTrue(menus.page!!.hint.contains("Publisher changed"))
        options().single { it.label == "Save and test launch" }.run()
        assertEquals("other", opened.single().steam?.publisher)
    }

    @Test fun reinstallCannotOfferRetryWhenTheLinkLeavesTheAvailabilityFilter() {
        for (secondary in listOf(false, true)) with(start()) {
            library.saveLink(link)
            replace(emptyList())
            results(Section.Games, ViewSpec(installed = false))
            if (secondary) {
                displays(true)
                transfer()
            } else act(Action.Details)
            assertEquals("Repair Steam link", options()[nav.row].label)
            replace(listOf(app))
            assertNull(active())
            assertEquals("Back to library", options().single().label)
            act(Action.Open)
            assertTrue(opened.isEmpty())
            assertNull(nav.sheet)
        }
    }

    @Test fun filteredSteamCopyLeavingDetailsCannotLaunchTheAndroidRoot() {
        val root = Entry("other/Icon@signer", "Android game", Role.Game)
        for (secondary in listOf(false, true)) with(start()) {
            library.saveLink(link)
            replace(listOf(root))
            library.update(library.shelves.group(root.id, link.id))
            results(Section.Games, ViewSpec(system = GAME_NATIVE, installed = false))
            if (secondary) {
                displays(true)
                transfer()
            } else act(Action.Details)
            assertEquals("Choose copy", options()[nav.row].label)
            replace(listOf(root, app))
            assertNull(active())
            act(Action.Open)
            assertTrue(opened.isEmpty())
            assertNull(nav.sheet)
            library.update(library.shelves.split(root.id))
        }
    }

    @Test fun missingSteamCopyDoesNotTellPlayersToReinstallTheAndroidGame() = with(start()) {
        val root = Entry("other/Icon@signer", "Android game", Role.Game)
        library.saveLink(link)
        replace(listOf(root))
        library.update(library.shelves.group(root.id, link.id))
        results(Section.Games, ViewSpec(system = GAME_NATIVE, installed = false))
        val group = requireNotNull(active())
        assertFalse(group.available)
        assertFalse(detailSubtitle(group).contains("Reinstall"))
        assertTrue(detailSubtitle(group).contains("Choose copy"))
        assertEquals(root.component, detailSubtitle(library.items(Section.Games).single()))
        assertTrue(detailSubtitle(link.entry(null)).contains("Install or enable GameNative"))
    }

    @Test fun reinstallWhileChoosingAMissingSteamCopyNeverLaunchesIt() {
        val root = Entry("other/Icon@signer", "Android game", Role.Game)
        for (filtered in listOf(false, true)) with(start()) {
            library.saveLink(link)
            replace(listOf(root))
            library.update(library.shelves.group(root.id, link.id))
            results(Section.Games, if (filtered) ViewSpec(system = GAME_NATIVE, installed = false) else ViewSpec())
            act(Action.Details)
            act(Action.Open)
            assertEquals("Choose a copy", menus.page?.title)
            move(0, 1)
            assertEquals(link.title, options()[nav.row].label)
            val stale = options()[nav.row]
            replace(listOf(root, app))
            act(Action.Open)
            assertTrue(opened.isEmpty())
            assertNull(nav.sheet)
            stale.run()
            assertTrue(opened.isEmpty())
            library.update(library.shelves.split(root.id))
        }
    }

    @Test fun noSilentSwitchAfterRemovalPublisherChangeOrLossOfCapability() = with(start()) {
        library.saveLink(link)
        val game = library.items(Section.Games).single()
        toggle(game)
        for (apps in listOf(emptyList(), listOf(app.copy(gameNative = client.copy(publisher = "changed"))),
            listOf(app.copy(gameNative = client.copy(supportsLaunch = false))))) {
            replace(apps)
            assertFalse(library.items(Section.Favorites).single().available)
            playCopy(game)
            assertTrue(opened.isEmpty())
            assertFalse(launching)
            assertTrue(library.shelves.recent.isEmpty())
            assertTrue(options().none { it.label == "Test launch" })
        }
        replace(listOf(app.copy(id = "pkg/NewIcon@publisher", gameNative = client.copy(version = "1.5"))))
        assertTrue(library.items(Section.Favorites).single().available)
        playCopy(game)
        assertEquals(link, opened.single().steam)
    }

    @Test fun testActionSendsOneRequestAndRemembersFavoriteOnReturn() = with(start()) {
        val answers = ArrayDeque(listOf(link.title, "456"))
        menus.prompt = { _, _, submit -> submit(answers.removeFirst()) }
        gameNative.add()
        assertTrue(opened.isEmpty())
        options().single { it.label == "Save and test launch" }.run()
        assertEquals(link, opened.single().steam)
        assertEquals(link.id, active()?.id)
        act(Action.Open)
        assertEquals(1, opened.size)
        assertTrue(library.shelves.recent.isEmpty())
        dispatched()
        paused()
        resumed()
        toggle(requireNotNull(active()))
        results(Section.Favorites)
        act(Action.Open)
        dispatched()
        paused()
        resumed()
        assertEquals(listOf(link, link), opened.map { it.steam })
        assertEquals(listOf(link.id), library.shelves.recent)
        assertEquals(link.id, start().active()?.id)
    }

    @Test fun invalidInputAndDuplicateIdsNeverOverwriteOrLaunch() = with(start()) {
        library.saveLink(link)
        val answers = ArrayDeque(listOf("New name", "0", "456"))
        menus.prompt = { _, _, submit -> submit(answers.removeFirst()) }
        gameNative.add()
        assertEquals("Check Steam link", menus.page?.title)
        options().single { it.label == "Try again" }.run()
        assertEquals("Already linked", menus.page?.title)
        assertEquals(listOf(link), library.shelves.steamLinks)
        assertTrue(opened.isEmpty())
    }

    @Test fun explicitClientOpenIsSeparateAndUnlinkDoesNotRemoveOtherGames() = with(start()) {
        gameNative.show()
        options().single { it.label == "Open GameNative" }.run()
        assertEquals(app, opened.single())
        dispatched()
        paused()
        resumed()
        val second = link.copy(appId = 789)
        library.saveLink(link)
        library.saveLink(second)
        toggle(link.entry(client))
        library.opened(link.id)
        library.update(library.shelves.folder("Test", link.id).group(link.id, second.id))
        library.unlink(link)
        val restored = start().library
        assertEquals(second, restored.items(Section.Games).single().steam)
        assertTrue(restored.favorites.isEmpty())
        assertFalse(link.id in restored.shelves.retainedIds())
        assertEquals(listOf(app.id), restored.shelves.recent)
        playCopy(link.entry(client))
        assertEquals(1, opened.size)
    }
}
