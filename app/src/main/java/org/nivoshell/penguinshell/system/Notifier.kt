/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.system

import android.Manifest
import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock

/** Aviso con el que puede terminar un temporizador. */
enum class TimerAlert {
    NOTIFY, ASK, NONE;

    companion object {
        /** Antes de Android 13 no hay permiso que pedir. Si no está declarado, no se puede pedir. */
        fun of(sdk: Int, declared: Boolean, granted: Boolean, canPost: Boolean): TimerAlert = when {
            sdk >= Build.VERSION_CODES.TIRAMISU && !granted -> if (declared) ASK else NONE
            canPost -> NOTIFY
            else -> NONE
        }
    }
}

/** Avisos locales de «timer». Nada sale del móvil. */
object Notifier {
    @SuppressLint("InlinedApi") // Constante de texto; solo se pide en Android 13+.
    private const val PERMISSION = Manifest.permission.POST_NOTIFICATIONS
    private const val CHANNEL = "avisos"
    const val EXTRA_TEXT = "text"
    const val EXTRA_ID = "id"

    fun canPost(context: Context): Boolean {
        return try {
            val nm = context.getSystemService(NotificationManager::class.java) ?: return false
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                context.checkSelfPermission(PERMISSION) != PackageManager.PERMISSION_GRANTED
            ) return false
            nm.areNotificationsEnabled()
        } catch (_: Exception) {
            false
        }
    }

    /** Qué puede hacer «timer» al terminar en esta edición y en este Android. */
    fun alert(context: Context): TimerAlert = TimerAlert.of(
        sdk = Build.VERSION.SDK_INT,
        declared = isDeclared(context),
        granted = context.checkSelfPermission(PERMISSION) == PackageManager.PERMISSION_GRANTED,
        canPost = canPost(context),
    )

    private fun isDeclared(context: Context): Boolean = try {
        context.packageManager.getPackageInfo(context.packageName, PackageManager.GET_PERMISSIONS)
            .requestedPermissions?.contains(PERMISSION) == true
    } catch (_: Exception) {
        false
    }

    fun post(context: Context, text: String, id: Int = (SystemClock.uptimeMillis() and 0x7fffffff).toInt()) {
        try {
            val app = context.applicationContext
            if (!canPost(app)) return
            val nm = app.getSystemService(NotificationManager::class.java) ?: return
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL, "Terminal notifications", NotificationManager.IMPORTANCE_DEFAULT),
            )
            val open = try { app.packageManager.getLaunchIntentForPackage(app.packageName) } catch (_: Exception) { null }
            val pi = open?.let {
                PendingIntent.getActivity(app, 0, it, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            }
            val n = Notification.Builder(app, CHANNEL)
                .setSmallIcon(android.R.drawable.ic_popup_reminder)
                .setContentTitle("terminal")
                .setContentText(text)
                .setStyle(Notification.BigTextStyle().bigText(text))
                .setAutoCancel(true)
                .apply { if (pi != null) setContentIntent(pi) }
                .build()
            nm.notify(id, n)
        } catch (_: Exception) {
        }
    }

    /** Recordatorio aproximado (alarma inexacta: sin permiso de alarmas exactas). Se pierde al reiniciar. */
    fun schedule(context: Context, text: String, delayMs: Long): Boolean {
        if (delayMs <= 0L) return false
        return try {
            val app = context.applicationContext
            val am = app.getSystemService(AlarmManager::class.java) ?: return false
            val id = (System.currentTimeMillis() and 0x7fffffff).toInt()
            val intent = Intent(app, ReminderReceiver::class.java)
                .putExtra(EXTRA_TEXT, text.take(500))
                .putExtra(EXTRA_ID, id)
            val pi = PendingIntent.getBroadcast(app, id, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            am.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, SystemClock.elapsedRealtime() + delayMs, pi)
            true
        } catch (_: Exception) {
            false
        }
    }
}

/** Receptor interno (exported=false) que muestra el recordatorio. */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        try {
            val text = intent.getStringExtra(Notifier.EXTRA_TEXT)?.take(500) ?: return
            Notifier.post(context, text, intent.getIntExtra(Notifier.EXTRA_ID, 1))
        } catch (_: Exception) {
        }
    }
}
