package io.github.bdrangova.pixeldust.library

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.util.LruCache
import androidx.core.graphics.drawable.toBitmap
import io.github.bdrangova.pixeldust.launch.GAME_NATIVE_PACKAGE
import io.github.bdrangova.pixeldust.launch.gameNativeClient
import java.security.MessageDigest

internal fun launcherIntent() = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)

// Keep identities across upgrades and verified signing-key rotations, never across unrelated publishers.
internal fun PackageManager.signedPackage(pkg: String) = getPackageInfo(
    pkg, PackageManager.PackageInfoFlags.of(PackageManager.GET_SIGNING_CERTIFICATES.toLong()),
)

internal fun PackageInfo.publisher(): String? {
    val signing = signingInfo ?: return null
    val certificates = if (signing.hasMultipleSigners()) signing.apkContentsSigners
        else signing.signingCertificateHistory.take(1).toTypedArray()
    return certificates.map {
        MessageDigest.getInstance("SHA-256").digest(it.toByteArray()).toHexString()
    }.sorted().joinToString("+").ifEmpty { null }
}

class Catalog(private val context: Context) {
    private val pm = context.packageManager
    private val icons = LruCache<Pair<String, Long>, Bitmap>(72)

    fun scan(): List<Entry> {
        val owners = mutableMapOf<String, Pair<String, Long>>()
        val client = pm.gameNativeClient()
        return pm.queryIntentActivities(launcherIntent(), PackageManager.ResolveInfoFlags.of(0))
            .mapNotNull { result ->
                val info = result.activityInfo
                if (!info.exported || info.packageName == context.packageName) return@mapNotNull null
                val component = ComponentName(info.packageName, info.name).flattenToString()
                val (signer, revision) = try {
                    owners.getOrPut(info.packageName) {
                        val pkg = pm.signedPackage(info.packageName)
                        (pkg.publisher() ?: return@mapNotNull null) to pkg.lastUpdateTime
                    }
                } catch (_: PackageManager.NameNotFoundException) { return@mapNotNull null }
                val hub = if (info.packageName == GAME_HUB_PACKAGE) try {
                    val pkg = pm.signedPackage(info.packageName)
                    if (pkg.publisher() != signer) return@mapNotNull null
                    PcClient(signer, pkg.versionName ?: pkg.longVersionCode.toString(), false)
                } catch (_: PackageManager.NameNotFoundException) { return@mapNotNull null }
                else null
                val native = client?.takeIf { info.packageName == GAME_NATIVE_PACKAGE && it.publisher == signer }
                val role = when {
                    native != null || hub != null -> Role.Utility
                    info.applicationInfo.category == ApplicationInfo.CATEGORY_GAME -> Role.Game
                    else -> Role.App
                }
                Entry(identity(component, signer), result.loadLabel(pm).toString().trim().ifBlank { info.name },
                    role, revision = revision, gameNative = native, gameHub = hub)
            }.distinctBy { it.id }.sortedWith(compareBy({ it.title.lowercase() }, { it.id }))
    }

    fun icon(entry: Entry): Bitmap? {
        icons[entry.iconKey]?.let { return it }
        val component = ComponentName.unflattenFromString(entry.component) ?: return null
        return try {
            pm.getActivityIcon(component).toBitmap(144, 144).also { icons.put(entry.iconKey, it) }
        } catch (_: PackageManager.NameNotFoundException) { null }
    }
}
