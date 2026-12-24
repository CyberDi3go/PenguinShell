/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.api

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

/*
 * 2.0.0-alpha1: contrato UI ↔ LÓGICA para la sesión Linux (PLAN-2.0.md §7.1, fijado el 24-nov).
 * La UI solo depende de estas dos interfaces; `full` las implementa en src/full/.
 */

/** Una sesión interactiva (proot sobre un pty). */
interface ShellSession {
 /** Salida ya decodificada en UTF-8, sin cortar caracteres multibyte entre trozos. Puede llevar ANSI/VT. */
    val output: Flow<String>

 /** Envía texto tal cual al pty. Ctrl-X llega como su carácter de control. La UI lo llama en el hilo principal. */
    fun write(text: String)

 /** Tamaño visible de la terminal en columnas y filas. */
    fun resize(cols: Int, rows: Int)

 /** true mientras la sesión está viva; al pasar a false la UI vuelve a la shell del launcher. */
    val isRunning: StateFlow<Boolean>

    fun close()

 /**
 * estado del eco del pty (flag ECHO de `tcgetattr` sobre el master). false = eco
 * apagado (se está pidiendo una contraseña), true = eco normal, null = no se sabe (la UI usa una
 * heurística por el texto del prompt). Puede llamarse desde cualquier hilo: debe ser inmediato.
 */
    fun echoEnabled(): Boolean? = null

 /**
 * bytes tal cual al pty, sin pasar por String (contraseñas). La sesión hace su copia
 * y la pone a cero tras escribirla; quien llama pone a cero la suya al volver. Por defecto no hace nada.
 */
    fun writeBytes(bytes: ByteArray) = Unit

 /**
 * manda [sig] (2, 9 o 15) SOLO al grupo en primer plano del pty (nano, vim…), nunca a la
 * shell ni a toda la sesión. false si no hay programa en primer plano o no se pudo.
 */
    fun signalForeground(sig: Int): Boolean = false
}

/** Sound and Firefox are added once to a Debian without them. See DesktopPrograms. */
enum class DesktopSetup { Adding, Added, Failed, NoRoom }
private val NoDesktopSetup: StateFlow<DesktopSetup?> = kotlinx.coroutines.flow.MutableStateFlow(null)

/** Inyectado por flavor: en `play` (y por defecto en `main`) es [NoLinuxProvider]; en `full`, el real. */
interface LinuxProvider {
    /** A dedicated PRoot process with no connection to the terminal input stream. */
    fun openDesktop(): ShellSession? = null
    fun currentDesktop(): ShellSession? = null
    fun desktopInstalled(): Boolean = false
    /** What happens to the programs that Debian lacks, or null when there is nothing to say. */
    val desktopSetup: StateFlow<DesktopSetup?> get() = NoDesktopSetup
    fun available(): Boolean
    fun open(): ShellSession?

 /**
 * predictor de LÓGICA para la sesión (PATH del rootfs, historial persistente,
 * subcomandos, rutas). null = la UI usa solo el historial en memoria de la sesión actual.
 */
    val predictor: SessionPredictor? get() = null

 /** eco del pty de la sesión activa; null si no hay sesión o no se sabe. */
    fun echoEnabled(): Boolean? = null

 /**
 * `history clear` borra también el último cwd guardado por LÓGICA (para que no se
 * restaure). No-op por defecto (play / sin Linux).
 */
    fun clearSavedCwd() {}

 /** true si falta crear el usuario de Linux: la UI muestra el asistente antes de `linux`. */
    val needsFirstBootPassword: Boolean get() = false

 /**
 * Contraseña del primer arranque. LÓGICA se queda una copia solo en memoria hasta que la pasada
 * de alta la escribe por stdin a `chpasswd` (eco apagado) y la pone a cero. Quien llama pone a
 * cero [pw] nada más volver. false = no válida (vacía, con caracteres de control o > 256).
 */
    fun setFirstBootPassword(pw: CharArray): Boolean = false

 /**
 * alta con el nombre que eligió el usuario en el asistente ([user] ya validado por la UI;
 * LÓGICA lo vuelve a validar). Bloquea (hash sha512-crypt y escritura de /etc): fuera del hilo
 * principal. Quien llama pone a cero [pw] al volver. Si devuelve false, [lastSetupError] dice por qué.
 */
    fun setFirstBootPassword(user: String, pw: CharArray): Boolean = setFirstBootPassword(pw)

