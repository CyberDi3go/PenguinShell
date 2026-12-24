// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.desktop

import android.annotation.SuppressLint
import android.content.Context
import android.hardware.input.InputManager
import android.os.Build
import android.os.CombinedVibration
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.os.VibrationEffect
import android.view.Choreographer
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import kotlinx.coroutines.CoroutineScope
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
 * Game controllers of PC mode. Android already understands almost every brand
 * by cable or Bluetooth, so this only passes them on: to the game that has a
 * controller open or, when there is none, to the pointer of Xfce.
 * Everything here runs on the main thread. Without controllers it does nothing.
 */
internal object DesktopPads {
    const val AUTO = 0
    const val PROGRAMS = 1
    const val DESKTOP = 2

    /** Names of the connected controllers, for the panel. */
    private val names = MutableStateFlow<List<String>>(emptyList())
    val connected: StateFlow<List<String>> get() = names

    /** What the test of the panel shows, one step after another. */
    data class Check(
        /** Why this session has no controllers at all, or null. */
        val failure: String? = null,
        /** Outside devices that Android does not present as a controller. */
        val others: List<String> = emptyList(),
        val pressed: List<String> = emptyList(),
        /** Something arrived since the test began, and came back from Debian. */
        val heard: Boolean = false,
        val debian: Boolean = false,
        /** Programs of Debian that have a controller open now. */
        val users: List<String> = emptyList(),
    )
    private val status = MutableStateFlow(Check())
    val check: StateFlow<Check> get() = status
    private var testing = false

    private var hub: Hub? = null
    private var surface: DesktopSurface? = null
    private var mode = AUTO

    /** Follows the session, not the screen: a game keeps its controller during a trip to the terminal. */
    fun update(context: Context, session: ShellSession?, dir: File) {
        val current = hub
        if (session != null && current?.session === session) return
        current?.close()
        hub = null
        names.value = emptyList()
        if (session == null || !session.isRunning.value) return
        val folder = File(dir, PadServer.FOLDER)
        val made = runCatching { check(folder.isDirectory) { "input" }; Hub(context.applicationContext, session, folder) }
        hub = made.getOrNull()
        status.value = Check(failure = made.exceptionOrNull()?.let { it::class.java.simpleName })
        hub?.adopt()
    }

    fun attach(view: DesktopSurface, choice: Int) {
        if (mode != choice) { mode = choice; hub?.release() }
        if (surface !== view) { surface = view; hub?.adopt() }
    }
    fun detach(view: DesktopSurface) { if (surface === view) { hub?.release(); surface = null; view.setPads(null) } }

    /** Every event of the window passes here first, whatever has the focus. False leaves it to Android. */
    fun key(e: KeyEvent): Boolean = listener()?.key(e) == true
    fun motion(e: MotionEvent): Boolean = listener()?.motion(e) == true
    private fun listener(): Hub? = hub?.takeIf { testing || surface?.padReady() == true }

    fun test(on: Boolean) {
        if (testing == on) return
        testing = on
        hub?.test(on)
    }

    private class Pad(val name: String, val slot: Int) {
        val state = PadState()
        var layout: Layout? = null
    }

    /** Where Android puts the right stick and the triggers of this model. */
    private class Layout(device: InputDevice) {
        private val ranges = device
        private fun has(axis: Int) = ranges.getMotionRange(axis, InputDevice.SOURCE_JOYSTICK) != null
        private val named = has(MotionEvent.AXIS_LTRIGGER) || has(MotionEvent.AXIS_BRAKE)
        // Without a map of its own, Android passes on the axes of the kernel.
        private val raw = !named && has(MotionEvent.AXIS_RX) && has(MotionEvent.AXIS_RY) && has(MotionEvent.AXIS_Z) && has(MotionEvent.AXIS_RZ)
        val rx = if (raw || !has(MotionEvent.AXIS_Z)) MotionEvent.AXIS_RX else MotionEvent.AXIS_Z
        val ry = if (raw || !has(MotionEvent.AXIS_RZ)) MotionEvent.AXIS_RY else MotionEvent.AXIS_RZ
        private val left = if (raw) intArrayOf(MotionEvent.AXIS_Z) else intArrayOf(MotionEvent.AXIS_LTRIGGER, MotionEvent.AXIS_BRAKE).filter(::has).toIntArray()
        private val right = if (raw) intArrayOf(MotionEvent.AXIS_RZ) else intArrayOf(MotionEvent.AXIS_RTRIGGER, MotionEvent.AXIS_GAS).filter(::has).toIntArray()
        val analog = left.isNotEmpty() && right.isNotEmpty()
        val hat = has(MotionEvent.AXIS_HAT_X)
        private val floor = if (raw) ranges.getMotionRange(MotionEvent.AXIS_Z, InputDevice.SOURCE_JOYSTICK)?.min ?: 0f else 0f

