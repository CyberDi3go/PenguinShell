// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.settings

import android.content.Intent
import android.provider.Settings
import org.nivoshell.penguinshell.core.AppMatcher

/**
 * Answers for the quick search, worked out on the phone while typing.
 * Most searches are app names, so an answer needs an unmistakable format.
 */
internal object MobileQuickAnswers {
    private const val LIMIT = 80
    private val percent = Regex("([0-9]+(?:[.,][0-9]+)?) *% *(?:de|of) *([0-9]+(?:[.,][0-9]+)?)", RegexOption.IGNORE_CASE)
    private val port = Regex("(?:puerto|port) +([0-9]{1,5}|[a-z][a-z0-9 -]{1,20})", RegexOption.IGNORE_CASE)
    private val status = Regex("http +([1-5][0-9]{2})", RegexOption.IGNORE_CASE)
    private val exit = Regex("(?:exit|salida) +([0-9]{1,3})", RegexOption.IGNORE_CASE)
    private val operation = Regex(".*[0-9)] *[-+*×/÷] *[-+(0-9].*")
    private val quantity = Regex("[0-9]+(?:[.,][0-9]+)? *(?:[kKmMgGtTpPeE][iI]?[Bb]|[Bb]).*")

    fun of(query: String): List<WorkToolsValue> {
        val text = query.trim()
        if (text.length !in 3..LIMIT) return emptyList()
        SubnetMath.parse(text)?.let { return SubnetMath.describe(it) }
        percent.matchEntire(text)?.let { return percentage(it.groupValues[1], it.groupValues[2]) }
        port.matchEntire(text)?.let { return ports(it.groupValues[1].trim().lowercase()) }
        status.matchEntire(text)?.let { match ->
            val code = match.groupValues[1].toInt()
            return listOfNotNull(httpCodes[code]?.let { WorkToolsValue("HTTP $code", it) })
        }
        exit.matchEntire(text)?.let { return exitCode(it.groupValues[1].toInt()) }
        val known = text.startsWith("0x", true) || text.startsWith("0b", true) || text.startsWith("0o", true) ||
            text.startsWith("chmod ", true) || text.startsWith("unix ", true) ||
            quantity.matches(text) || operation.matches(text)
        if (!known) return emptyList()
        return WorkToolsEngine.query(text).values.filter { it.text != text }
    }

    private fun percentage(part: String, whole: String): List<WorkToolsValue> {
        val value = part.replace(',', '.').toBigDecimal() * whole.replace(',', '.').toBigDecimal()
        return listOf(WorkToolsValue("Resultado", value.movePointLeft(2).stripTrailingZeros().toPlainString()))
    }

    private fun ports(wanted: String): List<WorkToolsValue> {
        val number = wanted.toIntOrNull()
        if (number != null) return listOfNotNull(services[number]?.let { WorkToolsValue("Puerto $number", it) })
        return services.entries.filter { (_, name) ->
            name.lowercase().split(' ', '(', ')', ',').any { it.startsWith(wanted) } || name.lowercase().startsWith(wanted)
        }.take(4).map { WorkToolsValue(it.value, it.key.toString()) }
    }

    /** A shell reports 128 plus the number of the signal that ended a process. */
    private fun exitCode(code: Int): List<WorkToolsValue> {
        val text = when (code) {
            0 -> "Terminó bien"
            1 -> "Error general"
            2 -> "Uso incorrecto de la orden"
            126 -> "No tiene permiso de ejecución"
            127 -> "Orden no encontrada"
            else -> signals[code - 128]
        } ?: return emptyList()
        return listOf(WorkToolsValue("Código de salida $code", text))
    }

    private val signals = mapOf(
        1 to "SIGHUP: se cerró la terminal", 2 to "SIGINT: interrumpido con Ctrl+C",
        3 to "SIGQUIT: interrumpido con Ctrl+\\", 6 to "SIGABRT: el programa se detuvo por un error interno",
        9 to "SIGKILL: cierre forzado, a menudo por falta de memoria",
        11 to "SIGSEGV: acceso a memoria no válido", 13 to "SIGPIPE: nadie leía su salida",
        15 to "SIGTERM: le pidieron que terminara"
    )

