// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.desktop

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.nivoshell.penguinshell.api.ShellSession
import java.io.File

/**
 * Lets the games and 3D programs of Xfce draw with the graphics chip of the phone.
 * The work is done by a small program of the app (native/gpu/ps-gpu.c), which runs
 * apart because a driver that fails would take the launcher with it. Each program of
 * Debian looks for it when it starts (packaging/gpu.c). Without it, or if it fails,
 * the processor draws as always. Everything here runs on the main thread.
 */
internal object DesktopGpu {
    const val FOLDER = "gpu"
    const val PROGRAM = "libpsgpu.so"

    private val shown = MutableStateFlow<GpuState>(GpuState.None)
    val state: StateFlow<GpuState> get() = shown

    private var service: GpuService? = null
    private var owner: ShellSession? = null
    private var watch: Job? = null
    private var wanted = false

    private fun program(context: Context) = File(context.applicationInfo.nativeLibraryDir.orEmpty(), PROGRAM)
    fun available(context: Context) = program(context).canExecute()

    /** Follows the session, not the screen: a game keeps drawing during a trip to the terminal. */
    fun update(context: Context, session: ShellSession?, dir: File, enabled: Boolean) {
        if (session == null || !session.isRunning.value) return close()
        if (owner !== session) close()
        val asked = enabled && !wanted
        owner = session
        wanted = enabled
        val running = service
        if (running != null && running.alive) return running.offer(enabled)
        // After a failure, only the user starts it again.
        if (!enabled || running != null && !asked) return
        val folder = File(dir, FOLDER)
        val program = program(context)
        if (!folder.isDirectory || !program.canExecute()) return
        shown.value = GpuState.Starting
        val scope = MainScope()
        watch?.cancel()
        service = GpuService(program.path, folder) { now, from ->
            scope.launch { if (service === from) shown.value = now }
        }
        watch = scope.launch(Dispatchers.Main.immediate) { session.isRunning.first { !it }; if (owner === session) close() }
    }

    private fun close() {
        val job = watch
        service?.close()
        service = null
        owner = null
        watch = null
        wanted = false
        shown.value = GpuState.None
        job?.cancel()
    }
}

internal sealed interface GpuState {
    data object None : GpuState
    data object Starting : GpuState
    data class Ready(val chip: String) : GpuState
    /** [failed] when it did work and then stopped. Otherwise this phone cannot do it. */
    data class Off(val failed: Boolean) : GpuState

    companion object {
        private val CHIP = Regex("""Xclipse \w+|Adreno \d+\w*|(?:Mali|Immortalis)-\w+(?: MC\d+)?|PowerVR [\w-]+(?: [\w-]+)?""")

        /** Drivers add a lot around the name, such as "ANGLE (Samsung Xclipse 920) on Vulkan 1.1". */
        fun chip(renderer: String): String = CHIP.find(renderer.replace("(TM) ", ""))?.value ?: "el chip del móvil"

        /** One line of the program. Null when it says nothing new. */
        fun read(line: String, before: GpuState): GpuState? = when {
            line.startsWith("ready ") -> Ready(chip(line.removePrefix("ready ").substringBefore('|')))
            line.startsWith("off ") -> Off(before is Ready)
            else -> null
        }
    }
}

/** The program and the thread that listens to it. */
internal class GpuService(program: String, folder: File, private val tell: (GpuState, GpuService) -> Unit) {
    @Volatile private var closed = false
    private val process: Process? = runCatching {
        ProcessBuilder(program, File(folder, "socket").path, File(folder, "ready").path)
            .redirectError(ProcessBuilder.Redirect.to(File("/dev/null"))).start()
    }.getOrNull()
    val alive: Boolean get() = !closed && process?.isAlive == true

    init {
        Thread({ listen() }, "Xfce-gpu").apply { isDaemon = true }.start()
    }

    private fun listen() {
        var state: GpuState = GpuState.Starting
        runCatching {
            process?.inputStream?.bufferedReader()?.forEachLine { line ->
                GpuState.read(line, state)?.let { state = it; if (!closed) tell(it, this) }
            }
        }
        // Gone without a word, or it never started.
        if (state !is GpuState.Off && !closed) tell(GpuState.Off(state is GpuState.Ready), this)
        runCatching { process?.waitFor() }
    }

    /** Only for programs that start from now on. Those already drawing are left alone. */
    fun offer(on: Boolean) {
        runCatching { process?.outputStream?.run { write(if (on) '1'.code else '0'.code); flush() } }
    }

    fun close() {
        if (closed) return
        closed = true
        // The end of its input is the order to finish. It removes its files on the way out.
        runCatching { process?.outputStream?.close() }
    }
}
