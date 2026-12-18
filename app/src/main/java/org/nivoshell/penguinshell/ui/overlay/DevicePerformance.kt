// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.overlay

import android.app.ActivityManager
import android.content.Context
import android.os.HardwarePropertiesManager
import org.nivoshell.penguinshell.system.SystemMonitor
import org.nivoshell.penguinshell.system.SystemMonitor.ProcStatCpu
import java.io.FileInputStream
import java.io.IOException
import kotlin.math.roundToInt

internal data class DeviceMemory(val used: String, val size: String, val fraction: Float) {
    companion object {
        private fun gib(bytes: Long): String {
            val n = (bytes * 10.0 / 1_073_741_824.0).roundToInt()
            return "${n / 10},${n % 10}"
        }

        fun from(available: Long, total: Long): DeviceMemory? {
            if (total <= 0L || available !in 0..total) return null
            return DeviceMemory(gib(total - available), gib(total), (total - available).toFloat() / total)
        }
    }
}

/** Cumulative busy time across online cores, never an app counter or a frequency proxy. */
internal class DeviceCpu(
    private val aggregate: () -> ProcStatCpu?,
    private val hardware: () -> ProcStatCpu?,
) {
    private var tryAggregate = true
    private var previous: ProcStatCpu? = null
    var unavailable = false
        private set

    fun rebase() { previous = null }

    fun sample(): Float? {
        if (unavailable) return null
        var now = if (tryAggregate) aggregate() else null
        if (now == null) {
            // Different sources use different clocks. Never subtract across them.
            if (tryAggregate) previous = null
            tryAggregate = false
            now = hardware()
        }
        unavailable = now == null
        val before = previous
        previous = now
        if (before == null || now == null || now.idle < before.idle ||
            now.total < before.total || now.idle - before.idle > now.total - before.total) return null
        return SystemMonitor.computeCpuUsagePercent(before, now)
    }
}

/** Created once per visible monitoring session. Restricted sources are not polled again. */
internal class DevicePerformance(private val context: Context) {
    private val manager = context.getSystemService(ActivityManager::class.java)
    private val info = ActivityManager.MemoryInfo()
    private val buffer = ByteArray(512)
    val cpu = DeviceCpu(::aggregate, ::hardware)
    private val properties by lazy { context.getSystemService(HardwarePropertiesManager::class.java) }
    private var online = 0L

    fun memory(): DeviceMemory? = try {
        manager?.let {
            it.getMemoryInfo(info)
            DeviceMemory.from(info.availMem, info.totalMem)
        }
    } catch (_: RuntimeException) { null }

    private fun aggregate(): ProcStatCpu? = try {
        // Only the first line is needed. Leave the terminal monitor's history untouched.
        FileInputStream("/proc/stat").use { stream ->
            val count = stream.read(buffer)
            var end = 0
            while (end < count && buffer[end] != 10.toByte()) end++
            if (end >= count) null
            else SystemMonitor.parseProcStatLine(String(buffer, 0, end, Charsets.US_ASCII))
        }
    } catch (_: IOException) { null } catch (_: SecurityException) { null }

    private fun hardware(): ProcStatCpu? {
        // This API is normally restricted to a device owner or VR service.
        val cores = try { properties?.cpuUsages } catch (_: RuntimeException) { null } ?: return null
        if (cores.isEmpty() || cores.size > 64) return null
        var mask = 0L
        var total = 0L
        var active = 0L
        for ((i, core) in cores.withIndex()) {
            if (core == null) continue
            if (core.total <= 0 || core.active !in 0..core.total || core.total > Long.MAX_VALUE - total) return null
            mask = mask or (1L shl i)
            total += core.total
            active += core.active
        }
        if (mask == 0L) return null
        // Discard the interval if unplugged cores changed the aggregate.
        if (mask != online) {
            online = mask
            cpu.rebase()
        }
        return ProcStatCpu(total, total - active)
    }
}
