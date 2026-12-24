// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.desktop

import org.nivoshell.penguinshell.ui.settings.pressBounce
import android.os.FileObserver
import androidx.compose.animation.*
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import org.nivoshell.penguinshell.ui.LocalAnimationsEnabled
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.AbsoluteRoundedCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import org.nivoshell.penguinshell.ui.settings.GlassMotion
import org.nivoshell.penguinshell.ui.settings.GlassScrim
import org.nivoshell.penguinshell.ui.settings.LocalFrost
import org.nivoshell.penguinshell.ui.settings.depth
import org.nivoshell.penguinshell.ui.settings.DesktopAppSearch
import kotlin.math.roundToInt
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.*
import androidx.compose.ui.viewinterop.AndroidView
import org.nivoshell.penguinshell.ui.LauncherBackHandler
import androidx.activity.compose.LocalActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.*
import org.nivoshell.penguinshell.api.DesktopSetup
import org.nivoshell.penguinshell.ui.AppDependencies
import org.nivoshell.penguinshell.ui.TerminalViewModel
import java.io.File
import java.nio.file.Files
import java.nio.file.LinkOption

// Keep Android's gesture edges and camera out of the controls only. Never
// apply safeDrawingPadding to the guest canvas, including on landscape phones.
@Composable
internal fun controlInsets() = WindowInsets.displayCutout.union(WindowInsets.mandatorySystemGestures)

private fun File.phase(): Int {
    fun has(name: String) = Files.isRegularFile(File(this, name).toPath(), LinkOption.NOFOLLOW_LINKS)
    return when {
        has("ready") && has("viewer-key") -> 4
        has("stage-shell") -> 3
        has("stage-display") -> 2
        has("stage-bus") -> 1
        else -> 0
    }
}

// Install the observer before the first read so a quick launch cannot miss "ready".
private fun stages(dir: File) = callbackFlow {
    val watcher = object : FileObserver(dir, FileObserver.CREATE or FileObserver.MOVED_TO or FileObserver.DELETE or FileObserver.CLOSE_WRITE) {
        override fun onEvent(event: Int, path: String?) { trySend(Unit) }
    }
    watcher.startWatching()
    trySend(Unit)
    awaitClose { watcher.stopWatching() }
}.conflate().map { dir.phase() }.distinctUntilChanged().flowOn(Dispatchers.IO)

