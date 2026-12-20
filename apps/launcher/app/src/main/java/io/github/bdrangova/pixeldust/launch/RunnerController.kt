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
import io.github.bdrangova.pixeldust.sources.Document
import io.github.bdrangova.pixeldust.sources.TreeReader
import io.github.bdrangova.pixeldust.sources.matches
import io.github.bdrangova.pixeldust.sources.descriptor
import java.io.IOException
import kotlinx.coroutines.*

// A VIEW handler is a candidate, not proof of emulation. Only an explicit user choice receives read access.
class RunnerController(
    private val host: ComponentActivity,
    private val session: Session,
    private val companion: () -> Display?,
) {
    private val pm = host.packageManager
    private val library = session.library
    private val menus = session.menus

    private fun intent(doc: Document, mime: String?) = Intent(Intent.ACTION_VIEW)
        .setDataAndType(doc.uri.toUri(), mime).addCategory(Intent.CATEGORY_DEFAULT)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)

    private fun candidates(doc: Document): List<Runner> =
        listOf(doc.mime, "application/octet-stream", null).distinct().flatMap { mime ->
            pm.queryIntentActivities(intent(doc, mime), PackageManager.ResolveInfoFlags.of(0)).mapNotNull { item ->
                val info = item.activityInfo
                if (!info.exported || !info.enabled || info.packageName == host.packageName) return@mapNotNull null
                val signer = try {
                    pm.signedPackage(info.packageName).publisher()
                } catch (_: PackageManager.NameNotFoundException) { null } ?: return@mapNotNull null
                val component = ComponentName(info.packageName, info.name).flattenToString()
                Runner(identity(component, signer), item.loadLabel(pm).toString(), mime)
            }
        }.distinctBy { it.id }

    fun choose(entry: Entry, play: Boolean) {
        val file = entry.file ?: return
        val current = library.entries.find { it.id == entry.id }
        if (current?.available != true || current.file != file) {
            repair(entry, "Check the folder, system exclusions and missing tracks. Rescan before retrying.")
            return
        }
        val choices = library.choices
        val saved = choices.resolve(entry.id, entry.system, entry.runner)
        if (play && saved != null) {
            session.playCopy(entry.copy(runner = saved))
            return
        }
        val handlers = candidates(file.main)
        val inherited = choices.systems[entry.system]
        val specific = choices.copies[entry.id]
        val hint = listOf(entry.subtitle, "Copy · ${specific?.label ?: "Inherit"}",
            "${entry.system} · ${inherited?.label ?: "Ask"}",
            if (handlers.isEmpty()) "No compatible Android file handler. Install one and retry."
            else "Select a trusted app. File support varies.").joinToString("\n")
        menus.menu("Choose emulator", hint, buildList {
            handlers.forEach { runner ->
                add(Option(runner.label, runner.id.substringBefore('@')) { configure(entry, runner) })
            }
            if (specific != null) add(Option("Clear copy choice") {
                library.update(choices.copy(copies = choices.copies - entry.id))
                choose(entry, false)
            })
            if (inherited != null) add(Option("Clear system default") { changeDefault(entry, null) })
            add(Option("Retry detection") { choose(entry, false) })
            add(Option("Check game folders") { menus.sources() })
        })
    }

    private fun configure(entry: Entry, runner: Runner) {
        menus.menu(runner.label, entry.subtitle, listOf(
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
        val affected = library.entries.filter { it.system == entry.system && it.id !in choices.copies }
        menus.menu("Change default?", "${affected.size} copies will use ${runner?.label ?: "Ask"}. Explicit choices stay unchanged.",
            listOf(Option("Cancel") { choose(entry, false) }, Option("Apply") {
                val systems = if (runner == null) choices.systems - entry.system
                    else choices.systems + (entry.system to runner)
                library.update(choices.copy(systems = systems))
                choose(entry, false)
            }) + affected.map { Option(it.title, it.subtitle) {} }) { choose(entry, false) }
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
                    candidates(file.main).find { it.id == runner.id }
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
                    repair(entry, "The selected emulator is missing or changed. Reinstall it or choose another.")
                    return@handoff
                }
                val request = intent(file.main, target.mime)
                request.component = ComponentName.unflattenFromString(target.id.substringBefore('@'))
                if (file.companions.isNotEmpty()) {
                    request.clipData = ClipData.newRawUri("Game", file.main.uri.toUri()).apply {
                        file.companions.forEach { addItem(ClipData.Item(it.uri.toUri())) }
                    }
                }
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
            catch (_: ChangedPlaylist) { repair(entry, "The disc or track list changed. Review the folder again before playing.") }
            catch (_: IOException) { repair(entry, "A game or supporting file is unavailable. Reconnect and rescan the folder.") }
            catch (_: ActivityNotFoundException) { repair(entry, "Emulator removed. Choose another or reinstall it.") }
            catch (_: SecurityException) { repair(entry, "Android denied access. Grant folder access again or check the emulator.") }
            catch (_: android.os.OperationCanceledException) { repair(entry, "File access cancelled. Retry when ready.") }
            catch (_: IllegalArgumentException) { repair(entry, "The display or folder changed. Check it and retry.") }
            catch (_: IllegalStateException) { repair(entry, "Storage is no longer ready. Check the folder and retry.") }
        }
    }
}
