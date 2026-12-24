/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.core

/**
 * 1.2.14: documentación uniforme. Categorías de `help`, ejemplos de `man` y la página
 * de manual con el mismo formato para todos los comandos. Lógica pura.
 * Los tests exigen que cada comando registrado tenga categoría y ejemplo (sin huérfanos).
 */
object CommandDocs {

    /** Categorías en el orden de `help`. */
    val CATEGORIES: List<Pair<String, List<String>>> = listOf(
        "Apps" to listOf("lsapps", "open", "fav", "tag", "hide", "unhide", "shortcuts", "uninstall"),
        "Móvil" to listOf(
            "wifi", "bluetooth", "nfc", "volume", "brightness", "torch", "settings", "setdefault", "home",
            "call", "search", "browse", "share", "notif", "screenshot",
        ),
        "Sistema" to listOf("battery", "device", "df", "free", "uptime", "uname", "top", "htop", "btop", "fastfetch", "doctor"),
        "Productividad" to listOf("notes", "todo", "timer", "stopwatch", "cal", "date", "calc", "clip", "qr"),
        "Texto" to listOf("echo", "base64", "rev", "seq", "uuidgen", "rand", "coin", "dice"),
        "Shell" to listOf(
            "set", "config", "theme", "font", "username", "hostname", "whoami", "alias", "unalias",
            "export", "unset", "env", "history", "palette", "clear", "buscar", "copiar", "type", "which", "linux", "tab",
        ),
        "Servidores" to listOf("servidores", "ordenes", "red"),
        "Ocio" to listOf("cowsay", "figlet", "fortune", "sl", "cmatrix", "pipes", "cbonsai", "tty-clock"),
        "Ayuda" to listOf("help", "man", "licenses", "crashlog", "crash-test"),
    )

    private val categoryOf: Map<String, String> =
        CATEGORIES.flatMap { (c, names) -> names.map { it to c } }.toMap()

    fun category(name: String): String? = categoryOf[name]

    /** Comandos por categoría, en el orden de [CATEGORIES]; lo que no tenga va a «Other». */
    fun grouped(all: List<Command>): List<Pair<String, List<Command>>> {
        val byName = all.associateBy { it.name }
        val out = CATEGORIES.map { (t, names) -> t to names.mapNotNull { byName[it] } }
            .filter { it.second.isNotEmpty() }
        val rest = all.filter { category(it.name) == null }
        return if (rest.isEmpty()) out else out + ("Otras" to rest)
    }

