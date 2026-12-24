package org.nivoshell.penguinshell.full.linux

import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.LinkOption

/** Ajustes mínimos del rootfs para funcionar bajo proot en Android. Idempotente. */
object Bootstrap {
 /** DNS públicos documentados: Quad9 y Cloudflare. */
    const val RESOLV_CONF = "nameserver 9.9.9.9\nnameserver 1.1.1.1\n"
 /** con el hostname por defecto (el real lo escribe [writeHostname]). */
    val HOSTS: String get() = ShellScripts.hostsFile(org.nivoshell.penguinshell.core.HostnameRule.DEFAULT)
 /** Bajo proot el usuario _apt no puede bajar privilegios. */
    const val APT_CONF = "APT::Sandbox::User \"root\";\n"
    const val APT_CONF_NAME = "99terminal-launcher"
 /**
 * bash avisa del directorio actual (OSC 7) y guarda el historial tras cada orden,
 * para que la predicción en gris acierte con rutas e historial. Todo queda dentro del rootfs.
 */
    const val PROFILE_NAME = "tl-cwd.sh"
    val PROFILE = "# PenguinShell: directorio actual (OSC 7) e historial al dia. Solo local.\n" +
        "if [ -n \"${'$'}BASH_VERSION\" ]; then\n" +
        "  __tl_prompt() { history -a; printf '\\033]7;file://localhost%s\\007' \"${'$'}PWD\"; }\n" +
        "  HISTCONTROL=ignorespace\n" +
        "  shopt -s histappend\n" +
        "  case \";${'$'}{PROMPT_COMMAND:-};\" in *\";__tl_prompt;\"*) ;; " +
        "*) PROMPT_COMMAND=\"__tl_prompt${'$'}{PROMPT_COMMAND:+;${'$'}PROMPT_COMMAND}\" ;; esac\n" +
        "fi\n"

 /** ningún servicio arranca solo al instalarlo con apt. */
    const val POLICY_RC = "#!/bin/sh\n# PenguinShell: no service starts on its own.\nexit 101\n"

 /**
 * apt solo por HTTPS. La imagen de Debian no trae ca-certificates, así que se
 * usan las CA del sistema Android (solo lectura, solo las del sistema, no las del usuario).
 */
    const val CA_BUNDLE = "/etc/ssl/certs/tl-android-ca.pem"
    const val DEBIAN_CA = "/etc/ssl/certs/ca-certificates.crt"
    val ANDROID_CA_DIRS = listOf(File("/apex/com.android.conscrypt/cacerts"), File("/system/etc/security/cacerts"))
    private val PEM = Regex("-----BEGIN CERTIFICATE-----[A-Za-z0-9+/=\\s]+-----END CERTIFICATE-----")
    private val DEBIAN_HTTP = Regex("http://(deb|security)\\.debian\\.org/")
    val SOURCES = listOf("etc/apt/sources.list.d/debian.sources", "etc/apt/sources.list")

 /** Bloques PEM de la primera carpeta de CA que tenga alguno. "" si no hay. */
    fun caBundle(dirs: List<File>): String {
        for (d in dirs) {
            val files = d.listFiles()?.filter { it.isFile }?.sortedBy { it.name } ?: continue
            val sb = StringBuilder()
            for (f in files) runCatching { PEM.findAll(f.readText()).forEach { sb.append(it.value).append('\n') } }
            if (sb.isNotEmpty()) return sb.toString()
        }
        return ""
    }

 /** Debian a https://deb.debian.org/ (security.debian.org/debian-security = deb.debian.org/debian-security). Suites intactas. */
    fun httpsSources(text: String): String = DEBIAN_HTTP.replace(text, "https://deb.debian.org/")

