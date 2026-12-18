/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.ui.fake

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import io.github.cyberdi3go.penguinshell.api.HeaderStatus
import io.github.cyberdi3go.penguinshell.api.StatusProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn

/**
 * Cabecera provisional: lee la batería del broadcast «sticky» ACTION_BATTERY_CHANGED
 * (no necesita permiso ni receptor registrado) cada 30 s mientras la UI está visible.
 * notificationCount queda en null (necesita un NotificationListenerService: decisión de LOGICA).
 */
class FakeStatusProvider(context: Context) : StatusProvider {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override val status: StateFlow<HeaderStatus> = flow {
        while (true) {
            emit(read(appContext))
            delay(30_000)
        }
    }.stateIn(scope, SharingStarted.WhileSubscribed(5_000), HeaderStatus())

    companion object {
        fun read(context: Context): HeaderStatus = try {
            val i: Intent? = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            if (i == null) {
                HeaderStatus()
            } else {
                val level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
                val scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
                val st = i.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
                HeaderStatus(
                    batteryPercent = if (level >= 0 && scale > 0) level * 100 / scale else null,
                    charging = st == BatteryManager.BATTERY_STATUS_CHARGING || st == BatteryManager.BATTERY_STATUS_FULL,
                    notificationCount = null,
                )
            }
        } catch (_: Throwable) {
            HeaderStatus()
        }
    }
}
