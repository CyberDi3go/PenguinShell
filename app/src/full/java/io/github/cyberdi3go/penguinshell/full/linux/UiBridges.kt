/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.full.linux

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.cyberdi3go.penguinshell.api.LinuxPhase
import io.github.cyberdi3go.penguinshell.api.LinuxShellState
import io.github.cyberdi3go.penguinshell.ui.linux.PackageOfferSource
import io.github.cyberdi3go.penguinshell.ui.terminal.LinuxPromptState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * `AppDependencies.linuxPromptState`. Estado de Compose sacado SOLO de las marcas
 * con nonce válido ([ShellController]): libre, root y cwd. Con Linux parado: libre/root null, cwd guardado.
 */
object ComposeLinuxPrompt : LinuxPromptState {
    override var bashIdle: Boolean? by mutableStateOf(null)
        private set
    override var root: Boolean? by mutableStateOf(null)
        private set
    override var cwd: String? by mutableStateOf(null)
        private set
    override var lastExit: Int? by mutableStateOf(null)
        private set

    fun update(s: LinuxShellState) {
        val on = s.phase == LinuxPhase.FREE || s.phase == LinuxPhase.BUSY || s.phase == LinuxPhase.STARTING || s.phase == LinuxPhase.STOPPING
        bashIdle = if (on) s.phase == LinuxPhase.FREE else null
        root = if (on) s.root else null
 // parado también hay cwd (el guardado o `~`): mismo prompt en los dos estados.
        cwd = s.cwd
        lastExit = if (on) s.lastExitCode else null
    }
}

/** `AppDependencies.packageOffer`. Nada se instala sin [accept]; el «no» se guarda para siempre. */
object FullPackageOffer : PackageOfferSource {
    private val none = MutableStateFlow(false)
    override val pending: StateFlow<Boolean> get() = FullLinux.managed?.offerPending ?: none
    override fun accept() { runCatching { FullLinux.answerExtrasOffer(true) } }
    override fun decline() { runCatching { FullLinux.answerExtrasOffer(false) } }
}
