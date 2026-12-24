/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.full.linux

import org.nivoshell.penguinshell.api.DeviceLockResult
import org.nivoshell.penguinshell.api.PasswdFlow
import org.nivoshell.penguinshell.core.PasswordRules
import org.nivoshell.penguinshell.core.PrivateFile
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.nio.file.Files
import java.nio.file.LinkOption
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.ScheduledThreadPoolExecutor
import java.util.concurrent.TimeUnit

/**
 * aplicar una contraseña nueva al usuario de Linux sin conocer la anterior (`linux passwd`).
 *
 * - Proot APARTE `-0` (root falso), sin tty y sin PTY del usuario ([ExtrasProcess]: ProcessBuilder,
 * stdin por pipe, entorno mínimo de [ProotCommand.build]); orden FIJA [ShellScripts.PASSWD_SCRIPT].
 * - `usuario:contraseña\n` va SOLO por stdin, como bytes UTF-8, y luego se cierra. Nunca en argv, entorno,
 * log (la salida del proceso se descarta), historial, predictor ni session.v1. Los búferes se ponen a cero.
 * - Hecha SOLO si chpasswd sale con 0 Y la app relee `etc/shadow` (sin seguir enlaces) y comprueba con
 * [Sha512Crypt.verify] (sal y rondas del hash leído) que la contraseña nueva es la del usuario, y que
 * NINGUNA otra línea de shadow cambió (root sigue bloqueado). Si no, se restaura el shadow de antes
 * byte a byte y la contraseña anterior se queda como estaba.
 * - No toca `sudoers`, `sudoers.d/90-tl-user` ni `passwd`; no añade NOPASSWD.
 */
object PasswdChange {
    const val TIMEOUT_MS = 60_000L
    const val SHADOW_MAX = 1L shl 20
    const val DONE_TEXT = "Contraseña cambiada."

    sealed interface Outcome {
        data object Ok : Outcome
        data class Fail(val message: String) : Outcome
    }

    private fun fail(msg: String) = Outcome.Fail("linux passwd: $msg")

    private fun shadowFile(rootfs: File) = File(rootfs, "etc/shadow")
    private fun readShadow(rootfs: File): ByteArray? = PrivateFile.read(shadowFile(rootfs), SHADOW_MAX)
    private fun lines(b: ByteArray): List<String> = String(b, Charsets.ISO_8859_1).split('\n').filter { it.isNotEmpty() }
    private fun field(line: String, i: Int): String? = line.split(':').getOrNull(i)

    private fun realDir(f: File) = Files.isDirectory(f.toPath(), LinkOption.NOFOLLOW_LINKS)
    private fun regularFile(f: File) = Files.isRegularFile(f.toPath(), LinkOption.NOFOLLOW_LINKS)

 /** chpasswd existe como fichero normal (sin seguir enlaces en el último tramo) en `usr/sbin` o `usr/bin`. */
    fun hasChpasswd(rootfs: File): Boolean {
        val usr = File(rootfs, "usr")
        if (!realDir(usr)) return false
        return listOf("sbin", "bin").any { d ->
            val dir = File(usr, d)
            realDir(dir) && regularFile(File(dir, "chpasswd"))
        }
    }

 /** Comprobaciones previas (sin ejecutar nada): error en una línea o null. */
    fun preflight(rootfs: File, user: String): String? {
        if (!LinuxUser.isValid(user)) return "nombre de usuario no válido."
        if (!realDir(File(rootfs, "etc"))) return "falta /etc en el sistema."
        val passwd = PrivateFile.read(File(rootfs, "etc/passwd"), SHADOW_MAX)
            ?: return "no se puede leer /etc/passwd de forma segura."
        val known = lines(passwd).any { field(it, 0) == user && field(it, 2) == LinuxUser.UID.toString() }
        if (!known) return "el usuario '$user' no existe en este Linux. Escribe 'linux' para crearlo."
        val shadow = readShadow(rootfs) ?: return "no se puede leer /etc/shadow de forma segura."
        if (lines(shadow).none { field(it, 0) == user }) return "el usuario '$user' no aparece en /etc/shadow."
        if (!hasChpasswd(rootfs)) {
            return "este Linux no tiene 'chpasswd' (shadow-utils). Usa 'passwd' dentro de Linux si sabes tu contraseña."
        }
        return null
    }