        private fun pull(e: MotionEvent, axes: IntArray): Float {
            var most = floor
            for (a in axes) most = maxOf(most, e.getAxisValue(a))
            return (most - floor) / (1 - floor)
        }
        fun left(e: MotionEvent) = pull(e, left)
        fun right(e: MotionEvent) = pull(e, right)
    }

    private class Hub(val context: Context, val session: ShellSession, folder: File) :
        DesktopSurface.Pads, InputManager.InputDeviceListener, PadPointer.Output, Choreographer.FrameCallback, SteamPads.Listener {
        private val handler = Handler(Looper.getMainLooper())
        private val input = context.getSystemService(InputManager::class.java)
        private val server = PadServer(folder, { handler.post(::report) }) { slot, rumble ->
            val (strong, weak, millis) = Triple(rumble.strong, rumble.weak, rumble.millis)
            handler.post { vibrate(slot, strong, weak, millis) }
        }
        private val pads = HashMap<Int, Pad>()
        private val pointer = PadPointer(this)
        private val steam = SteamPads(context, handler, this)
        private val scope: CoroutineScope = MainScope()
        private val watch: Job
        private var closed = false
        private var ticking = false
        private var lastFrame = 0L

        init {
            input.registerInputDeviceListener(this, handler)
            InputDevice.getDeviceIds().forEach(::onInputDeviceAdded)
            runCatching { steam.start() } // Never at the expense of the rest.
            watch = scope.launch(Dispatchers.Main.immediate) { session.isRunning.first { !it }; if (hub === this@Hub) update(context, null, folder) else close() }
        }

        fun close() {
            if (closed) return
            closed = true
            release()
            surface?.setPads(null)
            input.unregisterInputDeviceListener(this)
            steam.stop()
            server.close()
            watch.cancel()
        }

        fun adopt() { surface?.setPads(this) }

        fun test(on: Boolean) {
            release()
            server.test(on)
            status.value = status.value.copy(pressed = emptyList(), heard = false, debian = false, others = if (on) strangers() else emptyList())
        }
        private fun strangers() = InputDevice.getDeviceIds().toList().mapNotNull(InputDevice::getDevice)
            .filter { it.isExternal && !it.isVirtual && it.id !in pads }.map { it.name }.distinct()
        /** The server has news: a program came or went, or Debian answered. */
        private fun report() {
            if (closed || hub !== this) return
            status.value = status.value.copy(users = server.users(), debian = testing && server.answered)
        }

        private fun add(id: Int, name: String): Pad? {
            pads[id]?.let { return it }
            val slot = server.connect()
            if (slot < 0) return null
            return Pad(name, slot).also { pads[id] = it; tell() }
        }
        private fun remove(id: Int) {
            val pad = pads.remove(id) ?: return
            pointer.release()
            server.disconnect(pad.slot)
            tell()
        }
        private fun tell() {
            if (closed) return
            names.value = pads.values.sortedBy { it.slot }.map { it.name }
            if (testing) status.value = status.value.copy(others = strangers())
        }

        override fun onInputDeviceAdded(id: Int) {
            val device = InputDevice.getDevice(id) ?: return
            if (isPad(device)) add(id, device.name)?.layout = Layout(device)
            else if (testing) tell()
        }
        override fun onInputDeviceRemoved(id: Int) = remove(id)
        override fun onInputDeviceChanged(id: Int) {
            val device = InputDevice.getDevice(id)
            if (device == null || !isPad(device)) remove(id) else add(id, device.name)?.layout = Layout(device)
        }

        /** Phones declare buttons and sensors as inputs too. Ask for the shape of a real controller. */
        private fun isPad(d: InputDevice): Boolean {
            if (d.isVirtual) return false
            val sticks = d.supportsSource(InputDevice.SOURCE_JOYSTICK) && d.getMotionRange(MotionEvent.AXIS_X, InputDevice.SOURCE_JOYSTICK) != null
            val named = d.hasKeys(KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_BUTTON_B, KeyEvent.KEYCODE_BUTTON_1)
            return (d.supportsSource(InputDevice.SOURCE_GAMEPAD) && named[0] && named[1]) || (sticks && (named[0] || named[2]))
        }

        fun key(e: KeyEvent): Boolean {
            val pad = pads[e.deviceId] ?: return false
            val down = e.action == KeyEvent.ACTION_DOWN
            if (e.repeatCount > 0) return e.keyCode != KeyEvent.KEYCODE_BACK || testing || toGame()
            val s = pad.state
            when (val k = e.keyCode) {
                KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT -> {
                    // Some models report the cross twice, as keys and as an axis.
                    if (pad.layout?.hat == true) return true
                    val side = k == KeyEvent.KEYCODE_DPAD_LEFT || k == KeyEvent.KEYCODE_DPAD_RIGHT
                    val way = if (k == KeyEvent.KEYCODE_DPAD_UP || k == KeyEvent.KEYCODE_DPAD_LEFT) -1 else 1
                    val axis = if (side) PadState.HX else PadState.HY
                    if (down) s.hat(axis, way) else if (s.axes[axis] == way) s.hat(axis, 0)
                }
                KeyEvent.KEYCODE_BUTTON_L2, KeyEvent.KEYCODE_BUTTON_7 -> if (pad.layout?.analog != true) s.trigger(PadState.LT, if (down) 1f else 0f)
                KeyEvent.KEYCODE_BUTTON_R2, KeyEvent.KEYCODE_BUTTON_8 -> if (pad.layout?.analog != true) s.trigger(PadState.RT, if (down) 1f else 0f)
                // The select button of some old models. Outside a game it still goes back.
                KeyEvent.KEYCODE_BACK -> if (testing || toGame()) s.press(PadState.SELECT, down) else return false
                else -> s.press(BUTTONS[k] ?: return false, down)
            }
            changed(pad)
            return true
        }

        fun motion(e: MotionEvent): Boolean {
            val pad = pads[e.deviceId] ?: return false
            val layout = pad.layout ?: return false
            if (!e.isFromSource(InputDevice.SOURCE_JOYSTICK) || e.actionMasked != MotionEvent.ACTION_MOVE) return false
            val s = pad.state
            s.stick(PadState.LX, e.getAxisValue(MotionEvent.AXIS_X)); s.stick(PadState.LY, e.getAxisValue(MotionEvent.AXIS_Y))
            s.stick(PadState.RX, e.getAxisValue(layout.rx)); s.stick(PadState.RY, e.getAxisValue(layout.ry))
            if (layout.analog) { s.trigger(PadState.LT, layout.left(e)); s.trigger(PadState.RT, layout.right(e)) }
            if (layout.hat) {
                s.hat(PadState.HX, Math.round(e.getAxisValue(MotionEvent.AXIS_HAT_X)))
                s.hat(PadState.HY, Math.round(e.getAxisValue(MotionEvent.AXIS_HAT_Y)))
            }
            changed(pad)
            return true
        }

        private fun toGame() = mode == PROGRAMS || (mode == AUTO && server.playing)

        private fun changed(pad: Pad) {
            if (testing) {
                val pressed = pad.state.describe()
                // One short pulse, so that the motors can be felt too.
                if (pad.state.has(PadState.A) && PadState.NAMES[PadState.A] !in status.value.pressed) vibrate(pad.slot, 0x9000, 0x9000, 180)
                status.value = status.value.copy(pressed = pressed, heard = status.value.heard || pressed.isNotEmpty())
                server.update(pad.slot, pad.state)
            } else if (toGame()) { pointer.release(); server.update(pad.slot, pad.state) }
            else {
                pointer.update(pad.state, SystemClock.uptimeMillis())
                if (pointer.moving && !ticking && surface != null) {
                    ticking = true
                    lastFrame = 0
                    Choreographer.getInstance().postFrameCallback(this)
                }
            }
        }

        override fun doFrame(nanos: Long) {
            val view = surface
            if (closed || view == null || !pointer.moving) { ticking = false; return }
            if (toGame()) { ticking = false; pointer.release(); return }
            pointer.frame(if (lastFrame == 0L) 1 / 60f else (nanos - lastFrame) / 1e9f, view.padSpan(), SystemClock.uptimeMillis())
            lastFrame = nanos
            Choreographer.getInstance().postFrameCallback(this)
        }

        /** Android stops reporting to this window. A held button must not stay held. */
        override fun release() {
            pointer.release()
            for (pad in pads.values) { pad.state.clear(); server.update(pad.slot, pad.state) }
        }

        override fun move(dx: Float, dy: Float) { surface?.padMove(dx, dy) }
        override fun button(mask: Int) { surface?.padButtons(mask) }
        override fun scroll(ticks: Int, horizontal: Boolean) { surface?.padScroll(ticks, horizontal) }
        override fun key(sym: Int, down: Boolean) { surface?.padKey(sym, down) }
        override fun keyboard() { surface?.padKeyboard() }
        override fun menu() { surface?.padMenu() }

        override fun steamState(id: Int, state: PadState) {
            val pad = add(id, "Steam Controller") ?: return
            // While Android shows something else, the raw controller keeps talking. Do not listen.
            if ((!testing && surface?.padReady() != true) || pad.state.same(state)) return
            pad.state.copyFrom(state)
            changed(pad)
        }
        override fun steamGone(id: Int) = remove(id)
        override fun handled(product: Int) = pads.keys.any { it > 0 && InputDevice.getDevice(it)?.let { d ->
            d.vendorId == SteamReport.VENDOR && d.productId == product } == true }

        // Controllers bring their own motors, and Android asks no permission for those.
        @SuppressLint("MissingPermission")
        private fun vibrate(slot: Int, strong: Int, weak: Int, millis: Int) {
            val id = pads.entries.firstOrNull { it.value.slot == slot }?.key ?: return
            val device = InputDevice.getDevice(id) ?: return
            val low = Rumble.amplitude(strong)
            val high = Rumble.amplitude(weak)
            runCatching {
                if (Build.VERSION.SDK_INT >= 31) {
                    val manager = device.vibratorManager
                    val motors = manager.vibratorIds
                    if (motors.isEmpty()) return
                    if (low == 0 && high == 0) { manager.cancel(); return }
                    if (motors.size == 1) {
                        manager.vibrate(CombinedVibration.createParallel(VibrationEffect.createOneShot(millis.toLong(), maxOf(low, high))))
                        return
                    }
                    val both = CombinedVibration.startParallel()
                    if (low > 0) both.addVibrator(motors[0], VibrationEffect.createOneShot(millis.toLong(), low))
                    if (high > 0) both.addVibrator(motors[1], VibrationEffect.createOneShot(millis.toLong(), high))
                    manager.vibrate(both.combine())
                } else @Suppress("DEPRECATION") {
                    val motor = device.vibrator
                    if (!motor.hasVibrator()) return
                    if (low == 0 && high == 0) motor.cancel()
                    else motor.vibrate(VibrationEffect.createOneShot(millis.toLong(), maxOf(low, high)))
                }
            }
        }
    }

