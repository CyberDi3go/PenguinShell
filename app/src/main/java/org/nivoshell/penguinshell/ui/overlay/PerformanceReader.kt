// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.overlay

import android.content.Context
import android.os.Process
import android.os.SystemClock
import android.system.ErrnoException
import android.system.Os
import android.system.OsConstants
import java.io.FileInputStream
import java.io.IOException

/**
 * One instance per foreground sampling loop, called serially on an IO dispatcher.
 * Keep Android totals independent of the launcher process and its Java heap.
 */
internal class PerformanceReader(context: Context? = null) {
    private val device by lazy { context?.let { DevicePerformance(it) } }
    data class Sample(
        /** 100% is one logical core. Null until two consecutive valid readings. */
        val cpuPercent: Float?,
        /** Resident memory, including shared pages. Never substitute Java heap or PSS. */
        val rssMiB: Float?,
        val heapMiB: Float,
        val deviceCpu: Float? = null,
        val memory: DeviceMemory? = null,
        val deviceCpuUnavailable: Boolean = false,
    )

    private var lastTime = -1L
    private var lastCpu = -1L
    private val line = ByteArray(256)
    private val pageBytes by lazy {
        try {
            Os.sysconf(OsConstants._SC_PAGESIZE)
        } catch (_: ErrnoException) {
            -1L
        } catch (_: SecurityException) {
            -1L
        }
    }

    /** Do not average across a pause, e.g. while another app was on screen. */
    fun reset() {
        lastTime = -1L
        lastCpu = -1L
    }

    fun sample(phone: Boolean = true, launcher: Boolean = true): Sample {
        val cpu = if (launcher) cpuDelta(SystemClock.elapsedRealtime(), Process.getElapsedCpuTime()) else null
        val runtime = Runtime.getRuntime()
        val used = if (launcher) (runtime.totalMemory() - runtime.freeMemory()).coerceAtLeast(0L) else 0L
        val android = if (phone) device else null
        return Sample(cpu, if (launcher) residentBytes()?.let { it / MIB } else null, used / MIB,
            android?.cpu?.sample(), android?.memory(), android?.cpu?.unavailable == true)
    }

    internal fun cpuDelta(nowMs: Long, cpuMs: Long): Float? {
        if (nowMs < 0 || cpuMs < 0) {
            reset()
            return null
        }
        // Subtract before converting. A long uptime must not erase a small CPU delta.
        val percent = if (lastTime >= 0 && nowMs > lastTime && cpuMs >= lastCpu) {
            (100.0 * (cpuMs - lastCpu) / (nowMs - lastTime)).toFloat()
        } else null
        lastTime = nowMs
        lastCpu = cpuMs
        return percent
    }

    private fun residentBytes(): Long? {
        // statm is a single short line. Reuse its buffer and fetch the actual
        // page size once, including on Android devices configured for 16 KiB.
        if (pageBytes > 0) {
            readSelf("/proc/self/statm") { stream ->
                val n = stream.read(line)
                if (n <= 0 || line[n - 1] != '\n'.code.toByte()) null
                else statmBytes(String(line, 0, n, Charsets.US_ASCII), pageBytes)
            }?.let { return it }
        }
        // Some kernels restrict statm. VmRSS is the same quantity in KiB.
        return readSelf("/proc/self/status") { stream ->
            stream.reader(Charsets.US_ASCII).buffered(1024).useLines { rows ->
                rows.firstOrNull { it.startsWith("VmRSS:") }?.let { statusBytes(it) }
            }
        }
    }

    private inline fun readSelf(path: String, read: (FileInputStream) -> Long?): Long? = try {
        FileInputStream(path).use(read)
    } catch (_: IOException) {
        null
    } catch (_: SecurityException) {
        null
    }

    companion object {
        private const val MIB = 1_048_576f

        private fun positive(text: String): Long? {
            if (text.isEmpty() || text.any { it !in '0'..'9' }) return null
            return text.toLongOrNull()?.takeIf { it > 0 }
        }

        internal fun statmBytes(row: String, pageSize: Long): Long? {
            if (pageSize < 1024 || (pageSize and (pageSize - 1)) != 0L) return null
            val start = row.indexOfFirst { !it.isWhitespace() }
            if (start < 0) return null
            var end = start
            while (end < row.length && !row[end].isWhitespace()) end++
            val total = positive(row.substring(start, end)) ?: return null
            while (end < row.length && row[end].isWhitespace()) end++
            val residentStart = end
            while (end < row.length && !row[end].isWhitespace()) end++
            val pages = positive(row.substring(residentStart, end)) ?: return null
            if (pages > total || pages > Long.MAX_VALUE / pageSize) return null
            return pages * pageSize
        }

        internal fun statusBytes(row: String): Long? {
            if (!row.startsWith("VmRSS:")) return null
            val field = row.substring(6).trim()
            if (!field.endsWith(" kB")) return null
            val kib = positive(field.dropLast(3).trimEnd()) ?: return null
            if (kib > Long.MAX_VALUE / 1024) return null
            return kib * 1024
        }
    }
}
