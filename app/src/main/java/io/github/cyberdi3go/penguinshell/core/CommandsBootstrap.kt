/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.core

import io.github.cyberdi3go.penguinshell.BuildConfig
import io.github.cyberdi3go.penguinshell.commands.AppsCommand
import io.github.cyberdi3go.penguinshell.commands.TabCommand
import io.github.cyberdi3go.penguinshell.commands.TagCommand
import io.github.cyberdi3go.penguinshell.commands.HideCommand
import io.github.cyberdi3go.penguinshell.commands.UnhideCommand
import io.github.cyberdi3go.penguinshell.commands.ShortcutsCommand
import io.github.cyberdi3go.penguinshell.commands.NfcCommand
import io.github.cyberdi3go.penguinshell.commands.AliasCommand
import io.github.cyberdi3go.penguinshell.commands.BluetoothCommand
import io.github.cyberdi3go.penguinshell.commands.BrightnessCommand
import io.github.cyberdi3go.penguinshell.commands.BtopCommand
import io.github.cyberdi3go.penguinshell.commands.CbonsaiCommand
import io.github.cyberdi3go.penguinshell.commands.CmatrixCommand
import io.github.cyberdi3go.penguinshell.commands.FontCommand
import io.github.cyberdi3go.penguinshell.commands.HtopCommand
import io.github.cyberdi3go.penguinshell.commands.PipesCommand
import io.github.cyberdi3go.penguinshell.commands.TtyClockCommand
import io.github.cyberdi3go.penguinshell.commands.CalcCommand
import io.github.cyberdi3go.penguinshell.commands.CallCommand
import io.github.cyberdi3go.penguinshell.commands.ConfigCommand
import io.github.cyberdi3go.penguinshell.commands.PaletteCommand
import io.github.cyberdi3go.penguinshell.commands.SetCommand
import io.github.cyberdi3go.penguinshell.commands.DateCommand
import io.github.cyberdi3go.penguinshell.commands.DfCommand
import io.github.cyberdi3go.penguinshell.commands.FastfetchCommand
import io.github.cyberdi3go.penguinshell.commands.FavCommand
import io.github.cyberdi3go.penguinshell.commands.FreeCommand
import io.github.cyberdi3go.penguinshell.commands.NotesCommand
import io.github.cyberdi3go.penguinshell.commands.SearchCommand
import io.github.cyberdi3go.penguinshell.commands.TodoCommand
import io.github.cyberdi3go.penguinshell.commands.TorchCommand
import io.github.cyberdi3go.penguinshell.commands.UnaliasCommand
import io.github.cyberdi3go.penguinshell.commands.UptimeCommand
import io.github.cyberdi3go.penguinshell.commands.VolumeCommand
import io.github.cyberdi3go.penguinshell.commands.WifiCommand
import io.github.cyberdi3go.penguinshell.commands.QrCommand
import io.github.cyberdi3go.penguinshell.commands.ScreenshotCommand
import io.github.cyberdi3go.penguinshell.commands.NotifCommand
import io.github.cyberdi3go.penguinshell.commands.NotifyCommand
import io.github.cyberdi3go.penguinshell.commands.UninstallCommand
import io.github.cyberdi3go.penguinshell.commands.TopCommand
import io.github.cyberdi3go.penguinshell.commands.BatteryCommand
import io.github.cyberdi3go.penguinshell.commands.BrowseCommand
import io.github.cyberdi3go.penguinshell.commands.ClearCommand
import io.github.cyberdi3go.penguinshell.commands.ClipCommand
import io.github.cyberdi3go.penguinshell.commands.CrashTestCommand
import io.github.cyberdi3go.penguinshell.commands.DefaultHomeCommand
import io.github.cyberdi3go.penguinshell.commands.DeviceCommand
import io.github.cyberdi3go.penguinshell.commands.DoctorCommand
import io.github.cyberdi3go.penguinshell.commands.EchoCommand
import io.github.cyberdi3go.penguinshell.commands.EnvCommand
import io.github.cyberdi3go.penguinshell.commands.ExportCommand
import io.github.cyberdi3go.penguinshell.commands.HelpCommand
import io.github.cyberdi3go.penguinshell.commands.HistoryCommand
import io.github.cyberdi3go.penguinshell.commands.HomeCommand
import io.github.cyberdi3go.penguinshell.commands.HostnameCommand
import io.github.cyberdi3go.penguinshell.commands.ManCommand
import io.github.cyberdi3go.penguinshell.commands.OpenCommand
import io.github.cyberdi3go.penguinshell.commands.SettingsCommand
import io.github.cyberdi3go.penguinshell.commands.ShareCommand
import io.github.cyberdi3go.penguinshell.commands.ThemeCommand
import io.github.cyberdi3go.penguinshell.commands.UnameCommand
import io.github.cyberdi3go.penguinshell.commands.UnsetCommand
import io.github.cyberdi3go.penguinshell.commands.UsernameCommand
import io.github.cyberdi3go.penguinshell.commands.WhoamiCommand
import io.github.cyberdi3go.penguinshell.commands.FigletCommand
import io.github.cyberdi3go.penguinshell.commands.CowsayCommand
import io.github.cyberdi3go.penguinshell.commands.FortuneCommand
import io.github.cyberdi3go.penguinshell.commands.SlCommand
import io.github.cyberdi3go.penguinshell.commands.CalCommand
import io.github.cyberdi3go.penguinshell.commands.StopwatchCommand
import io.github.cyberdi3go.penguinshell.commands.TimerCommand
import io.github.cyberdi3go.penguinshell.commands.TypeCommand
import io.github.cyberdi3go.penguinshell.commands.WhichCommand
import io.github.cyberdi3go.penguinshell.commands.SeqCommand
import io.github.cyberdi3go.penguinshell.commands.RevCommand
import io.github.cyberdi3go.penguinshell.commands.RandCommand
import io.github.cyberdi3go.penguinshell.commands.DiceCommand
import io.github.cyberdi3go.penguinshell.commands.CoinCommand
import io.github.cyberdi3go.penguinshell.commands.UuidgenCommand
import io.github.cyberdi3go.penguinshell.commands.Base64Command

/** Registra todos los comandos (fase 1 Android + fase 2 útiles y personalización). */
object CommandsBootstrap {
    fun buildRegistry(): CommandRegistry {
        val r = CommandRegistry()
        r.register(HomeCommand())
        r.register(HelpCommand())
        r.register(io.github.cyberdi3go.penguinshell.commands.LicensesCommand())
        r.register(ManCommand())
        r.register(ClearCommand())
        r.register(TabCommand())
        r.register(io.github.cyberdi3go.penguinshell.commands.CrashlogCommand())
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
        r.register(NotifyCommand())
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
 // órdenes del flavor (full: `linux*`). Sin flavor que lo aporte, `linux` solo avisa.
        CommandExtensions.commands().forEach { r.register(it) }
        if (r.find(LinuxUnavailableCommand.NAME) == null) r.register(LinuxUnavailableCommand())
 // `fastfetch-android` (y el resto de internos solapados) apunta al comando del launcher.
        LineRouter.LINUX_OVERLAP.forEach { name -> LineRouter.androidAlias(name)?.let { r.addAlias(it, name) } }
 // Solo debug: nunca en release (GROK).
        if (BuildConfig.DEBUG) {
            r.register(CrashTestCommand())
        }
        return r
    }
}
