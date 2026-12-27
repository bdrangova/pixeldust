package io.github.bdrangova.pixeldust.launch

import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import io.github.bdrangova.pixeldust.library.PcClient
import io.github.bdrangova.pixeldust.library.SteamLink
import io.github.bdrangova.pixeldust.library.publisher
import io.github.bdrangova.pixeldust.library.signedPackage

internal const val GAME_NATIVE_PACKAGE = "app.gamenative"
private const val GAME_ACTION = "app.gamenative.LAUNCH_GAME"

private fun gameRequest() = Intent(GAME_ACTION).setPackage(GAME_NATIVE_PACKAGE)

// The launcher icon may be an alias. Resolve the advertised game action independently.
private fun PackageManager.gameActivity(): ComponentName? {
    val matches = queryIntentActivities(gameRequest(),
        PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong()))
    val info = matches.map { it.activityInfo }.singleOrNull {
        it.packageName == GAME_NATIVE_PACKAGE && it.exported && it.enabled && it.applicationInfo.enabled
    } ?: return null
    return ComponentName(info.packageName, info.name)
}

internal fun PackageManager.gameNativeClient(activity: ComponentName? = gameActivity()): PcClient? = try {
    val pkg = signedPackage(GAME_NATIVE_PACKAGE)
    pkg.publisher()?.let { PcClient(it, pkg.versionName ?: pkg.longVersionCode.toString(), activity != null) }
} catch (_: PackageManager.NameNotFoundException) {
    null
} catch (_: SecurityException) {
    null
}

internal fun PackageManager.gameNativeTarget(link: SteamLink): Intent? {
    if (link.viaHub) return null
    val target = gameActivity() ?: return null
    if (link.problem(gameNativeClient(target)) != null) return null
    return gameRequest().setComponent(target)
        .putExtra("app_id", link.appId)
        .putExtra("game_source", "STEAM")
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
}
