// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.snap

import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.WindowInfo
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import app.cash.paparazzi.Snapshot
import app.cash.paparazzi.SnapshotHandler
import java.lang.reflect.Proxy
import com.android.resources.Density
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.nivoshell.penguinshell.ui.LineKind
import org.nivoshell.penguinshell.ui.TermLine
import org.nivoshell.penguinshell.ui.terminal.RightTapEnter
import org.nivoshell.penguinshell.ui.terminal.TerminalActions
import org.nivoshell.penguinshell.ui.terminal.TerminalContent
import org.nivoshell.penguinshell.ui.terminal.TerminalUiState
import org.nivoshell.penguinshell.ui.theme.TerminalThemes

/**
 * Replays finger events through the real Compose pointer handlers. The window
 * stays portrait while the available height changes, as with adjustResize.
 * The keyboard itself is not emulated. No commands are actually executed.
 */
class TerminalTouchReplay {
    private enum class Action { ENTER, HISTORY, KEYBOARD, NONE }
    private data class Touch(
        val label: String,
        val x: Float = 275f,
        val y: Float = 120f,
        val height: Int = 640,
        val resizeTo: Int = height,
        val move: Float = 0f,
        val cancel: Boolean = false,
        val following: Boolean = false,
        val expected: Action = Action.ENTER,
    )

    private val touches = listOf(
        Touch("output"),
        Touch("top corner", x = 334f, y = 15f),
        Touch("edge", x = 351f, y = 95f),
        Touch("background", y = 417f),
        Touch("left", x = 90f, expected = Action.KEYBOARD),
        Touch("shorter than wide", height = 290),
        Touch("corner after resize", x = 334f, y = 15f, height = 290),
        Touch("background after resize", y = 242f, height = 290),
        Touch("left after resize", x = 70f, height = 290, expected = Action.KEYBOARD),
        Touch("show keyboard during tap", resizeTo = 290),
        Touch("hide keyboard during tap", height = 290, resizeTo = 640),
        // Editor focus starts a real IME thread. Exercise that on Android.
        Touch("short window near divider", x = 184f, y = 145f, height = 290),
        Touch("history drag", move = 60f, expected = Action.HISTORY),
        Touch("corner drag", x = 332f, y = 15f, move = 62f, expected = Action.NONE),
        Touch("cancel", cancel = true, expected = Action.NONE),
        Touch("small finger motion", move = 3f),
        Touch("background while following output", y = 409f, following = true),
        Touch("output after scroll"),
    )

    private lateinit var root: ComposeView
    private lateinit var follow: () -> Unit
    private var viewport by mutableStateOf(IntSize(360, 640))
    private var pressedAt = 0L
    private val results = mutableListOf<Action>()
    private val observed = mutableListOf<List<Action>>()

    // Use the layout clock as a scheduler. Frames are discarded, so the test
    // needs neither a golden image nor a file path.
    private val clock = object : SnapshotHandler {
        override fun close() = Unit
        override fun newFrameHandler(snapshot: Snapshot, frameCount: Int, fps: Int): SnapshotHandler.FrameHandler {
            // FrameHandler.handle takes java.awt.image.BufferedImage. Only the
            // host JVM has AWT, so keep the Android test source free of its types.
            val type = SnapshotHandler.FrameHandler::class.java
            var frame = 0
            return Proxy.newProxyInstance(type.classLoader, arrayOf(type)) { proxy, method, args ->
                when (method.name) {
                    "handle" -> { advance(frame++); null }
                    "close" -> null
                    "hashCode" -> System.identityHashCode(proxy)
                    "equals" -> proxy === args?.firstOrNull()
                    "toString" -> "TouchClock"
                    else -> error("Unexpected frame callback $method")
                }
            } as SnapshotHandler.FrameHandler
        }
    }

    @get:Rule val paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_5.copy(screenWidth = 360, screenHeight = 640, density = Density.MEDIUM),
        theme = "android:Theme.Material.NoActionBar", showSystemUi = false,
        useDeviceResolution = true, snapshotHandler = clock,
    )

    private fun dispatch(action: Int, x: Float, y: Float) {
        val point = MotionEvent.PointerCoords().also {
            it.x = x
            it.y = y
            it.pressure = if (action == MotionEvent.ACTION_UP) 0f else 1f
            it.size = .03f
        }
        val finger = MotionEvent.PointerProperties().apply {
            id = 0
            toolType = MotionEvent.TOOL_TYPE_FINGER
        }
        val event = MotionEvent.obtain(pressedAt, SystemClock.uptimeMillis(), action, 1, arrayOf(finger),
            arrayOf(point), 0, 0, 1f, 1f, 3, 0, InputDevice.SOURCE_TOUCHSCREEN, 0)
        try {
            root.dispatchTouchEvent(event)
        } finally {
            event.recycle()
        }
    }

    private fun advance(frame: Int) {
        val tick = frame - 2 // Allow composition and measurement first.
        if (tick < 0) return
        val touch = touches.getOrNull(tick / 8) ?: return
        with(touch) {
            when (tick % 8) {
                0 -> {
                    results.clear()
                    viewport = IntSize(360, height)
                    if (following) follow()
                }
                2 -> {
                    pressedAt = SystemClock.uptimeMillis()
                    dispatch(MotionEvent.ACTION_DOWN, x, y)
                }
                3 -> {
                    viewport = IntSize(360, resizeTo)
                    if (move != 0f) dispatch(MotionEvent.ACTION_MOVE, x, y + move)
                }
                4 -> dispatch(if (cancel) MotionEvent.ACTION_CANCEL else MotionEvent.ACTION_UP, x, y + move)
                6 -> observed.add(results.toList())
                else -> Unit
            }
        }
    }

    @Test fun singleTapDoesNotDependOnKeyboardHeight() {
        val window = object : WindowInfo {
            override val isWindowFocused = true
            override val containerSize: IntSize get() = viewport
        }
        val terminal = TerminalUiState(
            lines = List(8) { TermLine(it.toLong(), "Demo $it", LineKind.Output) },
            prompt = "user $ ", input = TextFieldValue("help", TextRange(4)),
        )
        root = ComposeView(paparazzi.context)
        root.setContent {
            val scope = rememberCoroutineScope()
            val list = rememberLazyListState()
            follow = { scope.launch { list.scroll { delay(650) } } }
            CompositionLocalProvider(LocalWindowInfo provides window) {
                Box(Modifier.fillMaxSize()) {
                    TerminalContent(
                        state = terminal, theme = TerminalThemes.Minimo, fontSizeSp = 15f,
                        actions = TerminalActions(
                            onHistoryNext = { results.add(Action.HISTORY) },
                            onHistoryPrev = { results.add(Action.HISTORY) },
                        ),
                        blinkCursor = false, listState = list, modifier = Modifier.height(viewport.height.dp),
                        onTapOutput = { x, width, split ->
                            if (RightTapEnter.shouldExecute(split, x, width, false, true)) results.add(Action.ENTER)
                            else if (split && x < width / 2) results.add(Action.KEYBOARD)
                        },
                    )
                }
            }
        }
        paparazzi.gif(root, "touch", 0L, (touches.size * 8 + 4) * 100L, 10)
        assertEquals(touches.size, observed.size)
        touches.forEachIndexed { i, touch ->
            val expected = if (touch.expected == Action.NONE) emptyList() else listOf(touch.expected)
            assertEquals(touch.label, expected, observed[i])
        }
    }
}