    private fun codeMessage(code: Int): String = when (code) {
        -1 -> "se agotó el tiempo tras ${TIMEOUT_MS / 1000} s; la contraseña no ha cambiado."
        1 -> "el chpasswd de este Linux no admite '-c SHA512'; la contraseña no ha cambiado."
        10 -> "chpasswd no pudo actualizar el fichero de contraseñas; la contraseña no ha cambiado."
        else -> "chpasswd falló (código de salida $code); la contraseña no ha cambiado. Escribe 'linux log' para ver los detalles."
    }

 /**
 * Aplica [password] (bytes UTF-8 ya validados; quien llama los pone a cero) a [user]. Bloquea hasta
 * [timeoutMs]. [specFor] construye el proot `-0` con el script que recibe (siempre [ShellScripts.PASSWD_SCRIPT]).
 * [log] recibe solo líneas fijas (código de salida y resultado); nunca la salida del proceso ni la contraseña.
 */
    fun apply(
        rootfs: File,
        user: String,
        password: ByteArray,
        specFor: (String) -> ProotCommand.Spec,
        timeoutMs: Long = TIMEOUT_MS,
        log: (String) -> Unit = {},
    ): Outcome {
        preflight(rootfs, user)?.let { return fail(it) }
        val before = readShadow(rootfs) ?: return fail("no se puede leer /etc/shadow de forma segura.")
        val beforeLines = lines(before)
        val etc = File(rootfs, "etc")
 // Repara restos (enlaces huérfanos que bloquearían a chpasswd) y cierres viejos: sin proot.
        runCatching { L2sRepair.repair(rootfs) }
        GuestAccounts.clearLocks(etc)

        val stdin = ByteArray(user.length + 1 + password.size + 1)
        var code = -1
        try {
            val u = user.toByteArray(Charsets.US_ASCII)
            System.arraycopy(u, 0, stdin, 0, u.size)
            stdin[u.size] = ':'.code.toByte()
            System.arraycopy(password, 0, stdin, u.size + 1, password.size)
            stdin[stdin.size - 1] = '\n'.code.toByte()
            code = ExtrasProcess.run(specFor(ShellScripts.PASSWD_SCRIPT), log = { }, timeoutMs = timeoutMs, stdin = stdin)
        } finally {
            stdin.fill(0)
            GuestAccounts.clearLocks(etc)
        }
        if (code != 0) {
            val restored = restoreIfChanged(rootfs, before)
            log("chpasswd exit code: $code\nresult: failed" + (if (restored) " (shadow restored)" else "") + "\n")
            return fail(codeMessage(code))
        }
        val verified = verify(rootfs, user, password, beforeLines)
        if (!verified) {
            val restored = restoreIfChanged(rootfs, before)
            log("chpasswd exit code: 0\nresult: not verified" + (if (restored) " (shadow restored)" else "") + "\n")
            return fail("no se pudo comprobar la contraseña nueva, así que se conserva la anterior.")
        }
        log("chpasswd exit code: 0\nresult: verified\n")
        return Outcome.Ok
    }

 /** La entrada del usuario recalcula con crypt a la contraseña nueva y NINGUNA otra línea cambió. */
    private fun verify(rootfs: File, user: String, password: ByteArray, beforeLines: List<String>): Boolean {
        val after = readShadow(rootfs) ?: return false
        val afterLines = lines(after)
        val mine = afterLines.filter { field(it, 0) == user }
        if (mine.size != 1) return false
        val others = { ls: List<String> -> ls.filter { field(it, 0) != user } }
        if (others(afterLines) != others(beforeLines)) return false
        val hash = field(mine[0], 1) ?: return false
        return Sha512Crypt.verify(password, hash)
    }

 /** Si el shadow ya no es el de antes, lo deja como estaba (bytes exactos, 0600, rename atómico). */
    private fun restoreIfChanged(rootfs: File, before: ByteArray): Boolean {
        val now = readShadow(rootfs)
        if (now != null && now.contentEquals(before)) return false
        return runCatching { GuestAccounts.writeBytesAtomic(shadowFile(rootfs), before, "rw-------"); true }.getOrDefault(false)
    }
}