 /**
 * programa conocido que no está instalado → qué paquete lo trae, en vez de un seco
 * «command not found». Solo escribe un mensaje (nunca instala ni ejecuta nada). Para cualquier
 * otra orden, el mensaje de siempre de bash.
 */
    const val NOTFOUND_NAME = "tl-notfound.sh"
    val NOTFOUND_PROFILE: String = (
        "# PenguinShell: sugiere el paquete de apt de los programas habituales. Solo muestra un mensaje.\n" +
        "if [ -n \"¤BASH_VERSION\" ]; then\n" +
        "  command_not_found_handle() {\n" +
        "    local p=\"\"\n" +
        "    case \"¤1\" in\n" +
        "      nano) p=nano;; vim|vi) p=vim;; less) p=less;; git) p=git;; python3|python) p=python3;;\n" +
        "      htop) p=htop;; man) p=man-db;; ssh|scp|sftp|ssh-keygen) p=openssh-client;; curl) p=curl;;\n" +
        "      wget) p=wget;; tmux) p=tmux;; top|ps|free|pgrep|pkill|watch) p=procps;;\n" +
        "      rsync) p=rsync;; jq) p=jq;; screen) p=screen;; dig|nslookup|host) p=dnsutils;; ping) p=iputils-ping;;\n" +
        "      traceroute) p=traceroute;; nmap) p=nmap;; nc|netcat) p=netcat-openbsd;; whois) p=whois;; tree) p=tree;;\n" +
        "      ip|ss) p=iproute2;; unzip) p=unzip;; zip) p=zip;; file) p=file;; lsof) p=lsof;; mtr) p=mtr-tiny;;\n" +
        "      systemctl|service|journalctl|reboot|shutdown)\n" +
        "        printf '%s: aquí no hay systemd. Arranca los programas directamente; mira: tl-limits\\n' \"¤1\" >&2; return 127;;\n" +
        "    esac\n" +
        "    if [ -n \"¤p\" ]; then\n" +
        "      printf '%s: no está instalado. Instálalo con: sudo apt install %s (o con un perfil: tl-setup list)\\n' \"¤1\" \"¤p\" >&2\n" +
        "    else\n" +
        "      printf 'bash: %s: orden no encontrada\\n' \"¤1\" >&2\n" +
        "    fi\n" +
        "    return 127\n" +
        "  }\n" +
        "fi\n").replace('¤', '$')

 /** Debian: apt.conf, fuentes https y `policy-rc.d`. */
    fun apply(rootfs: File, caDirs: List<File> = ANDROID_CA_DIRS, family: RootfsSpec.Family = RootfsSpec.Family.APT,
              host: String = org.nivoshell.penguinshell.core.HostnameRule.DEFAULT) {
        val etc = realDir(rootfs, "etc")
        writeReplacing(File(etc, "resolv.conf"), RESOLV_CONF)
        writeHostname(rootfs, host)
        writeReplacing(File(realDir(rootfs, "etc/profile.d"), PROFILE_NAME), PROFILE)
        writeReplacing(File(realDir(rootfs, "etc/profile.d"), NOTFOUND_NAME), NOTFOUND_PROFILE)
 // herramientas reales en /usr/local/bin (perfiles de apt y límites de proot).
        val bin = realDir(rootfs, "usr/local/bin")
        MobilePackages.install(bin)
        writeExecutable(File(bin, "tl-setup"), org.nivoshell.penguinshell.core.LinuxProfiles.script())
        writeExecutable(File(bin, "tl-limits"), org.nivoshell.penguinshell.core.LinuxLimits.script())
        realDir(rootfs, "root")
        val tmp = realDir(rootfs, "tmp")
 // Todo corre con el uid de la app: bastan los permisos del dueño (nada world-readable/writable).
        tmp.setReadable(true); tmp.setWritable(true); tmp.setExecutable(true)
        val apt = realDir(rootfs, "etc/apt/apt.conf.d")
        val ca = caBundle(caDirs)
        if (ca.isNotEmpty()) writeReplacing(File(realDir(rootfs, "etc/ssl/certs"), CA_BUNDLE.substringAfterLast('/')), ca)
 // Copiadas, no montadas. En cuanto apt instala el ca-certificates de Debian (firmado), se usa el suyo.
        val debianCa = File(rootfs, DEBIAN_CA.removePrefix("/"))
        val caInfo = when {
            Files.isRegularFile(debianCa.toPath(), LinkOption.NOFOLLOW_LINKS) && debianCa.length() > 0 -> DEBIAN_CA
            ca.isNotEmpty() -> CA_BUNDLE
            else -> null
        }
        writeReplacing(File(apt, APT_CONF_NAME), APT_CONF + if (caInfo != null) "Acquire::https::CaInfo \"$caInfo\";\n" else "")
        for (rel in SOURCES) {
            val f = File(rootfs, rel)
            if (!Files.isRegularFile(f.toPath(), LinkOption.NOFOLLOW_LINKS)) continue
            val old = f.readText()
            val new = httpsSources(old)
            if (new != old) { realDir(rootfs, rel.substringBeforeLast('/')); writeReplacing(f, new) }
        }
        if (family.policyRc) {
            val policy = File(realDir(rootfs, "usr/sbin"), "policy-rc.d")
            writeReplacing(policy, POLICY_RC)
            try { Files.setPosixFilePermissions(policy.toPath(), java.nio.file.attribute.PosixFilePermissions.fromString("rwx------")) }
            catch (_: UnsupportedOperationException) { }
        }
    }

