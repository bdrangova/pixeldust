package io.github.bdrangova.pixeldust.personalization

import io.github.bdrangova.pixeldust.art.ArtState
import io.github.bdrangova.pixeldust.art.Layer
import io.github.bdrangova.pixeldust.library.*
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

class StylingTest {
    @Test fun oldPreferenceAndUndoRestoreTheStandardControls() {
        val history = Json.decodeFromString<Looks>("""{"current":{"density":"Compact"}}""")
        assertEquals(Styling(), history.current.styling)
        val style = Styling(Lettering.Mono, FocusStyle.Square, Insets.Wide, HeaderStyle.Minimal,
            Opacity.Glass, Frame.Console, ButtonArt.Keycap, Shortcut.Search, details = false, hints = false)
        val saved = history.apply(history.current.copy(styling = style))
        val restored = Json.decodeFromString<Looks>(Json.encodeToString(saved))
        assertEquals(saved, restored)
        assertEquals(history, restored.undo())
    }

    @Test fun directoriesAlwaysRetainExactlyOneDetailsButton() {
        for (shortcut in Shortcut.entries) {
            val style = Styling(shortcut = shortcut)
            assertEquals(listOf(shortcut), style.shortcuts(directory = false))
            assertEquals(listOf(Shortcut.Details, shortcut).distinct(), style.shortcuts(directory = true))
        }
    }

    @Test fun previewReportsAllThreeFooterChoices() {
        val style = Styling(shortcut = Shortcut.Search, details = false, hints = true)
        assertEquals("Search shortcut · Summary off · Hints on", style.footerSummary)
    }

    @Test fun pinWinsThenUnpinRevealsSystemImageAndDefaultRestoresLocal() {
        val pinned = ArtState(listOf(Layer.Pinned, Layer.Local), null)
        val unpinned = ArtState(listOf(Layer.Local), null)
        assertEquals("Pinned", pinned.resolve({ error("Hidden image read") }) { it.name })
        assertEquals("System", unpinned.resolve({ "System" }) { error("Hidden cover read") })
        assertEquals("Local", unpinned.resolve({ null }) { it.name })
        assertEquals("System", pinned.resolve({ "System" }) { null })
    }

    @Test fun onlyLocalNavigationShortcutsAreAccepted() {
        assertEquals(setOf("Details", "Search", "Settings"), Shortcut.entries.map { it.name }.toSet())
        assertThrows(SerializationException::class.java) {
            Json.decodeFromString<Styling>("""{"shortcut":"Launch"}""")
        }
        assertEquals("B  Open", Styling().label("B", "Open"))
        assertEquals("Open", Styling(hints = false).label("B", "Open"))
    }

    @Test fun systemFilterDoesNotTurnASmartCollectionIntoASystemCard() {
        val look = Look().systemImage("PC", "wall1.img")
        val filter = ViewSpec(system = "PC")
        fun card(kind: String) = Entry(kind, "PC", Role.System, directory = Directory(kind, filter, 3))
        assertEquals("wall1.img", look.imageFor(card("System")))
        assertNull(look.imageFor(card("Smart")))
    }

    @Test fun systemImagesSurvivePreviewAndUndoWithoutChangingWallpapers() {
        val original = Look().set("Both:system:PC", "wall1.img").systemImage("PC", "wall2.img")
        val edited = original.systemImage("PC", "wall3.img")
        val history = Looks(original)
        val files = setOf("wall1.img", "wall2.img", "wall3.img")
        assertEquals(files, history.files(edited))
        assertEquals(files, history.apply(edited).files())
        assertEquals(original, history.apply(edited).undo().current)
        val cleared = edited.systemImage("PC", null)
        assertEquals(original.walls, cleared.walls)
        assertEquals(setOf("wall1.img"), Looks(cleared).files())
    }
}
