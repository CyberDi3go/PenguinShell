/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.system

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import io.github.cyberdi3go.penguinshell.api.HeaderStatus
import io.github.cyberdi3go.penguinshell.api.StatusProvider
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Estado de cabecera. Batería por el broadcast fijo del sistema (sin permisos).
 * Notificaciones: del listener opcional (apagado por defecto); null si no hay acceso.
 */
class StatusProviderImpl(context: Context) : StatusProvider {
    private val app = context.applicationContext
    private val _status = MutableStateFlow(HeaderStatus())
    override val status: StateFlow<HeaderStatus> = _status.asStateFlow()

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context?, i: Intent?) {
            if (i != null) apply(i)
        }
    }

    init {
        try {
            val filter = IntentFilter(Intent.ACTION_BATTERY_CHANGED)
            val sticky = try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    app.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
                } else {
                    @Suppress("DEPRECATION")
                    app.registerReceiver(receiver, filter)
                }
            } catch (_: Exception) {
                null
            }
            sticky?.let { apply(it) }
        } catch (_: Exception) {
        }
        // Contador de notificaciones retirado en la 1.0.1 (Play Protect); vuelve en la 2.0.
    }

    private fun apply(i: Intent) {
        try {
            val level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
            val scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
            val st = i.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
            val pct = if (level >= 0 && scale > 0) level * 100 / scale else null
            val charging = st == BatteryManager.BATTERY_STATUS_CHARGING || st == BatteryManager.BATTERY_STATUS_FULL
            _status.value = _status.value.copy(batteryPercent = pct, charging = charging)
        } catch (_: Exception) {
        }
    }

    /** Para el futuro listener de notificaciones (solo cuenta, nunca lee contenido). */
    fun setNotificationCount(n: Int?) {
        _status.value = _status.value.copy(notificationCount = n)
    }
}