    /** Ejemplos: orden escrita tal cual y qué hace. */
    val EXAMPLES: Map<String, List<Pair<String, String>>> = mapOf(
        "lsapps" to listOf("lsapps" to "lista todas las apps", "lsapps cam" to "apps con 'cam' en el nombre", "lsapps @games" to "apps del grupo games"),
        "open" to listOf("open maps" to "abre Maps", "open com.android.settings" to "abre por paquete"),
        "fav" to listOf("fav" to "lista las favoritas", "fav add Maps" to "añade una favorita", "fav 1" to "abre la favorita 1"),
        "tag" to listOf("tag" to "lista los grupos", "tag games add steam" to "añade Steam a games", "tag games del" to "borra el grupo"),
        "hide" to listOf("hide" to "lista las apps ocultas", "hide calculator" to "oculta una app"),
        "unhide" to listOf("unhide calculator" to "la vuelve a mostrar"),
        "shortcuts" to listOf("shortcuts maps" to "lista los accesos directos de Maps", "shortcuts maps 1" to "abre el primero"),
        "uninstall" to listOf("uninstall calculator" to "abre su ficha para desinstalarla"),
        "wifi" to listOf("wifi" to "panel de Wi-Fi", "wifi internet" to "panel de internet"),
        "bluetooth" to listOf("bt" to "ajustes de Bluetooth"),
        "nfc" to listOf("nfc" to "panel de NFC"),
        "volume" to listOf("vol" to "muestra el volumen multimedia", "vol 40" to "pone el volumen al 40%", "vol panel" to "panel de volumen"),
        "brightness" to listOf("brightness" to "ajustes de pantalla"),
        "torch" to listOf("torch" to "enciende o apaga la linterna", "torch off" to "la apaga"),
        "settings" to listOf("settings" to "ajustes de la app", "settings battery" to "ajustes de batería de Android"),
        "setdefault" to listOf("setdefault" to "usa esta app como pantalla de inicio"),
        "home" to listOf("home" to "elige otro launcher"),
        "call" to listOf("call 112" to "abre el teléfono con el 112"),
        "search" to listOf("search noticias de hoy" to "búsqueda en la web", "search tiempo \$CITY" to "con una variable (mira export)"),
        "browse" to listOf("browse https://example.com" to "abre una dirección"),
        "share" to listOf("share hola" to "comparte un texto"),
        "notif" to listOf("notif" to "historial de notificaciones"),
        "screenshot" to listOf("screenshot" to "guarda la terminal como PNG"),
        "battery" to listOf("battery" to "nivel y estado de la batería"),
        "device" to listOf("device" to "resumen del dispositivo"),
        "df" to listOf("df" to "espacio de almacenamiento"),
        "free" to listOf("free" to "uso de RAM"),
        "uptime" to listOf("uptime" to "tiempo desde el arranque"),
        "uname" to listOf("uname -a" to "toda la información del sistema"),
        "top" to listOf("top" to "CPU y memoria de esta app"),
        "htop" to listOf("htop" to "monitor clásico"),
        "btop" to listOf("btop" to "monitor moderno"),
        "fastfetch" to listOf("fastfetch" to "resumen del sistema con logotipo"),
        "doctor" to listOf("doctor" to "diagnóstico rápido"),
        "notes" to listOf("notes" to "lista las notas", "notes add comprar leche" to "añade una nota", "notes rm 1" to "borra la nota 1"),
        "todo" to listOf("todo add copia de las fotos" to "añade una tarea", "todo done 1" to "marca la tarea 1 como hecha", "todo clear done" to "borra las tareas hechas"),
        "timer" to listOf("timer 25m estudio" to "cuenta atrás de 25 minutos"),
        "stopwatch" to listOf("sw start" to "empezar", "sw lap" to "tiempo parcial", "sw stop" to "parar"),
        "cal" to listOf("cal" to "este mes", "cal 12 2026" to "diciembre de 2026"),
        "date" to listOf("date" to "fecha y hora locales", "date +%F" to "formato a medida", "date -u" to "UTC"),
        "calc" to listOf("calc 2^10" to "1024", "calc (3+4)*2" to "14"),
        "clip" to listOf("clip" to "muestra el portapapeles", "clip set hola" to "copia un texto"),
        "qr" to listOf("qr https://example.com" to "código QR de una dirección"),
        "echo" to listOf("echo hola" to "escribe un texto", "echo \$USER" to "muestra una variable", "echo \$?" to "código de salida de la última orden"),
        "base64" to listOf("base64 hola" to "codificar", "base64 -d aGVsbG8=" to "descodificar"),
        "rev" to listOf("rev hola" to "aloh"),
        "seq" to listOf("seq 5" to "del 1 al 5", "seq 0 2 10" to "de 0 a 10, de 2 en 2"),
        "uuidgen" to listOf("uuidgen" to "UUID al azar"),
        "rand" to listOf("rand 100" to "del 1 al 100", "rand 2d6" to "tira dos dados", "rand coin" to "lanza una moneda"),
        "coin" to listOf("coin" to "cara o cruz"),
        "dice" to listOf("dice" to "un dado de seis caras", "dice 3d20" to "tres dados de 20"),
        "set" to listOf("set" to "lista los ajustes", "set theme matrix" to "cambia un ajuste", "set app-sort recent" to "ordena las apps por uso reciente", "set keyboard auto off" to "sin teclado al abrir o volver", "set font default" to "vuelve al valor inicial"),
        "config" to listOf("config" to "muestra el fichero de configuración", "config export file" to "la guarda en un fichero", "config import" to "carga un fichero; después, config apply"),
        "theme" to listOf("theme" to "lista los temas", "theme amber-crt" to "cambia de tema"),
        "font" to listOf("font" to "muestra el tamaño de letra", "font 18" to "la pone a 18 sp"),
        "username" to listOf("username user" to "cambia el usuario del prompt"),
        "hostname" to listOf("hostname movil" to "cambia el equipo del prompt"),
        "whoami" to listOf("whoami" to "muestra el usuario del prompt"),
        "alias" to listOf("alias" to "lista los alias", "alias m='open maps'" to "crea un alias"),
        "unalias" to listOf("unalias m" to "borra un alias"),
        "export" to listOf("export CITY=Madrid" to "define una variable de la sesión"),
        "unset" to listOf("unset CITY" to "la borra"),
        "env" to listOf("env" to "lista las variables de la sesión"),
        "history" to listOf("history" to "historial de órdenes", "history 20" to "las 20 últimas líneas", "history clear" to "borra el historial y la sesión guardados"),
        "palette" to listOf("palette" to "abre la paleta de órdenes"),
        "buscar" to listOf("buscar error" to "resalta «error» en la pantalla y salta entre coincidencias"),
        "copiar" to listOf("copiar" to "copia la salida de la última orden", "copiar 2" to "la de la penúltima", "copiar todo" to "toda la pantalla"),
        "clear" to listOf("clear" to "limpia la pantalla"),
        "crashlog" to listOf("crashlog" to "muestra el último fallo registrado", "crashlog clear" to "borra el registro de fallos"),
        "type" to listOf("type maps" to "¿orden, alias o app?"),
        "which" to listOf("which open" to "qué ejecuta un nombre"),
        "cowsay" to listOf("cowsay hola" to "una vaca que habla"),
        "figlet" to listOf("figlet hola" to "letras grandes"),
        "fortune" to listOf("fortune" to "una frase al azar"),
        "sl" to listOf("sl" to "locomotora de vapor"),
        "cmatrix" to listOf("cmatrix" to "lluvia de Matrix"),
        "pipes" to listOf("pipes" to "salvapantallas", "pipes -p 4 -t 1" to "4 tuberías de línea doble"),
        "cbonsai" to listOf("cbonsai -l" to "míralo crecer"),
        "tty-clock" to listOf("tty-clock" to "reloj grande", "tty-clock -C cyan" to "en cian"),
        "help" to listOf("help" to "órdenes por categoría", "help open" to "cómo se usa open", "help gestures" to "gestos", "help licenses" to "licencias y avisos"),
        "licenses" to listOf("licenses" to "lista las licencias y los avisos de terceros"),
        "man" to listOf("man" to "índice del manual", "man set" to "manual de set", "man pipe" to "filtros de texto"),
        "crash-test" to listOf("crash-test" to "prueba el modo seguro (depuración)"),
        "tab" to listOf(
            "tab new" to "abre otra terminal de Debian",
            "tab 2" to "va a la pestaña 2 (la 1 es la terminal principal)",
            "tab list" to "lista las pestañas abiertas",
            "tab close" to "cierra la pestaña actual",
        ),
        "servidores" to listOf(
            "srv" to "abre el panel de servidores",
            "srv añadir web admin@192.168.1.10" to "guarda un servidor",
            "srv web" to "entra por SSH en una pestaña nueva",
            "srv web resumen" to "sistema, memoria, disco y servicios",
            "srv estado" to "qué servidores contestan",
        ),
        "ordenes" to listOf("ordenes" to "abre tus órdenes favoritas"),
        "red" to listOf(
            "red ejemplo.com" to "lo comprueba todo de una vez",
            "red dns ejemplo.com mx" to "servidores de correo",
            "red puertos 192.168.1.10 22,80,443" to "qué puertos contestan",
            "red cert ejemplo.com" to "caducidad del certificado",
            "red subred 10.0.5.9/22" to "red, máscara y número de equipos",
        ),
        "linux" to listOf(
            "linux install" to "instala el Debian incluido",
            "linux" to "arranca Linux ahora (también arranca con la primera orden de Linux)",
            "linux reset" to "reinstala desde cero (también 'linux reinstall')",
            "linux remove" to "borra Debian",
            "linux log" to "por qué falló el último arranque",
            "linux passwd" to "pone una contraseña nueva de Linux sin la anterior (Linux parado; pide el bloqueo de pantalla)",
        ),
    )

