package io.github.bdrangova.pixeldust.library

import org.junit.Assert.*
import org.junit.Test

class LibraryTest {
    @Test fun anIconUpdateChangesTheCacheKeyButNotTheIdentity() {
        val old = Entry(identity("pkg/a", "owner"), "Demo", Role.App, revision = 1)
        val updated = old.copy(revision = 2)
        assertEquals(old.id, updated.id)
        assertNotEquals(old.iconKey, updated.iconKey)
        assertEquals("pkg/a", old.component)
    }

    @Test fun sameLabelOrPackageDoesNotMergeEntries() {
        val app = Entry(identity("pkg/a", "owner"), "Demo", Role.App)
        val game = app.copy(id = identity("pkg/b", "owner"), role = Role.Game)
        val unrelated = app.copy(id = identity("pkg/a", "other"))
        val all = listOf(app, game, unrelated)
        assertEquals(listOf(app), collection(all, setOf(app.id), Section.Favorites))
        assertEquals(game, all.selection(game.id))
        assertNull(emptyList<Entry>().selection(game.id))
    }

    @Test fun missingFavoritesRemainInFavoritesOnly() {
        val missing = Entry("id", "Offline", Role.Game, available = false)
        val starred = setOf("id")
        assertTrue(collection(listOf(missing), starred, Section.Apps).isEmpty())
        assertEquals(missing, collection(listOf(missing), starred, Section.Favorites).single())
        val updated = missing.copy(title = "Updated", available = true)
        assertEquals(updated, collection(listOf(updated), starred, Section.Favorites).single())
    }
}