    private val BUTTONS = mapOf(
        KeyEvent.KEYCODE_BUTTON_A to PadState.A, KeyEvent.KEYCODE_BUTTON_B to PadState.B,
        KeyEvent.KEYCODE_BUTTON_X to PadState.X, KeyEvent.KEYCODE_BUTTON_Y to PadState.Y,
        KeyEvent.KEYCODE_BUTTON_L1 to PadState.L1, KeyEvent.KEYCODE_BUTTON_R1 to PadState.R1,
        KeyEvent.KEYCODE_BUTTON_THUMBL to PadState.L3, KeyEvent.KEYCODE_BUTTON_THUMBR to PadState.R3,
        KeyEvent.KEYCODE_BUTTON_SELECT to PadState.SELECT, KeyEvent.KEYCODE_BUTTON_START to PadState.START,
        KeyEvent.KEYCODE_BUTTON_MODE to PadState.MODE,
        // Models that Android has no map for only number their buttons.
        KeyEvent.KEYCODE_BUTTON_1 to PadState.A, KeyEvent.KEYCODE_BUTTON_2 to PadState.B,
        KeyEvent.KEYCODE_BUTTON_3 to PadState.X, KeyEvent.KEYCODE_BUTTON_4 to PadState.Y,
        KeyEvent.KEYCODE_BUTTON_5 to PadState.L1, KeyEvent.KEYCODE_BUTTON_6 to PadState.R1,
        KeyEvent.KEYCODE_BUTTON_9 to PadState.SELECT, KeyEvent.KEYCODE_BUTTON_10 to PadState.START,
        KeyEvent.KEYCODE_BUTTON_11 to PadState.L3, KeyEvent.KEYCODE_BUTTON_12 to PadState.R3)
}
