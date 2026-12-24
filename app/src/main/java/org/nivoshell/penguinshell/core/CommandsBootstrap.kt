/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.core

import org.nivoshell.penguinshell.BuildConfig
import org.nivoshell.penguinshell.commands.AppsCommand
import org.nivoshell.penguinshell.commands.TabCommand
import org.nivoshell.penguinshell.commands.TagCommand
import org.nivoshell.penguinshell.commands.HideCommand
import org.nivoshell.penguinshell.commands.UnhideCommand
import org.nivoshell.penguinshell.commands.ShortcutsCommand
import org.nivoshell.penguinshell.commands.NfcCommand
import org.nivoshell.penguinshell.commands.AliasCommand
import org.nivoshell.penguinshell.commands.BluetoothCommand
import org.nivoshell.penguinshell.commands.BrightnessCommand
import org.nivoshell.penguinshell.commands.BtopCommand
import org.nivoshell.penguinshell.commands.CbonsaiCommand
import org.nivoshell.penguinshell.commands.CmatrixCommand
import org.nivoshell.penguinshell.commands.FontCommand
import org.nivoshell.penguinshell.commands.HtopCommand
import org.nivoshell.penguinshell.commands.PipesCommand
import org.nivoshell.penguinshell.commands.TtyClockCommand
import org.nivoshell.penguinshell.commands.CalcCommand
import org.nivoshell.penguinshell.commands.CallCommand
import org.nivoshell.penguinshell.commands.ConfigCommand
import org.nivoshell.penguinshell.commands.PaletteCommand
import org.nivoshell.penguinshell.commands.SetCommand
import org.nivoshell.penguinshell.commands.DateCommand
import org.nivoshell.penguinshell.commands.DfCommand
import org.nivoshell.penguinshell.commands.FastfetchCommand
import org.nivoshell.penguinshell.commands.FavCommand
import org.nivoshell.penguinshell.commands.FreeCommand
import org.nivoshell.penguinshell.commands.NotesCommand
import org.nivoshell.penguinshell.commands.SearchCommand
import org.nivoshell.penguinshell.commands.TodoCommand
import org.nivoshell.penguinshell.commands.TorchCommand
import org.nivoshell.penguinshell.commands.UnaliasCommand
import org.nivoshell.penguinshell.commands.UptimeCommand
import org.nivoshell.penguinshell.commands.VolumeCommand
import org.nivoshell.penguinshell.commands.WifiCommand
import org.nivoshell.penguinshell.commands.QrCommand
import org.nivoshell.penguinshell.commands.ScreenshotCommand
import org.nivoshell.penguinshell.commands.NotifCommand
import org.nivoshell.penguinshell.commands.UninstallCommand
import org.nivoshell.penguinshell.commands.TopCommand
import org.nivoshell.penguinshell.commands.BatteryCommand
import org.nivoshell.penguinshell.commands.BrowseCommand
import org.nivoshell.penguinshell.commands.ClearCommand
import org.nivoshell.penguinshell.commands.ClipCommand
import org.nivoshell.penguinshell.commands.CrashTestCommand
import org.nivoshell.penguinshell.commands.DefaultHomeCommand
import org.nivoshell.penguinshell.commands.DeviceCommand
import org.nivoshell.penguinshell.commands.DoctorCommand
import org.nivoshell.penguinshell.commands.EchoCommand
import org.nivoshell.penguinshell.commands.EnvCommand
import org.nivoshell.penguinshell.commands.ExportCommand
import org.nivoshell.penguinshell.commands.HelpCommand
import org.nivoshell.penguinshell.commands.HistoryCommand
import org.nivoshell.penguinshell.commands.HomeCommand
import org.nivoshell.penguinshell.commands.HostnameCommand
import org.nivoshell.penguinshell.commands.ManCommand
import org.nivoshell.penguinshell.commands.OpenCommand
import org.nivoshell.penguinshell.commands.SettingsCommand
import org.nivoshell.penguinshell.commands.ShareCommand
import org.nivoshell.penguinshell.commands.ThemeCommand
import org.nivoshell.penguinshell.commands.UnameCommand
import org.nivoshell.penguinshell.commands.UnsetCommand
import org.nivoshell.penguinshell.commands.UsernameCommand
import org.nivoshell.penguinshell.commands.WhoamiCommand
import org.nivoshell.penguinshell.commands.FigletCommand
import org.nivoshell.penguinshell.commands.CowsayCommand
import org.nivoshell.penguinshell.commands.FortuneCommand
import org.nivoshell.penguinshell.commands.SlCommand
import org.nivoshell.penguinshell.commands.CalCommand
import org.nivoshell.penguinshell.commands.StopwatchCommand
import org.nivoshell.penguinshell.commands.TimerCommand
import org.nivoshell.penguinshell.commands.TypeCommand
import org.nivoshell.penguinshell.commands.WhichCommand
import org.nivoshell.penguinshell.commands.SeqCommand
import org.nivoshell.penguinshell.commands.RevCommand
import org.nivoshell.penguinshell.commands.RandCommand
import org.nivoshell.penguinshell.commands.DiceCommand
import org.nivoshell.penguinshell.commands.CoinCommand
import org.nivoshell.penguinshell.commands.UuidgenCommand
import org.nivoshell.penguinshell.commands.Base64Command

