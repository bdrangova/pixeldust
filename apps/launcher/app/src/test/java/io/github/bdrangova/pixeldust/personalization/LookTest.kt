package io.github.bdrangova.pixeldust.personalization

import io.github.bdrangova.pixeldust.navigation.Appearance
import io.github.bdrangova.pixeldust.navigation.Navigation
import io.github.bdrangova.pixeldust.library.*
import io.github.bdrangova.pixeldust.navigation.Cursor
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

class LookTest {
    private val targets = scopes("Favorites", "PC", "steam:7", "Title")

    @Test fun mostSpecificScopeWinsBeforePhysicalScreen() {
        var look = Look()
        for (target in targets) {
            look = look.set(target.slot(Screen.Both), target.key)
            assertEquals(target.key, look.wall(targets, Screen.Main))
            look = look.set(target.slot(Screen.Main), "Main " + target.key)
            assertEquals("Main " + target.key, look.wall(targets, Screen.Main))
            assertEquals(target.key, look.wall(targets, Screen.Companion))
        }
        assertEquals("Main system:PC", look.wall(scopes("Games", "PC", "steam:8", "Title"), Screen.Main))
        assertEquals("tab:Favorites", look.wall(scopes("Favorites", "Other", null, null), Screen.Companion))
        assertEquals("global", look.wall(scopes("Apps", null, null, null), Screen.Companion))
    }

    @Test fun plainOverridesAndInheritReveals() {
        val slot = targets.last().slot(Screen.Main)
        val global = Look().set(targets.first().slot(Screen.Both), "Aurora")
        val plain = global.set(slot, "Plain")
        assertEquals("Plain", plain.wall(targets, Screen.Main))
        assertEquals("Aurora", plain.wall(targets, Screen.Companion))
        assertEquals(global, plain.set(slot, null))
    }

    @Test fun stableGameIdAndPhysicalScreenSurviveRenameAndSwap() {
        val look = Look().set(targets.last().slot(Screen.Main), "Sunset")
        val renamed = scopes("Games", "Other", "steam:7", "New name")
        assertEquals("Sunset", look.wall(renamed, Screen.Main))
        assertNull(look.wall(renamed, Screen.Companion))
        val nav = Navigation(swapped = true)
        assertEquals(1, nav.pane(false, true))
        assertEquals(0, nav.browser(nav.pane(false, true)))
    }

    @Test fun draftDoesNotMutateSavedAndUndoSurvivesRestart() {
        val original = Looks(Look(Appearance.Frost))
        val draft = original.current.copy(palette = Appearance.Night, density = Density.Compact)
            .set(targets.first().slot(Screen.Both), "Aurora")
        assertTrue(original.current.walls.isEmpty())
        val applied = original.apply(draft)
        val restored = Json.decodeFromString<Looks>(Json.encodeToString(applied))
        assertEquals(draft, restored.current)
        assertEquals(original, restored.apply(draft).undo())
        assertEquals(original, original.undo())
    }

    @Test fun resetCanBeUndoneWithoutLosingOverrides() {
        val old = Look(density = Density.Spacious).set(targets.first().slot(Screen.Companion), "Sunset")
        assertEquals(old, Looks(old).apply(Look()).undo().current)
    }

    @Test fun groupedCopyUsesOpenSystemAndStableRootId() {
        val root = Entry("root", "Group", Role.Game)
        val link = SteamLink(7, "Copy", "test")
        val shelves = Shelves().group(root.id, link.id)
        val view = ViewSpec(system = GAME_NATIVE)
        val entry = shelves.browse(listOf(root, Entry(link.id, link.title, Role.Game, steam = link)), view).single()
        val cursor = Cursor(section = Section.Library, parent = Section.Systems).filter(view)
        assertEquals(listOf("global", "tab:Systems", "system:GameNative", "game:root"),
            wallpaperTargets(cursor, entry, shelves).map { it.key })
        assertEquals("system:Android", wallpaperTargets(Cursor(), entry, shelves)[2].key)
    }

    @Test fun pruneOnlyUnreferencedWallpaperFiles() {
        val first = Look().set("Main:global", "wall1.img")
        val second = first.set("Main:global", "wall-2.img")
        val history = Looks(second, first)
        val draft = second.set("Main:global", "wall3.img").set("Both:global", "Aurora")
        assertEquals(setOf("wall3.img"), history.files(draft) - history.files())
        assertEquals(setOf("wall-2.img"), history.files() - history.undo().files())
        assertEquals(setOf("wall1.img"), history.files() - history.apply(draft).files())
        assertTrue(history.files(Look().set("a", "../other")).none { '/' in it })
    }
}
