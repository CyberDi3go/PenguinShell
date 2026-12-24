/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.full.linux

import java.io.File
import java.nio.file.Files
import java.nio.file.attribute.PosixFilePermissions

/** Usuario normal de Debian con el nombre del launcher saneado (si no vale, `user`). */
object LinuxUser {
    const val UID = 1000
    const val FALLBACK = "user"
    private val VALID = Regex("[a-z_][a-z0-9_-]{0,31}")
    private val RESERVED = setOf("root", "daemon", "bin", "sys", "sync", "games", "man", "lp", "mail", "news", "uucp", "proxy",
        "www-data", "backup", "list", "irc", "_apt", "nobody", "nogroup", "sudo", "adm", "staff", "users",
        "systemd-network", "systemd-timesync", "messagebus", "admin")
    fun sanitize(launcherUser: String?): String {
        val s = (launcherUser ?: "").trim().lowercase().filter { it in 'a'..'z' || it in '0'..'9' || it == '_' || it == '-' }.take(32)
        return if (VALID.matches(s) && s !in RESERVED) s else FALLBACK
    }
    fun isValid(name: String) = VALID.matches(name) && name !in RESERVED
    fun home(name: String) = "/home/$name"
    fun file(linuxDir: File) = File(linuxDir, "user")
    fun read(linuxDir: File): String? = runCatching { file(linuxDir).readText().trim() }.getOrNull()?.takeIf { isValid(it) }
    fun write(linuxDir: File, name: String) {
        require(isValid(name)); val f = file(linuxDir)
        Files.deleteIfExists(f.toPath()); f.writeText(name + "\n")
        runCatching { Files.setPosixFilePermissions(f.toPath(), PosixFilePermissions.fromString("rw-------")) }
    }
    fun clear(linuxDir: File) { runCatching { Files.deleteIfExists(file(linuxDir).toPath()) } }

 /**
 * Alta pendiente tras importar una copia: el usuario Linux de la copia (ya validado contra su
 * /etc/passwd). Si existe, el alta lo usa en lugar del usuario del launcher.
 */
    fun setupFile(dir: File) = File(dir, "setup-user")
    fun readSetup(dir: File): String? = runCatching { setupFile(dir).readText().trim() }.getOrNull()?.takeIf { isValid(it) }
    fun writeSetup(dir: File, name: String) {
        require(isValid(name)); val f = setupFile(dir)
        Files.deleteIfExists(f.toPath()); f.writeText(name + "\n")
        runCatching { Files.setPosixFilePermissions(f.toPath(), PosixFilePermissions.fromString("rw-------")) }
    }
    fun clearSetup(dir: File) { runCatching { Files.deleteIfExists(setupFile(dir).toPath()) } }

 /** Marca OSC 777 (ya no la usa el alta; se mantiene por compatibilidad). */
    const val READY_MARK = "\u001b]777;tl-ready\u0007"

 /** falta la pasada de paquetes (sudo, ca-certificates) tras el alta. */
    fun packagesFile(dir: File) = File(dir, "setup-packages")
    fun packagesPending(dir: File) = packagesFile(dir).isFile
    fun markPackagesPending(dir: File) { dir.mkdirs(); packagesFile(dir).writeText("1\n") }
    fun clearPackagesPending(dir: File) { runCatching { Files.deleteIfExists(packagesFile(dir).toPath()) } }

 /** Clase + mensaje de una excepción para pantalla y log (las de alta nunca llevan secretos). */
    fun describe(e: Throwable): String = e.javaClass.simpleName + (e.message?.let { ": " + it.take(300) } ?: "")

 /**
 * pasada de root tras el alta (el usuario ya lo creó [GuestAccounts] desde la app, sin
 * useradd/chpasswd). Solo instala sudo y ca-certificates si faltan; con `set -e`, cualquier
 * fallo acaba con código ≠0 y la app lo enseña sin deshacer el alta ni repetirla.
 * también bash-completion, procps y libterm-readline-gnu-perl (opcionales: si fallan no
 * rompen el alta). DEBIAN_FRONTEND=noninteractive solo en cada apt-get, nunca exportado.
 */
    val SETUP_SCRIPT: String get() = setupScript(RootfsSpec.Family.APT)

    fun setupScript(family: RootfsSpec.Family): String {
        val pkgs = """if ! command -v sudo >/dev/null 2>&1 || [ ! -s /etc/ssl/certs/ca-certificates.crt ]; then
  echo "Instalando sudo y ca-certificates..."
  DEBIAN_FRONTEND=noninteractive apt-get update -q || { echo "Hace falta conexión para instalar sudo."; exit 3; }
  DEBIAN_FRONTEND=noninteractive apt-get install -y -q --no-install-recommends sudo ca-certificates
fi
if [ ! -r /usr/share/bash-completion/bash_completion ] || ! command -v ps >/dev/null 2>&1 || ! ls /usr/lib/*/perl5/*/Term/ReadLine/Gnu.pm >/dev/null 2>&1; then
  echo "Instalando ${ShellScripts.EXTRAS.joinToString(", ")}..."
  DEBIAN_FRONTEND=noninteractive apt-get install -y -q --no-install-recommends ${ShellScripts.EXTRAS.joinToString(" ")} || echo "No se han podido instalar los paquetes opcionales (mira 'help linux' para instalarlos más tarde)."
fi
"""
        return """set -e
case "${'$'}TL_USER" in ''|root|*[!a-z0-9_-]*) echo "nombre de usuario no válido"; exit 2;; esac
${pkgs}echo "El usuario ${'$'}TL_USER está listo (${family.adminGroup} activado)."
"""
    }

 /**
 * Contraseña válida (§24.8: la regla única de core.PasswordRules): 1..256 caracteres, sin
 * `\n`, `\r`, NUL ni ningún carácter de control (C0, DEL, C1) y sin sustitutos sueltos. Sin trim
 * ni normalización. No crea ningún String.
 */
    fun validPassword(pw: CharArray): Boolean = org.nivoshell.penguinshell.core.PasswordRules.isValid(pw)

 /** CharArray -> UTF-8 + "\n", sin String. Los búferes intermedios se ponen a cero. */
    fun passwordLine(pw: CharArray): ByteArray {
        val bb = Charsets.UTF_8.newEncoder().encode(java.nio.CharBuffer.wrap(pw))
        val out = ByteArray(bb.remaining() + 1)
        bb.get(out, 0, out.size - 1)
        out[out.size - 1] = '\n'.code.toByte()
        if (bb.hasArray()) bb.array().fill(0)
        return out
    }
}
