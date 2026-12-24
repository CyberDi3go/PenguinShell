/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.system

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.Debug
import android.os.Environment
import android.os.Process
import android.os.StatFs
import android.os.SystemClock
import java.io.File
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.abs

/** Frecuencia real de un núcleo de CPU leída de sysfs (MHz). null si el sistema no la expone. */
data class CpuCoreFreq(
    val core: Int,
    val curMhz: Int?,
    val maxMhz: Int?,
)

/** Métricas reales de CPU. Nunca inventa porcentajes ni frecuencias si SELinux bloquea la lectura. */
data class CpuMetrics(
    val cores: Int,
    /** Uso global 0..100 por delta de /proc/stat si es legible; null si Android/SELinux no lo permite o es la primera muestra. */
    val usagePercent: Float?,
    /** Frecuencias reales por núcleo desde /sys/devices/system/cpu/cpuN/cpufreq; lista vacía si ningún núcleo es legible. */
    val coreFreqs: List<CpuCoreFreq>,
    /** Uso por núcleo 0..100 desde líneas `cpu0..cpuN` de `/proc/stat` (null por núcleo si bloqueado o primera muestra). */
    val perCoreUsage: List<Float?> = emptyList(),
    /** Load average (1m, 5m, 15m) desde `/proc/loadavg`, o null si SELinux bloquea la lectura. */
    val loadAverage: Triple<Float, Float, Float>? = null,
)

/** Métricas reales de memoria RAM del dispositivo. */
data class MemoryMetrics(
    val totalBytes: Long,
    val usedBytes: Long,
    val freeBytes: Long,
    val lowMemory: Boolean,
    val buffersBytes: Long? = null,
    val cachedBytes: Long? = null,
    val swapTotalBytes: Long? = null,
    val swapUsedBytes: Long? = null,
) {
    val usedPercent: Float
        get() = if (totalBytes > 0L) (usedBytes.toFloat() / totalBytes * 100f).coerceIn(0f, 100f) else 0f
}

/** Métricas reales de batería desde ACTION_BATTERY_CHANGED y BatteryManager (0 permisos). */
data class BatteryMetrics(
    val percent: Int?,
    val charging: Boolean,
    /** Estado legible: Charging, Discharging, Full, Not charging, Unknown. */
    val status: String,
    val tempC: Float?,
    val voltageMv: Int?,
    /** Corriente instantánea real en mA si el kernel la expone (positiva o negativa según fabricante); null si no disponible. */
    val currentMa: Int? = null,
    /** Potencia real en vatios (W), calculada solo si hay voltageMv y currentMa reales; null si falta alguno. */
    val powerWatts: Float? = null,
    /** Fuente de alimentación real: AC, USB, Wireless, Dock, Battery o null si desconocida. */
    val plugged: String? = null,
)

/** Métricas reales del almacenamiento interno (/data) mediante StatFs (0 permisos). */
data class StorageMetrics(
    val totalBytes: Long,
    val usedBytes: Long,
    val freeBytes: Long,
) {
    val usedPercent: Float
        get() = if (totalBytes > 0L) (usedBytes.toFloat() / totalBytes * 100f).coerceIn(0f, 100f) else 0f
}

/** Información real de un hilo vivo del propio proceso de Terminal Launcher. */
data class AppThreadInfo(
    val id: Long,
    val name: String,
    val state: String,
    val priority: Int,
    val isDaemon: Boolean,
)

/** Métricas reales del propio proceso de Terminal Launcher (Android oculta el resto sin root). */
data class AppSelfMetrics(
    val pid: Int,
    val heapUsedBytes: Long,
    val heapMaxBytes: Long,
    val activeThreads: Int,
    val nativeHeapUsedBytes: Long = 0L,
    val threads: List<AppThreadInfo> = emptyList(),
) {
    val heapPercent: Float
        get() = if (heapMaxBytes > 0L) (heapUsedBytes.toFloat() / heapMaxBytes * 100f).coerceIn(0f, 100f) else 0f
}

