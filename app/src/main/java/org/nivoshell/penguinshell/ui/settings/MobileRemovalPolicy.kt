// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.settings

import android.Manifest
import android.app.admin.DevicePolicyManager
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Process
import android.os.UserHandle
import android.os.UserManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.nivoshell.penguinshell.core.AppKey

/** A launcher activity may identify a package. A label, profile or URI may never do so. */
internal fun removalPackage(key: String, self: String): String? {
    if (key != key.trim() || !AppKey.isValid(key)) return null
    val parts = AppKey.parse(key) ?: return null
    return parts.pkg.takeIf { parts.serial == null && it != self }
}

internal fun isInstalledUserApp(flags: Int): Boolean {
    val system = ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP
    return flags and ApplicationInfo.FLAG_INSTALLED != 0 && flags and system == 0
}

/**
 * Check on opening the sheet and again at the time of the request. The Android
 * installer owns confirmation and makes the final policy decision.
 */
internal suspend fun mobileUninstallTarget(context: Context, key: String): String? {
    val pkg = removalPackage(key, context.packageName) ?: return null
    return withContext(Dispatchers.IO) {
        try {
            // The Play flavor does not declare this capability.
            if (context.checkSelfPermission(Manifest.permission.REQUEST_DELETE_PACKAGES) !=
                PackageManager.PERMISSION_GRANTED) return@withContext null
            @Suppress("DEPRECATION")
            val app = context.packageManager.getApplicationInfo(pkg, 0)
            if (app.packageName != pkg || !isInstalledUserApp(app.flags) ||
                UserHandle.getUserHandleForUid(app.uid) != Process.myUserHandle()) return@withContext null
            val users = context.getSystemService(UserManager::class.java) ?: return@withContext null
            if (users.hasUserRestriction(UserManager.DISALLOW_APPS_CONTROL) ||
                users.hasUserRestriction(UserManager.DISALLOW_UNINSTALL_APPS)) return@withContext null
            val policy = context.getSystemService(DevicePolicyManager::class.java)
            if (policy != null) {
                // Some manufacturers restrict policy visibility to administrators.
                // Keep the two checks independent if one is unavailable.
                val blocked = try {
                    policy.isUninstallBlocked(null, pkg)
                } catch (_: SecurityException) { false }
                if (blocked) return@withContext null
                val admin = try {
                    policy.activeAdmins?.any { it.packageName == pkg } == true
                } catch (_: SecurityException) { false }
                if (admin) return@withContext null
            }
            pkg
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: PackageManager.NameNotFoundException) {
            null
        } catch (_: RuntimeException) {
            null
        }
    }
}
