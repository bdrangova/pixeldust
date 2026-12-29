package io.github.bdrangova.pixeldust.backup

import android.content.ContextWrapper
import androidx.test.platform.app.InstrumentationRegistry
import io.github.bdrangova.pixeldust.library.*
import io.github.bdrangova.pixeldust.navigation.Appearance
import io.github.bdrangova.pixeldust.personalization.*
import io.github.bdrangova.pixeldust.sources.*
import java.io.ByteArrayOutputStream
import java.io.File
import io.github.bdrangova.pixeldust.art.*
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

class BackupProbe {
    @Test fun isolatedRestore() {
        val app = InstrumentationRegistry.getInstrumentation().targetContext
        val root = kotlin.io.path.createTempDirectory(app.cacheDir.toPath(), "backup").toFile()
        val names = mutableSetOf<String>()
        val context = object : ContextWrapper(app) {
            override fun getNoBackupFilesDir() = root
            override fun getSharedPreferences(name: String, mode: Int) =
                app.getSharedPreferences((root.name + name).also { names.add(it) }, mode)
        }
        try {
            val old = BackupStore(context)
            val source = Source("content://example/tree/games", "Games", listOf(
                GameFile(Document("doc", "private.gb", "private-uri", "mime"), "Game Boy")))
            old.preferences.save(source)
            old.preferences.save(Shelves(recent = listOf("private-history")))
            old.library.edit().putString("title-private-history", "private-title").commit()
            context.getSharedPreferences("artwork", 0).edit().putString("token", "private-token").commit()
            val plain = old.snapshot(Look(), false, emptyList())
            val bytes = ByteArrayOutputStream().also { Archive.write(it, plain) { error("No images") } }
            assertFalse(bytes.toString("UTF-8").contains("private"))
            assertEquals(listOf("private-history"), old.snapshot(Look(), true, emptyList()).history)
            val library = Library(old.preferences)
            library.update(library.shelves.copy(folders = mapOf("Game Boy" to setOf("doc"))))
            library.replace(listOf(Entry("a", "Race", Role.App), Entry("b", "Race", Role.App)))
            val art = ArtStore(File(root, "covers"))
            val targets = library.items(Section.Systems) + library.items(Section.Collections)
            assertEquals(2, targets.size)
            targets.forEach { art.save(it.id, Layer.Pinned, byteArrayOf(1)) }
            listOf("a", "b").forEach { art.save(it, Layer.Local, byteArrayOf(1)) }
            val reminders = old.snapshot(Look(), false, library.artworkEntries()).localArtwork
            assertEquals(setOf("Game Boy · System", "Game Boy · Manual", "Race · Android", "Race · Android (2)"), reminders)
            old.images.mkdirs()
            File(old.images, "wall1.img").writeText("broken")
            var opened = false
            val broken = plain.copy(look = Look(systemImages = mapOf("NES" to "wall1.img")))
            val failure = runCatching { old.export(broken) { opened = true; ByteArrayOutputStream() } }
            assertTrue(failure.isFailure)
            assertFalse(opened)
            assertFalse(root.listFiles().orEmpty().any { it.name.startsWith("export") })
            val next = plain.copy(look = Look(Appearance.Frost), reverseConfirm = true,
                favorites = setOf("game"), history = listOf("new", "private-history"),
                titles = mapOf("new" to "New title", "private-history" to "Imported title"),
                folders = mapOf(source.tree to FolderRule("Games", "Arcade", setOf("NES")),
                    "missing" to FolderRule("Missing", "SNES", emptySet())))
            old.prepare(next, false)
            // Simulate abandoning a fully staged write before publication.
            val interrupted = BackupStore(context)
            assertFalse(interrupted.preferences.mapping().reverseConfirm)
            assertTrue(interrupted.preferences.favorites().isEmpty())
            assertEquals(source, interrupted.preferences.sources().single())
            assertFalse(interrupted.personal.contains("looks"))
            interrupted.prepare(next, false)
            interrupted.activate()
            old.preferences.save(Shelves()) // Late callback from the previous Activity.
            val restored = BackupStore(context)
            assertEquals(setOf("game"), restored.preferences.favorites())
            assertTrue(restored.preferences.mapping().reverseConfirm)
            assertEquals("Arcade", restored.preferences.sources().single().files.single().system)
            assertEquals("Arcade", restored.reconnect(Source(source.tree, "Games")).mapping)
            assertEquals(listOf("private-history"), restored.preferences.shelves().recent)
            assertFalse(restored.library.contains("title-new"))
            assertEquals("private-title", restored.library.getString("title-private-history", null))
            assertEquals(next.look, Json.decodeFromString<Looks>(restored.personal.getString("looks", null)!!).current)
            restored.prepare(next.copy(favorites = emptySet(), folders = emptyMap()), true)
            restored.activate()
            val repeated = BackupStore(context)
            assertEquals("SNES", repeated.reconnect(Source("missing", "Missing")).mapping)
            assertEquals(next.history, repeated.preferences.shelves().recent)
            assertEquals("New title", repeated.library.getString("title-new", null))
            assertTrue(repeated.preferences.favorites().isEmpty())
            assertEquals("private-token", context.getSharedPreferences("artwork", 0).getString("token", null))
        } finally {
            names.forEach { app.deleteSharedPreferences(it) }
            root.deleteRecursively()
        }
    }
}
