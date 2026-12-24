// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.sysadmin

/** Lee respuestas DNS (RFC 1035). Los datos vienen de la red: cada lectura comprueba los límites. */
object DnsWire {
    enum class Type(val code: Int) { A(1), NS(2), CNAME(5), SOA(6), PTR(12), MX(15), TXT(16), AAAA(28), SRV(33), CAA(257) }

    data class Record(val type: String, val value: String, val ttl: Long)
    data class Answer(val code: Int, val records: List<Record>)

    fun parse(m: ByteArray): Answer? = runCatching { Reader(m).answer() }.getOrNull()

    /** 1.2.3.4 → 4.3.2.1.in-addr.arpa (y su equivalente en IPv6). */
    fun reverseName(address: ByteArray): String =
        if (address.size == 4) address.reversed().joinToString(".") { (it.toInt() and 0xff).toString() } + ".in-addr.arpa"
        else address.reversed().joinToString(".") { b -> val v = b.toInt() and 0xff; "%x.%x".format(v and 15, v shr 4) } + ".ip6.arpa"

    fun error(code: Int): String? = when (code) {
        0 -> null
        1 -> "el servidor DNS no entendió la pregunta"
        2 -> "el servidor DNS ha fallado"
        3 -> "el nombre no existe"
        5 -> "el servidor DNS ha rechazado la consulta"
        else -> "error DNS $code"
    }

    private class Reader(private val m: ByteArray) {
        private var p = 0
        private fun u8(): Int { require(p < m.size); return m[p++].toInt() and 0xff }
        private fun u16() = (u8() shl 8) or u8()
        private fun u32() = (u16().toLong() shl 16) or u16().toLong()

        fun answer(): Answer {
            u16()
            val flags = u16()
            require(flags and 0x8000 != 0)
            val questions = u16(); val answers = u16()
            u32()
            repeat(questions) { name(); u16(); u16() }
            val out = ArrayList<Record>()
            repeat(minOf(answers, 200)) {
                name()
                val type = u16(); u16()
                val ttl = u32()
                val len = u16()
                val end = p + len
                require(end <= m.size)
                val known = Type.entries.firstOrNull { it.code == type }
                if (known != null) out += Record(known.name, value(known, end), ttl)
                p = end
            }
            return Answer(flags and 15, out)
        }

        private fun value(type: Type, end: Int): String = when (type) {
            Type.A -> List(4) { u8() }.joinToString(".")
            Type.AAAA -> java.net.InetAddress.getByAddress(ByteArray(16) { u8().toByte() }).hostAddress.orEmpty()
            Type.NS, Type.CNAME, Type.PTR -> name()
            Type.MX -> "${u16()} ${name()}"
            Type.SRV -> "${u16()} ${u16()} ${u16()} ${name()}"
            Type.SOA -> { val a = name(); val b = name(); "$a $b ${u32()} ${u32()} ${u32()} ${u32()} ${u32()}" }
            Type.TXT -> buildString { while (p < end) append(text(u8(), end)) }
            Type.CAA -> { val flag = u8(); val tag = text(u8(), end); "$flag $tag \"${text(end - p, end)}\"" }
        }

        private fun text(n: Int, end: Int): String {
            require(p + n <= end)
            return String(m, p, n, Charsets.UTF_8).filter { !it.isISOControl() }.also { p += n }
        }

        /** Nombre con compresión. Los saltos solo van hacia atrás, así que no puede haber bucles. */
        private fun name(): String {
            val out = StringBuilder()
            var at = p
            var limit = p
            var jumped = false
            while (true) {
                require(at < m.size)
                val n = m[at].toInt() and 0xff
                if (n and 0xc0 == 0xc0) {
                    require(at + 1 < m.size)
                    val to = ((n and 0x3f) shl 8) or (m[at + 1].toInt() and 0xff)
                    if (!jumped) p = at + 2
                    require(to < limit)
                    jumped = true; limit = to; at = to
                    continue
                }
                require(n < 64)
                if (n == 0) { if (!jumped) p = at + 1; break }
                require(at + 1 + n <= m.size && out.length + n < 255)
                if (out.isNotEmpty()) out.append('.')
                for (i in 1..n) { val c = m[at + i].toInt().toChar(); out.append(if (c in '!'..'~') c else '?') }
                at += n + 1
            }
            return out.ifEmpty { "." }.toString()
        }
    }
}
