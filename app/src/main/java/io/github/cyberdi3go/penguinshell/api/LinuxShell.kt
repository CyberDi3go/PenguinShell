/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.api

/*
 * contrato LÓGICA → UI de la terminal única con Linux bajo demanda.
 * La UI pinta el prompt solo a partir de [LinuxShellState] (core.PromptFormat) y las líneas
 * «Starting Linux…» / «Linux stopped (idle)» a partir de [LinuxEvent].
 */

enum class LinuxPhase {
 /** Variante play: no hay Linux. */
    UNAVAILABLE,
    NOT_INSTALLED,
 /** Instalado y parado: cero procesos de proot, sin servicio ni notificación. */
    STOPPED,
 /** proot/bash arrancando (todavía sin la primera marca válida). */
    STARTING,
 /** La shell activa (usuario o root) está en su prompt con marca válida: se interpretan órdenes del launcher. */
    FREE,
 /** Orden en marcha o shell anidada sin marca válida: todo lo tecleado va a stdin. */
    BUSY,
 /** Parada limpia en curso. */
    STOPPING,
}

data class LinuxShellState(
    val phase: LinuxPhase = LinuxPhase.UNAVAILABLE,
 /** Usuario de Linux (el del alta) o null si no hay alta. */
    val user: String? = null,
 /** Hostname validado (RFC 1123). */
    val host: String = "android",
 /**
 * cwd con `~` para el prompt. también con Linux parado (el guardado en prefs,
 * o `~`); null solo sin Linux instalado.
 */
    val cwd: String? = null,
 /** true con la shell de root (sudo -i) en primer plano y con marca válida. */
    val root: Boolean = false,
    val lastExitCode: Int? = null,
 /** órdenes tecleadas durante el arranque que esperan a la primera marca válida. */
    val queued: Int = 0,
 /** instalación de los paquetes opcionales (proot aparte, con Linux parado). */
    val packageInstall: PackageInstall = PackageInstall.Idle,
)

/**
 * pasos de `linux passwd` (cambiar la contraseña del usuario de Linux sin saber la anterior).
 * Lo publica [LinuxProvider.passwdFlow]. LÓGICA decide y aplica; la UI solo pinta los pasos y llama
 * a [LinuxProvider.onDeviceLockResult], [LinuxProvider.onNewPassword] y [LinuxProvider.cancelPasswd].
 *
 * - [Idle]: sin operación.
 * - [ConfirmDeviceLock]: la UI comprueba `KeyguardManager.isDeviceSecure`; si es false llama a
 * `onDeviceLockResult(DeviceLockResult.NO_SECURE_LOCK)`. Si no, lanza
 * `createConfirmDeviceCredentialIntent` y responde con CONFIRMED o CANCELLED.
 * - [AskNewPassword]: la UI pide la contraseña dos veces (SecretField, misma configuración que el
 * asistente) y llama a `onNewPassword(password, confirmation)`; si devuelve un error (no coinciden,
 * vacía, control…) lo enseña y el paso sigue en [AskNewPassword].
 * - [Running]: LÓGICA aplica el cambio en un proot aparte (máx. 60 s). La UI no hace nada.
 * - [Done]: «Password changed.» (el texto también llega como [LinuxEvent.Notice]).
 * - [Failed]: [message] en una línea, sin secretos; tampoco llega como [LinuxEvent.Notice].
 *
 * [Done] y [Failed] se quedan hasta el siguiente `linux passwd`: la UI cierra sus diálogos al verlos y
 * NO escribe el texto otra vez (ya sale por [LinuxEvent.Notice]).
 */
sealed interface PasswdFlow {
    data object Idle : PasswdFlow
    data object ConfirmDeviceLock : PasswdFlow
    data object AskNewPassword : PasswdFlow
    data object Running : PasswdFlow
    data object Done : PasswdFlow
    data class Failed(val message: String) : PasswdFlow
}

/** Resultado de confirmar el bloqueo del dispositivo (respuesta de la UI a [PasswdFlow.ConfirmDeviceLock]). */
enum class DeviceLockResult { CONFIRMED, CANCELLED, NO_SECURE_LOCK }

/**
 * estado de la instalación de los paquetes opcionales. Mientras es [Running], la
 * entrada del usuario se encola (nunca llega a apt) y la UI enseña solo una línea discreta.
 */
sealed interface PackageInstall {
    data object Idle : PackageInstall
 /** Aceptada con Linux arrancado: se instala en el siguiente arranque (tras la parada). */
    data object Queued : PackageInstall
    data object Running : PackageInstall
    data object Done : PackageInstall
 /** [message] en una línea, sin salida de apt (que va a `linux log`). La oferta vuelve a salir. */
    data class Failed(val message: String) : PackageInstall
}

/**
 * [EXIT]: el usuario salió (`exit`, `logout`, Ctrl+D en un prompt válido): «Linux stopped.» sin código.
 * [CRASHED]: señal, fallo de proot o cierre sin marca válida: la UI enseña el diagnóstico con el código.
 */
enum class LinuxStopReason { IDLE, EXIT, CLOSED, CRASHED }

sealed interface LinuxEvent {
 /** Lleva más de 1 s arrancando: la UI escribe «Starting Linux…». */
    data object StartingSlow : LinuxEvent
    data object Started : LinuxEvent
 /** La UI escribe una línea gris («Linux stopped (idle)» con [LinuxStopReason.IDLE]). */
    data class Stopped(val reason: LinuxStopReason, val exitCode: Int? = null) : LinuxEvent
 /**
 * Instalaciones existentes: oferta, UNA sola vez, de instalar paquetes opcionales. La UI
 * pregunta «sí/no» y llama a [LinuxProvider.answerExtrasOffer]. Nada se instala sin el sí.
 */
    data class ExtrasOffer(val packages: List<String>, val text: String) : LinuxEvent
 /**
 * una orden encolada durante el arranque sale ahora hacia bash (ya hay marca
 * válida). La UI pinta aquí su línea `prompt + orden` (no al teclearla), así cada orden queda
 * con su prompt y su salida, en orden.
 */
    data class QueuedRun(val command: String) : LinuxEvent
 /** una línea discreta del launcher sobre la instalación de paquetes opcionales. */
    data class Notice(val text: String) : LinuxEvent
}
