/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.commands

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import io.github.cyberdi3go.penguinshell.core.Command
import io.github.cyberdi3go.penguinshell.core.CommandContext
import io.github.cyberdi3go.penguinshell.core.CommandResult
import io.github.cyberdi3go.penguinshell.core.OutputLine
import io.github.cyberdi3go.penguinshell.system.Notifier

class NotifyCommand : Command {
    override val name = "notify"
    override val aliases = listOf("remind")
    override val summary = "Send a local notification, now or after a delay"
    override val usage = "notify [-t 10m] <text>"
    override val manual = """
        |notify — local notifications
        |
        |  notify hello             immediate notification
        |  notify -t 25m tea ready  reminder in 25 minutes (also 30s, 2h)
        |First use opens notification settings if notifications are disabled.
        |Reminders are approximate and cleared on reboot.
    """.trimMargin()

    override fun execute(args: List<String>, ctx: CommandContext): CommandResult {
        var rest = args
        var delayMs = 0L
        if (rest.firstOrNull() == "-t") {
            delayMs = parseDelay(rest.getOrNull(1)) ?: return CommandResult.error("notify: invalid duration (e.g. 30s, 10m, 2h; max 24h)")
            rest = rest.drop(2)
        }
        val text = rest.joinToString(" ").trim().take(500)
        if (text.isEmpty()) return CommandResult.error("Usage: $usage")
        val app = ctx.appContext
        if (Build.VERSION.SDK_INT >= 33 &&
            app.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            // La UI pide el permiso (lista cerrada) y reintenta esta línea una sola vez.
            val retry = "notify " + args.joinToString(" ") { a -> if (a.any { it.isWhitespace() || it == '"' }) "'" + a.replace("'", "") + "'" else a }
            return CommandResult(
                lines = listOf(OutputLine("notify: notification permission required.", OutputLine.Kind.INFO)),
                action = CommandResult.Action.REQUEST_NOTIFICATIONS,
                actionArg = retry,
            )
        }
        if (!Notifier.canPost(app)) {
            Notifier.openSettings(app)
            return CommandResult.error("notify: notifications are disabled. Enable them on the settings screen and try again.")
        }
        return if (delayMs == 0L) {
            Notifier.post(app, text)
            CommandResult.info("Notification sent.")
        } else if (Notifier.schedule(app, text, delayMs)) {
            CommandResult.info("Reminder scheduled in ${args[1]}.")
        } else {
            CommandResult.error("notify: could not schedule reminder.")
        }
    }

    companion object {
        /** 30s, 10m, 2h (sin sufijo = minutos). Entre 1 segundo y 24 horas. */
        fun parseDelay(s: String?): Long? {
            val t = s?.trim() ?: return null
            val m = Regex("^(\\d{1,5})([smh]?)$").find(t) ?: return null
            val n = m.groupValues[1].toLongOrNull() ?: return null
            val ms = when (m.groupValues[2]) {
                "s" -> n * 1000
                "h" -> n * 3_600_000
                else -> n * 60_000
            }
            return ms.takeIf { it in 1000..86_400_000 }
        }
    }
}

/**
 * Abre el Historial de notificaciones nativo de Android (sin permisos sensibles ni
 * servicios exportados), con respaldos seguros a los ajustes de notificaciones del sistema.
 */
class NotifCommand(
    private val launcher: (Context, String) -> Boolean = ::tryStartAction,
) : Command {

    override val name = "notif"
    override val aliases = listOf("notifs")
    override val summary = "Open Android notification history"
    override val usage = "notif"
    override val manual = """
        |notif — notification history
        |
        |Alias: notifs
        |
        |Usage
        |  notif    open Android's native Notification History (falls back to notification settings)
        |
        |Uses standard Android settings intents only (no extra permissions).
        |To send a local reminder from the terminal, use 'notify'.
    """.trimMargin()

    override fun execute(args: List<String>, ctx: CommandContext): CommandResult =
        run(args) { action -> launcher(ctx.appContext, action) }

    internal fun run(args: List<String>, tryOpen: (String) -> Boolean): CommandResult {
        if (args.isNotEmpty()) {
            return CommandResult.error("Usage: $usage")
        }
        for (target in FALLBACK_CHAIN) {
            if (tryOpen(target.action)) {
                return CommandResult.info(target.message)
            }
        }
        return CommandResult.error("notif: could not open Android notification settings.")
    }

    internal data class Target(val action: String, val message: String)

    companion object {
        const val ACTION_NOTIFICATION_HISTORY = "android.settings.NOTIFICATION_HISTORY"
        const val ACTION_ALL_APPS_NOTIFICATION_SETTINGS = "android.settings.ALL_APPS_NOTIFICATION_SETTINGS"
        const val ACTION_APP_NOTIFICATION_SETTINGS = Settings.ACTION_APP_NOTIFICATION_SETTINGS
        const val ACTION_SETTINGS = Settings.ACTION_SETTINGS

        internal val FALLBACK_CHAIN: List<Target> = listOf(
            Target(ACTION_NOTIFICATION_HISTORY, "Opening notification history…"),
            Target(ACTION_ALL_APPS_NOTIFICATION_SETTINGS, "Opening notification settings…"),
            Target(ACTION_APP_NOTIFICATION_SETTINGS, "Opening app notification settings…"),
            Target(ACTION_SETTINGS, "Opening system settings…"),
        )

        private fun tryStartAction(context: Context, action: String): Boolean = try {
            val intent = Intent(action).apply {
                if (action == ACTION_APP_NOTIFICATION_SETTINGS) {
                    putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                }
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }
}
