package io.github.bdrangova.pixeldust.art

import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.net.SocketTimeoutException

class ArtworkTest {
    @get:Rule val folder = TemporaryFolder()
    private val twins = """{"data":[{"name":"Twins","id":9,"release_date":978307200},{"name":"Twins","id":12,"release_date":1262304000}]}"""

    @Test fun rememberedMatchWinsEvenWithSteamId() {
        val api = SteamGrid("test") { _, _ -> error("No request expected") }
        assertEquals(12, api.resolve(12, 123, "Twins"))
    }

    @Test fun steamAssociationIsDistinctFromLaunchId() {
        val api = SteamGrid("test") { url, token ->
            assertEquals("https://www.steamgriddb.com/api/v2/games/steam/123", url)
            assertEquals("test", token)
            """{"data":{"name":"Example","id":9,"extra":false}}""".toByteArray()
        }
        assertEquals(9, api.resolve(null, 123, "Example"))
    }

    @Test fun ambiguousAndApproximateMatchesNeedConfirmation() {
        val api = SteamGrid("test") { _, _ -> twins.toByteArray() }
        assertEquals(listOf("2001", "2010"), api.search("Twins").map { it.year })
        for (term in listOf("Twins", "Twin")) {
            assertThrows(ArtError::class.java) { api.resolve(null, null, term) }
        }
    }

    @Test fun onlyExactTitleIsFilledAndPathIsEncoded() {
        val api = SteamGrid("test") { url, _ ->
            assertTrue(url.endsWith("/A%20%2F%20B%3F"))
            """{"data":[{"name":"a / b?","id":10}]}""".toByteArray()
        }
        assertEquals(10, api.resolve(null, null, "A / B?"))
    }

    @Test fun thumbnailsPreferTheCdnPreviewWithoutSendingTheKey() {
        val full = "https://cdn2.steamgriddb.com/grid/full.png"
        val small = "https://cdn2.steamgriddb.com/thumb/small.jpg"
        val urls = mutableListOf<String>()
        val api = SteamGrid("test") { url, token ->
            assertNull(token)
            urls.add(url)
            byteArrayOf(42)
        }
        val cover = Cover(full, 600, 900, small)
        api.thumbnail(cover)
        api.thumbnail(cover.copy(thumb = null))
        api.thumbnail(cover.copy(thumb = "https://cdn2.steamgriddb.com.evil.example/thumb"))
        api.image(cover)
        assertEquals(listOf(small, full, full, full), urls)
    }

    @Test fun keyStaysOnApiHost() {
        val api = SteamGrid("test") { url, key ->
            if (url.contains("/grids/game/")) {
                assertEquals("test", key)
                """{"data":[{"url":"https://cdn2.steamgriddb.com/grid/1.png","width":512,"height":512}]}""".toByteArray()
            } else {
                assertNull(key)
                byteArrayOf(1)
            }
        }
        val cover = api.covers(9).single()
        assertArrayEquals(byteArrayOf(1), api.image(cover))
        assertThrows(IllegalArgumentException::class.java) {
            api.image(cover.copy(url = "https://cdn2.steamgriddb.com@evil.example/grid/1.png"))
        }
    }

    @Test fun keyAndServiceFailuresAreDistinct() {
        val api = SteamGrid("") { _, _ -> error("No request expected") }
        assertThrows(ArtError::class.java) { api.search("Example") }
        assertEquals(3, listOf(401, 404, 429).map(::statusError).distinct().size)
        assertThrows(ArtError::class.java) { ByteArray(9).inputStream().limited(8) }
    }

    @Test fun pinsAndLocalCopiesOutliveCacheClearAndSameFileNames() {
        val store = ArtStore(folder.root)
        val a = "folder1/same.rom"
        val b = "folder2/same.rom"
        store.save(a, Layer.SteamGridDB, byteArrayOf(1), 9)
        store.save(a, Layer.SteamGridDB, byteArrayOf(2), 12)
        store.save(b, Layer.SteamGridDB, byteArrayOf(3), 9)
        store.save(a, Layer.Pinned, store.read(a, Layer.SteamGridDB))
        store.save(b, Layer.Local, byteArrayOf(4))
        assertEquals(2L, store.cacheBytes())
        store.clear()
        val restored = ArtStore(folder.root)
        assertEquals(0L, restored.cacheBytes())
        assertEquals(ArtState(listOf(Layer.Pinned), 12), restored.state(a))
        assertArrayEquals(byteArrayOf(2), restored.read(a, Layer.Pinned))
        assertEquals(ArtState(listOf(Layer.Local), 9), restored.state(b))
        restored.remove(a, Layer.Pinned)
        assertNull(restored.state(a).source)
        assertEquals(12, restored.state(a).match)
    }

    @Test fun interruptedReplacementLeavesPreviousMatchAndBytes() {
        val store = ArtStore(folder.root)
        store.save("a", Layer.SteamGridDB, byteArrayOf(3), 12)
        assertThrows(IllegalArgumentException::class.java) {
            store.save("a", Layer.SteamGridDB, byteArrayOf(), 9)
        }
        assertEquals(12, store.state("a").match)
        assertArrayEquals(byteArrayOf(3), store.read("a", Layer.SteamGridDB))
    }

    @Test fun failureDuringNetworkReadDoesNotCommitPartialArt() {
        val store = ArtStore(folder.root)
        store.save("game", Layer.SteamGridDB, byteArrayOf(1), 22)
        val partial = object : java.io.InputStream() {
            var count = 0
            override fun read(): Int {
                if (count++ > 5) throw java.io.EOFException()
                return 42
            }
        }
        val api = SteamGrid("test") { _, _ -> partial.limited() }
        val cover = Cover("https://cdn2.steamgriddb.com/grid/incomplete.png", 256, 256)
        assertThrows(java.io.EOFException::class.java) {
            store.save("game", Layer.SteamGridDB, api.image(cover), 11)
        }
        assertEquals(22, store.state("game").match)
        assertArrayEquals(byteArrayOf(1), store.read("game", Layer.SteamGridDB))
    }

    @Test fun missingSearchAndInvalidImageHostNeverTriggerDownload() {
        val api = SteamGrid("test") { url, token ->
            assertNotNull(token)
            val payload = if (url.contains("/search/")) """{"data":[]}"""
                else """{"data":[{"url":"https://other.example/grid/1.png","width":256,"height":256}]}"""
            payload.toByteArray()
        }
        assertEquals("No match", assertThrows(ArtError::class.java) {
            api.resolve(null, null, "Unknown")
        }.reason)
        assertEquals("No cover available", assertThrows(ArtError::class.java) { api.covers(1) }.reason)
    }

    @Test fun timeoutRetriesOnceButRateLimitNeverRetries() {
        var attempts = 0
        val api = SteamGrid("test") { _, _ ->
            attempts++
            throw SocketTimeoutException()
        }
        assertThrows(SocketTimeoutException::class.java) { api.search("test") }
        assertEquals(2, attempts)
        attempts = 0
        val limited = SteamGrid("test") { _, _ ->
            attempts++
            throw ArtError(statusError(429))
        }
        assertThrows(ArtError::class.java) { limited.search("test") }
        assertEquals(1, attempts)
    }
}