private enum class Symbol { Keyboard, Search, More, Fit, Collapse, CollapseLeft }
@Composable
private fun Tool(icon: Symbol, label: String, compact: Boolean, active: Boolean=false, click: () -> Unit) {
    val ink=if(active) LocalInk.current else white
    Row(Modifier.pressBounce(depth=.08f).clip(RoundedCornerShape(16.dp)).background(if(active) white.copy(alpha=.10f) else Color.Transparent)
        .semantics(mergeDescendants=true) {
            contentDescription=when {
                icon==Symbol.Search -> SEARCH_LABEL
                icon==Symbol.Keyboard && active -> "Ocultar teclado"
                else -> label
            }
        }
        .clickable(role=Role.Button,onClick=click).heightIn(min=48.dp).widthIn(min=48.dp)
        .padding(horizontal=9.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.Center) {
        ToolGlyph(icon,ink,21.dp)
        if(!compact) { Spacer(Modifier.width(7.dp)); Label(label,13,ink,true) }
    }
}

@Composable
private fun ToolGlyph(icon: Symbol, ink: Color, extent: Dp) {
    Canvas(Modifier.size(extent)) {
        val a=size.width/24f
        fun line(x:Int,y:Int,u:Int,v:Int) = drawLine(ink,Offset(a*x,a*y),Offset(a*u,a*v),a*1.9f,StrokeCap.Round)
        when(icon) {
            Symbol.Keyboard -> {
                drawRoundRect(ink,Offset(a,4*a),Size(22*a,16*a),CornerRadius(3*a),Stroke(a*1.8f))
                for(i in 0..3) for(j in 0..1) drawCircle(ink,a,Offset((6+4*i)*a,(9+3*j)*a))
                line(8,16,16,16)
            }
            Symbol.Search -> {
                drawCircle(ink, 7*a, Offset(10*a,10*a), style=Stroke(2*a))
                line(15,15,21,21)
            }
            Symbol.Collapse -> { line(9,6,15,12); line(15,12,9,18) }
            Symbol.CollapseLeft -> { line(15,6,9,12); line(9,12,15,18) }
            Symbol.More -> {
                line(3, 7, 6, 7); line(12, 7, 21, 7)
                line(3, 17, 12, 17); line(18, 17, 21, 17)
                drawCircle(ink, 2.7f*a, Offset(9*a, 7*a), style=Stroke(1.9f*a))
                drawCircle(ink, 2.7f*a, Offset(15*a, 17*a), style=Stroke(1.9f*a))
            }
            Symbol.Fit -> {
                for (x in listOf(3,21)) for (y in listOf(3,21)) {
                    line(x,y,if(x==3) 9 else 15,y)
                    line(x,y,x,if(y==3) 9 else 15)
                }
            }
        }
    }
}

internal const val CTRL = 0xffe3
internal const val ALT = 0xffe9
internal const val SHIFT = 0xffe1

internal data class Key(val text:String, val sym:Int, val mod:Int=0, val second:Int=0, val repeats:Boolean=false)
private val editing = listOf(
    Key("Esc",0xff1b), Key("Tab",0xff09), Key("←",0xff51,repeats=true), Key("→",0xff53,repeats=true),
    Key("↑",0xff52,repeats=true), Key("↓",0xff54,repeats=true), Key("Ctrl+C",99,CTRL), Key("Ctrl+Z",122,CTRL),
    Key("|",0x7c), Key("/",0x2f), Key("-",0x2d), Key("~",0x7e),
    Key("Inicio",0xff50), Key("Fin",0xff57), Key("Supr",0xffff,repeats=true), Key("Ctrl+L",108,CTRL),
    Key("Ctrl+V",118,CTRL), Key("Ctrl+X",120,CTRL), Key("Ctrl+A",97,CTRL), Key("Ctrl+S",115,CTRL), Key("Ctrl+D",100,CTRL),
    Key("Av Pág",0xff56,repeats=true), Key("Re Pág",0xff55,repeats=true)
)
private val functions = List(12) { Key("F${it+1}",0xffbe+it) }
/** Window and workspace actions have their own buttons in the panel. */
internal val shortcuts = listOf(
    Key("Alt+Tab",0xff09,ALT), Key("Ctrl+T",116,CTRL), Key("Ctrl+Shift+C",99,CTRL,SHIFT), Key("Ctrl+Shift+V",118,CTRL,SHIFT),
    Key("Ctrl+C",99,CTRL), Key("Ctrl+V",118,CTRL), Key("Ctrl+F",102,CTRL),
    Key("Ctrl+S",115,CTRL), Key("Ctrl+P",112,CTRL), Key("Ctrl+O",111,CTRL), Key("Deshacer",122,CTRL), Key("Rehacer",121,CTRL),
    Key("F2",0xffbf), Key("F5",0xffc2), Key("F11",0xffc8)
)

/** Text only crosses between Debian and Android through these two actions,
 * unless the user turns on the automatic clipboard. */
private class Clip(val copy:()->Unit, val paste:()->Unit)

@Composable
internal fun KeyButton(key:Key, side:Boolean=false, click:()->Unit) {
    val touch = remember { MutableInteractionSource() }
    val latest by rememberUpdatedState(click)
    var repeated by remember { mutableStateOf(false) }
    if (key.repeats) {
        // Same feel as a held physical key. A scroll of the row cancels the press.
        val pressed by touch.collectIsPressedAsState()
        LaunchedEffect(pressed) {
            if (!pressed) return@LaunchedEffect
            repeated=false
            delay(420)
            repeated=true
            while (true) { latest(); delay(55) }
        }
    }
    Box(Modifier.pressBounce(depth=.07f).clip(RoundedCornerShape(12.dp)).background(panel)
        .clickable(touch,LocalIndication.current,role=Role.Button) { if(repeated) repeated=false else latest() }
        .widthIn(min=48.dp).heightIn(min=48.dp)
        .padding(horizontal=if(side) 2.dp else 9.dp), contentAlignment=Alignment.Center) {
        Label(key.text,if(side && key.text.length>4) 11 else 14,white)
    }
}

@Composable
private fun EditingKeys(view: DesktopSurface?, side: Boolean, clip: Clip) {
    var mask by remember(view) { mutableIntStateOf(0) }
    var fn by remember(view) { mutableStateOf(false) }
    DisposableEffect(view) {
        onDispose { view?.setNextModifiers(0, null) }
    }
    fun arm(next:Int) {
        mask=next
        view?.setNextModifiers(next) { mask=0 }
    }
    for ((label,bit) in listOf("Ctrl" to DesktopInput.CTRL,"Alt" to DesktopInput.ALT,"Shift" to DesktopInput.SHIFT)) {
        val active=(mask and bit) != 0
        Box(Modifier.pressBounce(depth=.07f).clip(RoundedCornerShape(12.dp)).background(if(active) LocalInk.current else panel)
            .semantics { selected=active; stateDescription=if(active) "Activa para la próxima tecla" else "Desactivada" }
            .clickable(role=Role.Button) { arm(mask xor bit) }
            .widthIn(min=48.dp).heightIn(min=48.dp).padding(horizontal=if(side) 2.dp else 8.dp),
            contentAlignment=Alignment.Center) {
            Label(label,13,if(active) base else white,true)
        }
    }
    Box(Modifier.pressBounce(depth=.07f).clip(RoundedCornerShape(12.dp)).background(if(fn) LocalInk.current else panel)
        .semantics { selected=fn; contentDescription="Teclas de función" }
        .clickable(role=Role.Button) { fn=!fn }
        .widthIn(min=48.dp).heightIn(min=48.dp).padding(horizontal=if(side) 2.dp else 8.dp),
        contentAlignment=Alignment.Center) { Label("Fn",13,if(fn) base else white,true) }
    if (!fn) {
        for ((label,run) in listOf("Copiar" to clip.copy,"Pegar" to clip.paste)) KeyButton(Key(label,0),side) { arm(0); run() }
    }
    for (key in if(fn) functions else editing) KeyButton(key,side) {
        val pending=mask
        arm(0)
        if(key.mod==0) view?.modifiedKey(pending,key.sym) else view?.chord(key.mod,key.second,key.sym)
    }
}

@Composable
private fun Toolbar(view:DesktopSurface?, ime:Boolean, side:Boolean, clip:Clip, keyboard:()->Unit, more:()->Unit, search:()->Unit) {
    if (side) {
        // Landscape can leave only 120 dp above the IME. Keep the modifiers
        // reachable beside the navigation strip without shrinking tap targets.
        Row(Modifier.width(PocketLayout.sideWidthDp(ime).dp).fillMaxHeight().background(surface)) {
            if (ime) Column(Modifier.width(PocketLayout.HANDLE_DP.dp).fillMaxHeight().verticalScroll(rememberScrollState()),
                horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(4.dp)) {
                EditingKeys(view,true,clip)
            }
            Column(Modifier.width(PocketLayout.HANDLE_DP.dp).fillMaxHeight().verticalScroll(rememberScrollState()),
                horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(4.dp)) {
                Tool(Symbol.Keyboard,"Teclado",true,ime,keyboard)
                Tool(Symbol.Search,"Apps",true,click=search)
                Tool(Symbol.More,"Más",true,click=more)
                if(!ime) Tool(Symbol.Fit,"Zoom",true) { view?.magnify() }
            }
        }
    } else BoxWithConstraints(Modifier.fillMaxWidth().height(PocketLayout.HANDLE_DP.dp).background(surface)) {
        val showFit = maxWidth >= 200.dp
        val compact = ime || maxWidth < 456.dp || LocalDensity.current.fontScale > 1.10f
        val scroll = maxWidth < (if(ime) 200.dp else 152.dp)
        val overflow = if(scroll) Modifier.horizontalScroll(rememberScrollState()) else Modifier
        val span = if (ime) Modifier else Modifier.widthIn(max = if (compact) 216.dp else 456.dp)
        Row(Modifier.align(Alignment.Center).then(span).fillMaxSize().then(overflow).padding(horizontal=4.dp),
            horizontalArrangement=Arrangement.SpaceEvenly,verticalAlignment=Alignment.CenterVertically) {
            Tool(Symbol.Keyboard,"Teclado",compact,ime,keyboard)
            Tool(Symbol.Search,"Apps",compact,click=search)
            if (ime) {
                val strip = if(scroll) Modifier else Modifier.weight(1f).horizontalScroll(rememberScrollState())
                Row(strip,
                    horizontalArrangement=Arrangement.spacedBy(4.dp)) {
                    EditingKeys(view,false,clip)
                }
            } else if (showFit) Tool(Symbol.Fit,"Zoom",compact) { view?.magnify() }
            Tool(Symbol.More,"Más",compact,click=more)
        }
    }
}

/** Keep physical bars and curved glass clear even if a side camera can be bypassed. */
@Composable
private fun pocketBounds(left: Boolean, viewport: IntSize): PocketLayout.Bounds {
    val navigation = WindowInsets.navigationBars.union(WindowInsets.waterfall)
    val cutout = WindowInsets.displayCutout
    val mandatory = WindowInsets.mandatorySystemGestures
    val density = LocalDensity.current
    val direction = LocalLayoutDirection.current
    val side = if (left) cutout.getLeft(density,direction) else cutout.getRight(density,direction)
    var cameraAbove = false
    // Only compare Android's physical rectangle and our local coordinates
    // in a full-size, single window with consistent insets for this rotation.
    if (side > 0 && viewport == LocalWindowInfo.current.containerSize &&
        LocalActivity.current?.isInMultiWindowMode == false) {
        val camera = LocalView.current.rootWindowInsets?.displayCutout
        if (camera != null && camera.boundingRects.size == 1 &&
            side == (if (left) camera.safeInsetLeft else camera.safeInsetRight)) {
            val rect = if (left) camera.boundingRectLeft else camera.boundingRectRight
            val bottom = maxOf(navigation.getBottom(density),mandatory.getBottom(density),cutout.getBottom(density))
            val obstruction = IntRect(rect.left,rect.top,rect.right,rect.bottom)
            val reach = PocketLayout.HANDLE_BOTTOM_DP + PocketLayout.HANDLE_DP
            cameraAbove = PocketLayout.cameraAboveHandle(left,viewport,obstruction,
                side,bottom,with(density) { (reach + 2).dp.roundToPx() })
        }
    }
    return PocketLayout.bounds(navigation,cutout,mandatory,cameraAbove)
}

/** Animate the controls only. Never resize or recreate the desktop to fold its toolbar. */
@Composable
internal fun Pocket(view:DesktopSurface?, bounds:PocketLayout.Bounds, hidden:Boolean, left:Boolean, level:Int, tint:Color,
                   expand:()->Unit, keyboard:()->Unit,
                   collapse:()->Unit, more:()->Unit, search:()->Unit) {
    val animate = LocalAnimationsEnabled.current
    val expanded = remember { MutableTransitionState(!hidden) }
    expanded.targetState = !hidden
    val edge = if (left) -1 else 1
    Box(Modifier.fillMaxSize().windowInsetsPadding(bounds.frame)
        .padding(bottom=PocketLayout.HANDLE_BOTTOM_DP.dp), contentAlignment=PocketLayout.corner(left)) {
        AnimatedVisibility(
            visibleState = expanded,
            enter = if (animate) fadeIn(tween(90)) else EnterTransition.None,
            exit = if (animate) fadeOut(tween(70)) else ExitTransition.None
        ) {
            PocketBar(view, bounds.touch, level, expanded.isIdle && !hidden, !hidden,
                keyboard, collapse, more, search, left)
        }
        AnimatedVisibility(
            visible = hidden,
            enter = if (animate) fadeIn(tween(90)) else EnterTransition.None,
            exit = if (animate) fadeOut(tween(70)) else ExitTransition.None
        ) {
            // The narrow tab stays flush throughout the animation. Its 48 dp
            // hit target grows inward without excluding Android back gestures.
            Box(Modifier.size(PocketLayout.HANDLE_DP.dp)
                .semantics { contentDescription="Mostrar controles de Xfce" }
                .clickable(enabled=hidden, role=Role.Button, onClick=expand),
                contentAlignment=if(left) AbsoluteAlignment.CenterLeft else AbsoluteAlignment.CenterRight) {
                val shape = if (left) AbsoluteRoundedCornerShape(topRight=16.dp,bottomRight=16.dp)
                    else AbsoluteRoundedCornerShape(topLeft=16.dp,bottomLeft=16.dp)
                Canvas(Modifier.size(PocketLayout.TAB_WIDTH_DP.dp,PocketLayout.TAB_HEIGHT_DP.dp)
                    .clip(shape).background(surface.copy(alpha=.9f))) {
                    val dx = 3.dp.toPx()*edge
                    val dy = 5.dp.toPx()
                    for (n in -1..1 step 2) {
                        drawLine(lerp(tint,white,.4f),center-Offset(dx/2,0f),center+Offset(dx/2,n*dy),
                            2.dp.toPx(),StrokeCap.Round)
                    }
                }
            }
        }
    }
}

@Composable
private fun PocketKey(icon: Symbol, label: String, enabled: Boolean,
                      click: () -> Unit, search: (() -> Unit)? = null) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val focused by interaction.collectIsFocusedAsState()
    val hovered by interaction.collectIsHoveredAsState()
    val alpha = when {
        pressed -> .14f
        hovered || focused -> .10f
        else -> 0f
    }
    Box(Modifier.size(PocketLayout.KEY_WIDTH_DP.dp,PocketLayout.HANDLE_DP.dp).pressBounce(enabled,.10f).semantics { contentDescription = label }
        .combinedClickable(interactionSource = interaction, indication = null, enabled = enabled,
            role = Role.Button, onClick = click,
            onLongClickLabel = if (search == null) null else SEARCH_LABEL, onLongClick = search),
        contentAlignment = Alignment.Center) {
        Box(Modifier.size(34.dp,26.dp)
            .background(white.copy(alpha=alpha), RoundedCornerShape(50)),
            contentAlignment = Alignment.Center) {
            ToolGlyph(icon, white, 17.dp)
        }
    }
}

