package org.nivoshell.penguinshell.full.linux

import java.io.File

/** Línea de órdenes y entorno de proot. El invitado arranca con un entorno limpio (env -i). */
object ProotCommand {
    data class Spec(val path: String, val argv: List<String>, val env: List<String>, val cwd: String)

    const val GUEST_PATH = "/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin:/usr/local/games:/usr/games"
 // rseq=0: glibc 2.41 no llama a rseq, que el seccomp de zygote castiga con SIGSYS.
    val GUEST_ENV = listOf("HOME=/root", "TERM=xterm-256color", "LANG=C.UTF-8", "PATH=$GUEST_PATH", "GLIBC_TUNABLES=glibc.pthread.rseq=0")

 /**
 * además de `-b /dev`, los dispositivos básicos uno a uno,
 * para que el invitado vea siempre los de Android aunque el rootfs traiga ficheros propios en /dev.
 * Solo los que existen en el host (proot avisa por stderr de un bind inexistente).
 */
    val DEV_BINDS = listOf("/dev/null", "/dev/zero", "/dev/random", "/dev/urandom", "/dev/tty", "/dev/pts")

    fun devBinds(exists: (String) -> Boolean = { File(it).exists() }): List<String> =
        DEV_BINDS.filter(exists).flatMap { listOf("-b", it) }

 /**
 * carpeta compartida con Android SIN permisos nuevos: la carpeta externa propia de la app
 * (`Android/data/<paquete>/files/shared`, accesible por USB o con el gestor de archivos del sistema)
 * se ve dentro de Debian en [SHARED_GUEST]. Solo si existe.
 */
    const val SHARED_GUEST = "/mnt/shared"

 /**
 * [dir] es un directorio REAL (no un enlace simbólico, sin seguirlo) y su ruta canónica está
 * dentro de [base] (la carpeta externa propia de la app). Si no, no se monta /mnt/shared.
 */
    fun safeSharedDir(base: File, dir: File): Boolean = runCatching {
        val p = dir.toPath()
        if (!java.nio.file.Files.isDirectory(p, java.nio.file.LinkOption.NOFOLLOW_LINKS)) return false
        if (java.nio.file.Files.isSymbolicLink(p)) return false
        val canonBase = base.canonicalFile.toPath()
        val canon = dir.canonicalFile.toPath()
        canon != canonBase && canon.startsWith(canonBase) && canon.parent == canonBase
    }.getOrDefault(false)

    fun sharedBind(shared: File?): List<String> =
        if (shared != null && shared.isDirectory && !shared.absolutePath.contains(':')) listOf("-b", "${shared.absolutePath}:$SHARED_GUEST") else emptyList()

 /** Carpeta temporal privada de proot (dentro de cacheDir, 0700). */
    fun tmpDir(cacheDir: File) = File(cacheDir, "proot-tmp")

 /** cada pestaña extra tiene su carpeta temporal de proot (la limpieza de una no toca la de otra). */
    fun tabTmpDir(cacheDir: File, slot: Int) = File(cacheDir, "$TAB_TMP_PREFIX${slot.coerceIn(1, 99)}")
    const val TAB_TMP_PREFIX = "proot-tmp-tab"

 /**
 * como [safeSharedDir]: [dir] es un directorio REAL (NOFOLLOW_LINKS, no enlace) y su ruta
 * canónica es hija directa de [base] (cacheDir). Si no, no se lista ni se vacía.
 */
    fun safeTmpDir(base: File, dir: File): Boolean = runCatching {
        val p = dir.toPath()
        if (!java.nio.file.Files.isDirectory(p, java.nio.file.LinkOption.NOFOLLOW_LINKS)) return false
        if (java.nio.file.Files.isSymbolicLink(p)) return false
        val canonBase = base.canonicalFile.toPath()
        val canon = dir.canonicalFile.toPath()
        canon != canonBase && canon.startsWith(canonBase) && canon.parent == canonBase
    }.getOrDefault(false)