    private val services = linkedMapOf(
        20 to "FTP (datos)", 21 to "FTP", 22 to "SSH y SFTP", 23 to "Telnet", 25 to "SMTP", 53 to "DNS",
        67 to "DHCP (servidor)", 68 to "DHCP (cliente)", 69 to "TFTP", 80 to "HTTP", 88 to "Kerberos",
        110 to "POP3", 111 to "RPC", 123 to "NTP", 135 to "RPC de Windows", 139 to "NetBIOS", 143 to "IMAP",
        161 to "SNMP", 162 to "SNMP (avisos)", 179 to "BGP", 389 to "LDAP", 443 to "HTTPS", 445 to "SMB",
        465 to "SMTPS", 500 to "IPsec (IKE)", 514 to "Syslog", 587 to "SMTP (envío)", 636 to "LDAPS",
        853 to "DNS sobre TLS", 873 to "rsync", 993 to "IMAPS", 995 to "POP3S", 1194 to "OpenVPN",
        1433 to "SQL Server", 1521 to "Oracle", 1883 to "MQTT", 2049 to "NFS", 2375 to "Docker (sin cifrar)",
        2376 to "Docker (TLS)", 2379 to "etcd", 3000 to "Grafana", 3128 to "Squid", 3260 to "iSCSI",
        3306 to "MySQL y MariaDB", 3389 to "RDP (escritorio remoto)", 5060 to "SIP", 5432 to "PostgreSQL",
        5672 to "RabbitMQ", 5900 to "VNC", 5985 to "WinRM", 6379 to "Redis", 6443 to "Kubernetes (API)",
        8006 to "Proxmox VE", 8080 to "HTTP alternativo", 8443 to "HTTPS alternativo", 9000 to "Portainer",
        9090 to "Prometheus y Cockpit", 9100 to "Node Exporter e impresoras", 9200 to "Elasticsearch",
        10050 to "Zabbix (agente)", 10051 to "Zabbix (servidor)", 10250 to "Kubernetes (kubelet)",
        11211 to "Memcached", 27017 to "MongoDB", 51820 to "WireGuard"
    )

    private val httpCodes = mapOf(
        200 to "OK", 201 to "Created: recurso creado", 204 to "No Content: sin contenido",
        301 to "Moved Permanently: dirección nueva", 302 to "Found: redirección temporal",
        304 to "Not Modified: sin cambios", 307 to "Temporary Redirect", 308 to "Permanent Redirect",
        400 to "Bad Request: petición incorrecta", 401 to "Unauthorized: falta iniciar sesión",
        403 to "Forbidden: sin permiso", 404 to "Not Found: no existe", 405 to "Method Not Allowed",
        408 to "Request Timeout: el cliente tardó demasiado", 409 to "Conflict", 410 to "Gone: se retiró",
        413 to "Content Too Large: envío demasiado grande", 415 to "Unsupported Media Type",
        418 to "I'm a teapot: soy una tetera", 422 to "Unprocessable Content",
        429 to "Too Many Requests: demasiadas peticiones", 500 to "Internal Server Error: fallo del servidor",
        501 to "Not Implemented", 502 to "Bad Gateway: el servidor de detrás respondió mal",
        503 to "Service Unavailable: servicio caído o saturado",
        504 to "Gateway Timeout: el servidor de detrás no respondió"
    )
}

/** Somewhere to go that is not an app. [action] is an Android settings screen, or null for our own. */
internal class SearchPlace(val id: String, val label: String, words: String, val action: String? = null) {
    private val name = split(label)
    private val terms = name + split(words)
    val detail get() = if (action == null) "Penguin Shell" else "Ajustes de Android"

    /** Smaller is better. Null when a typed word is missing. */
    fun rank(query: List<String>): Int? = when {
        query.any { word -> terms.none { it.startsWith(word) } } -> null
        name.first().startsWith(query.first()) -> 0
        query.all { word -> name.any { it.startsWith(word) } } -> 1
        else -> 2
    }

