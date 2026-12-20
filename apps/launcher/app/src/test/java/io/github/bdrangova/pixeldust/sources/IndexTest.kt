package io.github.bdrangova.pixeldust.sources

import org.junit.Assert.*
import org.junit.Test

class IndexTest {
    private fun file(path: String, vararg refs: String) =
        Candidate(Document(path, path, "uri/$path", "test"), refs.toList())

    @Test fun incompleteOrInvalidGdiCannotBeLaunched() {
        val first = "1 0 4 2352 track01.bin 0"
        assertEquals(listOf("track01.bin"), references("gdi", listOf("1", first)))
        assertTrue(references("gdi", listOf("2", first)).isEmpty())
        assertTrue(references("gdi", listOf("2", first, "2 damaged")).isEmpty())
        assertTrue(index("root", listOf(file("disc.gdi"))).games.single().missing.isNotEmpty())
    }

    @Test fun changedPlaylistOrNestedCueRequiresNewPreview() {
        val files = listOf(file("set.m3u","a.cue"),file("a.cue","a.bin"),file("a.bin"))
        val accepted = index("root", files).games.single()
        assertTrue(accepted.matches(files))
        assertFalse(accepted.matches(files.map { if (it.doc.ext == "cue") file("a.cue","b.bin") else it }))
        assertFalse(accepted.matches(files.map { if (it.doc.ext == "m3u") file("set.m3u","b.cue") else it }))
    }

    @Test fun playlistOwnsDiscsAndTracksWithinItsFolder() {
        val scan = index("root", listOf(file("x/set.m3u","a.cue","b.chd"),
            file("x/a.cue","A B.bin"), file("x/A B.bin"), file("x/b.chd"),
            file("y/b.chd"), file("notes.txt")))
        assertEquals(listOf("x/set.m3u", "y/b.chd"), scan.games.map { it.main.path })
        assertEquals(3, scan.games.first().companions.size)
        assertEquals(listOf("notes.txt"), scan.unsupported)
        assertEquals(listOf("A B.bin"), references("cue",listOf(" FILE \"A B.bin\" BINARY")))
    }

    @Test fun missingTracksDoNotResolveByDisplayNameElsewhere() {
        val scan = index("root", listOf(file("x/a.cue","audio.bin"),file("y/audio.bin")))
        assertEquals(listOf("audio.bin"), scan.games.single().missing)
    }

    @Test fun disconnectAndEmptyScanRetainRecordsAndReconnectWithoutDuplicates() {
        val scan = index("root", listOf(file("game.gba")))
        val before = Source("root", "SD").accept(scan)
        val offline = before.copy(offline = true)
        val empty = offline.accept(index("root", emptyList()))
        assertFalse(empty.files.single().present)
        assertEquals(before, empty.accept(scan))
    }

    @Test(expected = IllegalArgumentException::class)
    fun noCrossSourceReconciliation() {
        Source("main", "Games").accept(index("other", emptyList()))
    }

    @Test fun playlistCannotGrantUnrelatedDocuments() {
        val scan = index("root", listOf(file("set.m3u","private.txt"),file("private.txt")))
        assertTrue(scan.games.single().companions.isEmpty())
        assertEquals(listOf("private.txt"), scan.games.single().missing)
    }
}