@Composable
private fun PocketBar(view:DesktopSurface?, touch:WindowInsets, level:Int, settled:Boolean, enabled:Boolean,
                      keyboard:()->Unit, collapse:()->Unit,
                      more:()->Unit, search:()->Unit, left:Boolean) {
    val shape = RoundedCornerShape(50)
    val lens=settled && level>0 && android.os.Build.VERSION.SDK_INT>=31
    // Keep RenderNode blur at the final position, never on a moving or hidden bar.
    var bounds by remember { mutableStateOf(IntRect.Zero) }
    DisposableEffect(view,level,bounds,lens) {
        if (lens && bounds.width>0) view?.setLens(bounds.left,bounds.top,bounds.width,bounds.height,level)
        onDispose { if (lens) view?.clearLens() }
    }
    // Attaching the observer only after the fold settles also guarantees
    // a fresh position when an animation ends without changing layout size.
    val track = if (lens) Modifier.onGloballyPositioned { node ->
        val at = node.positionInWindow()
        bounds = IntRect(IntOffset(at.x.roundToInt(),at.y.roundToInt()),node.size)
    } else Modifier
    val fill=surface.copy(alpha=if(lens) .72f else 1f)
    val side = if (left) WindowInsetsSides.Left else WindowInsetsSides.Right
    CompositionLocalProvider(LocalLayoutDirection provides if (left) LayoutDirection.Rtl else LayoutDirection.Ltr) {
        Box(Modifier.windowInsetsPadding(touch.only(side))) {
            // The lens samples only the 32 dp strip of glass, not its transparent hit areas.
            Box(Modifier.matchParentSize().padding(vertical=PocketLayout.BAR_INSET_DP.dp)) {
                Box(Modifier.fillMaxSize().then(track).clip(shape).background(fill))
            }
            Row(Modifier.padding(horizontal=4.dp), verticalAlignment=Alignment.CenterVertically) {
                // In split screen the main keys scroll, the fold arrow stays at the edge.
                Row(Modifier.weight(1f, fill=false).horizontalScroll(rememberScrollState())) {
                    PocketKey(Symbol.Keyboard,"Teclado",enabled,keyboard)
                    PocketKey(Symbol.More,"Más",enabled,more,search)
                }
                PocketKey(if(left) Symbol.CollapseLeft else Symbol.Collapse,
                    "Ocultar controles",enabled,collapse)
            }
        }
    }
}

