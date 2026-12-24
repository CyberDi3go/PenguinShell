/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.core

/**
 * Reparto de cada línea entre el launcher, Linux y las apps (PLAN §23). Determinista, sin red y
 * sin E/S: solo consulta las funciones que recibe (la caché del PATH se lee de disco, nunca se
 * arranca proot para decidir).
 *
 * Orden de [decide] (gana la primera coincidencia):
 * 1. Prefijos explícitos: `!orden` → Linux; `@app` → abrir la app; `open <app>` → la orden
 * `open` del launcher (abre la app). `linux <sub>` con sub de [LINUX_SUBCOMMANDS] → launcher;
 * `linux <otra cosa>` → Linux.
 * 2. Órdenes propias del launcher (lista cerrada del registro; incluye `clear` y `which`).
 * Excepción: con la shell de root abierta, `exit` y `logout` van a esa shell.
 * 3. Orden de Linux: nombre en la caché del PATH del invitado, en [LINUX_COMMON] o una ruta
 * `./`, `/` o `~/`. Sin Linux instalado: [Target.NO_LINUX] con [NOT_INSTALLED] (o
 * [NOT_AVAILABLE] en play). `su`, `su -`, `su -l`, `su --login` y `sudo -i` → `sudo -i`
 * con [Route.rootSwitch] (solo así se prepara la marca de la shell de root).
 * 4. Nombre de app instalada → [Target.APP] (lo abre el launcher; nunca despierta proot).
 * 5. Nada de lo anterior → [Target.UNKNOWN] (el launcher responde «command not found»).
 */
object LineRouter {
    enum class Target { LAUNCHER, LINUX, UNKNOWN, APP, NO_LINUX }

 /**
 * [command] es lo que se manda a bash (sin el `!` ni el `linux` delante) o al launcher.
 * [rootSwitch]: el usuario escribió `su`/`su -`/`sudo -i` (ya traducido a `sudo -i`).
 */
    data class Route(val target: Target, val command: String, val rootSwitch: Boolean = false, val message: String? = null)

 /** Estado de Linux para el reparto. */
    enum class Linux { INSTALLED, NOT_INSTALLED, UNAVAILABLE }

 /** Lo que [decide] necesita saber. Todas las funciones deben ser inmediatas y sin E/S pesada. */
    class Context(
        val isLauncherCommand: (String) -> Boolean,
        val hasGuestCommand: (String) -> Boolean,
        val isApp: (String) -> Boolean = { false },
        val linux: Linux = Linux.INSTALLED,
 /** true con la shell de root (marca válida) en su prompt: `exit` vuelve al usuario. */
        val rootShell: Boolean = false,
 /**
 * la shell de USUARIO está libre en su prompt (marca válida): `exit` y
 * `logout` van a bash y paran Linux limpio («Linux stopped.»). Parado, `exit` sigue siendo
 * la salida de emergencia del launcher (y `home`/`android` lo son siempre).
 */
        val userShell: Boolean = false,
 /** lo escrito es el nombre exacto de UNA app (insensible a mayúsculas/tildes/espacios). */
        val isExactApp: (String) -> Boolean = { false },
 /** hay sesión de Linux abierta o arrancando (no hace falta despertar proot). */
        val linuxRunning: Boolean = false,
        /** Edición completa: lo que existe en Linux lo ejecuta Debian (ver [RealLinux]). */
        val realLinux: Boolean = false,
        /** Texto de un alias guardado en el launcher, o null. */
        val launcherAlias: (String) -> String? = { null },
        /** La palabra se parece a una orden del launcher (`setings`): se sugiere sin despertar Debian. */
        val looksLikeLauncher: (String) -> Boolean = { false },
    )

    const val NOT_INSTALLED = "Linux no está instalado. Escribe 'linux install debian'."
    const val NOT_AVAILABLE = "Linux no está disponible en esta versión."
    const val ROOT_COMMAND = "sudo -i"

 /** Subórdenes propias de `linux`; cualquier otra palabra tras `linux` se ejecuta en Linux. */
 // `linux passwd` (recuperar la contraseña, con Linux parado); el `passwd` normal sigue en bash.
    val LINUX_SUBCOMMANDS = setOf("install", "reset", "reinstall", "remove", "log", "red", "net", "distro", "passwd", "setup", "limits", "legacy")