/** Registra todos los comandos (fase 1 Android + fase 2 útiles y personalización). */
object CommandsBootstrap {
    /** El registro de esta edición: en la completa, lo que existe en Linux lo ejecuta Debian. */
    fun appRegistry(): CommandRegistry = buildRegistry(RealLinux.ACTIVE)

    /** Con [realLinux] no queda ninguna orden que imite a un programa de Linux (ver [RealLinux]). */
    fun buildRegistry(realLinux: Boolean = false): CommandRegistry {
        val r = CommandRegistry()
        r.register(HomeCommand())
        r.register(HelpCommand())
        r.register(org.nivoshell.penguinshell.commands.LicensesCommand())
        r.register(ManCommand())
        r.register(ClearCommand())
        r.register(TabCommand())
        r.register(org.nivoshell.penguinshell.commands.CrashlogCommand())
        r.register(EchoCommand())
        r.register(HistoryCommand())
        r.register(WhoamiCommand())
        r.register(UsernameCommand())
        r.register(HostnameCommand())
        r.register(UnameCommand())
        r.register(OpenCommand())
        r.register(AppsCommand())
        r.register(TagCommand())
        r.register(HideCommand())
        r.register(UnhideCommand())
        r.register(ShortcutsCommand())
        r.register(NfcCommand())
        r.register(SettingsCommand())
        r.register(ThemeCommand())
        r.register(BatteryCommand())
        r.register(DeviceCommand())
        r.register(ClipCommand())
        r.register(ShareCommand())
        r.register(BrowseCommand())
        r.register(EnvCommand())
        r.register(ExportCommand())
        r.register(UnsetCommand())
        r.register(DefaultHomeCommand())
        r.register(DoctorCommand())
 // Fase 2
        r.register(AliasCommand())
        r.register(BluetoothCommand())
        r.register(BrightnessCommand())
        r.register(CalcCommand())
        r.register(CallCommand())
        r.register(DateCommand())
        r.register(DfCommand())
        r.register(FastfetchCommand())
        r.register(FavCommand())
        r.register(FreeCommand())
        r.register(NotesCommand())
        r.register(SearchCommand())
        r.register(TodoCommand())
        r.register(TorchCommand())
        r.register(UnaliasCommand())
        r.register(UptimeCommand())
        r.register(VolumeCommand())
        r.register(WifiCommand())
        r.register(QrCommand())
        r.register(ScreenshotCommand())
        r.register(NotifCommand())
        r.register(UninstallCommand())
        r.register(TopCommand())
 // 1.1.0
        r.register(SetCommand())
        r.register(ConfigCommand())
        r.register(PaletteCommand())
 // 1.2.2 / 1.2.4
        r.register(BtopCommand())
        r.register(HtopCommand())
        r.register(CmatrixCommand())
        r.register(PipesCommand())
        r.register(CbonsaiCommand())
        r.register(TtyClockCommand())
        r.register(FontCommand())
 // 1.2.7: offline y frikis
        r.register(CalCommand())
        r.register(StopwatchCommand())
        r.register(TimerCommand())
        r.register(TypeCommand())
        r.register(WhichCommand())
        r.register(SeqCommand())
        r.register(RevCommand())
        r.register(RandCommand())
        r.register(DiceCommand())
        r.register(CoinCommand())
        r.register(FigletCommand())
        r.register(CowsayCommand())
        r.register(FortuneCommand())
        r.register(SlCommand())
        r.register(UuidgenCommand())
        r.register(Base64Command())
        r.register(org.nivoshell.penguinshell.commands.ServersCommand())
        r.register(org.nivoshell.penguinshell.commands.SnippetsCommand())
        r.register(org.nivoshell.penguinshell.commands.NetCommand())
        r.register(org.nivoshell.penguinshell.commands.FindOutputCommand())
        r.register(org.nivoshell.penguinshell.commands.CopyOutputCommand())
 // órdenes del flavor (full: `linux*`). Sin flavor que lo aporte, `linux` solo avisa.
        CommandExtensions.commands().forEach { r.register(it) }
        if (r.find(LinuxUnavailableCommand.NAME) == null) r.register(LinuxUnavailableCommand())
 // `fastfetch-android` (y el resto de internos solapados) apunta al comando del launcher.
        if (realLinux) RealLinux.IMITATIONS.forEach { r.remove(it) }
        else LineRouter.LINUX_OVERLAP.forEach { name -> LineRouter.androidAlias(name)?.let { r.addAlias(it, name) } }
 // Solo debug: nunca en release (GROK).
        if (BuildConfig.DEBUG) {
            r.register(CrashTestCommand())
        }
        return r
    }
}
