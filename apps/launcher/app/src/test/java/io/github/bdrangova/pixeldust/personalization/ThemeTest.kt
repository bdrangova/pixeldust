package io.github.bdrangova.pixeldust.personalization

import io.github.bdrangova.pixeldust.library.Section
import io.github.bdrangova.pixeldust.navigation.Appearance
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ThemeTest {
    @get:Rule val cache = TemporaryFolder()
    private val minimal = Theme(1, "Paper", "Tester", 1, look = Look(palette = Appearance.Frost))
    private val image = "assets/sky.png"
    private fun header(width: Int, height: Int, depth: Int = 8) = java.nio.ByteBuffer.allocate(33)
        .put(byteArrayOf(-119, 80, 78, 71, 13, 10, 26, 10)).putInt(13).putInt(0x49484452)
        .putInt(width).putInt(height).put(depth.toByte()).array()
    private val signature = header(1, 1)

    private val rich = minimal.copy(optional = listOf("motion"), required = listOf("grid"),
        look = Look(walls = mapOf("Both:global" to image, "Main:tab:Apps" to image)))
    private var staged = 0

    private fun read(
        theme: Theme = minimal,
        assets: Map<String, ByteArray> = emptyMap(),
        json: String = Json.encodeToString(theme),
    ): Theme {
        val output = ByteArrayOutputStream()
        ZipOutputStream(output).use { zip ->
            (assets + ("theme.json" to json.toByteArray())).forEach { (name, data) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(data)
                zip.closeEntry()
            }
        }
        try {
            return readTheme(output.toByteArray().inputStream(), cache.root) { "theme${++staged}.img" }
        } finally {
            assertEquals(0, cache.root.listFiles()!!.size)
        }
    }

    @Test fun studioLimitsMatchImporter() {
        val expected = Json.decodeFromString<Map<String, Int>>(
            java.io.File("../../../packages/theme-contract/limits.json").readText())
        with(ThemeLimits) {
            assertEquals(expected, mapOf("archiveBytes" to archiveBytes, "expandedBytes" to expandedBytes,
                "manifestBytes" to manifestBytes, "imageBytes" to imageBytes, "images" to images,
                "sourceEdge" to sourceEdge, "sourcePixels" to sourcePixels, "renderEdge" to renderEdge,
                "decodedBytes" to decodedBytes))
        }
    }

    @Test fun chargesTargetPixelsAndHigherPrecisionBeforeDecode() {
        assertEquals(1920L * 1280 * 4, ThemeLimits.cost(header(6000, 4000)))
        assertEquals(1920L * 8, ThemeLimits.cost(header(1, 8192, 16)))
        assertThrows(ThemeError::class.java) { ThemeLimits.cost(header(8193, 1)) }
        assertThrows(ThemeError::class.java) { ThemeLimits.cost(header(6000, 4001)) }
        assertThrows(IllegalArgumentException::class.java) { ThemeLimits.cost(header(-1, 1)) }
    }

    @Test fun stopsBeforeStagingTheFirstOverBudgetPath() {
        val walls = mapOf("Main:global" to image, "Both:global" to image,
            "Companion:global" to "assets/b.png", "Both:tab:Apps" to "assets/c.png")
        val theme = minimal.copy(look = Look(walls = walls))
        val assets = walls.values.associateWith { header(1920, 1920) }
        val error = assertThrows(ThemeError::class.java) { read(theme, assets) }
        assertTrue(error.message!!.contains("32 MiB"))
        assertEquals(2, staged)
    }

    @Test fun checksCombinedEntrySizesBeforeStaging() {
        val walls = mapOf("Main:global" to image, "Companion:global" to "assets/b.png",
            "Both:tab:Apps" to "assets/c.png")
        val data = signature.copyOf(ThemeLimits.imageBytes)
        assertThrows(IllegalArgumentException::class.java) {
            read(minimal.copy(look = Look(walls = walls)), walls.values.associateWith { data })
        }
        assertEquals(0, staged)
    }

    @Test fun minimalAndRichUsePrivateNamesAndStageSharedImagesOnce() {
        assertEquals(minimal, read())
        val imported = read(rich, mapOf(image to signature))
        assertEquals(listOf("motion"), imported.fallback)
        assertEquals(1, staged)
        val before = Looks(Look(walls = mapOf("Both:global" to "wall1.img")))
        val saved = before.apply(imported.look)
        assertEquals(setOf("wall1.img", "theme1.img"), saved.files())
        assertEquals(before, Json.decodeFromString<Looks>(Json.encodeToString(saved)).undo())
    }

    @Test fun keepOverridesPreservesLocalScopesAndUsesThemeDefaultsElsewhere() {
        val owner = Look(density = Density.Spacious, styling = Styling(frame = Frame.Console),
            walls = mapOf("Both:game:local" to "wall2.img"), systemImages = mapOf("Nintendo" to "wall3.img"))
        assertEquals(owner.copy(palette = Appearance.Frost), minimal.look.keepOverrides(owner))
    }

    @Test fun blocksUnsafeMembersUnreferencedFilesAndMissingOrWrongImages() {
        for (path in listOf("../x.png", "/x.png", "assets\\x.png", "script.js", image)) {
            assertThrows(Exception::class.java) { read(minimal, mapOf(path to signature)) }
        }
        assertThrows(Exception::class.java) { read(rich) }
        assertThrows(Exception::class.java) { read(rich, mapOf(image to "text".toByteArray())) }
        for (path in listOf("../x.png", "wall1.img", "https://example.org/a.png")) {
            assertThrows(Exception::class.java) { read(minimal.copy(look = Look(walls = mapOf("Main:global" to path)))) }
        }
        assertEquals(0, staged)
    }

    @Test fun rejectsUnknownActionsScriptsAndLibraryFields() {
        for (field in listOf(""""styling":{"shortcut":"Launch"}""", """"script":"noop"""", """"roles":{}""")) {
            assertThrows(Exception::class.java) {
                read(json = """{"name":"A","author":"B","version":1,"revision":1,"look":{$field}}""")
            }
        }
    }

    @Test fun refusesIncompatibleVersionsAndFeaturesBeforeStaging() {
        assertThrows(ThemeError::class.java) { read(minimal.copy(version = 2)) }
        assertThrows(ThemeError::class.java) { read(rich.copy(required = listOf("motion"))) }
        assertEquals(0, staged)
    }

    @Test fun rejectsUnreachableTabsAndUnsafeDimensions() {
        for (layout in listOf(Layout(order = emptyList()), Layout(hidden = Section.tabs.toSet()),
            Layout(order = Section.tabs.reversed() + Section.Apps), Layout(columns = 1),
            Layout(width = -1), Layout(height = Int.MAX_VALUE), Layout(gap = -4))) {
            assertThrows(IllegalArgumentException::class.java) { read(minimal.copy(look = Look(layout = layout))) }
        }
    }

    @Test fun enforcesExpandedSizeAndManifestBounds() {
        assertThrows(IllegalArgumentException::class.java) { read(json = " ".repeat(32769)) }
        assertThrows(IllegalArgumentException::class.java) { read(rich, mapOf(image to ByteArray(8388609))) }
        assertEquals(0, staged)
    }

    @Test fun brokenSharedImageDropsOnlyAffectedSlotsInBothSnapshots() {
        val original = Look(
            walls = mapOf("Both:global" to "theme1.img", "Main:tab:Apps" to "theme1.img",
                "Both:game:local" to "wall2.img", "Companion:global" to "Sunset"),
            systemImages = mapOf("Local" to "wall3.img"),
        )
        val edited = original.copy(palette = Appearance.Frost)
        val fixed = Looks(edited, original).recoverImage("theme1.img")
        val expected = original.copy(walls = mapOf("Both:game:local" to "wall2.img", "Companion:global" to "Sunset"))
        assertEquals(Looks(expected.copy(palette = Appearance.Frost), expected), fixed)
        assertEquals(setOf("wall2.img", "wall3.img"), fixed.files())
        assertEquals(Looks(expected), Looks(original).recoverImage("theme1.img"))
        assertEquals(Looks(expected), Looks(original, expected).recoverImage("theme1.img"))
        assertEquals(fixed, fixed.recoverImage("theme1.img"))
    }

    @Test fun ownerBothBeatsSpecificThemeScreensAtTheSameScopeOnly() {
        val twilight = Look(walls = mapOf("Both:global" to "theme1.img", "Companion:global" to "Sunset",
            "Main:tab:Apps" to "Plain"))
        val owner = Look(walls = mapOf("Both:global" to "Aurora"))
        val merged = twilight.keepOverrides(owner)
        val global = listOf(Scope("global", "Everywhere"))
        assertEquals("Aurora", merged.wall(global, Screen.Companion))
        assertEquals("Aurora", merged.wall(global, Screen.Main))
        assertEquals("Plain", merged.wall(global + Scope("tab:Apps", "Apps"), Screen.Main))
        assertEquals("Plain", twilight.keepOverrides(owner.set("Companion:global", "Plain")).wall(global, Screen.Companion))
        assertTrue(Looks(merged).files().isEmpty())
    }

    @Test fun listsOptionalFallbacksAndCountsOverflow() {
        assertEquals("", minimal.fallbackNotice)
        val theme = rich.copy(optional = listOf("motion", "grid", "audio", "motion"))
        assertEquals("Using fallback for motion, audio. ", theme.fallbackNotice)
        assertEquals("Using fallback for a, b, c and 2 more. ",
            rich.copy(optional = listOf("a", "b", "c", "d", "e")).fallbackNotice)
    }
}
