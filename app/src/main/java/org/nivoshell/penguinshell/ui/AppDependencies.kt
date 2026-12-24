/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.ui

import android.content.Context
import org.nivoshell.penguinshell.api.BackupService
import org.nivoshell.penguinshell.api.EmergencyExit
import org.nivoshell.penguinshell.api.LinuxProvider
import org.nivoshell.penguinshell.api.NoLinuxProvider
import org.nivoshell.penguinshell.api.SettingsStore
import org.nivoshell.penguinshell.api.TerminalEngine
import org.nivoshell.penguinshell.core.ManualTexts
import org.nivoshell.penguinshell.core.TerminalEngineImpl
import org.nivoshell.penguinshell.data.BackupServiceImpl
import org.nivoshell.penguinshell.data.SettingsStoreImpl
import org.nivoshell.penguinshell.system.EmergencyExitImpl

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
 * Copia de seguridad / importación (fase 2). null → FakeBackupService («no implementado»).
 * Se llama fuera del hilo principal; si lanza, también se usa el falso.
 */
    fun createBackupService(context: Context, settings: SettingsStore): BackupService? =
        BackupServiceImpl(context, settings)

 /**
 * 2.0.0-alpha1: Linux (proot). En `main` no hay Linux ([NoLinuxProvider], `available() = false`).
 * El flavor `full` (LÓGICA) asigna aquí su implementación antes de que se use `linux`, p. ej. al
 * registrar sus órdenes en el punto de extensión. La UI lo lee al recibir [org.nivoshell.penguinshell.api.EngineEvent.OpenLinux].
 */
    @Volatile
    var linuxProvider: LinuxProvider = NoLinuxProvider

    /** Órdenes de Android pedidas desde Debian (nombre y argumentos). null = el motor no está listo. */
    @Volatile
    var androidCommands: ((List<String>) -> org.nivoshell.penguinshell.core.CommandResult)? = null

 /**
 * candidatos de completado (consulta oculta a bash con nonce, órdenes del
 * launcher, caché del PATH y apps). Lo asigna LÓGICA; null = TAB 
 */
    @Volatile
    var completionSource: org.nivoshell.penguinshell.ui.terminal.CompletionSource? = null

 /** ofrecimiento único de paquetes. Lo asigna LÓGICA; null = no se enseña. */
    @Volatile
    var packageOffer: org.nivoshell.penguinshell.ui.linux.PackageOfferSource? = null

 /**
 * estado del prompt según la marca con nonce (bash libre, root, cwd).
 * Lo asigna LÓGICA (respaldado por estado de Compose); null = la UI lo deduce solo para pintar.
 */
    @Volatile
    var linuxPromptState: org.nivoshell.penguinshell.ui.terminal.LinuxPromptState? = null
}
