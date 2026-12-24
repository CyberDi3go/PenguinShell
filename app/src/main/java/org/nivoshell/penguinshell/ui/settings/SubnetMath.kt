// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.settings

import java.math.BigInteger

/**
 * One IPv4 or IPv6 address with its prefix. Pure arithmetic on the typed text:
 * nothing here resolves a name or opens a connection.
 */
internal data class Subnet(val address: BigInteger, val prefix: Int, val bits: Int) {
    val isV4 get() = bits == 32
    private val hostBits get() = bits - prefix
    private val span: BigInteger = BigInteger.ONE.shiftLeft(bits - prefix)

    val network: BigInteger = address.shiftRight(hostBits).shiftLeft(hostBits)
    /** Highest address of the block. It is the broadcast address of an ordinary IPv4 subnet. */
    val last: BigInteger = network + span - BigInteger.ONE
    val mask: BigInteger = BigInteger.ONE.shiftLeft(bits) - span
    val wildcard: BigInteger = span - BigInteger.ONE

    /** A /31 joins two routers and a /32 is a single host. Neither has a broadcast address. */
    val broadcast: BigInteger? get() = if (isV4 && prefix < 31) last else null
    val firstHost: BigInteger get() = if (broadcast == null) network else network + BigInteger.ONE
    val lastHost: BigInteger get() = if (broadcast == null) last else last - BigInteger.ONE
    val hosts: BigInteger get() = if (broadcast == null) span else span - 2.toBigInteger()

    operator fun contains(other: BigInteger) = other in network..last

    /** The first [limit] subnets with a longer prefix, in order. */
    fun split(longer: Int, limit: Int = 256): List<Subnet> {
        if (longer !in prefix..bits) return emptyList()
        val count = BigInteger.ONE.shiftLeft(longer - prefix).min(limit.toBigInteger()).toInt()
        val step = BigInteger.ONE.shiftLeft(bits - longer)
        return List(count) { Subnet(network + step * it.toBigInteger(), longer, bits) }
    }

    fun text(value: BigInteger): String = SubnetMath.format(value, bits)
    override fun toString() = "${text(address)}/$prefix"
}

internal object SubnetMath {
    private val blank = Regex("\\s+")

    /** Accept `10.0.0.5/24`, `10.0.0.5 255.255.255.0` and `2001:db8::1/48`. Null for anything else. */
    fun parse(input: String): Subnet? {
        val text = input.trim()
        if (text.length > 80) return null
        val parts = if ('/' in text) text.split('/') else text.split(blank)
        if (parts.size != 2) return null
        val ip = parts[0].trim()
        val size = parts[1].trim()
        val v4 = parseV4(ip)
        if (v4 != null) {
            val prefix = if ('.' in size) prefixOf(parseV4(size) ?: return null) else digits(size, 32)
            return Subnet(v4, prefix ?: return null, 32)
        }
        if ('/' !in text) return null
        return Subnet(parseV6(ip) ?: return null, digits(size, 128) ?: return null, 128)
    }

    private fun digits(text: String, max: Int): Int? =
        if (text.length in 1..3 && text.all { it in '0'..'9' }) text.toInt().takeIf { it <= max } else null

    /** Four plain decimal numbers. A leading zero is refused because some tools read it as octal. */
    fun parseV4(text: String): BigInteger? {
        val parts = text.split('.')
        if (parts.size != 4) return null
        var value = 0L
        for (part in parts) {
            if (part.length > 1 && part[0] == '0') return null
            value = value * 256 + (digits(part, 255) ?: return null)
        }
        return value.toBigInteger()
    }

