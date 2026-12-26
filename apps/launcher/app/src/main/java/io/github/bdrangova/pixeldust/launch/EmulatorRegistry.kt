package io.github.bdrangova.pixeldust.launch

import android.content.ClipData
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Environment
import android.provider.DocumentsContract
import androidx.core.net.toUri
import io.github.bdrangova.pixeldust.library.identity
import io.github.bdrangova.pixeldust.library.publisher
import io.github.bdrangova.pixeldust.library.signedPackage
import io.github.bdrangova.pixeldust.sources.Document
import io.github.bdrangova.pixeldust.sources.GameFile

internal data class Detected(val profile: EmulatorProfile, val runner: Runner?)

internal class EmulatorRegistry(private val context: Context) {
    private val pm = context.packageManager
    val bundled by lazy {
        val assets = context.assets
        assets.list("emulators").orEmpty().filter { it.endsWith(".json") }.sorted().map {
            assets.open("emulators/$it").use { stream -> EmulatorProfile.parse(stream.readBytes()) }
        }
    }

    private fun genericIntent(doc: Document, mime: String?) = Intent(Intent.ACTION_VIEW)
        .setDataAndType(doc.uri.toUri(), mime).addCategory(Intent.CATEGORY_DEFAULT)

    fun generic(doc: Document): List<Runner> =
        listOf(doc.mime, "application/octet-stream", null).distinct().flatMap { mime ->
            pm.queryIntentActivities(genericIntent(doc, mime), PackageManager.ResolveInfoFlags.of(0))
                .mapNotNull { item ->
                    val info = item.activityInfo
                    val component = ComponentName(info.packageName, info.name)
                    val id = verifiedId(component) ?: return@mapNotNull null
                    Runner(id, item.loadLabel(pm).toString(), mime)
                }
        }.distinctBy { it.id }

    private fun verifiedId(component: ComponentName): String? {
        val pkg = component.packageName
        if (pkg == context.packageName) return null
        return try {
            val info = pm.getActivityInfo(component, PackageManager.ComponentInfoFlags.of(0))
            if (!info.exported || !info.enabled || !info.applicationInfo.enabled) return null
            val signer = pm.signedPackage(pkg).publisher() ?: return null
            identity(component.flattenToString(), signer)
        } catch (_: PackageManager.NameNotFoundException) {
            null
        } catch (_: SecurityException) {
            null
        }
    }

    fun detect(profile: EmulatorProfile): Detected {
        val id = verifiedId(ComponentName(profile.packageName, profile.activity))
        return Detected(profile, id?.let { Runner(it, profile.name, route = profile.route) })
    }

    fun suggested(profiles: List<EmulatorProfile>, file: GameFile) =
        availableFor(profiles, file.system, file.main.ext).mapNotNull { profile ->
            detect(profile).runner?.copy(extensions = profile.games.getValue(file.system))
        }

    // Re-resolve the exact signed activity and launch method. Never switch a saved request to
    // another build or treat a removed profile as a generic VIEW request.
    fun resolve(file: GameFile, runner: Runner, profiles: List<EmulatorProfile>): Intent? {
        val component = ComponentName.unflattenFromString(runner.component) ?: return null
        val uri = file.main.uri.toUri()
        val route = runner.route
        val intent = if (route == null) {
            // Previous M2 preferences saved only the signed activity and its MIME type.
            val handler = generic(file.main).find { it.id == runner.id } ?: return null
            genericIntent(file.main, handler.mime)
        } else {
            val profile = profiles.singleOrNull { it.packageName == component.packageName } ?: return null
            if (profile.activity != component.className || !profile.accepts(runner, file.system, file.main.ext) ||
                verifiedId(component) != runner.id) return null
            when (route.method) {
                Method.View -> Intent(Intent.ACTION_VIEW, uri)
                Method.UriExtra, Method.MainUriExtra -> {
                    val action = if (route.method == Method.UriExtra) Intent.ACTION_VIEW else Intent.ACTION_MAIN
                    Intent(action).putExtra(requireNotNull(route.extra), uri.toString())
                }
                Method.PathExtra -> Intent(Intent.ACTION_VIEW)
                    .putExtra(requireNotNull(route.extra), path(file.main))
                Method.RetroArch -> {
                    val data = pm.getActivityInfo(component, PackageManager.ComponentInfoFlags.of(0)).applicationInfo.dataDir
                    Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                        .putExtra("ROM", path(file.main))
                        .putExtra("LIBRETRO", "$data/cores/${runner.core}_libretro_android.so")
                }
            }
        }
        intent.component = component
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        // A path-only app must already have storage access of its own.
        if (route?.method != Method.PathExtra && route?.method != Method.RetroArch) {
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            intent.clipData = ClipData.newRawUri("Game", uri).apply {
                file.companions.forEach { addItem(ClipData.Item(it.uri.toUri())) }
            }
        }
        return intent
    }

    fun path(doc: Document): String {
        val uri = doc.uri.toUri()
        if (uri.authority != "com.android.externalstorage.documents" ||
            !DocumentsContract.isDocumentUri(context, uri)) throw PathUnavailable()
        return sharedPath(DocumentsContract.getDocumentId(uri), Environment.getExternalStorageDirectory().path)
            ?: throw PathUnavailable()
    }
}

internal class PathUnavailable : Exception()
