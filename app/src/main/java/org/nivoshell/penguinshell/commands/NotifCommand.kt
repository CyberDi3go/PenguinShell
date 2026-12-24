/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.commands

import android.content.Context
import android.content.Intent
import android.provider.Settings
import org.nivoshell.penguinshell.core.Command
import org.nivoshell.penguinshell.core.CommandContext
import org.nivoshell.penguinshell.core.CommandResult

/**
 * Abre el Historial de notificaciones nativo de Android (sin permisos sensibles ni
 * servicios exportados), con respaldos seguros a los ajustes de notificaciones del sistema.
 */
class NotifCommand(
    private val launcher: (Context, String) -> Boolean = ::tryStartAction,
) : Command {

    override val name = "notif"
    override val aliases = listOf("notifs")
    override val summary = "Abre el historial de notificaciones de Android"
    override val usage = "notif"
    override val manual = """
        |notif — historial de notificaciones
        |
        |También: notifs
        |
        |Uso
        |  notif    abre el historial de Android (o los ajustes de notificaciones si no existe)
        |
        |Solo abre pantallas de ajustes de Android (sin permisos adicionales).
    """.trimMargin()

    override fun execute(args: List<String>, ctx: CommandContext): CommandResult =
        run(args) { action -> launcher(ctx.appContext, action) }

    internal fun run(args: List<String>, tryOpen: (String) -> Boolean): CommandResult {
        if (args.isNotEmpty()) {
            return CommandResult.error("Uso: $usage")
        }
        for (target in FALLBACK_CHAIN) {
            if (tryOpen(target.action)) {
                return CommandResult.info(target.message)
            }
        }
        return CommandResult.error("notif: no se pudieron abrir los ajustes de notificaciones de Android.")
    }

    internal data class Target(val action: String, val message: String)

    companion object {
        const val ACTION_NOTIFICATION_HISTORY = "android.settings.NOTIFICATION_HISTORY"
        const val ACTION_ALL_APPS_NOTIFICATION_SETTINGS = "android.settings.ALL_APPS_NOTIFICATION_SETTINGS"
        const val ACTION_APP_NOTIFICATION_SETTINGS = Settings.ACTION_APP_NOTIFICATION_SETTINGS
        const val ACTION_SETTINGS = Settings.ACTION_SETTINGS

        internal val FALLBACK_CHAIN: List<Target> = listOf(
            Target(ACTION_NOTIFICATION_HISTORY, "Abriendo el historial de notificaciones…"),
            Target(ACTION_ALL_APPS_NOTIFICATION_SETTINGS, "Abriendo los ajustes de notificaciones…"),
            Target(ACTION_APP_NOTIFICATION_SETTINGS, "Abriendo los ajustes de notificaciones de la app…"),
            Target(ACTION_SETTINGS, "Abriendo los ajustes del sistema…"),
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