/** Said once, also when the user comes back to the desktop later. */
private var toldSetup: DesktopSetup? = null

@Composable
internal fun DesktopHost(vm: TerminalViewModel, ime:Boolean, level:Int, accent:Color) {
    CompositionLocalProvider(LocalInk provides remember(accent) { inkOf(accent) },
        LocalFrost provides (level>0 && android.os.Build.VERSION.SDK_INT>=31)) { Desktop(vm,ime,level,accent) }
}

@Composable
private fun Desktop(vm: TerminalViewModel, ime:Boolean, level:Int, accent:Color) {
    val context=LocalContext.current
    val options=remember(context) { DesktopOptions(context.getSharedPreferences("desktop-controls",0)) }
    var hidden by remember(options.dock) { mutableStateOf(options.dock==1) }
    val owner=LocalLifecycleOwner.current
    val session=vm.desktopSession
    val dir=remember { File(context.filesDir,"desk") }
    var stage by remember(session) { mutableIntStateOf(0) }
    var slow by remember(session) { mutableStateOf(false) }
    var menu by remember(session,vm.mobileHomeTick) { mutableStateOf(false) }
    var closing by remember(session) { mutableStateOf(false) }

    // Keep the AndroidView, its last frame, zoom and local connection alive across
    // app switches. A stopped activity may not recompose until it is visible again.
    var view by remember(session) { mutableStateOf<DesktopSurface?>(null) }
    var searching by remember(session,vm.mobileHomeTick) { mutableStateOf(false) }
    var texts by remember(session,vm.mobileHomeTick) { mutableStateOf(false) }
    var link by remember(session) { mutableStateOf<String?>(null) }
    var attempt by remember(session) { mutableIntStateOf(0) }
    var failures by remember(session) { mutableIntStateOf(0) }
    var connected by remember(session,attempt) { mutableStateOf(false) }
    var lost by remember(session,attempt) { mutableStateOf(false) }
    var searchKeyboard by remember(session) { mutableStateOf(false) }
    var active by remember(owner) { mutableStateOf(owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) }
    DisposableEffect(owner,session) {
        val observer=LifecycleEventObserver { _,_ ->
            active=owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
            // A system document picker pauses the host. Keep its result callback alive.
            view?.setHostActive(active)
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
    val reduceEffects = remember(context, active) {
        context.getSystemService(android.app.ActivityManager::class.java)?.isLowRamDevice == true ||
            context.getSystemService(android.os.PowerManager::class.java)?.isPowerSaveMode == true
    }
    val animate = LocalAnimationsEnabled.current
    val sheet = remember(session) { MutableTransitionState(false) }
    sheet.targetState = (menu || vm.confirmStop || link!=null) && !closing && session != null
    val controlsOpen = searching || sheet.targetState || sheet.currentState || !sheet.isIdle
    // The app search has its own dialog window and its own keyboard. Its
    // closing animation can briefly report IME insets to the Activity below.
    // Ignore those until Android has finished restoring the desktop window.
    LaunchedEffect(searchKeyboard,searching,active,ime) {
        if(searchKeyboard && !searching && active) {
            if(ime) view?.dismissKeyboard()
            else {
                delay(300)
                searchKeyboard=false
            }
        }
    }
    // Android may report the IME as visible with only the navigation bar
    // present while it starts. A floating keyboard also has no docked inset.
    // Keep the hide action available without resizing the guest for either.
    val imeOpen=ime && !searchKeyboard
    val imeArea=WindowInsets.ime
    val navigation=WindowInsets.navigationBars
    val density=LocalDensity.current
    val docked by remember(imeArea,navigation,density) {
        derivedStateOf { PocketLayout.docked(imeArea.getBottom(density),navigation.getBottom(density)) }
    }
    val keyboardVisible=imeOpen && docked
    val typing by rememberUpdatedState(keyboardVisible)
    fun toggleKeyboard() {
        searchKeyboard=false
        if(imeOpen) view?.dismissKeyboard() else view?.keyboard()
    }
    if(active && options.dock==1 && !hidden && !keyboardVisible && !controlsOpen) LaunchedEffect(Unit) { delay(5500); hidden=true }
    LaunchedEffect(session,closing,active) {
        if(!active || session==null || closing || stage==4) return@LaunchedEffect
        val timeout=launch { delay(30000); slow=true }
        try {
            // End the observer as soon as the viewer can connect. Session termination
            // is already observed by the ViewModel, including in the background.
            stages(dir).first { phase -> stage=phase; phase==4 }
            slow=false
        } finally { timeout.cancel() }
    }
    // Coming back to a running session starts at stage 0 again. Keep the music playing.
    LaunchedEffect(session,options.sound,stage) { if(session==null || stage==4) DesktopAudio.update(session,dir,options.sound) }
    LaunchedEffect(session,stage) { if(session==null || stage==4) DesktopPads.update(context,session,dir) }
    LaunchedEffect(session,options.gpu,stage) { if(session==null || stage==4) DesktopGpu.update(context,session,dir,options.gpu) }
    LaunchedEffect(view,options.gamepad,connected) { if(connected) view?.let { DesktopPads.attach(it,options.gamepad) } }
    var notice by remember(session) { mutableStateOf<String?>(null) }
    LaunchedEffect(notice) { notice?.let { delay(maxOf(1900L,it.length*65L)); notice=null } }
    val setup by AppDependencies.linuxProvider.desktopSetup.collectAsState()
    LaunchedEffect(setup,connected,active) {
        if(!connected || !active || setup==toldSetup) return@LaunchedEffect
        toldSetup=setup
        notice=when(setup) {
            DesktopSetup.Adding -> "Añadiendo sonido y Firefox. Tarda unos minutos y solo pasa esta vez"
            DesktopSetup.Added -> "Listo. El sonido funciona y Firefox está en la barra de Debian"
            DesktopSetup.NoRoom -> "Faltan unos 800 MB libres para añadir el sonido y Firefox"
            DesktopSetup.Failed -> "No se pudo añadir todo. Se intentará otra vez al abrir el modo PC"
            null -> null
        }
    }
    val clip = Clip(
        // Android 13 and later already confirm every copy by themselves.
        copy={ view?.copyToAndroid { if(android.os.Build.VERSION.SDK_INT<33) notice="Copiado en Android" } },
        paste={ if(view?.pasteFromAndroid()==false) notice="No hay texto copiado en Android" })
    val display=LocalView.current.display
    val hertz=remember(display) { DesktopWire.FrameGate.screenRate(display?.run {
        // The current mode can be a slow one while nothing moves.
        supportedModes.filter { it.physicalWidth==mode.physicalWidth && it.physicalHeight==mode.physicalHeight }
            .maxOfOrNull { it.refreshRate } ?: refreshRate
    } ?: 60f) }
    // Debian prepares pictures at 60 Hz unless the user wants the pace of the screen.
    val pace=if(options.speed==DesktopWire.FrameGate.SCREEN) hertz else 60
    var paced by remember(session) { mutableIntStateOf(60) }
    LaunchedEffect(session,connected,pace) {
        if(connected && pace!=paced) { session?.write("rate-$pace\n"); paced=pace }
    }
    // The phone goes back to its own orientation as soon as Xfce is out of sight.
    val activity=LocalActivity.current
    DisposableEffect(activity,options.orientation) {
        val before=activity?.requestedOrientation
        val request=options.orientationRequest
        if(request!=null) activity?.requestedOrientation=request
        onDispose { if(request!=null && before!=null) activity.requestedOrientation=before }
    }
    // Listen only while the user can see the question.
    if(active && connected && options.links && session!=null) LaunchedEffect(session) {
        DesktopLinks.flow(dir).collect { url -> if(link==null && !searching && !menu) { view?.dismissKeyboard(); link=url } }
    }
    val scope=rememberCoroutineScope()
    fun picture() {
        menu=false
        val image=view?.snapshot() ?: return
        scope.launch {
            val saved=withContext(Dispatchers.IO) { DesktopPicture.save(context.applicationContext,image) }
            image.recycle()
            notice=if(saved) "Captura guardada en Imágenes, carpeta ${DesktopPicture.FOLDER}" else "No se pudo guardar la captura"
        }
    }
    fun openLink(url:String) {
        link=null
        val intent=android.content.Intent(android.content.Intent.ACTION_VIEW,android.net.Uri.parse(url))
            .addCategory(android.content.Intent.CATEGORY_BROWSABLE)
        if(runCatching { context.startActivity(intent) }.isFailure) notice="No hay ningún navegador en Android"
    }
    fun copyLink(url:String) {
        link=null
        runCatching { context.getSystemService(android.content.ClipboardManager::class.java)
            .setPrimaryClip(android.content.ClipData.newPlainText("Enlace",url)) }
        if(android.os.Build.VERSION.SDK_INT<33) notice="Copiado en Android"
    }
    fun leave() { menu=false; view?.dismissKeyboard(); vm.hideDesktop() }
    fun resetStart() { vm.setStartInDesktop(false); leave() }
    fun retryDesktop() { leave(); vm.openDesktop() }
    fun cancelLaunch() { session?.close(); leave() }
    fun openPhoneApps(saved:Boolean=false) {
        texts=saved
        view?.dismissKeyboard()
        view?.setControlsOpen(true)
        view?.setSearching(true)
        searchKeyboard=true
        searching = true
    }
    fun closePhoneApps() {
        searching = false
        // AndroidView.update restores the input target once the dialog is gone.
    }
    fun back() {
        when {
            searching -> closePhoneApps()
            vm.confirmStop -> vm.confirmStop=false
            link!=null -> link=null
            menu -> menu=false
            !sheet.isIdle -> Unit
            imeOpen -> view?.dismissKeyboard()
            else -> leave()
        }
    }
    LauncherBackHandler(onBack=::back)
    val keyboardInsets=if(keyboardVisible) WindowInsets.ime else WindowInsets(0,0,0,0)
    Box(Modifier.fillMaxSize().background(base).windowInsetsPadding(keyboardInsets)) {
        val failure=vm.desktopError
        if (failure==null && stage==4 && !closing) {
            LaunchedEffect(connected,session) {
                if (connected && session!=null) vm.onDesktopConnected(session)
            }
            LaunchedEffect(lost,attempt,connected,active) {
                if (!active) return@LaunchedEffect
                if(lost && failures<2) { delay(650L*(failures+1)); failures++; attempt++ }
                else if(connected && failures>0) { delay(15000); failures=0 }
            }
            val glass=if(reduceEffects) 0 else level
            BoxWithConstraints(Modifier.fillMaxSize().depth(glass,GlassMotion.focus(controlsOpen),zoom=.02f)) {
                // Keep the AndroidView at the same composition slot when the keyboard
                // slides in. Only its constraints change, never its connection.
                val side=maxHeight<300.dp && maxWidth>maxHeight && maxWidth>=300.dp
                // The keyboard owns a temporary strip in every dock mode. Preserve
                // the user's hidden/expanded state when Android retracts the IME.
                val fixed=options.dock==2 || keyboardVisible
                val safe=controlInsets()
                // The keyboard can move the dock from the bottom to the side
                // mid-animation. Keep the original window width for that case.
                val keyboardWidth=if(keyboardVisible && side) constraints.maxWidth else 0
                // Reserve precisely the drawn dock on its one occupied edge.
                // The rest of the guest keeps the full display, even if the
                // camera is on the other side. The parent has consumed the IME.
                val area=if(!fixed) Modifier else if(side) Modifier
                    .windowInsetsPadding(safe.only(WindowInsetsSides.End))
                    .padding(end=PocketLayout.sideWidthDp(keyboardVisible).dp)
                else Modifier.windowInsetsPadding(safe.only(WindowInsetsSides.Bottom)).padding(bottom=PocketLayout.HANDLE_DP.dp)
                Box(Modifier.fillMaxSize().then(area)) {
                    key(session,attempt) {
                        AndroidView(factory={ c -> DesktopSurface(c, { connected=true }, {
                            lost=true; connected=false
                        }).also { surface ->
                            view=surface
                            surface.setApplicationMenu { session?.write("apps\n") }
                            surface.setDesktopGesture { direction ->
                                when(direction) {
                                    DesktopInput.TripleSwipe.LEFT -> surface.chord(CTRL,ALT,0xff53)
                                    DesktopInput.TripleSwipe.RIGHT -> surface.chord(CTRL,ALT,0xff51)
                                    DesktopInput.TripleSwipe.UP -> session?.write("windows\n")
                                    DesktopInput.TripleSwipe.DOWN -> surface.chord(CTRL,ALT,0x64)
                                }
                            }
                            // A window that ends behind the keyboard moves up, and later goes back.
                            var raised=false
                            surface.setResized {
                                if(typing) { raised=true; session?.write("keys-on\n") }
                                else if(raised) { raised=false; session?.write("keys-off\n") }
                            }
                            surface.setPanelControl { l,r -> session?.write("panel-inset-$l-$r\n") }
                        } }, modifier=Modifier.fillMaxSize(),onReset=null,onRelease={
                            DesktopPads.detach(it)
                            it.release()
                            if(view===it) view=null
                        },update={
                            it.setKeyboardWindowWidth(keyboardWidth)
                            it.setHostActive(active)
                            it.setControlsOpen(controlsOpen)
                            it.setSearching(searching)
                            it.preferences(options.trackpad,options.scale,options.speed,hertz)
                            it.touch(options.pointerFactor,options.pointerScale,options.invertScroll,options.clickFeedback,animate)
                            it.setClipboardSharing(options.clipboard)
                            it.keepScreenOn=options.awake
                        })
                    }
                }
                // Drop the extra frosted lens when the sheet already blurs the full viewer.
                if(connected && !fixed && !controlsOpen) {
                    val bounds=pocketBounds(options.left, IntSize(constraints.maxWidth,constraints.maxHeight))
                    Pocket(view,bounds,hidden,options.left,if(reduceEffects) 0 else level,accent,
                        expand={hidden=false},keyboard=::toggleKeyboard,collapse={hidden=true},
                        more={view?.dismissKeyboard(); menu=true},
                        search={ openPhoneApps() })
                } else if(connected && fixed && !controlsOpen) {
                    val anchor=if(side) Alignment.CenterEnd else Alignment.BottomCenter
                    val edges=if(side) WindowInsetsSides.Vertical + WindowInsetsSides.End
                        else WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom
                    Box(Modifier.align(anchor).background(surface).windowInsetsPadding(safe.only(edges))) {
                        Toolbar(view,keyboardVisible,side,clip,::toggleKeyboard,
                            { view?.dismissKeyboard(); menu=true },{ openPhoneApps() })
                    }
                }
            }
        }
        // One screen from the first step to the first picture, so that the
        // progress never restarts and the desktop appears from behind it.
        AnimatedVisibility(failure!=null || stage!=4 || closing || !connected, Modifier.fillMaxSize(),
            enter=EnterTransition.None, exit=if(animate) fadeOut(tween(140)) else ExitTransition.None) {
            val broken=stage==4 && lost && failures>=2
            when {
                failure!=null -> Status("No se pudo abrir Xfce",failure,null,::leave,retry=::retryDesktop,
                    resetStart=if(vm.startInDesktop) ::resetStart else null)
                closing -> Status("Cerrando Xfce","Las aplicaciones se están cerrando.",null,::leave)
                broken -> Status("Conexión interrumpida","Intenta reconectar sin reiniciar Debian o vuelve a la terminal.",null,::leave,
                    retry={ failures=0; attempt++ }, resetStart=if(vm.startInDesktop) ::resetStart else null)
                else -> Status("Abriendo Xfce",when {
                    slow -> "Está tardando más de lo habitual. Puedes volver a la terminal y escribir xfce más tarde."
                    stage==1 -> "Preparando la sesión privada"
                    stage==2 -> "Conectando la pantalla"
                    stage==3 -> "Iniciando el panel y las ventanas"
                    stage==4 -> "Mostrando el escritorio"
                    else -> "Iniciando Debian"
                },stage,::leave,
                    resetStart=if(slow && vm.startInDesktop) ::resetStart else null,
                    cancel=if(slow && session!=null) ::cancelLaunch else null)
            }
        }
        notice?.let { text ->
            Box(Modifier.align(Alignment.TopCenter).windowInsetsPadding(controlInsets()).padding(top=14.dp)
                .clip(RoundedCornerShape(50)).background(surface)
                .semantics { liveRegion=LiveRegionMode.Polite }.padding(horizontal=18.dp,vertical=10.dp)) {
                Label(text,14)
            }
        }
        if (searching && failure == null && !closing) {
            if (texts) QuickTextsDialog(options, accent, { closePhoneApps(); view?.write(it) }, ::closePhoneApps)
            else DesktopAppSearch(vm, accent, level, ::closePhoneApps)
        }
        if (session != null) androidx.compose.animation.AnimatedVisibility(
            visibleState = sheet,
            enter = if (animate) fadeIn(GlassMotion.fade(true)) else EnterTransition.None,
            exit = if (animate) fadeOut(GlassMotion.leave()) else ExitTransition.None
        ) {
            Box(Modifier.fillMaxSize().background(GlassScrim)
                .clickable(indication=null,interactionSource=remember { androidx.compose.foundation.interaction.MutableInteractionSource() }) { back() },
                contentAlignment=Alignment.BottomCenter) {
                // Keep showing the same link while the panel slides away.
                val shown=remember { mutableStateOf<String?>(null) }
                SideEffect { if(link!=null) shown.value=link }
                val url=link ?: shown.value.takeIf { !sheet.targetState }
                val rise=if (animate) Modifier.animateEnterExit(slideInVertically(GlassMotion.arrive()) { it/5 }+
                    scaleIn(GlassMotion.arrive(),initialScale=.95f), slideOutVertically(GlassMotion.leave()) { it/7 }) else Modifier
                Box(rise) { ControlSheet(when {
                    vm.confirmStop -> "Cerrar Xfce"
                    url!=null -> "Enlace de Debian"
                    else -> "Controles de Xfce"
                },::back) {
                    if(vm.confirmStop) Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(10.dp)) {
                        Label("¿Cerrar el escritorio?",18,modifier=Modifier.fillMaxWidth())
                        Label("Guarda primero tus documentos. Se cerrarán todas las ventanas de Xfce. La terminal seguirá disponible.",15,muted,modifier=Modifier.fillMaxWidth())
                        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                            Action("Cancelar",modifier=Modifier.weight(1f)) { vm.confirmStop=false; menu=false }
                            Action("Cerrar Xfce",true,Modifier.weight(1f)) {
                                menu=false; vm.confirmStop=false; closing=true
                                vm.stopDesktop(session)
                            }
                        }
                    } else if(url!=null) LinkRequest(url,{ openLink(url) },{ copyLink(url) },{ link=null })
                    else {
                        fun done() { menu=false; view?.requestFocus() }
                        DesktopPanel(options,PanelActions(
                            guest={ done(); session.write(it+"\n") }, adjust={ session.write(it+"\n") },
                            chord={ mod,second,sym -> done(); view?.chord(mod,second,sym) },
                            copy={ done(); clip.copy() }, paste={ done(); clip.paste() },
                            texts={ menu=false; openPhoneApps(true) }, picture=::picture,
                            magnify={ done(); view?.magnify() }, fit={ done(); view?.restoreView() },
                            search={ menu=false; openPhoneApps() }, leave=::leave,
                            stop={ vm.confirmStop=true }, dismiss=::done,
                            hertz=hertz, reached={ view?.recentRate() ?: 0 }))
                    }
                } }
            }
        }
    }
}