/** Instantánea completa de métricas reales del dispositivo para `btop` y `htop`. */
data class SystemSnapshot(
    val timestampMillis: Long,
    val memory: MemoryMetrics,
    val cpu: CpuMetrics,
    val battery: BatteryMetrics,
    val storage: StorageMetrics,
    val uptimeMillis: Long,
    val app: AppSelfMetrics,
    val deviceModel: String = "",
    val socModel: String? = null,
    val androidRelease: String = "",
    val kernelVersion: String? = null,
)

/**
 * Lector de métricas reales del dispositivo para `btop` y `htop`.
 *
 * - 0 permisos nuevos, 0 código de red, 0 escritura a disco.
 * - Solo devuelve datos reales medidos por APIs públicas de Android o nodos `/proc`/`/sys`
 *   si el kernel/SELinux permite leerlos. Cuando una fuente no es legible, devuelve `null`
 *   (o lista vacía), nunca cifras inventadas ni procesos falsos.
 */
object SystemMonitor {

    internal data class ProcStatCpu(val total: Long, val idle: Long)

    internal data class ProcStatSample(
        val aggregate: ProcStatCpu?,
        val perCore: Map<Int, ProcStatCpu>,
    )

    internal data class ProcMemInfo(
        val memTotalBytes: Long?,
        val memAvailableBytes: Long?,
        val memFreeBytes: Long?,
        val buffersBytes: Long?,
        val cachedBytes: Long?,
        val swapTotalBytes: Long?,
        val swapFreeBytes: Long?,
    )

    private const val MAX_THREADS_REPORTED = 128
    private val lastCpuSample = AtomicReference<ProcStatSample?>(null)

    /** Limpia la muestra previa de /proc/stat (útil al abrir/cerrar `btop`/`htop` o en tests). */
    fun resetCpuDelta() {
        lastCpuSample.set(null)
    }

    /** Toma una instantánea en vivo de todas las métricas reales disponibles. */
    fun snapshot(context: Context): SystemSnapshot {
        val app = context.applicationContext
        return SystemSnapshot(
            timestampMillis = System.currentTimeMillis(),
            memory = readMemory(app),
            cpu = readCpu(),
            battery = readBattery(app),
            storage = readStorage(),
            uptimeMillis = runCatching { SystemClock.elapsedRealtime() }.getOrDefault(0L),
            app = readAppSelf(),
            deviceModel = readDeviceModel(),
            socModel = readSocModel(),
            androidRelease = runCatching { Build.VERSION.RELEASE.orEmpty() }.getOrDefault(""),
            kernelVersion = runCatching { System.getProperty("os.version")?.takeIf { it.isNotBlank() } }.getOrNull(),
        )
    }

    private fun readDeviceModel(): String = runCatching {
        val mfr = Build.MANUFACTURER?.trim().orEmpty()
        val model = Build.MODEL?.trim().orEmpty()
        when {
            model.isEmpty() -> mfr
            mfr.isEmpty() || model.startsWith(mfr, ignoreCase = true) -> model
            else -> "$mfr $model"
        }
    }.getOrDefault("")

