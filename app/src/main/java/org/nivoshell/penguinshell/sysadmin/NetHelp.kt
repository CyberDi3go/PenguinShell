// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.sysadmin

/** Ayuda de `red`, igual en el launcher y en el guion de Debian que hace el trabajo. */
object NetHelp {
    const val USAGE = "red [ping|dns|puertos|cert|web|subred|encender|ip] <equipo>"
    val LINES = listOf(
        "red ejemplo.com              nombre, ping, web y certificado de una vez",
        "red ping ejemplo.com         si contesta y cuánto tarda (ping)",
        "red dns ejemplo.com mx txt   registros DNS (dig); añade @1.1.1.1 para elegir servidor",
        "red dns 9.9.9.9              nombre que corresponde a una IP",
        "red puertos 10.0.0.5         puertos habituales abiertos (nc)",
        "red puertos 10.0.0.5 22,8000-8010",
        "red cert ejemplo.com         caducidad y emisor del certificado (openssl)",
        "red web https://ejemplo.com  respuesta, cabeceras y tiempos (curl)",
        "red subred 10.0.5.9/22       red, máscara y equipos (ipcalc)",
        "red encender AA:BB:CC:DD:EE:FF  enciende un equipo de tu red (wakeonlan)",
        "red ip                       direcciones de este móvil",
    )
}
