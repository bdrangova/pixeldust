package io.github.bdrangova.pixeldust.art

import io.github.bdrangova.pixeldust.navigation.ArtGallery
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class FormatTest {
    @get:Rule val folder = TemporaryFolder()

    @Test fun defaultsToSquaresBeforePagination() {
        val api = SteamGrid("test") { url, _ ->
            assertTrue(url.contains("/grids/game/19?"))
            assertTrue(url.contains("dimensions=512x512,1024x1024"))
            """{"data":[{"url":"https://cdn2.steamgriddb.com/grid/portrait","width":600,"height":900},
                {"url":"https://cdn2.steamgriddb.com/grid/square","width":1024,"height":1024}]}""".toByteArray()
        }
        assertEquals(1024, api.covers(19).single().width)
        assertEquals(ArtFormat.Square, ArtFormat.preferred(null))
        assertEquals(ArtFormat.Square, ArtFormat.preferred("unknown"))
        assertEquals(ArtFormat.Hero, ArtFormat.preferred("Hero"))
    }

    @Test fun eachFormatUsesItsOwnQueryAndImagePath() {
        for ((format, expected) in mapOf(
            ArtFormat.Portrait to "dimensions=600x900,342x482,660x930",
            ArtFormat.Landscape to "dimensions=460x215,920x430",
            ArtFormat.Icon to "icons/game/8?",
            ArtFormat.Hero to "heroes/game/8?",
            ArtFormat.Logo to "logos/game/8?",
        )) {
            val api = SteamGrid("test") { url, _ ->
                assertTrue(url.contains(expected))
                val (width, height) = when (format) {
                    ArtFormat.Portrait -> 600 to 900
                    ArtFormat.Icon -> 0 to 0
                    else -> 920 to 430
                }
                """{"data":[{"url":"https://cdn2.steamgriddb.com/${format.path}/art","width":$width,"height":$height}]}""".toByteArray()
            }
            assertEquals(1, api.covers(8, format).size)
        }
    }

    @Test fun noSilentReplacementForMissingSquares() {
        val api = SteamGrid("test") { _, _ ->
            """{"data":[{"url":"https://cdn2.steamgriddb.com/grid/1","width":600,"height":900}]}""".toByteArray()
        }
        assertEquals("No cover available", assertThrows(ArtError::class.java) { api.covers(9) }.reason)
        assertEquals(1, api.covers(9, ArtFormat.Portrait).size)
    }

    @Test fun retainOriginalAndCropSeparatelyAndClearOnlyDownloads() {
        val store = ArtStore(folder.root)
        store.keep("game", ArtFormat.Portrait, 7, byteArrayOf(1))
        store.select("game", ArtFormat.Square, 7, byteArrayOf(2))
        store.save("game", Layer.Pinned, byteArrayOf(3))
        val restored = ArtStore(folder.root)
        assertEquals(listOf(ArtFormat.Square, ArtFormat.Portrait), restored.saved("game", 7))
        assertTrue(restored.saved("game", 8).isEmpty())
        assertArrayEquals(byteArrayOf(1), restored.savedImage("game", ArtFormat.Portrait, 7))
        assertArrayEquals(byteArrayOf(2), restored.read("game", Layer.SteamGridDB))
        restored.clear()
        assertTrue(restored.saved("game", 7).isEmpty())
        assertEquals(ArtState(listOf(Layer.Pinned), 7), restored.state("game"))
    }

    @Test fun forgetRemovesAllFormatsAndMatch() {
        val store = ArtStore(folder.root)
        ArtFormat.entries.forEach { store.select("game", it, 1, byteArrayOf(1)) }
        store.remove("game", Layer.SteamGridDB)
        assertTrue(store.saved("game", 1).isEmpty())
        assertEquals(ArtState(emptyList(), null), store.state("game"))
    }

    @Test fun gridWrapsTabsAndHandlesPartialLastRow() {
        val grid = ArtGallery(6, 2, 5).apply { columns = 3 }
        assertEquals(2, grid.move(7, 0, -1))
        assertEquals(6, grid.move(2, 0, 1))
        assertEquals(10, grid.move(8, 0, 1))
        assertEquals(10, grid.move(10, 0, 1))
        assertEquals(5, grid.move(0, -1, 0))
        assertEquals(0, ArtGallery(6, 0, 0).move(0, 0, 1))
    }
}
