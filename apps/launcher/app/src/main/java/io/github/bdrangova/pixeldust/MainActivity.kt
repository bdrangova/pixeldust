package io.github.bdrangova.pixeldust

import android.app.Presentation
import android.app.role.RoleManager
import android.content.*
import android.content.pm.PackageManager
import android.hardware.display.DisplayManager
import android.os.Bundle
import android.provider.Settings
import android.view.*
import android.widget.FrameLayout
import androidx.activity.*
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import io.github.bdrangova.pixeldust.launch.RunnerController
import io.github.bdrangova.pixeldust.launch.target
import io.github.bdrangova.pixeldust.launch.gameNativeTarget
import io.github.bdrangova.pixeldust.library.Catalog
import io.github.bdrangova.pixeldust.library.Entry
import io.github.bdrangova.pixeldust.navigation.Controls
import io.github.bdrangova.pixeldust.navigation.Session
import io.github.bdrangova.pixeldust.sources.FolderController
import io.github.bdrangova.pixeldust.backup.*
import io.github.bdrangova.pixeldust.ui.Launcher
import kotlinx.coroutines.*
import java.lang.ref.WeakReference

// Only the isolated performance build supplies an observer.
internal interface HomeObserver {
    fun input(event: KeyEvent)
    fun focused(view: View, id: String, count: Int)
}

class MainActivity : ComponentActivity(), DisplayManager.DisplayListener {
    private companion object {
        var current = WeakReference<MainActivity>(null)
    }

