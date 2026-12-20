package io.github.bdrangova.pixeldust.launch

import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import io.github.bdrangova.pixeldust.library.Entry
import io.github.bdrangova.pixeldust.library.identity
import io.github.bdrangova.pixeldust.library.launcherIntent
import io.github.bdrangova.pixeldust.library.publisher
import io.github.bdrangova.pixeldust.library.signedPackage

/** Re-resolve the exact launcher entry. Never substitute a package's first activity. */
fun PackageManager.target(entry: Entry): Intent? {
    val component = ComponentName.unflattenFromString(entry.component) ?: return null
    val intent = launcherIntent().setPackage(component.packageName)
    val match = queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0)).any {
        val info = it.activityInfo
        info.exported && info.enabled && info.name == component.className && info.packageName == component.packageName
    }
    if (!match) return null
    val signer = try {
        signedPackage(component.packageName).publisher()
    } catch (_: PackageManager.NameNotFoundException) {
        null
    } ?: return null
    if (identity(component.flattenToString(), signer) != entry.id) return null
    return Intent.makeMainActivity(component).addFlags(
        Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED,
    )
}