    fun parseV6(text: String): BigInteger? {
        if (':' !in text || text.length > 45) return null
        var source = text
        if ('.' in text) {
            // The last 32 bits may be written as an IPv4 address.
            val tail = text.substringAfterLast(':')
            val v4 = parseV4(tail)?.toLong() ?: return null
            source = text.dropLast(tail.length) + (v4 shr 16).toString(16) + ":" + (v4 and 0xffff).toString(16)
        }
        val halves = source.split("::")
        if (halves.size > 2) return null
        val head = groups(halves[0]) ?: return null
        val tail = if (halves.size == 2) groups(halves[1]) ?: return null else emptyList()
        val missing = 8 - head.size - tail.size
        if (if (halves.size == 2) missing < 1 else missing != 0) return null
        return (head + List(missing) { 0 } + tail).fold(BigInteger.ZERO) { sum, group ->
            sum.shiftLeft(16) + group.toBigInteger()
        }
    }

    private fun groups(text: String): List<Int>? {
        if (text.isEmpty()) return emptyList()
        return text.split(':').map { group ->
            if (group.length !in 1..4) return null
            group.toIntOrNull(16)?.takeIf { group[0] != '+' && group[0] != '-' } ?: return null
        }
    }

    /** Null unless all the ones come first. */
    fun prefixOf(mask: BigInteger): Int? {
        val ones = mask.bitCount()
        return ones.takeIf { mask == BigInteger.ONE.shiftLeft(32) - BigInteger.ONE.shiftLeft(32 - ones) }
    }

    /** Dotted decimal, or the short lower-case form of RFC 5952. */
    fun format(value: BigInteger, bits: Int): String {
        if (bits == 32) {
            val v = value.toLong()
            return "${v shr 24 and 255}.${v shr 16 and 255}.${v shr 8 and 255}.${v and 255}"
        }
        val groups = List(8) { value.shiftRight(112 - 16 * it).toInt() and 0xffff }
        var start = -1
        var length = 1
        var i = 0
        while (i < 8) {
            var end = i
            while (end < 8 && groups[end] == 0) end++
            if (end - i > length) { start = i; length = end - i }
            i = maxOf(end, i + 1)
        }
        fun join(part: List<Int>) = part.joinToString(":") { it.toString(16) }
        return if (start < 0) join(groups)
            else join(groups.take(start)) + "::" + join(groups.drop(start + length))
    }

    private val kinds = listOf(
        "10.0.0.0/8" to "Privada", "172.16.0.0/12" to "Privada", "192.168.0.0/16" to "Privada",
        "100.64.0.0/10" to "Compartida por el operador (CGNAT)", "127.0.0.0/8" to "Este mismo equipo",
        "169.254.0.0/16" to "Enlace local", "224.0.0.0/4" to "Multidifusión",
        "192.0.2.0/24" to "Documentación", "198.51.100.0/24" to "Documentación",
        "203.0.113.0/24" to "Documentación", "240.0.0.0/4" to "Reservada", "0.0.0.0/8" to "Reservada",
        "fe80::/10" to "Enlace local", "fc00::/7" to "Privada (ULA)", "ff00::/8" to "Multidifusión",
        "2001:db8::/32" to "Documentación", "::1/128" to "Este mismo equipo"
    ).map { (block, name) -> requireNotNull(parse(block)) to name }

    fun kind(net: Subnet): String = kinds.firstOrNull { (block, _) ->
        block.bits == net.bits && net.network in block && net.last in block
    }?.second ?: "Pública"

    fun describe(net: Subnet): List<WorkToolsValue> = buildList {
        add(WorkToolsValue("Red", "${net.text(net.network)}/${net.prefix}"))
        add(WorkToolsValue("Equipos", if (net.hosts.bitLength() > 63) "2^${net.hosts.bitLength() - 1}"
            else net.hosts.toString()))
        add(WorkToolsValue("Primera y última", "${net.text(net.firstHost)} - ${net.text(net.lastHost)}"))
        net.broadcast?.let { add(WorkToolsValue("Difusión", net.text(it))) }
        if (net.isV4) {
            add(WorkToolsValue("Máscara", net.text(net.mask)))
            add(WorkToolsValue("Máscara inversa", net.text(net.wildcard)))
        }
        add(WorkToolsValue("Tipo", kind(net)))
    }
}