    fun allTabTmpDirs(cacheDir: File): List<File> =
        cacheDir.listFiles()?.filter { it.name.startsWith(TAB_TMP_PREFIX) && safeTmpDir(cacheDir, it) } ?: emptyList()

 /**
 * [user] null = root falso (-0, como ; solo para la pasada de alta). Con usuario:
 * uid 1000 (-i), home y variables suyas. [script] se corre con /bin/sh -c en vez de bash -l.
 */
    internal fun desktopBinds(dir: File, versionReadable: Boolean): List<String> {
        val path = dir.absolutePath
        require(':' !in path)
        return buildList {
            add("-b"); add("$path:/mnt/desk")
            add("-b"); add("$path/shm:/dev/shm")
            // Android keeps its own input devices to itself. The library of the image
            // for connections gains the controllers, only during this session.
            add("-b"); add("$path/input:/dev/input")
            // The connection of the screen, for the movements of mice and controllers.
            add("-b"); add("$path/x11:/tmp/.X11-unix")
            add("-b"); add("$path/ps-pad.so:/usr/local/lib/ps-accept.so")
            if (!versionReadable) {
                add("-b"); add("$path/version:/proc/version")
            }
        }
    }

    fun build(nativeLibDir: File, rootfs: File, tmpDir: File, user: String? = null, script: String? = null,
              extraGuestEnv: List<String> = emptyList(), netOffFile: File? = null, host: String? = null,
              shared: File? = null, desktopDir: File? = null, procBinds: List<String> = emptyList()): Spec {
        require(user == null || LinuxUser.isValid(user))
        val home = if (user == null) "/root" else LinuxUser.home(user)
        val guestEnv = GUEST_ENV.map { if (it.startsWith("HOME=")) "HOME=$home" else it } +
            (if (user == null) emptyList() else listOf("USER=$user", "LOGNAME=$user")) + extraGuestEnv
        val shell = if (script == null) listOf("/bin/bash", "-l") else listOf("/bin/sh", "-c", script)
        val proot = File(nativeLibDir, "libproot.so").absolutePath
        val argv = listOf(
            proot, "--kill-on-exit", "--link2symlink",
        ) + (if (user == null) listOf("-0") else listOf("-i", "${LinuxUser.UID}:${LinuxUser.UID}")) + listOf(
            "-r", rootfs.absolutePath,
            "-b", "/dev",
        ) + devBinds() + listOf(
            "-b", "/proc", "-b", "/sys",
        ) + procBinds + sharedBind(shared) + (desktopDir?.let {
            desktopBinds(it, runCatching { File("/proc/version").inputStream().use { f -> f.read() >= 0 } }.getOrDefault(false))
        } ?: emptyList()) + listOf(
            "-w", home,
            "/usr/bin/env", "-i",
        ) + guestEnv + shell
        val env = buildList {
            add("PROOT_LOADER=" + File(nativeLibDir, "libproot-loader.so").absolutePath)
            add("PROOT_TMP_DIR=" + tmpDir.absolutePath)
 // Parche 3 (BUILD): si existe este fichero, el guest no tiene red. proot quita la variable del guest.
            netOffFile?.let { add("PROOT_NET_OFF_FILE=" + it.absolutePath) }
 // nombre de uname(2). Solo en el entorno de proot; proot lo quita del guest.
            host?.takeIf { org.nivoshell.penguinshell.core.HostnameRule.isValid(it) }?.let { add("PROOT_HOSTNAME=$it") }
 // libproot.so encuentra libtalloc.so por su RUNPATH ($ORIGIN): sin LD_LIBRARY_PATH.
            add("HOME=/root")
            add("TERM=xterm-256color")
            add("LANG=C.UTF-8")
            add("PATH=/system/bin")
        }
        return Spec(proot, argv, env, rootfs.absolutePath)
    }
}