    private fun readSocModel(): String? = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Build.SOC_MODEL?.trim()?.takeIf { it.isNotEmpty() && !it.equals("unknown", ignoreCase = true) }
        } else {
            null
        } ?: Build.HARDWARE?.trim()?.takeIf { it.isNotEmpty() && !it.equals("unknown", ignoreCase = true) }
    }.getOrNull()

    private fun readMemory(context: Context): MemoryMetrics {
        val procInfo = readTextOrNull("/proc/meminfo")?.let(::parseProcMeminfo)
        var total = 0L
        var free = 0L
        var low = false
        try {
            val am = context.getSystemService(ActivityManager::class.java)
            if (am != null) {
                val mi = ActivityManager.MemoryInfo()
                am.getMemoryInfo(mi)
                total = mi.totalMem.coerceAtLeast(0L)
                free = mi.availMem.coerceAtLeast(0L)
                low = mi.lowMemory
            }
        } catch (_: Exception) {
            // Fallback limpio a /proc/meminfo si es legible.
        }
        if (total <= 0L && procInfo?.memTotalBytes != null) {
            total = procInfo.memTotalBytes
            free = procInfo.memAvailableBytes ?: procInfo.memFreeBytes ?: 0L
        }
        val clampedFree = if (total > 0L) free.coerceIn(0L, total) else free.coerceAtLeast(0L)
        val used = (total - clampedFree).coerceAtLeast(0L)
        val swapTotal = procInfo?.swapTotalBytes
        val swapUsed = if (swapTotal != null && procInfo.swapFreeBytes != null) {
            (swapTotal - procInfo.swapFreeBytes).coerceAtLeast(0L)
        } else {
            null
        }
        return MemoryMetrics(
            totalBytes = total,
            usedBytes = used,
            freeBytes = clampedFree,
            lowMemory = low,
            buffersBytes = procInfo?.buffersBytes,
            cachedBytes = procInfo?.cachedBytes,
            swapTotalBytes = swapTotal,
            swapUsedBytes = swapUsed,
        )
    }

    private fun readCpu(): CpuMetrics {
        val cores = Runtime.getRuntime().availableProcessors().coerceAtLeast(1)
        val (usagePercent, perCoreUsage) = readProcStatDelta(cores)
        val loadAverage = readTextOrNull("/proc/loadavg")?.let(::parseProcLoadAvg)
        val rawFreqs = (0 until cores).map { idx ->
            val cur = readTextOrNull("/sys/devices/system/cpu/cpu$idx/cpufreq/scaling_cur_freq")
                ?.let(::parseKhzToMhz)
            val max = readTextOrNull("/sys/devices/system/cpu/cpu$idx/cpufreq/cpuinfo_max_freq")
                ?.let(::parseKhzToMhz)
            CpuCoreFreq(core = idx, curMhz = cur, maxMhz = max)
        }
        val freqs = if (rawFreqs.any { it.curMhz != null || it.maxMhz != null }) rawFreqs else emptyList()
        return CpuMetrics(
            cores = cores,
            usagePercent = usagePercent,
            coreFreqs = freqs,
            perCoreUsage = perCoreUsage,
            loadAverage = loadAverage,
        )
    }

    private fun readProcStatDelta(cores: Int): Pair<Float?, List<Float?>> {
        val text = readTextOrNull("/proc/stat") ?: return null to List(cores) { null }
        val cur = parseProcStat(text)
        val prev = lastCpuSample.getAndSet(cur) ?: return null to List(cores) { null }
        val totalPct = if (prev.aggregate != null && cur.aggregate != null) {
            computeCpuUsagePercent(prev.aggregate, cur.aggregate)
        } else {
            null
        }
        val perCore = (0 until cores).map { idx ->
            val p = prev.perCore[idx]
            val c = cur.perCore[idx]
            if (p != null && c != null) computeCpuUsagePercent(p, c) else null
        }
        return totalPct to perCore
    }

    private fun readBattery(context: Context): BatteryMetrics {
        val intent = try {
            context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        } catch (_: Exception) {
            null
        }
        val currentMa = try {
            val bm = context.getSystemService(BatteryManager::class.java)
            val raw = bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW) ?: Int.MIN_VALUE
            normalizeCurrentMa(raw)
        } catch (_: Exception) {
            null
        }
        if (intent == null) {
            return BatteryMetrics(
                percent = null,
                charging = false,
                status = "Desconocida",
                tempC = null,
                voltageMv = null,
                currentMa = currentMa,
                powerWatts = null,
                plugged = null,
            )
        }
        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
        val percent = if (level >= 0 && scale > 0) (level * 100 / scale).coerceIn(0, 100) else null
        val statusCode = intent.getIntExtra(BatteryManager.EXTRA_STATUS, BatteryManager.BATTERY_STATUS_UNKNOWN)
        val (statusText, charging) = mapBatteryStatus(statusCode)
        val tempTenths = intent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE)
        val tempC = if (tempTenths != Int.MIN_VALUE && tempTenths in -500..1500) tempTenths / 10f else null
        val rawVolt = intent.getIntExtra(BatteryManager.EXTRA_VOLTAGE, -1)
        val voltageMv = normalizeVoltageMv(rawVolt)
        val pluggedCode = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, -1)
        val plugged = mapBatteryPlugged(pluggedCode)
        val powerWatts = computePowerWatts(voltageMv, currentMa)
        return BatteryMetrics(
            percent = percent,
            charging = charging,
            status = statusText,
            tempC = tempC,
            voltageMv = voltageMv,
            currentMa = currentMa,
            powerWatts = powerWatts,
            plugged = plugged,
        )
    }

    private fun readStorage(): StorageMetrics = try {
        val st = StatFs(Environment.getDataDirectory().path)
        val total = st.totalBytes.coerceAtLeast(0L)
        val free = st.availableBytes.coerceIn(0L, total)
        val used = (total - free).coerceAtLeast(0L)
        StorageMetrics(totalBytes = total, usedBytes = used, freeBytes = free)
    } catch (_: Exception) {
        StorageMetrics(totalBytes = 0L, usedBytes = 0L, freeBytes = 0L)
    }

    private fun readAppSelf(): AppSelfMetrics {
        val rt = Runtime.getRuntime()
        val heapMax = rt.maxMemory().coerceAtLeast(0L)
        val heapUsed = (rt.totalMemory() - rt.freeMemory()).coerceAtLeast(0L)
        val pid = runCatching { Process.myPid() }.getOrDefault(0)
        val nativeHeap = runCatching { Debug.getNativeHeapAllocatedSize().coerceAtLeast(0L) }.getOrDefault(0L)
        val threads = readLiveThreads()
        val active = threads.size.coerceAtLeast(Thread.activeCount()).coerceAtLeast(1)
        return AppSelfMetrics(
            pid = pid,
            heapUsedBytes = heapUsed,
            heapMaxBytes = heapMax,
            activeThreads = active,
            nativeHeapUsedBytes = nativeHeap,
            threads = threads,
        )
    }

    @Suppress("DEPRECATION")
    internal fun readLiveThreads(): List<AppThreadInfo> = try {
        Thread.getAllStackTraces().keys
            .asSequence()
            .filter { it.isAlive }
            .map { t ->
                AppThreadInfo(
                    id = t.id,
                    name = t.name.ifBlank { "thread-${t.id}" },
                    state = t.state.name,
                    priority = t.priority,
                    isDaemon = t.isDaemon,
                )
            }
            .sortedBy { it.id }
            .take(MAX_THREADS_REPORTED)
            .toList()
    } catch (_: Exception) {
        emptyList()
    }

    private fun readTextOrNull(path: String): String? = try {
        val f = File(path)
        if (!f.canRead()) null else f.readText()
    } catch (_: Exception) {
        null
    }

    // ---------------- Pure parsers (JVM-testable) ----------------

    internal fun parseKhzToMhz(raw: String): Int? {
        val khz = raw.trim().toLongOrNull() ?: return null
        if (khz <= 0L) return null
        return (khz / 1000L).toInt().takeIf { it > 0 }
    }

    internal fun parseProcStatLine(line: String): ProcStatCpu? {
        val trimmed = line.trim()
        if (!trimmed.startsWith("cpu ") && !trimmed.startsWith("cpu\t")) return null
        return parseProcStatValues(trimmed)
    }

    internal fun parseProcStat(text: String): ProcStatSample {
        var aggregate: ProcStatCpu? = null
        val perCore = LinkedHashMap<Int, ProcStatCpu>()
        for (raw in text.lineSequence()) {
            val trimmed = raw.trim()
            if (!trimmed.startsWith("cpu")) continue
            val head = trimmed.substringBefore(' ').substringBefore('\t')
            if (head == "cpu") {
                aggregate = parseProcStatValues(trimmed)
            } else {
                val coreIdx = head.removePrefix("cpu").toIntOrNull()
                if (coreIdx != null && coreIdx >= 0) {
                    parseProcStatValues(trimmed)?.let { perCore[coreIdx] = it }
                }
            }
        }
        return ProcStatSample(aggregate = aggregate, perCore = perCore)
    }

    private fun parseProcStatValues(trimmed: String): ProcStatCpu? {
        // User and nice already include guest ticks. Validate in place so a
        // malformed counter cannot shift the idle column or overflow the sum.
        var pos = 0
        while (pos < trimmed.length && !trimmed[pos].isWhitespace()) pos++
        var count = 0
        var total = 0L
        var idle = 0L
        while (count < 8) {
            while (pos < trimmed.length && trimmed[pos].isWhitespace()) pos++
            if (pos == trimmed.length) break
            var value = 0L
            while (pos < trimmed.length && !trimmed[pos].isWhitespace()) {
                val digit = trimmed[pos++] - '0'
                if (digit !in 0..9 || value > (Long.MAX_VALUE - digit) / 10) return null
                value = value * 10 + digit
            }
            if (value > Long.MAX_VALUE - total) return null
            total += value
            if (count == 3 || count == 4) idle += value
            count++
        }
        return if (count >= 4 && total > 0) ProcStatCpu(total, idle) else null
    }

    internal fun parseProcLoadAvg(text: String): Triple<Float, Float, Float>? {
        val parts = text.trim().split(Regex("\\s+"))
        if (parts.size < 3) return null
        val l1 = parts[0].toFloatOrNull()?.takeIf { it.isFinite() && it >= 0f } ?: return null
        val l5 = parts[1].toFloatOrNull()?.takeIf { it.isFinite() && it >= 0f } ?: return null
        val l15 = parts[2].toFloatOrNull()?.takeIf { it.isFinite() && it >= 0f } ?: return null
        return Triple(l1, l5, l15)
    }

    internal fun computeCpuUsagePercent(prev: ProcStatCpu, cur: ProcStatCpu): Float? {
        val deltaTotal = cur.total - prev.total
        val deltaIdle = cur.idle - prev.idle
        if (deltaTotal <= 0L) return null
        val busy = (deltaTotal - deltaIdle).coerceIn(0L, deltaTotal)
        return (busy.toFloat() / deltaTotal.toFloat() * 100f).coerceIn(0f, 100f)
    }

    internal fun parseProcMeminfo(text: String): ProcMemInfo {
        val map = HashMap<String, Long>()
        for (raw in text.lineSequence()) {
            val colon = raw.indexOf(':')
            if (colon <= 0) continue
            val key = raw.substring(0, colon).trim()
            val num = raw.substring(colon + 1).trim().split(Regex("\\s+")).firstOrNull()?.toLongOrNull()
                ?: continue
            if (num >= 0L) map[key] = num * 1024L
        }
        return ProcMemInfo(
            memTotalBytes = map["MemTotal"],
            memAvailableBytes = map["MemAvailable"],
            memFreeBytes = map["MemFree"],
            buffersBytes = map["Buffers"],
            cachedBytes = map["Cached"],
            swapTotalBytes = map["SwapTotal"],
            swapFreeBytes = map["SwapFree"],
        )
    }

    internal fun mapBatteryStatus(statusCode: Int): Pair<String, Boolean> = when (statusCode) {
        BatteryManager.BATTERY_STATUS_CHARGING -> "Cargando" to true
        BatteryManager.BATTERY_STATUS_FULL -> "Completa" to true
        BatteryManager.BATTERY_STATUS_DISCHARGING -> "En uso" to false
        BatteryManager.BATTERY_STATUS_NOT_CHARGING -> "Sin cargar" to false
        else -> "Desconocida" to false
    }

    internal fun mapBatteryPlugged(pluggedCode: Int): String? = when (pluggedCode) {
        BatteryManager.BATTERY_PLUGGED_AC -> "AC"
        BatteryManager.BATTERY_PLUGGED_USB -> "USB"
        BatteryManager.BATTERY_PLUGGED_WIRELESS -> "Inalámbrica"
        8 -> "Dock" // BatteryManager.BATTERY_PLUGGED_DOCK (API 33+)
        0 -> "Battery"
        else -> null
    }

    internal fun normalizeVoltageMv(raw: Int): Int? = when {
        raw <= 0 -> null
        raw > 100_000 -> raw / 1000 // microvoltios -> mV en algunos kernels
        else -> raw
    }

    internal fun normalizeCurrentMa(raw: Int): Int? {
        if (raw == Int.MIN_VALUE || raw == Int.MAX_VALUE || raw == 0) return null
        val ma = if (abs(raw) >= 10_000) raw / 1000 else raw
        return ma.takeIf { it != 0 && abs(it) <= 20_000 }
    }

    internal fun computePowerWatts(voltageMv: Int?, currentMa: Int?): Float? {
        if (voltageMv == null || currentMa == null || voltageMv <= 0 || currentMa == 0) return null
        return (voltageMv.toFloat() * abs(currentMa).toFloat()) / 1_000_000f
    }
}
