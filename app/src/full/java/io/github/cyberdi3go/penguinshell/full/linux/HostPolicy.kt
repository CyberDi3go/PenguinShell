package io.github.cyberdi3go.penguinshell.full.linux

import java.net.URI

/** Decide si una URL se puede pedir: solo https, host de la lista cerrada, puerto 443 y sin credenciales. */
class HostPolicy(private val allowed: Set<String>) {

    fun isAllowed(url: String): Boolean {
        val uri = try { URI(url) } catch (_: Exception) { return false }
        if (!"https".equals(uri.scheme, ignoreCase = true)) return false
        if (uri.rawUserInfo != null) return false
        val host = uri.host?.lowercase() ?: return false
        if (uri.port != -1 && uri.port != 443) return false
        return host in allowed
    }

    /**
     * Resuelve una cabecera Location contra la URL actual.
     * Devuelve null si falta o si sale de la lista cerrada.
     */
    fun resolveRedirect(current: String, location: String?): String? {
        if (location.isNullOrBlank()) return null
        val next = try { URI(current).resolve(location.trim()).toString() } catch (_: Exception) { return null }
        return if (isAllowed(next)) next else null
    }
}
