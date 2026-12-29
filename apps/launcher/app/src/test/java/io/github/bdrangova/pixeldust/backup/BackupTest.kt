package io.github.bdrangova.pixeldust.backup

import io.github.bdrangova.pixeldust.art.ArtFormat
import io.github.bdrangova.pixeldust.launch.*
import io.github.bdrangova.pixeldust.library.*
import io.github.bdrangova.pixeldust.navigation.Mode
import io.github.bdrangova.pixeldust.personalization.*
import java.io.ByteArrayOutputStream
import org.junit.Assert.*
import org.junit.Test

class BackupTest {
    private val sample = Backup(Mode.Independent, true, true, false, ArtFormat.Icon,
        Look(walls = mapOf("Both:global" to "theme1.img"), systemImages = mapOf("NES" to "theme1.img")),
        Shelves(folders = mapOf("Racing" to setOf("one")), parents = mapOf("two" to "one")),
        Choices(systems = mapOf("NES" to Runner("app/Main@signature", "Runner"))),
        setOf("one"), mapOf("one" to Role.Game), mapOf("one" to "Race"), emptyMap(), null, setOf("Race"))

    private fun encode(data: Backup = sample) = ByteArrayOutputStream().also {
        Archive.write(it, data) { byteArrayOf(1, 2, 3) }
    }.toByteArray()

    @Test fun equalCountsCanHideChanges() {
        val changes = sample.changesFrom(sample.copy(favorites = setOf("two"), choices = Choices()))
        assertEquals("+1 / −1", changes["Favorites"])
        assertEquals("Replace", changes["Runners and profiles"])
        assertEquals("Same", changes["Collections"])
    }

    @Test fun previewReportsPreferencesEvenWhenHistoryIsDeclined() {
        val old = sample.copy(format = ArtFormat.Square, shelves = sample.shelves.copy(
            tracking = false, hidden = setOf("one"), exclusive = mapOf("NES" to "tree"),
            catalogs = mapOf("app" to "NES"), previousRoles = mapOf("app" to Role.Utility)))
        val changes = sample.changesFrom(old)
        assertEquals("Off → On", changes["Remember opened items"])
        for (row in listOf("Hidden items", "Exclusive folders", "Catalog actions", "Role undo", "Preferred artwork")) {
            assertEquals(row, "Replace", changes[row])
        }
    }

    @Test fun decliningHistoryDropsOnlyTitlesWithoutAnotherReference() {
        val backup = sample.copy(history = listOf("one", "two", "three"),
            titles = mapOf("one" to "Favorite", "two" to "Grouped", "three" to "Private", "extra" to "Unknown"))
        assertEquals(setOf("one", "two"), backup.titlesForRestore(false).keys)
        assertEquals(setOf("one", "two", "three"), backup.titlesForRestore(true).keys)
    }

    @Test fun personalTabNamesCanUseJoinedEmoji() {
        val label = "Play 👩‍💻"
        val data = sample.copy(look = Look(layout = Layout(labels = mapOf(Section.Apps to label))))
        assertEquals(data, Archive.read(encode(data).inputStream()) { error("Unexpected image") })
        assertThrows(IllegalArgumentException::class.java) {
            Theme(1, "Public", "Tester", 1, look = data.look).validate()
        }
    }

    @Test fun sharesOneImageUnderFreshName() {
        var calls = 0
        val data = Archive.read(encode().inputStream()) {
            calls++
            assertArrayEquals(byteArrayOf(1, 2, 3), it)
            "wall9.img"
        }
        assertEquals(1, calls)
        assertEquals(sample.renamed(mapOf("theme1.img" to "wall9.img")), data)
    }

    @Test fun futureVersionStopsBeforeExtraction() {
        val future = encode().apply { this[7] = 2 }
        assertThrows(UnsupportedBackup::class.java) {
            Archive.read(future.inputStream()) { error("Unexpected extraction") }
        }
        assertEquals(2, future[7].toInt())
    }

    @Test fun rejectsTruncationCorruptionTrailingBytesAndOversize() {
        val bytes = encode()
        for (bad in listOf(bytes.copyOf(10), bytes.copyOf(bytes.size - 1), bytes + 0.toByte(),
            bytes.clone().apply { this[size - 9] = 9 }, bytes.clone().apply { this[8] = 127 })) {
            assertThrows(Exception::class.java) { Archive.read(bad.inputStream()) { "wall9.img" } }
        }
    }

    @Test fun rejectsUnsafePathsLayoutsNestedGroupsAndHiddenHistory() {
        for (bad in listOf(sample.copy(look = Look(systemImages = mapOf("NES" to "../secret"))),
            sample.copy(look = Look(layout = Layout(columns = -1))),
            sample.copy(shelves = Shelves(parents = mapOf("a" to "b", "b" to "a"))),
            sample.copy(shelves = Shelves(recent = listOf("secret"))))) {
            assertThrows(IllegalArgumentException::class.java) { encode(bad) }
        }
    }
}
