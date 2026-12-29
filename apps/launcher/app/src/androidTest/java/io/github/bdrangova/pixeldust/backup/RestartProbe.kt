package io.github.bdrangova.pixeldust.backup

import android.content.ContextWrapper
import androidx.test.platform.app.InstrumentationRegistry
import io.github.bdrangova.pixeldust.library.Shelves
import io.github.bdrangova.pixeldust.navigation.Appearance
import io.github.bdrangova.pixeldust.personalization.*
import io.github.bdrangova.pixeldust.sources.Source
import java.io.File
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

// Run each phase as a separate instrumentation invocation with a force-stop
// in between. Each phase uses only the explicitly named probe sandbox.
class RestartProbe {
    @Test fun restartBoundary() {
        val phase = InstrumentationRegistry.getArguments().getString("phase") ?: return
        val app = InstrumentationRegistry.getInstrumentation().targetContext
        val prefix = "restart_probe_"
        val root = File(app.noBackupFilesDir, prefix)
        val context = object : ContextWrapper(app) {
            override fun getNoBackupFilesDir() = root
            override fun getSharedPreferences(name: String, mode: Int) = app.getSharedPreferences(prefix + name, mode)
        }
        fun cleanup() {
            for (name in listOf("library", "personalization", "folder_index", "artwork")) {
                app.deleteSharedPreferences(prefix + name)
                app.deleteSharedPreferences(prefix + name + "_second")
            }
            root.deleteRecursively()
        }
        if (phase == "clean") return cleanup()
        if (phase == "stage") {
            cleanup()
            root.mkdirs()
            val old = BackupStore(context)
            old.preferences.save(Shelves(recent = listOf("old")))
            old.preferences.save(Source("tree", "Games"))
            val data = old.snapshot(Look(Appearance.Night), true, emptyList()).copy(
                history = listOf("new"), favorites = setOf("new"), reverseDetails = true,
                folders = mapOf("tree" to FolderRule("Games", "Arcade", emptySet())))
            old.prepare(data, true)
            return
        }
        val store = BackupStore(context)
        when (phase) {
            "publish" -> {
                assertEquals(listOf("old"), store.preferences.shelves().recent)
                assertFalse(store.preferences.mapping().reverseDetails)
                assertTrue(store.preferences.favorites().isEmpty())
                assertNull(store.preferences.sources().single().mapping)
                assertFalse(store.personal.contains("looks"))
                val next = store.inactiveBank()
                assertEquals(setOf("new"), next.preferences.favorites())
                assertEquals("Arcade", next.preferences.sources().single().mapping)
                assertTrue(next.library.edit().putBoolean("validated", true).commit())
                assertFalse(BackupStore(context).library.contains("validated"))
                store.activate()
            }
            "verify" -> {
                assertTrue(store.library.getBoolean("validated", false))
                assertFalse(store.inactiveBank().library.contains("validated"))
                assertEquals(listOf("new"), store.preferences.shelves().recent)
                assertTrue(store.preferences.mapping().reverseDetails)
                assertEquals(setOf("new"), store.preferences.favorites())
                assertEquals("Arcade", store.preferences.sources().single().mapping)
                assertEquals(Appearance.Night, Json.decodeFromString<Looks>(
                    store.personal.getString("looks", null)!!).current.palette)
                cleanup()
            }
            else -> error("Unknown restart phase")
        }
    }
}
