package io.github.bdrangova.pixeldust.navigation

import org.junit.Assert.assertEquals
import org.junit.Test

class DisplayInfoTest {
    private val primary = DisplayInfo(7, 1920, 1080)
    private val extra = DisplayInfo(2, 1240, 1080)

    @Test fun primaryComesFirstEvenWithALargerId() {
        assertEquals(listOf(primary, extra), listOf(extra, primary).primaryFirst(7))
    }

    @Test fun noPhantomScreensDuringDisconnect() {
        assertEquals(listOf(primary), listOf(primary).primaryFirst(7))
        assertEquals(listOf(extra), listOf(extra).primaryFirst(7))
        assertEquals(emptyList<DisplayInfo>(), emptyList<DisplayInfo>().primaryFirst(7))
    }
}