    private val manager by lazy { getSystemService(DisplayManager::class.java) }
    private var companionWindow: Presentation? = null
    private lateinit var session: Session
    private lateinit var folders: FolderController
    private lateinit var runners: RunnerController
    private lateinit var controls: Controls
    private val catalog by lazy { Catalog(applicationContext) }
    private var scan: Job? = null
    private var timeout: Job? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Android can create a separate Home task while the original launcher
        // is stopped under the role picker. Retire only our previous activity
        // so Back from that picker cannot revive a second, stale library.
        val previous = current.get()
        current = WeakReference(this)
        if (previous != null && previous.taskId != taskId && !previous.isDestroyed) {
            previous.finish()
        }
        enableEdgeToEdge()
        val store = BackupStore(this)
        session = Session(store.preferences,
            ::settings, ::chooseHome, ::open) { moveTaskToBack(true) }
        session.menus.prompt = { title, value, submit ->
            val input = android.widget.EditText(this).apply {
                setSingleLine()
                setText(value)
                selectAll()
            }
            android.app.AlertDialog.Builder(this).setTitle(title).setView(input)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(android.R.string.ok) { _, _ -> submit(input.text.toString()) }.show()
            input.requestFocus()
        }
        session.artwork = io.github.bdrangova.pixeldust.art.Artwork(
            this, session, store.library, savedInstanceState?.getString("artTarget"), savedInstanceState?.getBoolean("artBatch") == true,
        )
        session.personal = io.github.bdrangova.pixeldust.personalization.Personalization(this, session, savedInstanceState, store.personal)
        folders = FolderController(this, session, store::reconnect)
        session.backups = BackupMenus(this, session, store, savedInstanceState)
        runners = RunnerController(this, session) { companionWindow?.display }
        session.menus.runner = runners::choose
        session.menus.emulators = runners::emulators
        session.menus.sources = folders::folders
        controls = Controls(session)
        onBackPressedDispatcher.addCallback(this) { session.back() }
        setContentView(content(window, secondary = false))
    }

    private fun settings() = launchSettings(Settings.ACTION_SETTINGS)

    private val homeAlias by lazy {
        ComponentName(packageName, "${MainActivity::class.java.packageName}.Home")
    }

    private fun chooseHome() {
        // Android alone makes the choice. The alias is disabled in the manifest.
        packageManager.setComponentEnabledSetting(
            homeAlias, PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP,
        )
        launchSettings(Settings.ACTION_HOME_SETTINGS)
    }

    private fun hideUnusedHomeEntry() {
        if (packageManager.getComponentEnabledSetting(homeAlias) !=
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED) return
        val roles = getSystemService(RoleManager::class.java)
        if (!roles.isRoleAvailable(RoleManager.ROLE_HOME) || roles.isRoleHeld(RoleManager.ROLE_HOME)) return
        packageManager.setComponentEnabledSetting(
            homeAlias, PackageManager.COMPONENT_ENABLED_STATE_DEFAULT, PackageManager.DONT_KILL_APP,
        )
    }

    private fun launchSettings(action: String) {
        try {
            startActivity(Intent(action))
        } catch (_: ActivityNotFoundException) {
            hideUnusedHomeEntry()
            session.fail("Android settings are unavailable on this device.")
        } catch (_: SecurityException) {
            hideUnusedHomeEntry()
            session.fail("Android blocked access to these settings.")
        }
    }

    private fun open(entry: Entry) {
        fun rejected(reason: String) {
            session.fail(reason, entry)
        }
        fun watchReturn() {
            session.dispatched()
            timeout = lifecycleScope.launch {
                delay(4000)
                rejected("Android did not switch to the app. Check the target display, then retry.")
            }
        }
        if (entry.file != null) return runners.launch(entry, ::watchReturn)
        try {
            val intent = if (entry.steam != null) packageManager.gameNativeTarget(entry.steam)
                else packageManager.target(entry)
            if (intent == null) {
                rejected(if (entry.steam != null) "GameNative changed or cannot open this title. Check Settings → GameNative."
                    else "This entry is unavailable or has changed. Reinstall the original app, then retry.")
                return
            }
            startActivity(intent)
            watchReturn()
        } catch (_: ActivityNotFoundException) {
            rejected("The app was removed. Reinstall it, then retry.")
        } catch (_: SecurityException) {
            rejected("Android blocked this entry. Check its permissions, then retry.")
        }
    }

    // Keep platform focus on the input host, even during taps. Otherwise Android
    // uses the first D-pad event to leave touch mode and focus a random control.
    // The logical cursor handles keys, while Compose still receives touch and semantics.
    private fun content(host: Window, secondary: Boolean): View {
        val root = object : FrameLayout(host.context) {
            init {
                isFocusableInTouchMode = true
                defaultFocusHighlightEnabled = false
                descendantFocusability = FOCUS_BLOCK_DESCENDANTS
            }

            override fun onAttachedToWindow() {
                super.onAttachedToWindow()
                requestFocus()
            }

            override fun dispatchKeyEvent(event: KeyEvent): Boolean {
                (application as? HomeObserver)?.input(event)
                return controls.handle(event) || super.dispatchKeyEvent(event)
            }

            override fun dispatchTouchEvent(event: MotionEvent) =
                session.launching || super.dispatchTouchEvent(event)
        }
        root.addView(ComposeView(host.context).apply {
            setContent { Launcher(session, host, secondary, catalog) }
        })
        return root
    }

    private val packages = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == Intent.ACTION_PACKAGE_REMOVED && intent.getBooleanExtra(Intent.EXTRA_REPLACING, false)) return
            refreshCatalog()
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        session.personal?.saveState(outState)
        session.backups?.saveState(outState)
        outState.putString("artTarget", session.artwork?.picking)
        outState.putBoolean("artBatch", session.artwork?.reviewingBatch == true)
        super.onSaveInstanceState(outState)
    }

    override fun onStart() {
        super.onStart()
        registerReceiver(packages, IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_CHANGED)
            addDataScheme("package")
        }, RECEIVER_NOT_EXPORTED)
        manager.registerDisplayListener(this, null)
        syncDisplays()
        session.personal?.restoreEditor()
    }

    override fun onResume() {
        super.onResume()
        hideUnusedHomeEntry()
        session.resumed()
        refreshCatalog()
    }

    private fun refreshCatalog() {
        scan?.cancel()
        scan = lifecycleScope.launch {
            val entries = withContext(Dispatchers.IO) { catalog.scan() }
            session.replace(entries)
            session.artwork?.deliverImage()
            session.backups?.deliverExport()
            if (!session.launching) runners.refresh()
            folders.checkAccess()
        }
    }

    override fun onPause() {
        timeout?.cancel()
        session.paused()
        super.onPause()
    }

    override fun onStop() {
        unregisterReceiver(packages)
        manager.unregisterDisplayListener(this)
        companionWindow?.dismiss()
        companionWindow = null
        super.onStop()
    }

    override fun onDisplayAdded(id: Int) = syncDisplays()
    override fun onDisplayRemoved(id: Int) = syncDisplays()
    override fun onDisplayChanged(id: Int) = syncDisplays()

    private fun syncDisplays() {
        val target = manager.getDisplays(DisplayManager.DISPLAY_CATEGORY_PRESENTATION).firstOrNull {
            it.displayId != display?.displayId && it.isValid && it.state != Display.STATE_OFF
        }
        if (target != null && companionWindow?.display?.displayId == target.displayId &&
            companionWindow?.isShowing == true) return
        companionWindow?.dismiss()
        companionWindow = null
        if (target != null) {
            try {
                companionWindow = CompanionWindow(target).also { it.show() }
            } catch (_: WindowManager.InvalidDisplayException) {
                // A panel can disappear between enumeration and window creation.
            }
        }
        session.displays(companionWindow != null)
    }

    private inner class CompanionWindow(target: Display) :
        Presentation(this@MainActivity, target, android.R.style.Theme_Material_NoActionBar) {
        override fun onCreate(savedInstanceState: Bundle?) {
            super.onCreate(savedInstanceState)
            val activity = this@MainActivity
            window!!.decorView.apply {
                setViewTreeLifecycleOwner(activity)
                setViewTreeViewModelStoreOwner(activity)
                setViewTreeSavedStateRegistryOwner(activity)
            }
            setContentView(content(window!!, secondary = true))
            setCancelable(false)
            onBackInvokedDispatcher.registerOnBackInvokedCallback(
                android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT, session::back,
            )
        }
    }
}
