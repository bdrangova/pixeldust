package io.github.bdrangova.pixeldust

import android.app.Application
import android.os.Process
import android.os.SystemClock.uptimeMillis
import android.util.Log
import android.view.KeyEvent
import android.view.View
import io.github.bdrangova.pixeldust.backup.BackupStore
import io.github.bdrangova.pixeldust.library.Section
import io.github.bdrangova.pixeldust.library.ViewSpec
import io.github.bdrangova.pixeldust.navigation.Cursor
import io.github.bdrangova.pixeldust.sources.*
import java.io.File
import kotlin.concurrent.thread

private const val TREE = "content://test.invalid/tree/home"
private const val TAG = "PixeldustHome"

private fun documents() = List(1000) {
    val id = "probe-" + it.toString().padStart(4, '0')
    Candidate(Document(id, "Orbit $id.gb", "$TREE/$id", "application/octet-stream"))
}

class HomeProbe : Application(), HomeObserver {
    private val sample by lazy { File(filesDir, "sample").takeIf { it.exists() }?.readText()?.trim() ?: "manual" }
    private var selected: String? = null
    private var pressed: Long? = null
    @Volatile private var scanning = false

    override fun onCreate() {
        super.onCreate()
        val store = BackupStore(this)
        if (!store.library.contains("cursor0")) {
            val prefs = store.preferences
            prefs.save(Source(TREE, "Orbit", index(TREE, documents()).games, offline = true))
            val games = Cursor(Section.Games, filters = mapOf(Section.Games to ViewSpec(query = "Orbit probe-")))
            prefs.save(prefs.navigation().edit(0) { games })
            check(store.library.edit().commit())
            check(getSharedPreferences("folder_index", 0).edit().commit())
            Log.i(TAG, "$sample seeded")
        }
        if (File(filesDir, "scan").exists()) {
            thread(name = "Background index") {
                val docs = documents()
                val until = uptimeMillis() + 10000
                scanning = true
                try {
                    while (scanning && uptimeMillis() < until) check(index(TREE, docs).games.size == 1000)
                } finally {
                    scanning = false
                }
            }
        }
    }

    override fun input(event: KeyEvent) {
        if (event.action == KeyEvent.ACTION_DOWN && event.keyCode == KeyEvent.KEYCODE_DPAD_RIGHT) {
            pressed = event.eventTime
        }
    }

    override fun focused(view: View, id: String, count: Int) {
        if (count != 1000 || id == selected || !view.isHardwareAccelerated) return
        val cold = selected == null
        selected = id
        val start = if (cold) Process.getStartUptimeMillis() else pressed ?: return
        pressed = null
        val kind = if (cold) "cold" else "focus"
        view.viewTreeObserver.registerFrameCommitCallback {
            if (selected == id) {
                val elapsed = uptimeMillis() - start
                Log.i(TAG, "$sample $kind $id $elapsed scan=$scanning")
                if (!cold) scanning = false
            }
        }
        view.invalidate()
    }
}
