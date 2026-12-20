package io.github.bdrangova.pixeldust.library

import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

class ShelvesTest {
    private val a = Entry("a", "Moon", Role.Game)
    private val b = a.copy(id = "b")
    private val books = Shelves().folder("Favorites night", "a").folder("Family", "a")
    private fun Shelves.grid(view: ViewSpec = ViewSpec()) = browse(listOf(a,b), view)

    @Test fun groupedAvailabilityFollowsTheMatchingCopyAndRecentSource() {
        val linked = books.group(a.id, b.id).opened(b.id)
        val file = io.github.bdrangova.pixeldust.sources.GameFile(
            io.github.bdrangova.pixeldust.sources.Document("b", "Moon.gba", "uri", "test"), "GBA")
        val copies = listOf(a.copy(available = false), b.copy(source = "Card", file = file))
        val recent = linked.browse(copies, ViewSpec(recent = true)).single()
        assertTrue(recent.available)
        assertEquals("Card", recent.lastSource)
        assertTrue(linked.browse(copies, ViewSpec(system = "Android", installed = true)).isEmpty())
    }

    @Test fun excludedItemsStayReachableInHiddenManagement() {
        val game = a.copy(excluded = true, available = false)
        val shelves = books.copy(hidden = setOf(a.id))
        assertEquals(game, shelves.browse(listOf(game), ViewSpec(manageHidden = true)).single())
    }

    @Test fun matchingNamesAreIndependentUntilExplicitlyGrouped() {
        assertEquals(2, books.grid().size)
        val linked = books.group("b", "a")
        assertEquals(listOf(b), linked.grid())
        assertEquals(listOf(b), linked.grid(ViewSpec(folder = "Family")))
        assertEquals(books, linked.split("b"))
    }

    @Test fun groupingDoesNotChangeSourceHistoryAndSurvivesRestart() {
        val saved = books.opened("a").opened("b").opened("a").group("b", "a")
        val restored = Json.decodeFromString<Shelves>(Json.encodeToString(saved))
        assertEquals(listOf("a","b"), restored.recent)
        assertEquals(1, restored.grid(ViewSpec(recent = true)).size)
        assertEquals(2, restored.folders.size)
        assertEquals(listOf(a,b), restored.split("b").grid(ViewSpec(recent = true)))
    }

    @Test fun managementFindsHiddenTitlesAndDisabledTrackingAddsNothing() {
        val state = books.copy(hidden = setOf("b"), tracking = false).opened("a")
        assertTrue(state.recent.isEmpty())
        assertEquals(listOf(a), state.grid(ViewSpec(query = "oO", role = Role.Game)))
        assertEquals(listOf(b), state.grid(ViewSpec(manageHidden = true)))
        assertTrue(state.grid(ViewSpec(role = Role.Utility)).isEmpty())
    }

    @Test fun exclusiveSourceIsScopedToOneSystem() {
        val shelves = Shelves(exclusive = mapOf("PSP" to "card"))
        assertTrue(shelves.included("PSP", "card"))
        assertFalse(shelves.included("PSP", "internal"))
        assertTrue(shelves.included("NES", "internal"))
    }
}
