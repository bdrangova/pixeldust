package io.github.bdrangova.pixeldust

import android.app.Application
import android.content.pm.PackageManager
import android.util.Log
import io.github.bdrangova.pixeldust.backup.BackupStore
import io.github.bdrangova.pixeldust.navigation.Appearance
import io.github.bdrangova.pixeldust.personalization.Look
import io.github.bdrangova.pixeldust.personalization.Looks
import java.io.File
import kotlinx.serialization.json.Json

// Compiled only into the offline rehearsal package. No migration hooks in Dev or release.
class UpgradeRehearsal : Application() {
    override fun onCreate() {
        super.onCreate()
        val version = packageManager.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(0))
        val store = BackupStore(this)
        if (version.longVersionCode == 1L) {
            // Exercise the real legacy palette fallback before upgrading to structured looks.
            if (!store.library.contains("appearance")) {
                check(store.library.edit().putString("appearance", Appearance.Night.name)
                    .putBoolean("reverseDetails", true).commit())
            }
            report("baseline", store)
            return
        }
        if (store.library.getBoolean("upgradeVerified", false)) {
            report("current", store)
            return
        }
        if (!store.library.contains("appearance") || File(noBackupFilesDir, "active-bank").exists()) {
            report("unprepared", store)
            return
        }

        val looks = looks(store)
        val snapshot = store.snapshot(looks.current, true, emptyList())
        val nav = store.preferences.navigation()
        store.prepare(snapshot, true)
        // A local upgrade also retains cursor positions and Undo, unlike a portable restore.
        val next = store.inactiveBank()
        next.preferences.save(nav)
        check(next.library.edit().commit())
        check(next.personal.edit().putString("looks", Json.encodeToString(looks)).commit())

        // Stop at a deterministic boundary on the first attempt. Let the tester
        // force-stop the process while the old bank is still serving the UI.
        if (File(noBackupFilesDir, "staged").createNewFile()) {
            report("staged", store)
            return
        }
        // A retry has just rebuilt the inactive bank from the latest edits.
        // Publish the proof with the data, so a kill after activate needs no repair.
        if (looks(next) != looks || next.snapshot(looks.current, true, emptyList()) != snapshot ||
            next.preferences.navigation() != nav || next.preferences.sources() != store.preferences.sources()) {
            report("rejected", store)
            return
        }
        check(next.library.edit().putBoolean("upgradeVerified", true).commit())
        Log.i("PixeldustUpgrade", "validated")
        store.activate()
        report("recovered", BackupStore(this))
    }

    private fun looks(store: BackupStore) = store.personal.getString("looks", null)
        ?.let { Json.decodeFromString<Looks>(it) } ?: Looks(Look(store.preferences.appearance()))

    private fun report(stage: String, store: BackupStore) {
        val prefs = store.preferences
        val grants = contentResolver.persistedUriPermissions.filter { it.isReadPermission }.map { it.uri.toString() }
        Log.i("PixeldustUpgrade", "$stage favorites=${prefs.favorites().size} history=${prefs.shelves().recent.size}" +
            " folders=${prefs.sources().size} granted=${prefs.sources().count { it.tree in grants }}" +
            " palette=${looks(store).current.palette} structured=${store.personal.contains("looks")}" +
            " reversed=${prefs.mapping().reverseDetails}")
    }
}