    /** `linux red` y `linux red on|off` son el interruptor; `linux red ejemplo.com`, la orden de Debian. */
    private val NET_SWITCH = Regex("red(\\s+(on|off|si|sí|no|estado|status))?", RegexOption.IGNORE_CASE)

 /** `su` en cualquiera de sus formas sin usuario (root) o `sudo -i`: se traduce a [ROOT_COMMAND]. */
    fun rootSwitch(command: String): Boolean {
        val w = command.trim().split(' ', '\t').filter { it.isNotEmpty() }
        if (w.isEmpty()) return false
        return when (w[0]) {
            "su" -> w.size == 1 || (w.size == 2 && w[1] in setOf("-", "-l", "--login", "root")) ||
                (w.size == 3 && w[1] in setOf("-", "-l", "--login") && w[2] == "root")
            "sudo" -> w.size == 2 && w[1] in setOf("-i", "--login")
            else -> false
        }
    }

    private fun linuxRoute(command: String, ctx: Context): Route = when {
        ctx.linux == Linux.NOT_INSTALLED -> Route(Target.NO_LINUX, command, message = NOT_INSTALLED)
        ctx.linux == Linux.UNAVAILABLE -> Route(Target.NO_LINUX, command, message = NOT_AVAILABLE)
        rootSwitch(command) -> Route(Target.LINUX, ROOT_COMMAND, rootSwitch = true)
        else -> Route(Target.LINUX, command)
    }

 /** Reparto [line] es lo que tecleó el usuario. */
    fun decide(line: String, ctx: Context): Route = decide(line, ctx, emptySet())

