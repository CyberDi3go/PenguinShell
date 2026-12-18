// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.settings

import android.Manifest
import android.app.Activity
import android.content.ComponentName
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.net.Uri
import androidx.lifecycle.Lifecycle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * This is only an explicit request to show Android's confirmation. Never forward a
 * package name to a third party or let label text determine the uninstall target.
 */
internal suspend fun requestMobileRemoval(
    host: Activity,
    owner: Lifecycle,
    key: String,
    current: () -> Boolean
): Boolean {
    return try {
        if (host.checkSelfPermission(Manifest.permission.REQUEST_DELETE_PACKAGES) !=
            PackageManager.PERMISSION_GRANTED) return false
        val pkg = mobileUninstallTarget(host.applicationContext, key) ?: return false
        val intent = Intent(Intent.ACTION_DELETE, Uri.fromParts("package", pkg, null))
        val installer = withContext(Dispatchers.IO) {
            val flags = PackageManager.MATCH_DEFAULT_ONLY or PackageManager.MATCH_SYSTEM_ONLY
            @Suppress("DEPRECATION")
            host.packageManager.queryIntentActivities(intent, flags).firstOrNull {
                val info = it.activityInfo
                info != null && info.exported && info.enabled &&
                    info.applicationInfo.flags and ApplicationInfo.FLAG_SYSTEM != 0
            }?.activityInfo?.let { ComponentName(it.packageName, it.name) }
        } ?: return false
        if (!owner.currentState.isAtLeast(Lifecycle.State.RESUMED) || host.isFinishing ||
            host.isDestroyed || !current()) return false
        host.startActivity(intent.setComponent(installer))
        true
    } catch (e: CancellationException) {
        throw e
    } catch (_: RuntimeException) {
        false
    }
}