    companion object {
        fun split(text: String) = AppMatcher.norm(text).split(' ', '-').filter(String::isNotEmpty)
    }

    fun intent(): Intent? = action?.let { Intent(it).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
}

internal object SearchPlaces {
    private val all = listOf(
        SearchPlace("terminal", "Terminal", "consola shell bash comandos linux"),
        SearchPlace("debian", "Debian con Xfce", "escritorio pc ordenador linux"),
        SearchPlace("wrench", "Ajustes de Penguin Shell", "configuracion personalizar opciones launcher"),
        SearchPlace("drawer", "Todas las aplicaciones", "cajon apps lista"),
        SearchPlace("torch", "Linterna", "luz flash torch encender apagar"),
        SearchPlace("wifi", "Wi-Fi", "wifi wlan inalambrica red ip", Settings.ACTION_WIFI_SETTINGS),
        SearchPlace("bluetooth", "Bluetooth", "auriculares emparejar", Settings.ACTION_BLUETOOTH_SETTINGS),
        SearchPlace("network", "Red e Internet", "datos moviles sim dns conexiones", Settings.ACTION_WIRELESS_SETTINGS),
        SearchPlace("vpn", "VPN", "wireguard openvpn tunel red", Settings.ACTION_VPN_SETTINGS),
        SearchPlace("airplane", "Modo avión", "vuelo", Settings.ACTION_AIRPLANE_MODE_SETTINGS),
        SearchPlace("nfc", "NFC", "pagos", Settings.ACTION_NFC_SETTINGS),
        SearchPlace("display", "Pantalla", "brillo hz tema oscuro", Settings.ACTION_DISPLAY_SETTINGS),
        SearchPlace("sound", "Sonido", "volumen tono vibracion audio", Settings.ACTION_SOUND_SETTINGS),
        SearchPlace("battery", "Batería", "energia consumo carga", Intent.ACTION_POWER_USAGE_SUMMARY),
        SearchPlace("storage", "Almacenamiento", "disco espacio memoria", Settings.ACTION_INTERNAL_STORAGE_SETTINGS),
        SearchPlace("apps", "Gestionar aplicaciones", "apps permisos forzar", Settings.ACTION_MANAGE_ALL_APPLICATIONS_SETTINGS),
        SearchPlace("developer", "Opciones de desarrollador", "developer adb depuracion usb debug",
            Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS),
        SearchPlace("date", "Fecha y hora", "zona horaria reloj ntp", Settings.ACTION_DATE_SETTINGS),
        SearchPlace("locale", "Idioma", "language lengua region", Settings.ACTION_LOCALE_SETTINGS),
        SearchPlace("keyboard", "Teclado", "input metodo escritura", Settings.ACTION_INPUT_METHOD_SETTINGS),
        SearchPlace("location", "Ubicación", "gps localizacion", Settings.ACTION_LOCATION_SOURCE_SETTINGS),
        SearchPlace("security", "Seguridad", "huella bloqueo pin certificados", Settings.ACTION_SECURITY_SETTINGS),
        SearchPlace("accessibility", "Accesibilidad", "talkback contraste", Settings.ACTION_ACCESSIBILITY_SETTINGS),
        SearchPlace("home", "Aplicación de inicio", "launcher predeterminado home", Settings.ACTION_HOME_SETTINGS),
        SearchPlace("about", "Información del teléfono", "version android modelo acerca", Settings.ACTION_DEVICE_INFO_SETTINGS),
        SearchPlace("settings", "Ajustes de Android", "configuracion sistema", Settings.ACTION_SETTINGS)
    )

    fun matching(query: String, limit: Int = 3): List<SearchPlace> {
        val words = SearchPlace.split(query)
        if (words.isEmpty() || query.trim().length < 2 || query.length > 40) return emptyList()
        return all.mapNotNull { place -> place.rank(words)?.let { place to it } }
            .sortedBy { it.second }.take(limit).map { it.first }
    }
}