    private fun decide(line: String, ctx: Context, expanded: Set<String>): Route {
        val t = line.trim()
        if (t.isEmpty()) return Route(Target.LAUNCHER, t)
 // 1. Prefijos explícitos.
        if (t.startsWith("!")) {
            // `!42`: la orden 42 de `history`, que en la edición completa es el historial de bash.
            if (ctx.realLinux && t.length > 1 && t[1].isDigit()) return linuxRoute(t, ctx)
            val cmd = t.substring(1).trimStart()
            return if (cmd.isEmpty()) Route(Target.LAUNCHER, t) else linuxRoute(cmd, ctx)
        }
        if (t.startsWith("@")) {
            val app = t.substring(1).trim()
            return if (app.isEmpty()) Route(Target.UNKNOWN, t) else Route(Target.APP, "open ${AppMatcher.quoteArg(app)}")
        }
        val first = t.substringBefore(' ').substringBefore('\t')
        val rest = t.substring(first.length).trimStart()
        if (ctx.realLinux) {
            // Un alias guardado vale igual para las dos partes: se amplía y se vuelve a decidir.
            if (first !in expanded && expanded.size < LineParser.MAX_ALIAS_DEPTH && !ctx.isLauncherCommand(first)) {
                ctx.launcherAlias(first)?.takeIf { it.isNotBlank() }?.let { body ->
                    val r = decide(RealLinux.expandAlias(body, rest), ctx, expanded + first)
                    if (r.target != Target.UNKNOWN) return if (r.target == Target.LAUNCHER) r.copy(command = t) else r
                }
            }
            // `lsapps | grep maps`: una orden del launcher dentro de una línea de shell la une bash, con
            // los programas reales a la derecha. Una cadena solo de órdenes propias no arranca Debian.
            if (ctx.linux == Linux.INSTALLED && first in RealLinux.BRIDGED && RealLinux.shellSyntax(t) &&
                !RealLinux.launcherOnlyChain(t, ctx.isLauncherCommand)) return linuxRoute(t, ctx)
        }
        if (first == "open") return Route(Target.LAUNCHER, t)
        if (first.equals("linux", ignoreCase = true) && rest.isNotEmpty()) {
            val sub = rest.substringBefore(' ').lowercase()
            val query = ctx.realLinux && sub == "red" && !NET_SWITCH.matches(rest.trim())
            return if (sub in LINUX_SUBCOMMANDS && !query) Route(Target.LAUNCHER, t) else linuxRoute(rest, ctx)
        }
        if (ctx.realLinux && ctx.linux != Linux.UNAVAILABLE && ctx.isLauncherCommand(first) &&
            !RealLinux.launcherOwns(first, rest, ctx)) return linuxRoute(t, ctx)
        if ((ctx.rootShell || ctx.userShell) && (first == "exit" || first == "logout")) return Route(Target.LINUX, t)
 // con Linux parado, `clear` a secas lo limpia el launcher (mismo efecto, sin despertar
 // proot solo para borrar la pantalla). Con Linux en marcha sigue yendo a la distro.
        if (t == "clear" && !ctx.linuxRunning && ctx.isLauncherCommand("clear")) return Route(Target.LAUNCHER, t)
 // si TODA la línea, normalizada (sin mayúsculas, espacios, tildes ni barras de escape),
 // es exactamente el nombre de una app, se abre la app: `ps app`, `psapp`, `PSApp` y `PS\ App`
 // abren «PS App». Una sola palabra de LINUX_COMMON (`nano`, `vim`, `sudo`…) va a Linux
 // (para la app: `open` o `@`). Para forzar Linux: `!orden` o `linux orden`.
        exactAppLine(t, ctx)?.let { return Route(Target.APP, "open ${AppMatcher.quoteArg(it)}") }
 // Una sola palabra de LINUX_COMMON (sin distinguir mayúsculas) va a Linux aunque
 // exactAppLine haya dicho que no es app: si no, `Nano` caería luego en isApp y se abriría.
        run {
            val plain = t.replace("\\", "").trim()
            if (plain.isNotEmpty() && plain.none { it.isWhitespace() } &&
                isCommonName(plain) && !(ctx.realLinux && ctx.isLauncherCommand(plain)) &&
                (plain.lowercase(java.util.Locale.ROOT) in LINUX_COMMON || !ctx.isLauncherCommand(plain))) return linuxRoute(t, ctx)
        }
 // `fastfetch-android` (y el resto de internos) siempre van al launcher.
        androidBase(first)?.let { base ->
            if (ctx.isLauncherCommand(base)) {
                val rewritten = if (rest.isEmpty()) base else "$base $rest"
                return Route(Target.LAUNCHER, rewritten)
            }
        }
 // un nombre de app con espacios («Home Assistant») no es la orden `home`.
        if (t.any { it.isWhitespace() } && first !in AppGhost.BASH_BUILTINS && !isLinuxName(first, ctx.hasGuestCommand) && !pathLike(t) && ctx.isExactApp(t)) return Route(Target.APP, "open ${AppMatcher.quoteArg(t)}")
 // 2. Órdenes del launcher. Con Linux instalado, las que coinciden con Linux van a la distro.
        if (ctx.isLauncherCommand(first)) {
            if (preferLinux(first, ctx)) return linuxRoute(t, ctx)
            return Route(Target.LAUNCHER, t)
        }
 // 3. Linux. si lo escrito es EXACTAMENTE el nombre de una app (sin mayúsculas, tildes
 // ni espacios) y solo choca con un programa del PATH de la distro, gana la app: «firefox» y
 // «Firefox» hacen lo mismo. Para el programa de Linux: `!firefox` o `linux firefox`.
        if (isLinuxName(first, ctx.hasGuestCommand)) {
 // solo la línea SIN argumentos (`foo bar` con `foo` en el PATH sigue siendo Linux).
            if (t.none { it.isWhitespace() } && !isCommonName(first) && first[0] != '.' && first[0] != '/' && first[0] != '~' && ctx.isExactApp(t)) {
                return Route(Target.APP, "open ${AppMatcher.quoteArg(t)}")
            }
            return linuxRoute(t, ctx)
        }
 // los builtins de bash nunca se toman por apps (igual que la predicción en gris, AppGhost).
 // con Linux sin instalar un builtin no lleva al aviso de Linux;
 // tampoco abre una app por parecido (Intro y la predicción en gris dicen lo mismo).
        if (first in AppGhost.BASH_BUILTINS) {
            return if (ctx.linux != Linux.NOT_INSTALLED) linuxRoute(t, ctx) else Route(Target.UNKNOWN, t)
        }
 // 4. Apps.
 // con espacios o argumentos solo se abre la app si TODA la línea es su nombre exacto
 // (ya comprobado arriba en exactAppLine). Antes, «ip a» abría «Buses Municipales» porque
 // «ipa» está dentro de «munici**pa**les» (coincidencia «contiene» de AppMatcher.resolve).
        val hasArgs = t.any { it.isWhitespace() }
        if (!hasArgs && !pathLike(t) && ctx.isApp(t)) return Route(Target.APP, "open ${AppMatcher.quoteArg(t)}")
 // 5. Con argumentos y sin nada que la reclame: a Linux (bash dirá «command not found» si no existe).
        if (hasArgs && !pathLike(t)) return linuxRoute(t, ctx)
        // Una palabra suelta puede ser un alias o una función de bash, o un programa que aún no está:
        // lo decide Debian, que ofrece instalarlo.
        if (ctx.realLinux && ctx.linux == Linux.INSTALLED && !pathLike(t) && !ctx.looksLikeLauncher(first)) return linuxRoute(t, ctx)
        return Route(Target.UNKNOWN, t)
    }

