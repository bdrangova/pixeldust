package io.github.bdrangova.pixeldust.art

import java.net.SocketTimeoutException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test

class ReviewTest {
    @Test fun malformedCdnPathIsSkippedBeforeRequest() {
        val api = SteamGrid("test") { url, token ->
            if (token != null) {
                val list = listOf("bad%zz.png", "ok.png").joinToString(",") {
                    """{"width":512,"height":512,"url":"https://cdn2.steamgriddb.com/grid/$it"}"""
                }
                """{"data":[$list]}""".toByteArray()
            } else {
                assertTrue(url.endsWith("/ok.png"))
                byteArrayOf(1)
            }
        }
        assertArrayEquals(byteArrayOf(1), api.firstUsable(9, ArtFormat.Square) { it })
    }

    @Test fun failedFirstTitleDoesNotStarveFollowingGames() {
        val attempts = mutableListOf<String>()
        val api = SteamGrid("test") { url, token ->
            if (token == null) {
                val name = url.substringAfterLast('/')
                attempts += name
                byteArrayOf(if (name == "2-1") 1 else 0)
            } else {
                val id = url.substringAfter("/game/").substringBefore('?')
                val grids = (0..4).joinToString(",") {
                    """{"width":512,"height":512,"url":"https://cdn2.steamgriddb.com/grid/$id-$it"}"""
                }
                """{"data":[$grids]}""".toByteArray()
            }
        }
        fun fetch(id: Int) = api.firstUsable(id, ArtFormat.Square) {
            if (it.single() == 0.toByte()) throw BadImage("Invalid data")
            it
        }
        assertEquals("No cover available", assertThrows(ArtError::class.java) { fetch(1) }.reason)
        assertArrayEquals(byteArrayOf(1), fetch(2))
        assertEquals(listOf("1-0", "1-1", "1-2", "2-0", "2-1"), attempts)
    }

    @Test fun doNotFanOutWhenTheNetworkOrServiceFails() {
        for (error in listOf(SocketTimeoutException(), ArtError(statusError(429)))) {
            var attempts = 0
            val api = SteamGrid("test") { _, token ->
                if (token == null) {
                    attempts++
                    throw error
                }
                val item = """{"width":512,"height":512,"url":"https://cdn2.steamgriddb.com/grid/1"}"""
                """{"data":[$item,$item,$item]}""".toByteArray()
            }
            assertThrows(error.javaClass) { api.firstUsable(9, ArtFormat.Square) { it } }
            assertEquals(if (error is SocketTimeoutException) 2 else 1, attempts)
        }
    }

    @Test fun committedChangeFinishesAndRefreshesAfterLeaving() = runBlocking {
        val disk = ArtDisk()
        val writes = mutableListOf<String>()
        val started = CompletableDeferred<Unit>()
        val finish = CountDownLatch(1)
        val first = launch {
            disk.write {
                started.complete(Unit)
                check(finish.await(5, TimeUnit.SECONDS))
                writes.add("clear")
            }
        }
        started.await()
        first.cancel()
        val second = launch(start = CoroutineStart.UNDISPATCHED) { disk.write { writes.add("save") } }
        finish.countDown()
        joinAll(first, second)
        assertEquals(listOf("clear", "save"), writes)
        assertEquals(2, disk.revision)
    }

    @Test fun measurementsAreOffThreadAndInvalidatedEvenOnPartialFailure() = runBlocking {
        val disk = ArtDisk()
        val caller = Thread.currentThread()
        var calls = 0
        suspend fun measure() = disk.cacheBytes {
            assertNotSame(caller, Thread.currentThread())
            (++calls).toLong()
        }
        assertEquals(1L, measure())
        assertEquals(1L, measure())
        try {
            disk.write { throw java.io.IOException() }
            fail("Expected write failure")
        } catch (_: java.io.IOException) {
            assertEquals(1, disk.revision)
        }
        assertEquals(2L, measure())
    }
}