 /**
 * /etc/hostname, /etc/hosts y el PS1 fijo de /etc/bash.bashrc con [host]
 * (validado con HostnameRule antes de llegar aquí). Temporal + fsync + rename.
 */
    fun writeHostname(rootfs: File, host: String) {
        require(org.nivoshell.penguinshell.core.HostnameRule.isValid(host)) { "nombre de equipo no válido" }
        val etc = realDir(rootfs, "etc")
        for (n in listOf("hostname", "hosts", "bash.bashrc")) {
            if (Files.isSymbolicLink(File(etc, n).toPath())) throw java.io.IOException("no se sobrescribe un enlace: $n")
        }
        writeAtomic(File(etc, "hostname"), ShellScripts.hostnameFile(host))
        writeAtomic(File(etc, "hosts"), ShellScripts.hostsFile(host))
        val rc = File(etc, "bash.bashrc")
        val old = if (Files.isRegularFile(rc.toPath(), LinkOption.NOFOLLOW_LINKS)) rc.readText() else ""
        writeAtomic(rc, ShellScripts.withBashrcBlock(old, host))
    }

 /**
 * Escritura atómica: temporal en la misma carpeta real, fsync y rename. El padre tiene que ser
 * un directorio real (lstat, sin seguir enlaces) y [f] no puede ser un enlace: si lo es, no se
 * escribe nada (ni se sigue el destino). Un temporal que sea enlace se borra (el enlace, no el destino).
 */
    fun writeAtomic(f: File, text: String, perms: String = "rw-------") {
        val dest = f.toPath()
        val parent = dest.parent ?: throw java.io.IOException("sin carpeta: ${f.path}")
        if (Files.isSymbolicLink(parent) || !Files.isDirectory(parent, LinkOption.NOFOLLOW_LINKS)) {
            throw java.io.IOException("la carpeta no es una carpeta real: ${f.path}")
        }
        if (Files.isSymbolicLink(dest)) throw java.io.IOException("no se sobrescribe un enlace: ${f.path}")
        val tmp = parent.resolve(".${f.name}.tl-tmp")
        if (Files.exists(tmp, LinkOption.NOFOLLOW_LINKS) || Files.isSymbolicLink(tmp)) Files.deleteIfExists(tmp)
        java.io.FileOutputStream(tmp.toFile()).use { o -> o.write(text.toByteArray(Charsets.UTF_8)); o.fd.sync() }
        try { Files.setPosixFilePermissions(tmp, java.nio.file.attribute.PosixFilePermissions.fromString(perms)) }
        catch (_: UnsupportedOperationException) { }
        Files.move(tmp, dest, java.nio.file.StandardCopyOption.REPLACE_EXISTING, java.nio.file.StandardCopyOption.ATOMIC_MOVE)
    }

 /** Carpeta real dentro del rootfs; falla si algún tramo es un symlink. */
 /** Carpeta del rootfs creada sin seguir enlaces (para [LinuxMigration]). */
    internal fun dir(rootfs: File, rel: String): File = realDir(rootfs, rel)

    private fun realDir(rootfs: File, rel: String): File {
        var cur = rootfs
        for (part in rel.split('/')) {
            cur = File(cur, part)
            val p = cur.toPath()
            if (Files.isSymbolicLink(p)) throw IOException("enlace inesperado: $rel")
            if (!Files.exists(p, LinkOption.NOFOLLOW_LINKS)) Files.createDirectory(p)
            else if (!Files.isDirectory(p, LinkOption.NOFOLLOW_LINKS)) throw IOException("no es una carpeta: $rel")
        }
        return cur
    }

 /** como [writeReplacing] pero ejecutable por el dueño (rwx------). */
    private fun writeExecutable(f: File, text: String) {
        writeReplacing(f, text)
        try { Files.setPosixFilePermissions(f.toPath(), java.nio.file.attribute.PosixFilePermissions.fromString("rwx------")) }
        catch (_: UnsupportedOperationException) { f.setExecutable(true, true) }
    }

    private fun writeReplacing(f: File, text: String) {
        Files.deleteIfExists(f.toPath()) // si era un symlink, se borra el enlace, no su destino
        f.writeText(text)
        try { Files.setPosixFilePermissions(f.toPath(), java.nio.file.attribute.PosixFilePermissions.fromString("rw-------")) }
        catch (_: UnsupportedOperationException) { }
    }
}