 /** Caracteres de shell que nunca forman parte de un nombre de app escrito a mano. */
    private val SHELL_CHARS = ("|&;<>()" + "\$" + "`*?![]{}=/~\"#%^").toSet()

 /**
 * nombre de app si la línea entera (quitando las barras de escape) es EXACTAMENTE su
 * etiqueta según [AppMatcher.isExactLabel]. Nunca con builtins de bash, rutas, opciones (`-x`),
 * metacaracteres de shell ni una orden del launcher escrita sola.
 */
 /** Tras quitar escapes: parece una ruta (`.nano`, `\.nano`, `/bin/x`, `~/x`). */
    private fun pathLike(t: String): Boolean {
        val word = t.replace("\\", "").trim().substringBefore(' ').substringBefore('\t')
        return word.startsWith(".") || word.startsWith("/") || word.startsWith("~")
    }

    fun exactAppLine(t: String, ctx: Context): String? {
        val plain = t.replace("\\", "").trim()
        if (plain.isEmpty() || plain.length > 128) return null
 // el veto de ruta y de opción se aplica DESPUÉS de quitar las barras,
 // para que `\.nano` no se compacte al nombre de una app.
        val word = plain.substringBefore(' ').substringBefore('\t')
        if (word in AppGhost.BASH_BUILTINS || word.startsWith(".") || word.startsWith("-")) return null
        if (plain.any { it in SHELL_CHARS || it.isISOControl() }) return null
        if (plain.split(' ', '\t').any { it.startsWith("-") }) return null
        if (plain.none { it.isWhitespace() } && ctx.isLauncherCommand(plain)) return null
 // Una sola palabra de LINUX_COMMON (`nano`, `vim`, `sudo`, `rm`, `ssh`…) va a Linux,
 // aunque exista una app con ese nombre. Varias palabras (`ps app`) o una palabra
 // compacta que no esté en la lista (`psapp`) sí abren la app. Para forzarla: `open` o `@`.
        if (plain.none { it.isWhitespace() } && isCommonName(word) &&
            word.lowercase(java.util.Locale.ROOT) !in RealLinux.ALSO_APP_NAMES) return null
        return plain.takeIf { ctx.isExactApp(it) }
    }

    const val ANDROID_SUFFIX = "-android"

 /**
 * Internos del launcher que también existen en Linux. Lista fija (sin E/S, sin latencia por tecla).
 * `exit`/`logout` se tratan aparte; `set`/`alias`/`history`/`which` y similares se quedan en el launcher.
 */
    val LINUX_OVERLAP = setOf(
        "clear", "echo", "whoami", "uname", "date", "df", "free", "uptime", "fastfetch",
        "top", "htop", "btop", "cal", "seq", "rev", "base64", "uuidgen",
        "cowsay", "figlet", "fortune", "sl", "cmatrix", "pipes", "cbonsai", "tty-clock",
    )