 /** último fallo del alta (clase + mensaje, nunca la contraseña ni el hash); null = ninguno. */
    val lastSetupError: String? get() = null

 /** F3: distros con SHA fijada en el APK (Kali no entra). Inmediato. */
    fun distros(): List<DistroInfo> = emptyList()

 /** F3: descarga por HTTPS, comprueba la SHA fijada y extrae. Devuelve la sesión de progreso; null si [id] no existe o hay otra tarea. */
    fun installDistro(id: String): ShellSession? = null

 /** F3: cambia la distro activa (cierra la sesión actual). Bloquea: fuera del hilo principal. */
    fun switchDistro(id: String): Boolean = false

    /** Run on an I/O thread. The operation must finish before the backend releases its backup lock. */
    fun <T> withDocuments(block: (HomeDocuments) -> T): T = throw UnsupportedOperationException()

    /** Visible regular files under the Debian user's home, as a portable ZIP. Call on an IO thread. */
    fun exportUserFiles(out: java.io.OutputStream): Result<Int> =
        Result.failure(UnsupportedOperationException("export"))

 /**
 * F4: escribe en [out] un tar.gz con [launcherSettings], el home y la distro activa, sin
 * `shadow` ni `gshadow`. Bloquea: fuera del hilo principal. [out] lo abre y cierra la UI
 * (ContentResolver.openOutputStream del Uri de ACTION_CREATE_DOCUMENT).
 */
    fun exportBackup(out: java.io.OutputStream, launcherSettings: ByteArray): Result<Unit> =
        Result.failure(UnsupportedOperationException("backup"))

 /**
 * F4: valida y restaura desde [input] (Uri de ACTION_OPEN_DOCUMENT) en un temporal y cambia
 * de golpe solo si todo vale. Devuelve los ajustes del launcher para que la UI los aplique.
 * Después [needsFirstBootPassword] es true: hay que volver a pedir la contraseña.
 */
    fun importBackup(input: java.io.InputStream): Result<ByteArray> =
        Result.failure(UnsupportedOperationException("backup"))

 /** F2: true si [name] es un ejecutable del PATH del rootfs (para el launcher unificado). Inmediato, con caché. */
    fun hasGuestCommand(name: String): Boolean = false

 /**
 * F2: ejecuta [command] en el bash persistente del usuario. Si no hay sesión, la abre (bajo
 * demanda) y la orden queda en cola en el pty; si ya hay una, se escribe en ella, así que `cd`
 * y las variables se mantienen. null = Linux no instalado, ocupado instalando o falta el
 * primer arranque ([needsFirstBootPassword]). Llamar en el hilo principal: no bloquea.
 */
    fun runInShell(command: String): ShellSession? = null

 /**
 * Tras `linux red off` (si la UI pregunta «¿Reiniciar la sesión ahora?» y dice sí): cierra la
 * sesión activa, espera hasta 5 s a que acabe y abre una nueva. Bloquea: llamar fuera del hilo
 * principal. null = no se pudo (la UI vuelve a la shell del launcher).
 */
    fun restartSession(): ShellSession? = null

 /** Datos del panel de estado; null si no hay Linux. */
    fun status(): LinuxStatus? = null

 // ------------------------------------------------------------ terminal única

 /** Estado de la shell persistente (fase, root, cwd). La UI pinta el prompt desde aquí. */
    val shellState: kotlinx.coroutines.flow.StateFlow<LinuxShellState>
        get() = NO_LINUX_STATE

 /** Arranque lento, parada (idle/exit) y la oferta única de paquetes opcionales. */
    val events: Flow<LinuxEvent> get() = kotlinx.coroutines.flow.emptyFlow()

 /**
 * Como [runInShell], pero [rootSwitch] = el usuario tecleó `su`/`su -`/`sudo -i` (ya
 * traducido por core.LineRouter a `sudo -i`). Solo entonces LÓGICA intenta poner la marca
 * en la shell de root, tras comprobar por /proc que de verdad es bash hijo de sudo.
 */
    fun runInShell(command: String, rootSwitch: Boolean): ShellSession? = runInShell(command)

