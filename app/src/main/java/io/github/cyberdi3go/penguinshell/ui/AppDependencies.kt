/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.ui

import android.content.Context
import io.github.cyberdi3go.penguinshell.api.BackupService
import io.github.cyberdi3go.penguinshell.api.EmergencyExit
import io.github.cyberdi3go.penguinshell.api.LinuxProvider
import io.github.cyberdi3go.penguinshell.api.NoLinuxProvider
import io.github.cyberdi3go.penguinshell.api.SettingsStore
import io.github.cyberdi3go.penguinshell.api.StatusProvider
import io.github.cyberdi3go.penguinshell.api.TerminalEngine
import io.github.cyberdi3go.penguinshell.core.ManualTexts
import io.github.cyberdi3go.penguinshell.core.TerminalEngineImpl
import io.github.cyberdi3go.penguinshell.data.BackupServiceImpl
import io.github.cyberdi3go.penguinshell.data.SettingsStoreImpl
import io.github.cyberdi3go.penguinshell.system.EmergencyExitImpl
import io.github.cyberdi3go.penguinshell.system.StatusProviderImpl

/**
 * ÚNICO punto de conexión entre la UI y las implementaciones.
 * Motor real de LÓGICA (fase 1). Lo que devuelva null usa el falso de ui/fake.
 */
object AppDependencies {

 /** Se llama fuera del hilo principal. Si lanza, la UI entra en modo seguro. */
    fun createSettingsStore(context: Context): SettingsStore =
        SettingsStoreImpl(context)

 /** Se llama fuera del hilo principal. Si lanza, la UI entra en modo seguro. */
    fun createEngine(
        context: Context,
        settings: SettingsStore,
        emergencyExit: EmergencyExit,
    ): TerminalEngine = TerminalEngineImpl(context, settings, emergencyExit)

 /** Salida de emergencia. Ligera y sin depender del motor ni de proot. */
    val emergencyExit: EmergencyExit get() = EmergencyExitImpl()

 /** Texto del manual (puede llevar ANSI). */
    fun manualText(topic: String?): String = ManualTexts.render(topic)

 /**
 * Widgets de cabecera (fase 2). null → FakeStatusProvider (solo batería).
 * Se llama fuera del hilo principal; si lanza, también se usa el falso.
 */
    fun createStatusProvider(context: Context): StatusProvider? = StatusProviderImpl(context)

 /**
 * Copia de seguridad / importación (fase 2). null → FakeBackupService («no implementado»).
 * Se llama fuera del hilo principal; si lanza, también se usa el falso.
 */
    fun createBackupService(context: Context, settings: SettingsStore): BackupService? =
        BackupServiceImpl(context, settings)

 /**
 * 2.0.0-alpha1: Linux (proot). En `main` no hay Linux ([NoLinuxProvider], `available() = false`).
 * El flavor `full` (LÓGICA) asigna aquí su implementación antes de que se use `linux`, p. ej. al
 * registrar sus órdenes en el punto de extensión. La UI lo lee al recibir [io.github.cyberdi3go.penguinshell.api.EngineEvent.OpenLinux].
 */
    @Volatile
    var linuxProvider: LinuxProvider = NoLinuxProvider

 /**
 * candidatos de completado (consulta oculta a bash con nonce, órdenes del
 * launcher, caché del PATH y apps). Lo asigna LÓGICA; null = TAB 
 */
    @Volatile
    var completionSource: io.github.cyberdi3go.penguinshell.ui.terminal.CompletionSource? = null

 /** ofrecimiento único de paquetes. Lo asigna LÓGICA; null = no se enseña. */
    @Volatile
    var packageOffer: io.github.cyberdi3go.penguinshell.ui.linux.PackageOfferSource? = null

 /**
 * estado del prompt según la marca con nonce (bash libre, root, cwd).
 * Lo asigna LÓGICA (respaldado por estado de Compose); null = la UI lo deduce solo para pintar.
 */
    @Volatile
    var linuxPromptState: io.github.cyberdi3go.penguinshell.ui.terminal.LinuxPromptState? = null
}