 /** Órdenes del launcher que no se envían a Linux aunque existan en el PATH (ajustes, ayuda, apps). */
    val LAUNCHER_STAY = setOf(
        "help", "?", "man", "linux", "tab", "open", "set", "alias", "unalias", "export", "unset", "env",
        "history", "type", "which", "hostname", "username", "config", "theme", "font", "palette",
        "doctor", "home", "setdefault", "settings", "apps", "fav", "tag", "hide", "unhide",
        "shortcuts", "uninstall", "notes", "todo", "wifi", "bluetooth", "nfc", "volume",
        "brightness", "torch", "call", "search", "browse", "share", "notif",
        "screenshot", "battery", "device", "clip", "qr", "calc", "timer", "stopwatch",
        "rand", "coin", "dice", "crash-test", "exit", "logout",
        "servidores", "servers", "srv", "ordenes", "recetas", "red", "net",
    )

    fun androidBase(name: String): String? {
        val s = ANDROID_SUFFIX
        return if (name.endsWith(s) && name.length > s.length) name.dropLast(s.length) else null
    }

    fun androidAlias(name: String): String? = if (name in LINUX_OVERLAP) name + ANDROID_SUFFIX else null

    fun displayAliases(name: String, existing: List<String>): List<String> {
        val extra = androidAlias(name)
        return if (extra == null || extra in existing) existing else existing + extra
    }

 /** ¿Con Linux instalado esta orden del launcher debe ir a la distro? */
    fun preferLinux(first: String, ctx: Context): Boolean =
        ctx.linux == Linux.INSTALLED && first !in LAUNCHER_STAY &&
            (first in LINUX_OVERLAP || ctx.hasGuestCommand(first))

 /** Paso 3 sin estado: caché del PATH, [LINUX_COMMON] o ruta. */
    fun isLinuxName(first: String, hasGuestCommand: (String) -> Boolean): Boolean =
        isCommonName(first) || first.startsWith("./") || first.startsWith("/") || first.startsWith("~/") ||
            hasGuestCommand(first)

    /** Nombre conocido de Linux, esté o no instalado. */
    fun isCommonName(name: String): Boolean {
        val n = name.lowercase(java.util.Locale.ROOT)
        return n in LINUX_COMMON || n in RealLinux.PROGRAMS
    }

 /**
 * órdenes típicas de Linux que van siempre a la distro aunque aún no esté instalada
 * (así el aviso es «linux install debian» y nunca «Did you mean …» ni abrir una app).
 */
    val LINUX_COMMON = setOf(
        "apt", "apt-get", "apt-cache", "dpkg", "dnf", "rpm", "sudo", "su", "bash", "sh",
        "nano", "vim", "vi", "python", "python3", "pip", "pip3", "git", "curl", "wget",
        "ssh", "scp", "make", "gcc", "man", "grep", "cat", "chmod", "mkdir", "rm", "cp", "mv",
    )

    fun route(line: String, isLauncherCommand: (String) -> Boolean, hasGuestCommand: (String) -> Boolean, realLinux: Boolean = false): Route {
        val t = line.trim()
        if (t.isEmpty()) return Route(Target.LAUNCHER, t)
        if (t.startsWith("!")) return Route(Target.LINUX, t.substring(1).trimStart())
        val first = t.substringBefore(' ').substringBefore('\t')
        val rest = t.substring(first.length).trimStart()
        if (first.equals("linux", ignoreCase = true) && rest.isNotEmpty()) {
            val sub = rest.substringBefore(' ').lowercase()
            return if (sub in LINUX_SUBCOMMANDS) Route(Target.LAUNCHER, t) else Route(Target.LINUX, rest)
        }
 // Si hay choque de nombres, gana el launcher.
        if (isLauncherCommand(first)) {
            val linux = realLinux && !RealLinux.launcherOwns(first, rest, Context(isLauncherCommand, hasGuestCommand))
            return Route(if (linux) Target.LINUX else Target.LAUNCHER, t)
        }
        if (hasGuestCommand(first) || isCommonName(first) || first.startsWith("./") || first.startsWith("/") || first.startsWith("~/")) {
            return Route(Target.LINUX, t)
        }
        return Route(Target.UNKNOWN, t)
    }
}
