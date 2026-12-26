package io.github.bdrangova.pixeldust.launch

import android.app.ActivityManager
import android.app.ActivityOptions
import android.content.*
import android.content.pm.PackageManager
import android.view.Display
import android.os.CancellationSignal
import androidx.activity.ComponentActivity
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import io.github.bdrangova.pixeldust.library.*
import io.github.bdrangova.pixeldust.navigation.*
import io.github.bdrangova.pixeldust.sources.TreeReader
import io.github.bdrangova.pixeldust.sources.matches
import io.github.bdrangova.pixeldust.sources.descriptor
import java.io.IOException
import kotlinx.coroutines.*

// Only a confirmed choice may receive a game. Discovery itself never grants access.
class RunnerController(
    private val host: ComponentActivity,
    private val session: Session,
    private val companion: () -> Display?,
) {
    private val registry = EmulatorRegistry(host)
    private val profiles = ProfileMenus(host, session, registry)
    private var chooser: Menu? = null
    private var browsing: Entry? = null
    private val library = session.library
    private val menus = session.menus

    fun emulators() = profiles.show()

    fun refresh() {
        profiles.refresh()
        if (session.nav.sheet == Sheet.Menu && chooser != null && menus.page === chooser) {
            browsing?.let { choose(it, false) }
        }
    }

    fun choose(entry: Entry, play: Boolean) {
        val file = entry.file ?: return
        val current = library.entries.find { it.id == entry.id }
        if (current?.available != true || current.file != file) {
            repair(entry, "Check the folder, system exclusions and missing tracks. Rescan before retrying.")
            return
        }
        val choices = library.choices
        val saved = choices.resolve(entry.id, entry.system, entry.runner, file.main.ext)
        if (play && saved != null) {
            session.playCopy(entry.copy(runner = saved))
            return
        }
        val suggested = registry.suggested(profiles.profiles, file)
        val handlers = registry.generic(file.main)
        val inherited = choices.systems[entry.system]
        val default = inherited?.takeIf { it.covers(file.main.ext) }
        val specific = choices.copies[entry.id]
        val hint = listOf(entry.subtitle, "Copy · ${specific?.summary ?: "Inherit"}",
            "${entry.system} · ${default?.summary ?: "Ask"}",
            if (suggested.isEmpty()) "No matching profile. Android handlers may still work."
            else "Suggested for ${entry.system} · .${file.main.ext}").joinToString("\n")
        menus.menu("Choose emulator", hint, buildList {
            addAll(emulatorOptions(suggested, handlers) { select(entry, it) })
            add(Option("Add custom emulator") { profiles.addFromGame(entry) { choose(entry, false) } })
            if (specific != null) add(Option("Clear copy choice") {
                library.update(choices.copy(copies = choices.copies - entry.id))
                choose(entry, false)
            })
            if (inherited != null) add(Option("Clear system default") { changeDefault(entry, null) })
            add(Option("Retry detection") { choose(entry, false) })
            add(Option("Check game folders") { menus.sources() })
        })
        browsing = entry
        chooser = menus.page
    }

    private fun select(entry: Entry, runner: Runner) {
        if (runner.route?.method != Method.RetroArch) return configure(entry, runner)
        val cores = coreOptions.getValue(entry.system)
        menus.menu("Choose core", "${runner.label} · ${entry.system}. Install the chosen core in this edition of RetroArch first. Its private files cannot be checked.",
            cores.map { core -> Option(core, "Suggested") { configure(entry, runner.copy(core = core)) } }
        ) { choose(entry, false) }
    }

    private fun configure(entry: Entry, runner: Runner) {
        val component = runner.component
        val access = when (runner.route?.method) {
            Method.PathExtra, Method.RetroArch -> "Requires the app’s own storage access."
            else -> "Only open with a trusted app."
        }
        val method = runner.route?.description ?: "Android file handler"
        menus.menu(runner.summary, "${entry.subtitle}\n$component\n$method · $access", listOf(
            Option("Open once") { session.playCopy(entry.copy(runner = runner)) },
            Option("Remember for this copy") {
                val choices = library.choices
                library.update(choices.copy(copies = choices.copies + (entry.id to runner)))
                choose(entry, false)
            },
            Option("Set default for ${entry.system}") { changeDefault(entry, runner) },
            Option("Display", if (runner.companion) "Companion" else "Main") {
                configure(entry, runner.copy(companion = !runner.companion))
            },
        )) { choose(entry, false) }
    }

    private fun changeDefault(entry: Entry, runner: Runner?) {
        val choices = library.choices
        val previous = choices.systems[entry.system]
        val affected = library.entries.filter {
            it.system == entry.system && it.id !in choices.copies && it.file != null &&
                (runner?.covers(it.file.main.ext) == true || previous?.covers(it.file.main.ext) == true)
        }
        val count = affected.count { runner?.covers(requireNotNull(it.file).main.ext) == true }
        val change = if (runner == null) "${affected.size} copies will ask." else
            "$count copies will use ${runner.summary}. ${affected.size - count} will ask."
        menus.menu("Change default?", "$change Explicit choices stay unchanged.",
            listOf(Option("Cancel") { choose(entry, false) }, Option("Apply") {
                val systems = if (runner == null) choices.systems - entry.system
                    else choices.systems + (entry.system to runner)
                library.update(choices.copy(systems = systems))
                choose(entry, false)
            }) + affected.map {
                val next = runner?.takeIf { choice -> choice.covers(requireNotNull(it.file).main.ext) }
                Option(it.title, "${next?.summary ?: "Ask"} · ${it.subtitle}") {}
            }) { choose(entry, false) }
    }

    private fun repair(entry: Entry, message: String) {
        session.fail(message)
        menus.menu("Check launch", message, buildList {
            add(Option("Retry") { session.retry(entry) })
            if (entry.available) add(Option("Choose another emulator") { choose(entry.copy(runner = null), false) })
            add(Option("Check game folders") { menus.sources() })
        })
    }

    private class ChangedPlaylist : IOException()

    fun launch(entry: Entry, dispatched: () -> Unit) {
        val file = requireNotNull(entry.file)
        val runner = requireNotNull(entry.runner)
        host.lifecycleScope.launch handoff@{
            try {
                val signal = CancellationSignal()
                val target = host.lifecycleScope.prepare(5000, signal::cancel) {
                    val reader = TreeReader(host.contentResolver)
                    val current = (listOf(file.main) + file.companions).map { doc ->
                        currentCoroutineContext().ensureActive()
                        if (doc.descriptor == null) {
                            host.contentResolver.openFileDescriptor(doc.uri.toUri(), "r", signal)?.close()
                                ?: throw IOException()
                        }
                        reader.candidate(doc, signal)
                    }
                    if (!file.matches(current)) throw ChangedPlaylist()
                    currentCoroutineContext().ensureActive()
                    registry.resolve(file, runner, profiles.profiles)
                }
                if (!host.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
                    repair(entry, "Launch interrupted. Return to Pixeldust and retry.")
                    return@handoff
                }
                if (library.entries.none { it.id == entry.id && it.available && it.file == file }) {
                    repair(entry, "This copy changed during launch. Check the folder and retry.")
                    return@handoff
                }
                if (target == null) {
                    repair(entry, "The emulator, profile or format no longer matches. Check the installed app and choose a compatible emulator.")
                    return@handoff
                }
                val request = target
                val display = if (runner.companion) companion() else host.display
                if (display == null || !display.isValid || display.state == Display.STATE_OFF ||
                    !host.getSystemService(ActivityManager::class.java).isActivityStartAllowedOnDisplay(host, display.displayId, request)) {
                    repair(entry, "The selected display is unavailable. Reconnect it or select the main display.")
                    return@handoff
                }
                host.startActivity(request, ActivityOptions.makeBasic().setLaunchDisplayId(display.displayId).toBundle())
                dispatched()
            } catch (_: TimeoutCancellationException) {
                repair(entry, "Storage did not respond. Reconnect it and retry.")
            } catch (e: CancellationException) { throw e }
            catch (_: PathUnavailable) { repair(entry, "This app needs a storage path. Use a local game folder or a file-opening emulator.") }
            catch (_: ChangedPlaylist) { repair(entry, "The disc or track list changed. Review the folder again before playing.") }
            catch (_: IOException) { repair(entry, "A game or supporting file is unavailable. Reconnect and rescan the folder.") }
            catch (_: PackageManager.NameNotFoundException) { repair(entry, "Emulator removed. Choose another or reinstall it.") }
            catch (_: ActivityNotFoundException) { repair(entry, "Android could not open this activity. Check the installed app and its launch method.") }
            catch (_: SecurityException) { repair(entry, "Android denied access. Grant folder access again or check the emulator.") }
            catch (_: android.os.OperationCanceledException) { repair(entry, "File access cancelled. Retry when ready.") }
            catch (_: IllegalArgumentException) { repair(entry, "The display or folder changed. Check it and retry.") }
            catch (_: IllegalStateException) { repair(entry, "Storage is no longer ready. Check the folder and retry.") }
        }
    }
}

// A single signed activity may accept both a profile request and Android's VIEW request.
// Keep the two actions explicit so a failed route never silently selects the other.
internal fun emulatorOptions(
    suggested: List<Runner>,
    handlers: List<Runner>,
    select: (Runner) -> Unit,
): List<Option> {
    val handlerLabels = handlers.groupingBy { it.label }.eachCount()
    return (suggested + handlers).map { runner ->
        val method = when (runner.route?.method) {
            null -> "Android file handler"
            Method.RetroArch -> "Choose core"
            else -> "Suggested"
        }
        val label = if (runner.route == null && handlerLabels[runner.label] != 1)
            "${runner.label} · ${runner.component}" else runner.label
        Option(label, method) { select(runner) }
    }
}