/**
 * la máquina de estados de `linux passwd` (sin Android, testeable). La UI solo llama a
 * [onDeviceLockResult], [onNewPassword] y [cancel]; el resto lo decide LÓGICA.
 *
 * [ProotGate] se toma al empezar (tras comprobar que Linux está parado) y se suelta SIEMPRE al terminar
 * (hecho, fallo, cancelación o tiempo agotado), así que mientras dura ninguna otra operación toca el rootfs.
 * Si la UI deja el flujo colgado más de [idleTimeoutMs], se cancela solo.
 */
class PasswdService(
    private val notice: (String) -> Unit = {},
    private val idleTimeoutMs: Long = IDLE_TIMEOUT_MS,
    private val workTimeoutMs: Long = PasswdChange.TIMEOUT_MS,
    private val async: (Runnable) -> Unit = { r -> Thread(r, "linux-passwd").apply { isDaemon = true }.start() },
 /** Solo tests: sustituye a [PasswdChange.apply]. Recibe los bytes UTF-8 de la contraseña (el servicio los borra después). */
    private val applier: ((Target, ByteArray) -> PasswdChange.Outcome)? = null,
) {
    class Target(
        val rootfs: File,
        val user: String?,
 /** proot `-0` con el script que recibe (siempre [ShellScripts.PASSWD_SCRIPT]). */
        val specFor: (String) -> ProotCommand.Spec,
 /** Linux parado de verdad (sin sesión, ni la gestionada, ni copia de seguridad). */
        val linuxStopped: () -> Boolean,
 /** Solo líneas fijas (código y resultado); nunca contraseñas ni la salida del proceso. */
        val log: (String) -> Unit = {},
        val afterChange: () -> Unit = {},
    )

    private val _flow = MutableStateFlow<PasswdFlow>(PasswdFlow.Idle)
    val flow: StateFlow<PasswdFlow> = _flow.asStateFlow()

    private var target: Target? = null
    private var owner: Any? = null
    private var watchdog: ScheduledFuture<*>? = null
    private val timer: ScheduledThreadPoolExecutor by lazy {
        ScheduledThreadPoolExecutor(1) { r -> Thread(r, "linux-passwd-timer").apply { isDaemon = true } }
            .also { it.removeOnCancelPolicy = true }
    }

 /** Hay una operación en curso (esperando a la UI o aplicando). */
    val isActive: Boolean
        @Synchronized get() = _flow.value.let { it is PasswdFlow.ConfirmDeviceLock || it is PasswdFlow.AskNewPassword || it is PasswdFlow.Running }

 /** Empieza. null = arrancado (paso [PasswdFlow.ConfirmDeviceLock]); si no, el motivo en una línea. */
    @Synchronized
    fun start(t: Target): String? {
        if (isActive) return "linux passwd: ya hay un cambio en marcha. Termínalo antes."
        val user = t.user
        if (user == null || !LinuxUser.isValid(user)) return "linux passwd: Linux todavía no tiene usuario. Escribe 'linux' para crearlo."
        if (!t.linuxStopped()) return "linux passwd: Linux está en marcha. Escribe 'exit' para pararlo y después 'linux passwd'."
        val token = Any()
        if (!ProotGate.tryAcquire(t.rootfs, token)) return "linux passwd: Linux todavía se está cerrando. Prueba otra vez en un momento."
        val err = try { PasswdChange.preflight(t.rootfs, user) } catch (e: Throwable) { "no se puede comprobar el sistema de ficheros." }
        if (err != null) {
            ProotGate.release(t.rootfs, token)
            return "linux passwd: $err"
        }
        target = t
        owner = token
        _flow.value = PasswdFlow.ConfirmDeviceLock
        arm()
        return null
    }

    @Synchronized
    fun onDeviceLockResult(result: DeviceLockResult) {
        if (_flow.value !is PasswdFlow.ConfirmDeviceLock) return
        when (result) {
            DeviceLockResult.CONFIRMED -> { _flow.value = PasswdFlow.AskNewPassword; arm() }
            DeviceLockResult.CANCELLED -> finish(PasswdFlow.Failed("linux passwd: cancelado; no ha cambiado nada."))
            DeviceLockResult.NO_SECURE_LOCK -> finish(PasswdFlow.Failed(
                "linux passwd: pon antes un bloqueo de pantalla en Android (PIN, patrón o contraseña); no ha cambiado nada."))
        }
    }

 /** Ver [org.nivoshell.penguinshell.api.LinuxProvider.onNewPassword]. Pone a cero los dos arrays. */
    fun onNewPassword(password: CharArray, confirmation: CharArray): String? {
        var bytes: ByteArray? = null
        try {
            synchronized(this) {
                if (_flow.value !is PasswdFlow.AskNewPassword) return "linux passwd: no se esperaba una contraseña."
            }
            PasswordRules.reject(password)?.let { return "linux passwd: $it." }
            if (!PasswordRules.sameChars(password, confirmation)) return "linux passwd: las contraseñas no coinciden."
            bytes = PasswordRules.utf8(password)
        } finally {
            password.fill('\u0000')
            confirmation.fill('\u0000')
        }
        val pw = bytes!!
        val t: Target
        val token: Any
        synchronized(this) {
            if (_flow.value !is PasswdFlow.AskNewPassword) { pw.fill(0); return "linux passwd: se agotó el tiempo; no ha cambiado nada." }
            t = target!!
            token = owner!!
            _flow.value = PasswdFlow.Running
            disarm()
        }
        async(Runnable { work(t, token, pw) })
        return null
    }

    private fun work(t: Target, token: Any, pw: ByteArray) {
        var outcome: PasswdChange.Outcome
        try {
            outcome = applier?.invoke(t, pw) ?: PasswdChange.apply(t.rootfs, t.user!!, pw, t.specFor, workTimeoutMs, t.log)
        } catch (e: Throwable) {
            outcome = PasswdChange.Outcome.Fail("linux passwd: algo ha fallado; la contraseña no ha cambiado.")
        } finally {
            pw.fill(0)
            ProotGate.release(t.rootfs, token)
        }
        synchronized(this) {
            target = null; owner = null
            when (outcome) {
                PasswdChange.Outcome.Ok -> {
                    runCatching { t.afterChange() }
                    _flow.value = PasswdFlow.Done
                    notice(PasswdChange.DONE_TEXT)
                }
                is PasswdChange.Outcome.Fail -> {
                    _flow.value = PasswdFlow.Failed((outcome as PasswdChange.Outcome.Fail).message)
                    notice((outcome as PasswdChange.Outcome.Fail).message)
                }
            }
        }
    }

 /** Cancela salvo en [PasswdFlow.Running]. En [PasswdFlow.Done]/[PasswdFlow.Failed] vuelve a [PasswdFlow.Idle]. */
    @Synchronized
    fun cancel() {
        when (_flow.value) {
            is PasswdFlow.ConfirmDeviceLock, is PasswdFlow.AskNewPassword ->
                finish(PasswdFlow.Failed("linux passwd: cancelado; no ha cambiado nada."))
            is PasswdFlow.Done, is PasswdFlow.Failed -> _flow.value = PasswdFlow.Idle
            else -> Unit
        }
    }

 /** Fin sin aplicar nada: suelta el candado ([ProotGate]) y publica [end]. */
    private fun finish(end: PasswdFlow.Failed) {
        disarm()
        val t = target; val o = owner
        target = null; owner = null
        if (t != null && o != null) ProotGate.release(t.rootfs, o)
        _flow.value = end
        notice(end.message)
    }

    private fun arm() {
        disarm()
        watchdog = timer.schedule({ timedOut() }, idleTimeoutMs.coerceAtLeast(1L), TimeUnit.MILLISECONDS)
    }

    private fun disarm() { watchdog?.cancel(false); watchdog = null }

    @Synchronized
    private fun timedOut() {
        val s = _flow.value
        if (s is PasswdFlow.ConfirmDeviceLock || s is PasswdFlow.AskNewPassword) {
            finish(PasswdFlow.Failed("linux passwd: se agotó el tiempo esperando el bloqueo de pantalla o la contraseña; no ha cambiado nada."))
        }
    }

    companion object {
        const val IDLE_TIMEOUT_MS = 5 * 60_000L
    }
}
