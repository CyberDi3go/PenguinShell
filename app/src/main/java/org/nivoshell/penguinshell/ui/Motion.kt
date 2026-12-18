/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.ui

import android.content.Context
import android.provider.Settings
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

/**
 * Animaciones activas (fundido de paneles, fundido de salida y parpadeo del cursor).
 * Se apagan si el sistema las tiene quitadas (ANIMATOR_DURATION_SCALE == 0,
 * «Quitar animaciones») o con `set anim off` ([api.TerminalSettings.anim]).
 * La animación CRT también respeta el ahorro de energía del sistema.
 */
val LocalAnimationsEnabled = compositionLocalOf { true }

const val OUTPUT_FADE_MS = 150

object Motion {
    fun systemAnimationsEnabled(context: Context): Boolean = runCatching {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f
    }.getOrDefault(true)
}

/** Re-read Android accessibility settings on resume and observe live changes. */
@Composable
internal fun rememberAnimationsEnabled(enabled: Boolean): Boolean {
    if (!enabled) return false
    val context = LocalContext.current.applicationContext
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var active by remember(context) { mutableStateOf(Motion.systemAnimationsEnabled(context)) }
    DisposableEffect(context, lifecycle) {
        fun refresh() { active = Motion.systemAnimationsEnabled(context) }
        val onResume = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) refresh()
        }
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) = refresh()
        }
        val resolver = context.contentResolver
        val registered = runCatching {
            resolver.registerContentObserver(
                Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE), false, observer,
            )
        }.isSuccess
        lifecycle.addObserver(onResume)
        onDispose {
            lifecycle.removeObserver(onResume)
            if (registered) resolver.unregisterContentObserver(observer)
        }
    }
    return active
}