 /** La UI avisa de cada tecla en la línea (el usuario está escribiendo: no se para por inactividad). */
    fun noteTyping() = Unit

 /** Nombres de la caché del PATH (sin arrancar proot). Vacío si no hay Linux. */
    fun guestCommands(): Set<String> = emptySet()

 /** `set hostname`: [name] ya validado (core.HostnameRule). Escribe /etc/hostname y /etc/hosts. */
    fun setHostname(name: String): Result<Unit> = Result.failure(UnsupportedOperationException("linux"))

    fun idleMinutes(): Int = 5

 /** `set linux idle <1-30>`: false si está fuera de rango o no hay Linux. */
    fun setIdleMinutes(minutes: Int): Boolean = false

 /**
 * TAB con bash libre: consulta oculta a la completion real de bash (la línea va en base64,
 * nunca evaluada; si lleva `$`, `` ` ``, `;`, `|`, `&`, `<`, `>`, comillas o controles no se
 * consulta). Devuelve las palabras SIN escapar, ya sin caracteres de control, y los
 * directorios acabados en `/`. Bloquea hasta 2 s: fuera del hilo principal. null = no se
 * pudo (bash no está libre, línea no segura o sin respuesta).
 */
    fun completeWords(line: String): List<String>? = null

 /**
 * completion programable de bash con la LÍNEA entera hasta el cursor (COMP_WORDS/COMP_LINE, sudo, apt install
 * <paquete>, git...). La línea viaja en base64 y nunca se evalúa. Devuelve los candidatos sin escapar (con
 * [org.nivoshell.penguinshell.core.WordCompletion.TRUNCATED] si había más); lista vacía = nada que completar;
 * null = no hay shell libre, línea no segura o sin respuesta (hasta ~3,5 s): se usa el camino por palabra.
 */
    fun completeLine(line: String): List<String>? = null

 /**
 * -d (§24.9): TAB con bash libre. Consulta oculta a bash (compgen -c para la primera palabra, compgen -f
 * para el resto, carpetas con `/`), sin eco, sin historial y sin dejar nada en readline. La palabra se parsea y
 * des-escapa aquí y viaja a bash en base64 (nunca se evalúa). Bloquea hasta 2 s: llamar fuera del hilo principal.
 * null = no se puede (bash no está libre o hay una orden en marcha, palabra con `$`, comilla invertida,
 * comodines, paréntesis o comilla sin cerrar, o bash no contestó). Contrato exacto en [Completion].
 */
    fun complete(line: String, cursor: Int = line.length): Completion? = null

 /**
 * -d (§24.9): la forma mínima de [complete]. [word] es un dato literal (ya sin escapes) que viaja en base64 y
 * se pasa a bash tras `--` (`compgen -c -- word` / `compgen -f -- word`), nunca evaluado. Devuelve los nombres SIN
 * escapar (carpetas acabadas en `/`; `~` se conserva); si hay más de 199 acaba con el centinela
 * [org.nivoshell.penguinshell.core.WordCompletion.TRUNCATED]. Bloquea hasta 2 s: llamar fuera del hilo
 * principal. null = shell no libre o sin respuesta.
 */
    fun complete(word: String, kind: Completion.Kind): List<String>? = null

 /** Respuesta a [LinuxEvent.ExtrasOffer]. Con sí, devuelve la sesión donde corre la instalación. */
    fun answerExtrasOffer(accept: Boolean): ShellSession? = null

 /** Parada limpia (orden `exit` en la shell de usuario o «Close Linux»). */
    fun stopShell() = Unit

 /**
 * tamaño de la rejilla que pinta la UI (columnas y filas, nunca 0). Idempotente.
 * Se aplica a la PTY viva (TIOCSWINSZ → SIGWINCH) y se recuerda para el siguiente arranque, que
 * ya nace con este tamaño en vez de 80×24. La UI lo llama al medir, girar, abrir/cerrar el teclado
 * y cambiar el tamaño de letra.
 */
    fun setTerminalSize(cols: Int, rows: Int) = Unit

 // ------------------------------------------------------------ `linux passwd`

 /** Paso actual de `linux passwd` (ver [PasswdFlow]). La orden `linux passwd` del launcher lo arranca. */
    val passwdFlow: StateFlow<PasswdFlow> get() = NO_PASSWD_FLOW

