package io.github.bdrangova.pixeldust.launch

import android.content.ActivityNotFoundException
import android.net.Uri
import android.os.CancellationSignal
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.lifecycleScope
import io.github.bdrangova.pixeldust.library.Entry
import io.github.bdrangova.pixeldust.navigation.Menu
import io.github.bdrangova.pixeldust.navigation.Option
import io.github.bdrangova.pixeldust.navigation.Session
import io.github.bdrangova.pixeldust.navigation.Sheet
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.launch
import java.io.IOException

internal class ProfileMenus(
    private val host: ComponentActivity,
    private val session: Session,
    private val registry: EmulatorRegistry,
) {
    private val menus = session.menus
    private val library = session.library
    private val custom get() = library.choices.custom
    // Keep a local profile usable if an app becomes bundled in a future update.
    val profiles get() = (custom + registry.bundled).distinctBy { it.packageName }
    private var livePage: Menu? = null
    private var redraw: () -> Unit = ::show
    private val picker = host.registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        // The system can recreate the launcher while the picker owns the screen.
        // Rebuild its return page before starting the guarded asynchronous read.
        if (livePage == null) show()
        if (uri != null) readProfile(uri)
    }

    fun refresh() {
        // A package broadcast must never replace a different page, such as a
        // removal confirmation, while the player is choosing an action.
        if (session.nav.sheet == Sheet.Menu && livePage != null && menus.page === livePage) redraw()
    }

    private fun observeDetection(render: () -> Unit) {
        livePage = menus.page
        redraw = render
    }

    fun show() {
        val entries = profiles.map(registry::detect)
            .sortedWith(compareBy({ it.runner == null }, { it.profile.name.lowercase() }))
        val count = entries.count { it.runner != null }
        menus.menu("Emulators", "$count detected · ${entries.size} profiles. Android file handlers are also available from game details.",
            buildList {
                add(Option("Import profile", "JSON") {
                    try {
                        picker.launch(arrayOf("application/json", "text/plain", "application/octet-stream"))
                    } catch (_: ActivityNotFoundException) {
                        problem("Android’s file picker is unavailable.")
                    }
                })
                add(Option("Refresh detection") { show() })
                for ((profile, runner) in entries) {
                    val origin = if (profile in custom) "Custom" else "Built-in"
                    val status = if (runner == null) "Unavailable" else "Detected"
                    add(Option(profile.name, "$origin · $status") { details(profile) })
                }
            }) { session.show(Sheet.Settings) }
        observeDetection(::show)
    }

    private fun details(profile: EmulatorProfile) {
        val status = if (registry.detect(profile).runner == null) "Missing or disabled activity" else "Activity detected"
        menus.menu(profile.name, "$status · ${profile.packageName}\n${profile.activity}\n${profile.route.description}",
            buildList {
                add(Option("Back to emulators") { show() })
                if (profile in custom) add(Option("Remove profile") {
                    menus.menu("Remove profile?", "Saved choices will need repair. The app and game files stay in place.",
                        listOf(Option("Cancel") { details(profile) }, Option("Remove") {
                            library.update(library.choices.copy(custom = custom - profile))
                            show()
                        })) { details(profile) }
                })
                profile.games.forEach { (system, extensions) ->
                    add(Option(system, extensions.joinToString(", ")) {
                        val cores = if (profile.route.method == Method.RetroArch)
                            "\nSuggested cores · " + coreOptions.getValue(system).joinToString(", ") else ""
                        menus.menu(system, "Formats · " + extensions.joinToString(", ") + cores,
                            listOf(Option("Back") { details(profile) })) { details(profile) }
                    })
                }
            }) { show() }
        observeDetection { details(profile) }
    }

    private fun readProfile(uri: Uri) {
        if (uri.scheme != "content") return problem("Choose a JSON document in Android’s file picker.")
        livePage = null
        val current = menus.page
        host.lifecycleScope.launch {
            val result = try {
                val signal = CancellationSignal()
                host.lifecycleScope.prepare(5000, signal::cancel) {
                    val bytes = host.contentResolver.openAssetFileDescriptor(uri, "r", signal)?.createInputStream()?.use {
                        it.readNBytes(EmulatorProfile.MAX_BYTES + 1)
                    } ?: throw IOException()
                    EmulatorProfile.parse(bytes)
                }
            } catch (_: TimeoutCancellationException) {
                null
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
            if (session.nav.sheet != Sheet.Menu || menus.page !== current) return@launch
            if (result == null) problem("Choose a valid Pixeldust profile up to 16 KiB. Check the system, extensions and launch method.")
            else preview(result, ::show)
        }
    }

    private fun problem(text: String) {
        menus.menu("Cannot add profile", text, listOf(Option("Back to emulators") { show() }), ::show)
    }

    private fun preview(profile: EmulatorProfile, back: () -> Unit) {
        if (profile.packageName == host.packageName || profiles.any { it.packageName == profile.packageName }) {
            return problem("Choose a different app or remove its existing custom profile first.")
        }
        val state = if (registry.detect(profile).runner == null) "Activity unavailable" else "Activity detected"
        val games = profile.games.entries.joinToString("\n") { (key, values) -> "$key · " + values.joinToString(", ") }
        menus.menu("Review profile",
            "${profile.name} · $state\n${profile.packageName}\n${profile.activity}\n${profile.route.description}\n$games",
            listOf(Option("Cancel", run = back), Option("Add profile") {
                library.update(library.choices.copy(custom = custom + profile))
                back()
            }), back)
        observeDetection { preview(profile, back) }
    }

    // A guided shortcut for ordinary apps. Profile files can name a different exported activity.
    fun addFromGame(entry: Entry, back: () -> Unit) {
        val file = requireNotNull(entry.file)
        val known = profiles.map { it.packageName }.toSet()
        val apps = library.entries.filter { it.available && it.file == null && it.component.substringBefore('/') !in known }
        menus.menu("Add custom emulator",
            "Use an installed app’s launcher activity for ${file.system} (.${file.main.ext}). For other activities use Settings → Emulators → Import profile.",
            listOf(Option("Cancel", run = back)) + apps.map { app ->
                val pkg = app.component.substringBefore('/')
                Option(app.title, pkg) {
                    fun create(method: Method, extra: String?) {
                        val profile = try {
                            EmulatorProfile(app.title, pkg, app.component.substringAfter('/'),
                                mapOf(file.system to listOf(file.main.ext)), Route(method, extra))
                        } catch (_: IllegalArgumentException) {
                            return problem("Check the app name and argument. Use a simple key such as bootPath.")
                        }
                        preview(profile, back)
                    }
                    menus.menu("Launch method", "${app.title} · $pkg",
                        listOf(
                            Option("Open file", "Android VIEW") { create(Method.View, null) },
                            Option("URI argument", "VIEW") { menus.prompt("Argument key", "") { create(Method.UriExtra, it) } },
                            Option("URI argument", "MAIN") { menus.prompt("Argument key", "") { create(Method.MainUriExtra, it) } },
                            Option("Path argument", "VIEW") { menus.prompt("Argument key", "") { create(Method.PathExtra, it) } },
                        )) { addFromGame(entry, back) }
                }
            }, back)
    }
}