    /** Página de manual con el mismo formato para todos: NAME, SYNOPSIS, ALIASES, DESCRIPTION, EXAMPLES. */
    fun page(cmd: Command, aliases: List<String> = LineRouter.displayAliases(cmd.name, cmd.aliases)): String {
        val out = ArrayList<String>()
        out += "NOMBRE"
        out += "    ${cmd.name} - ${cmd.summary}"
        out += ""
        out += "USO"
        out += "    ${cmd.usage}"
        if (aliases.isNotEmpty()) {
            out += ""
            out += "TAMBIÉN"
            out += "    ${aliases.joinToString(", ")}"
        }
        val body = description(cmd)
        if (body.isNotEmpty()) {
            out += ""
            out += "DESCRIPCIÓN"
            body.forEach { out += if (it.isBlank()) "" else "    $it" }
        }
        val ex = EXAMPLES[cmd.name].orEmpty()
        if (ex.isNotEmpty()) {
            out += ""
            out += "EJEMPLOS"
            val w = ex.maxOf { it.first.length }.coerceAtMost(28)
            ex.forEach { (c, what) -> out += "    ${c.padEnd(w)}  $what" }
        }
        category(cmd.name)?.let {
            out += ""
            out += "VER TAMBIÉN"
            out += "    help (categoría: $it)"
        }
        return out.joinToString("\n")
    }

    /** Texto propio del comando sin su primera línea de título («name — ...») ni el resumen repetido. */
    internal fun description(cmd: Command): List<String> {
        if (cmd.manual.trim() == cmd.summary.trim()) return emptyList()
        val lines = cmd.manual.lines().toMutableList()
        val first = lines.firstOrNull()?.trim().orEmpty()
        if (first.startsWith(cmd.name) && (first.contains(" — ") || first.contains(" - "))) lines.removeAt(0)
        while (lines.isNotEmpty() && lines.first().isBlank()) lines.removeAt(0)
        while (lines.isNotEmpty() && lines.last().isBlank()) lines.removeAt(lines.size - 1)
        return lines.map { it.trimEnd() }
    }
}