 /** Respuesta de la UI a [PasswdFlow.ConfirmDeviceLock]. Se ignora en cualquier otro paso. */
    fun onDeviceLockResult(result: DeviceLockResult) = Unit

 /** Atajo: `true` = [DeviceLockResult.CONFIRMED], `false` = [DeviceLockResult.CANCELLED]. */
    fun onDeviceLockResult(ok: Boolean) =
        onDeviceLockResult(if (ok) DeviceLockResult.CONFIRMED else DeviceLockResult.CANCELLED)

 /**
 * Respuesta a [PasswdFlow.AskNewPassword]: la contraseña y su confirmación, tal como se teclearon (sin
 * recortar nada). LÓGICA comprueba que coinciden y que valen ([org.nivoshell.penguinshell.core.PasswordRules])
 * y **pone a cero los dos arrays antes de volver** (no los reutilices ni los pongas a cero tú antes de
 * llamar). Devuelve null si la acepta (el paso pasa a [PasswdFlow.Running]) o el motivo en una línea
 * (sin la contraseña); con un motivo, el paso sigue en [PasswdFlow.AskNewPassword] y se puede repetir.
 * Rápido: llamar desde el hilo principal.
 */
    fun onNewPassword(password: CharArray, confirmation: CharArray): String? {
        password.fill('\u0000'); confirmation.fill('\u0000')
        return "linux passwd: no disponible"
    }

 /** Cancela `linux passwd` en cualquier paso salvo [PasswdFlow.Running]. No cambia nada. */
    fun cancelPasswd() = Unit

 /**
 * pestañas. null si se puede abrir una terminal Debian más; si no, el motivo en una línea.
 * Por defecto (play / sin Linux) no hay pestañas.
 */
    fun tabUnavailableReason(): String? = "tab: las pestañas de Debian necesitan Linux (versión completa)"

 /**
 * abre una terminal Debian independiente (su propio proot, pty y bash con su historial
 * `~/.bash_history_tab<index>`). Fuera del hilo principal. null si no se pudo.
 */
    fun openTab(index: Int, cols: Int, rows: Int): ShellSession? = null

    /** Como [openTab], pero ejecuta [script] con `/bin/sh -c` en lugar de abrir una terminal vacía. */
    fun openTab(index: Int, cols: Int, rows: Int, script: String?): ShellSession? =
        if (script == null) openTab(index, cols, rows) else null

    /** Deja los servidores guardados en `~/.ssh` de Debian. null = hecho; si no, el motivo. Fuera del hilo principal. */
    fun writeSshConfig(text: String): String? = "Debian no está disponible"

 /** la pestaña [slot] se ha tocado o mirado: no cuenta como ociosa (reposo de pestañas). */
    fun touchTab(slot: Int) = Unit

 /**
 * la UI dice si la app está en primer plano y qué pestaña extra se está mirando
 * ([visibleSlot] null = pestaña 1). Al volver a primer plano, la visible se toca.
 */
    fun setTabWatch(foreground: Boolean, visibleSlot: Int?) = Unit
}

/** Estado fijo de [LinuxProvider.passwdFlow] sin Linux. */
val NO_PASSWD_FLOW: StateFlow<PasswdFlow> = kotlinx.coroutines.flow.MutableStateFlow(PasswdFlow.Idle)

/** Estado fijo de [LinuxProvider.shellState] sin Linux (play o antes de enganchar full). */
val NO_LINUX_STATE: StateFlow<LinuxShellState> = kotlinx.coroutines.flow.MutableStateFlow(LinuxShellState())

/** Panel de estado. [networkOn] = interruptor `linux red`; [usedBytes] = tamaño del rootfs. */
data class DistroInfo(val id: String, val name: String, val installed: Boolean, val active: Boolean, val sizeBytes: Long)

data class LinuxStatus(
    val user: String?,
    val networkOn: Boolean,
    val usedBytes: Long,
    val distro: String,
    val version: String,
)

/** Sin Linux: lo que usa `main` hasta que `full` instala el suyo en `AppDependencies.linuxProvider`. */
object NoLinuxProvider : LinuxProvider {
    override fun available(): Boolean = false
    override fun open(): ShellSession? = null
}
