// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.desktop

import androidx.core.content.edit
import android.os.FileObserver
import androidx.compose.animation.*
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import org.nivoshell.penguinshell.ui.LocalAnimationsEnabled
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.AbsoluteRoundedCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.*
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import org.nivoshell.penguinshell.ui.settings.frost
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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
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
import org.nivoshell.penguinshell.ui.TerminalViewModel
import java.io.File
import java.nio.file.Files
import java.nio.file.LinkOption

private val base = Color(0xff090f19)
private val panel = Color(0xff172332)
private val mint = Color(0xff8fe4d2)
private val white = Color(0xffedf5fc)
private val muted = Color(0xffadbed1)
private val danger = Color(0xffffb6ac)
private val rimLight = Color.White.copy(alpha=.14f)
private val dockFinish = Brush.verticalGradient(listOf(Color(0xff152336),base))
private const val RETURN_LABEL = "Volver al inicio"
private const val SEARCH_LABEL = "Buscar apps y programas"

// Keep Android's gesture edges and camera out of the controls only. Never
// apply safeDrawingPadding to the guest canvas, including on landscape phones.
@Composable
private fun controlInsets() = WindowInsets.displayCutout.union(WindowInsets.mandatorySystemGestures)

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

@Composable
private fun Label(text: String, size: Int = 15, color: Color = white, strong: Boolean = false) {
    BasicText(text, style = TextStyle(color=color, fontSize=size.sp, lineHeight=(size+5).sp,
        textAlign=TextAlign.Center, fontWeight=if (strong) FontWeight.SemiBold else FontWeight.Normal))
}

@Composable
private fun Action(text: String, alert: Boolean = false, onClick: () -> Unit) {
    val shape=RoundedCornerShape(16.dp)
    Box(Modifier.clip(shape).background(if(alert) Color(0xff502532) else Color(0xff1a3340))
        .border(1.dp,if(alert) danger.copy(alpha=.16f) else mint.copy(alpha=.12f),shape)
        .clickable(role=Role.Button, onClick=onClick).heightIn(min=48.dp)
        .padding(horizontal=17.dp,vertical=10.dp), contentAlignment=Alignment.Center) {
        Label(text,15,if(alert) danger else mint,true)
    }
}

@Composable
private fun Status(title: String, text: String, step: Int, leave: () -> Unit,
                   retry: (() -> Unit)?=null, resetStart: (() -> Unit)?=null, cancel: (() -> Unit)?=null) {
    val card=RoundedCornerShape(28.dp)
    Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(Color(0xff143344),base,Color(0xff11162c)))),
        contentAlignment=Alignment.Center) {
        Column(Modifier.windowInsetsPadding(controlInsets()).widthIn(max=428.dp)
            .verticalScroll(rememberScrollState()).padding(16.dp),
            horizontalAlignment=Alignment.CenterHorizontally) {
            Column(Modifier.fillMaxWidth().clip(card).background(dockFinish).border(1.dp,rimLight,card)
                .padding(horizontal=20.dp,vertical=22.dp),
                horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(14.dp)) {
                Label("Debian   /   Xfce",14,mint,true)
                Column(Modifier.semantics(mergeDescendants=true) { liveRegion=LiveRegionMode.Polite },
                    horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(6.dp)) {
                    Label(title,22,white,true)
                    Label(text,15,muted)
                }
                if (step>=0) Row(Modifier.width(156.dp).semantics { contentDescription="Paso ${step+1} de 5" },
                    horizontalArrangement=Arrangement.spacedBy(5.dp)) {
                    repeat(5) { i -> Box(Modifier.weight(1f).height(5.dp).background(
                        if(i<=step) mint else Color(0xff344456), RoundedCornerShape(4.dp))) }
                }
                if (retry!=null) Action("Reintentar",onClick=retry)
                Action(RETURN_LABEL,onClick=leave)
                if (resetStart!=null) Action("Iniciar siempre en la terminal",onClick=resetStart)
                if (cancel!=null) Action("Cancelar inicio",true,onClick=cancel)
            }
        }
    }
}

private enum class Symbol { Keyboard, Search, More, Fit, Collapse, CollapseLeft }
@Composable
private fun Tool(icon: Symbol, label: String, compact: Boolean, active: Boolean=false, click: () -> Unit) {
    val ink=if(active) mint else white
    Row(Modifier.clip(RoundedCornerShape(16.dp)).background(if(active) Color(0xff1a4045) else Color.Transparent)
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

private const val CTRL = 0xffe3
private const val ALT = 0xffe9
private const val SHIFT = 0xffe1

private data class Key(val text:String, val sym:Int, val mod:Int=0, val second:Int=0, val repeats:Boolean=false)
private val editing = listOf(
    Key("Esc",0xff1b), Key("Tab",0xff09), Key("←",0xff51,repeats=true), Key("→",0xff53,repeats=true),
    Key("↑",0xff52,repeats=true), Key("↓",0xff54,repeats=true), Key("Ctrl+C",99,CTRL), Key("Ctrl+Z",122,CTRL),
    Key("|",0x7c), Key("/",0x2f), Key("-",0x2d), Key("~",0x7e),
    Key("Inicio",0xff50), Key("Fin",0xff57), Key("Supr",0xffff,repeats=true), Key("Ctrl+L",108,CTRL),
    Key("Ctrl+V",118,CTRL), Key("Ctrl+X",120,CTRL), Key("Ctrl+A",97,CTRL), Key("Ctrl+S",115,CTRL), Key("Ctrl+D",100,CTRL),
    Key("Av Pág",0xff56,repeats=true), Key("Re Pág",0xff55,repeats=true)
)
private val functions = List(12) { Key("F${it+1}",0xffbe+it) }
private val shortcuts = listOf(
    Key("Escritorio anterior",0xff51,CTRL,ALT), Key("Escritorio siguiente",0xff53,CTRL,ALT),
    Key("Redimensionar",0xffc5,ALT), Key("Maximizar",0xffc7,ALT), Key("Alt+Tab",0xff09,ALT), Key("Mover",0xffc4,ALT), Key("Cerrar",0xffc1,ALT), Key("F11",0xffc8), Key("Ctrl+T",116,CTRL),
    Key("Ctrl+Shift+C",99,CTRL,SHIFT), Key("Ctrl+Shift+V",118,CTRL,SHIFT),
    Key("Ctrl+C",99,CTRL), Key("Ctrl+V",118,CTRL), Key("Ctrl+F",102,CTRL),
    Key("Ctrl+S",115,CTRL), Key("Ctrl+P",112,CTRL), Key("Ctrl+O",111,CTRL), Key("Deshacer",122,CTRL), Key("Rehacer",121,CTRL), Key("F2",0xffbf), Key("F5",0xffc2)
)

/** Text only crosses between Debian and Android through these two actions,
 * unless the user turns on the automatic clipboard. */
private class Clip(val copy:()->Unit, val paste:()->Unit)

/** Switches that need no more than a stored preference. */
private class Comfort(val share:Boolean, val awake:Boolean, val sound:Boolean, val set:(String,Boolean)->Unit)

@Composable
private fun KeyButton(key:Key, side:Boolean=false, click:()->Unit) {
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
    Box(Modifier.clip(RoundedCornerShape(10.dp)).background(panel)
        .clickable(touch,LocalIndication.current,role=Role.Button) { if(repeated) repeated=false else latest() }
        .widthIn(min=48.dp).heightIn(min=48.dp)
        .padding(horizontal=if(side) 2.dp else 9.dp), contentAlignment=Alignment.Center) {
        Label(key.text,if(side && key.text.length>4) 11 else 14,mint,true)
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
        Box(Modifier.clip(RoundedCornerShape(12.dp)).background(if(active) mint else panel)
            .semantics { selected=active; stateDescription=if(active) "Activa para la próxima tecla" else "Desactivada" }
            .clickable(role=Role.Button) { arm(mask xor bit) }
            .widthIn(min=48.dp).heightIn(min=48.dp).padding(horizontal=if(side) 2.dp else 8.dp),
            contentAlignment=Alignment.Center) {
            Label(label,13,if(active) base else white,true)
        }
    }
    Box(Modifier.clip(RoundedCornerShape(12.dp)).background(if(fn) mint else panel)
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
        Row(Modifier.width(PocketLayout.sideWidthDp(ime).dp).fillMaxHeight().background(dockFinish)) {
            if (ime) Column(Modifier.width(PocketLayout.HANDLE_DP.dp).fillMaxHeight().verticalScroll(rememberScrollState()),
                horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(4.dp)) {
                EditingKeys(view,true,clip)
            }
            Column(Modifier.width(PocketLayout.HANDLE_DP.dp).fillMaxHeight().verticalScroll(rememberScrollState()),
                horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(4.dp)) {
                Tool(Symbol.Keyboard,"Teclado",true,ime,keyboard)
                Tool(Symbol.Search,"Apps",true,click=search)
                Tool(Symbol.More,"Más",true,click=more)
                if(!ime) Tool(Symbol.Fit,"Ajustar",true) { view?.fit() }
            }
        }
    } else BoxWithConstraints(Modifier.fillMaxWidth().height(PocketLayout.HANDLE_DP.dp).background(dockFinish)) {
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
            } else if (showFit) Tool(Symbol.Fit,"Ajustar",compact) { view?.fit() }
            Tool(Symbol.More,"Más",compact,click=more)
        }
    }
}

@Composable
private fun Choices(labels:List<String>, selected:Int, onPick:(Int)->Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(15.dp)).background(base).padding(4.dp),
        horizontalArrangement=Arrangement.spacedBy(3.dp)) {
        labels.forEachIndexed { index, text ->
            val current=index==selected
            Box(Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
                .background(if(current) Color(0xff1a4045) else Color.Transparent)
                .semantics { this.selected=current }
                .clickable(role=Role.RadioButton) { onPick(index) }
                .heightIn(min=48.dp).padding(horizontal=4.dp),contentAlignment=Alignment.Center) {
                Label(text,14,if(current) mint else muted,current)
            }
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
    return PocketLayout.bounds(navigation,cutout,mandatory,WindowInsets.systemGestures,cameraAbove)
}

/** Animate the controls only. Never resize or recreate the desktop to fold its toolbar. */
@Composable
internal fun Pocket(view:DesktopSurface?, bounds:PocketLayout.Bounds, hidden:Boolean, left:Boolean, level:Int, tint:Color,
                   expand:()->Unit, keyboard:()->Unit,
                   collapse:()->Unit, more:()->Unit, search:()->Unit) {
    val animate = LocalAnimationsEnabled.current
    val expanded = remember { MutableTransitionState(!hidden) }
    expanded.targetState = !hidden
    val pivot = if (left) 0f else 1f
    val edge = if (left) -1 else 1
    // Place both layers on the same axis. Keep the bottom margin out of the
    // animated content so the pivot stays fixed when the user reverses a fold.
    Box(Modifier.fillMaxSize().windowInsetsPadding(bounds.frame)
        .padding(bottom=PocketLayout.HANDLE_BOTTOM_DP.dp), contentAlignment=PocketLayout.corner(left)) {
        AnimatedVisibility(
            visibleState = expanded,
            enter = if (animate) fadeIn(tween(105)) +
                scaleIn(tween(195, easing = FastOutSlowInEasing), .82f, TransformOrigin(pivot,.5f))
                else EnterTransition.None,
            exit = if (animate) fadeOut(tween(105)) +
                scaleOut(tween(145), .82f, TransformOrigin(pivot,.5f)) else ExitTransition.None
        ) {
            PocketBar(view, bounds.touch, level, tint, expanded.isIdle && !hidden, !hidden,
                keyboard, collapse, more, search, left)
        }
        AnimatedVisibility(
            visible = hidden,
            enter = if (animate) fadeIn(tween(95,45)) +
                scaleIn(tween(155,35), .84f, TransformOrigin(pivot,.5f)) else EnterTransition.None,
            exit = if (animate) fadeOut(tween(95)) else ExitTransition.None
        ) {
            // The 20 dp tab stays flush throughout the animation. Its 48 dp
            // hit target grows inward without excluding Android back gestures.
            Box(Modifier.size(PocketLayout.HANDLE_DP.dp)
                .semantics { contentDescription="Mostrar controles de Xfce" }
                .clickable(enabled=hidden, role=Role.Button, onClick=expand),
                contentAlignment=if(left) AbsoluteAlignment.CenterLeft else AbsoluteAlignment.CenterRight) {
                val shape = if (left) AbsoluteRoundedCornerShape(topRight=16.dp,bottomRight=16.dp)
                    else AbsoluteRoundedCornerShape(topLeft=16.dp,bottomLeft=16.dp)
                Canvas(Modifier.size(PocketLayout.TAB_WIDTH_DP.dp,PocketLayout.TAB_HEIGHT_DP.dp)
                    .clip(shape).background(base.copy(alpha=.92f)).border(1.dp,rimLight,shape)) {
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
private fun PocketKey(icon: Symbol, label: String, tint: Color, enabled: Boolean,
                      click: () -> Unit, search: (() -> Unit)? = null) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val focused by interaction.collectIsFocusedAsState()
    val hovered by interaction.collectIsHoveredAsState()
    val scale = animateFloatAsState(if (pressed) .9f else 1f,
        animationSpec = if (LocalAnimationsEnabled.current) tween(if (pressed) 55 else 125) else snap(),
        label = "Pulsación de Xfce")
    val primary = icon == Symbol.Keyboard
    // Keep the entire stroke of the arrow inside the back-gesture boundary.
    val inward = if (icon == Symbol.Collapse || icon == Symbol.CollapseLeft) (-4).dp else 0.dp
    val alpha = when {
        pressed -> .4f
        hovered || focused -> .32f
        primary -> .21f
        else -> 0f
    }
    Box(Modifier.size(PocketLayout.HANDLE_DP.dp).semantics { contentDescription = label }
        .combinedClickable(interactionSource = interaction, indication = null, enabled = enabled,
            role = Role.Button, onClick = click,
            onLongClickLabel = if (search == null) null else SEARCH_LABEL, onLongClick = search),
        contentAlignment = Alignment.Center) {
        Box(Modifier.offset(x=inward).size(38.dp,28.dp).graphicsLayer { scaleX = scale.value; scaleY = scale.value }
            .background(tint.copy(alpha=alpha), RoundedCornerShape(50)),
            contentAlignment = Alignment.Center) {
            ToolGlyph(icon, if (primary) lerp(tint,white,.65f) else white, 19.dp)
        }
    }
}

@Composable
private fun PocketBar(view:DesktopSurface?, touch:WindowInsets, level:Int, tint:Color, settled:Boolean, enabled:Boolean,
                      keyboard:()->Unit, collapse:()->Unit,
                      more:()->Unit, search:()->Unit, left:Boolean) {
    val cap = (PocketLayout.BAR_HEIGHT_DP / 2).dp
    val shape = if (left) AbsoluteRoundedCornerShape(topRight=cap,bottomRight=cap)
        else AbsoluteRoundedCornerShape(topLeft=cap,bottomLeft=cap)
    val lens=settled && level>0 && android.os.Build.VERSION.SDK_INT>=31
    // Keep RenderNode blur at the final position, never on a moving or hidden bar.
    var bounds by remember { mutableStateOf(IntRect.Zero) }
    DisposableEffect(view,level,bounds,lens,left) {
        if (lens && bounds.width>0) view?.setLens(bounds.left,bounds.top,bounds.width,bounds.height,level,left)
        onDispose { if (lens) view?.clearLens() }
    }
    // Attaching the observer only after the fold settles also guarantees
    // a fresh position when an animation ends without changing layout size.
    val track = if (lens) Modifier.onGloballyPositioned { node ->
        val at = node.positionInWindow()
        bounds = IntRect(IntOffset(at.x.roundToInt(),at.y.roundToInt()),node.size)
    } else Modifier
    val rim=remember(tint) { Brush.linearGradient(listOf(
        Color.White.copy(alpha=.40f),tint.copy(alpha=.20f),Color.White.copy(alpha=.18f))) }
    val fill=remember(tint,lens) { Brush.verticalGradient(listOf(
        lerp(base,tint,.14f).copy(alpha=if(lens) .74f else 1f),
        base.copy(alpha=if(lens) .82f else 1f))) }
    val side = if (left) WindowInsetsSides.Left else WindowInsetsSides.Right
    CompositionLocalProvider(LocalLayoutDirection provides if (left) LayoutDirection.Rtl else LayoutDirection.Ltr) {
        Box {
            // The lens samples only the 36 dp strip of glass, not its transparent hit areas.
            Box(Modifier.matchParentSize().padding(vertical=PocketLayout.BAR_INSET_DP.dp)) {
                Box(Modifier.fillMaxSize().then(track).clip(shape).background(fill).border(1.dp,rim,shape))
            }
            Row(Modifier.windowInsetsPadding(touch.only(side)), verticalAlignment=Alignment.CenterVertically) {
                // In split screen the main keys scroll, the fold arrow stays at the edge.
                Row(Modifier.weight(1f, fill=false).horizontalScroll(rememberScrollState())) {
                    PocketKey(Symbol.Keyboard,"Teclado",tint,enabled,keyboard)
                    PocketKey(Symbol.More,"Más",tint,enabled,more,search)
                }
                PocketKey(if(left) Symbol.CollapseLeft else Symbol.Collapse,
                    "Ocultar controles",tint,enabled,collapse)
            }
        }
    }
}

@Composable
private fun QuickRow(vararg items:Pair<String,String>, action:(String)->Unit) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement=Arrangement.spacedBy(7.dp)) {
        items.forEach { (text,id) -> Action(text) { action(id) } }
    }
}

@Composable
private fun MobileControls(view:DesktopSurface?, relative:Boolean, mode:Int, setPointer:(Boolean)->Unit,
                           setSize:(Int)->Unit, dock:Int, setDock:(Int)->Unit, speed:Int, setSpeed:(Int)->Unit, left:Boolean, setLeft:(Boolean)->Unit,
                           clip:Clip, comfort:Comfort, action:(String)->Unit, dismiss:()->Unit, terminal:()->Unit, stop:()->Unit, search:()->Unit) {
    var page by remember { mutableIntStateOf(0) }
    val animate = LocalAnimationsEnabled.current
    Row(Modifier.fillMaxWidth(), verticalAlignment=Alignment.CenterVertically,
        horizontalArrangement=Arrangement.SpaceBetween) {
        Box(Modifier.weight(1f).padding(end=8.dp),contentAlignment=Alignment.CenterStart) {
            Action(RETURN_LABEL,onClick=terminal)
        }
        Action("Listo",onClick=dismiss)
    }
    Choices(listOf("Sesión","Pantalla","Controles"),page) { page=it }
    AnimatedContent(
        targetState = page,
        transitionSpec = {
            if (!animate) {
                (EnterTransition.None togetherWith ExitTransition.None).using(null)
            } else {
                val sign = if (targetState > initialState) 1 else -1
                ((fadeIn(tween(150,45)) + slideInHorizontally(tween(205)) { sign * it / 12 })
                    togetherWith (fadeOut(tween(90)) + slideOutHorizontally(tween(120)) { -sign * it / 15 }))
                    .using(SizeTransform { _, _ -> tween(205, easing = FastOutSlowInEasing) })
            }
        },
        label = "Páginas de Xfce"
    ) { tab ->
      Column(Modifier.fillMaxWidth(),horizontalAlignment=Alignment.CenterHorizontally,
          verticalArrangement=Arrangement.spacedBy(13.dp)) {
        when(tab) {
        0 -> {
            Action(SEARCH_LABEL,onClick=search)
            QuickRow("Menú de Xfce" to "apps","Ventanas" to "windows",action=action)
            QuickRow("Archivos" to "files","Consola" to "console","Buscar" to "search",action=action)
            Label("Administración de sistemas",15,white,true)
            QuickRow("Servidores SSH" to "ssh","Instalar herramientas" to "kits","Sonido" to "sound",action=action)
            Label("Copiar y pegar con Android",15,white,true)
            Row(horizontalArrangement=Arrangement.spacedBy(7.dp)) {
                Action("Copiar selección") { dismiss(); clip.copy() }
                Action("Pegar") { dismiss(); clip.paste() }
            }
            Label("Atajos de teclado",15,white,true)
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                for (key in shortcuts) Box(Modifier.clip(RoundedCornerShape(12.dp)).background(base)) {
                    KeyButton(key) { dismiss(); view?.chord(key.mod,key.second,key.sym) }
                }
            }
            Action("Cerrar Xfce…",true,onClick=stop)
        }
        1 -> {
            Label("Tamaño del contenido",15,white,true)
            Choices(listOf("Grande","Auto","Más espacio"),mode+1) { setSize(it-1) }
            Label("Pellizca para ampliar. Con dos dedos puedes desplazarte en vertical y horizontal.",14,muted)
            Action("Ajustar a la pantalla") { view?.fit(); dismiss() }
            Label("Fondo del escritorio",15,white,true)
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                for ((name,verb,color) in listOf(
                    Triple("Marea","wall-tide",Color(0xff57cecc)),Triple("Dunas","wall-dusk",Color(0xffeb8373)),
                    Triple("Aurora","wall-aurora",Color(0xff565bc3)),Triple("Eclipse","wall-eclipse",Color(0xff444777)),
                    Triple("Original","wall-wallpaper",Color(0xff21778b)))) {
                    Box(Modifier.size(92.dp,82.dp).clip(RoundedCornerShape(14.dp))
                        .background(Brush.verticalGradient(listOf(color,base))).clickable(role=Role.Button){action(verb)}
                        .padding(8.dp),contentAlignment=Alignment.BottomCenter) { Label(name,13,white,true) }
                }
            }
            Label("Rendimiento",15,white,true)
            Choices(listOf("Ahorro","Equilibrio","Fluido"),speed,setSpeed)
            Label("Hasta ${DesktopWire.FrameGate.framesPerSecond(speed)} fps${if(speed==1) ", y 60 mientras tocas o escribes" else ""}. El cambio es inmediato. La fluidez depende del equipo y de la carga de Xfce.",13,muted)
            Label("Pantalla del móvil",15,white,true)
            Choices(listOf("Se apaga sola","Siempre encendida"),if(comfort.awake) 1 else 0) { comfort.set("awake",it==1) }
            Action("Ajustes de Xfce") { action("settings") }
        }
        else -> {
            Label("Puntero",15,white,true)
            Choices(listOf("Panel táctil","Toque directo"),if(relative) 0 else 1) { setPointer(it==0) }
            Label(if(relative) "Desliza para mover el puntero. Para redimensionar, sitúalo en una esquina, mantén pulsado y arrastra. También puedes tocar dos veces y arrastrar en el segundo toque. Toca con dos dedos para el clic derecho."
                else "Toca para hacer clic. Mantén pulsado para el menú contextual. Arrastra para mover o seleccionar.",14,muted)
            Label("Con tres dedos: a los lados cambias de escritorio, hacia arriba ves las ventanas y hacia abajo muestras el fondo. El botón del S Pen hace clic derecho.",14,muted)
            Label("Portapapeles",15,white,true)
            Choices(listOf("Con botones","Automático"),if(comfort.share) 1 else 0) { comfort.set("clipboard",it==1) }
            Label(if(comfort.share) "Lo que copies en Android o en Debian se puede pegar en el otro lado. No lo uses si copias contraseñas."
                else "El texto solo pasa de un lado a otro cuando pulsas Copiar o Pegar.",13,muted)
            Label("Sonido de Debian",15,white,true)
            Choices(listOf("Silenciado","Activado"),if(comfort.sound) 1 else 0) { comfort.set("sound",it==1) }
            Label("Barra de herramientas",15,white,true)
            Choices(listOf("Flotante","Oculta","Fija"),dock,setDock)
            if(dock!=2) {
                Label("Posición",15,white,true)
                Choices(listOf("Izquierda","Derecha"),if(left) 0 else 1){setLeft(it==0)}
                if(dock==1) Label("Toca la pestaña del borde para recuperar los controles.",13,muted)
            }
            Label("Abrir archivos e iconos",15,white,true)
            QuickRow("Un toque" to "single","Dos toques" to "double",action=action)
        }
    }
      }
    }
}

@Composable
internal fun DesktopHost(vm: TerminalViewModel, ime:Boolean, level:Int, accent:Color) {
    val context=LocalContext.current
    val prefs=remember(context) { context.getSharedPreferences("desktop-controls",0) }
    var mode by remember(prefs) { mutableIntStateOf(prefs.getInt("scale",0).coerceIn(-1,1)) }
    var relative by remember(prefs) { mutableStateOf(prefs.getBoolean("trackpad",PocketLayout.DEFAULT_TRACKPAD)) }
    var dock by remember(prefs) { mutableIntStateOf(prefs.getInt("dock",0).coerceIn(0,2)) }
    var speed by remember(prefs) { mutableIntStateOf(prefs.getInt("speed",1).coerceIn(0,2)) }
    var left by remember(prefs){ mutableStateOf(prefs.getBoolean("left",false)) }
    var share by remember(prefs) { mutableStateOf(prefs.getBoolean("clipboard",false)) }
    var awake by remember(prefs) { mutableStateOf(prefs.getBoolean("awake",false)) }
    var sound by remember(prefs) { mutableStateOf(prefs.getBoolean("sound",true)) }
    var hidden by remember(dock) { mutableStateOf(dock==1) }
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
    sheet.targetState = (menu || vm.confirmStop) && !closing && session != null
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
    fun toggleKeyboard() {
        searchKeyboard=false
        if(imeOpen) view?.dismissKeyboard() else view?.keyboard()
    }
    if(active && dock==1 && !hidden && !keyboardVisible && !controlsOpen) LaunchedEffect(Unit) { delay(5500); hidden=true }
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
    LaunchedEffect(session,sound,stage) { if(session==null || stage==4) DesktopAudio.update(session,dir,sound) }
    var notice by remember(session) { mutableStateOf<String?>(null) }
    LaunchedEffect(notice) { if(notice!=null) { delay(1900); notice=null } }
    val clip = Clip(
        // Android 13 and later already confirm every copy by themselves.
        copy={ view?.copyToAndroid { if(android.os.Build.VERSION.SDK_INT<33) notice="Copiado en Android" } },
        paste={ if(view?.pasteFromAndroid()==false) notice="No hay texto copiado en Android" })
    fun leave() { menu=false; view?.dismissKeyboard(); vm.hideDesktop() }
    fun resetStart() { vm.setStartInDesktop(false); leave() }
    fun retryDesktop() { leave(); vm.openDesktop() }
    fun cancelLaunch() { session?.close(); leave() }
    fun openPhoneApps() {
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
        if (failure!=null) {
            Status("No se pudo abrir Xfce",failure,-1,::leave,retry=::retryDesktop,
                resetStart=if(vm.startInDesktop) ::resetStart else null)
        } else if (stage!=4 || closing) {
            Status(if(closing) "Cerrando Xfce" else "Abriendo Xfce",
                when {
                    closing -> "Las aplicaciones se están cerrando."
                    slow -> "Está tardando más de lo habitual. Puedes volver a la terminal y escribir xfce más tarde."
                    stage==1 -> "Preparando la sesión privada"
                    stage==2 -> "Conectando la pantalla"
                    stage==3 -> "Iniciando el panel y las ventanas"
                    else -> "Iniciando Debian"
                },if(closing) -1 else stage,::leave,
                resetStart=if(!closing && slow && vm.startInDesktop) ::resetStart else null,
                cancel=if(slow && !closing && session!=null) ::cancelLaunch else null)
        } else {
            var attempt by remember { mutableIntStateOf(0) }
            var failures by remember { mutableIntStateOf(0) }
            var connected by remember(attempt) { mutableStateOf(false) }
            var lost by remember(attempt) { mutableStateOf(false) }
            LaunchedEffect(connected,session) {
                if (connected && session!=null) vm.onDesktopConnected(session)
            }
            LaunchedEffect(lost,attempt,connected,active) {
                if (!active) return@LaunchedEffect
                if(lost && failures<2) { delay(650L*(failures+1)); failures++; attempt++ }
                else if(connected && failures>0) { delay(15000); failures=0 }
            }
            BoxWithConstraints(Modifier.fillMaxSize().frost(if(controlsOpen && !searching && !reduceEffects) level else 0)) {
                // Keep the AndroidView at the same composition slot when the keyboard
                // slides in. Only its constraints change, never its connection.
                val side=maxHeight<300.dp && maxWidth>maxHeight && maxWidth>=300.dp
                // The keyboard owns a temporary strip in every dock mode. Preserve
                // the user's hidden/expanded state when Android retracts the IME.
                val fixed=dock==2 || keyboardVisible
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
                            surface.setPanelControl { l,r -> session?.write("panel-inset-$l-$r\n") }
                        } }, modifier=Modifier.fillMaxSize(),onReset=null,onRelease={
                            it.release()
                            if(view===it) view=null
                        },update={
                            it.setKeyboardWindowWidth(keyboardWidth)
                            it.setHostActive(active)
                            it.setControlsOpen(controlsOpen)
                            it.setSearching(searching)
                            it.preferences(relative,mode,speed)
                            it.setClipboardSharing(share)
                            it.keepScreenOn=awake
                        })
                    }
                    if(!connected) {
                        val retry=lost && failures>=2
                        fun reconnect() { failures=0; attempt++ }
                        Status(if(retry) "Conexión interrumpida" else "Conectando con Xfce",
                            if(retry) "Intenta reconectar sin reiniciar Debian o vuelve a la terminal." else "Preparando la pantalla local",
                            if(retry) -1 else 4,::leave,
                            retry=if(retry) ::reconnect else null,
                            resetStart=if(retry && vm.startInDesktop) ::resetStart else null)
                    }
                }
                // Drop the extra frosted lens when the sheet already blurs the full viewer.
                if(connected && !fixed && !controlsOpen) {
                    val bounds=pocketBounds(left, IntSize(constraints.maxWidth,constraints.maxHeight))
                    Pocket(view,bounds,hidden,left,if(reduceEffects) 0 else level,accent,
                        expand={hidden=false},keyboard=::toggleKeyboard,collapse={hidden=true},
                        more={view?.dismissKeyboard(); menu=true},
                        search=::openPhoneApps)
                } else if(connected && fixed && !controlsOpen) {
                    val anchor=if(side) Alignment.CenterEnd else Alignment.BottomCenter
                    val edges=if(side) WindowInsetsSides.Vertical + WindowInsetsSides.End
                        else WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom
                    Box(Modifier.align(anchor).background(dockFinish).windowInsetsPadding(safe.only(edges))) {
                        Toolbar(view,keyboardVisible,side,clip,::toggleKeyboard,
                            { view?.dismissKeyboard(); menu=true },::openPhoneApps)
                    }
                }
            }
        }
        notice?.let { text ->
            Box(Modifier.align(Alignment.TopCenter).windowInsetsPadding(controlInsets()).padding(top=14.dp)
                .clip(RoundedCornerShape(50)).background(panel).border(1.dp,rimLight,RoundedCornerShape(50))
                .semantics { liveRegion=LiveRegionMode.Polite }.padding(horizontal=18.dp,vertical=10.dp)) {
                Label(text,14)
            }
        }
        if (searching && failure == null && !closing) {
            DesktopAppSearch(vm, accent, level, ::closePhoneApps)
        }
        if (session != null) androidx.compose.animation.AnimatedVisibility(
            visibleState = sheet,
            enter = if (animate) fadeIn(tween(175)) else EnterTransition.None,
            exit = if (animate) fadeOut(tween(145)) else ExitTransition.None
        ) {
            val motion = Modifier.animateEnterExit(
                enter = if (animate) slideInVertically(tween(235, easing=FastOutSlowInEasing)) { it/5 } else EnterTransition.None,
                exit = if (animate) slideOutVertically(tween(155)) { it/7 } else ExitTransition.None
            )
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha=.65f))
                .clickable(indication=null,interactionSource=remember { androidx.compose.foundation.interaction.MutableInteractionSource() }) { back() },
                contentAlignment=Alignment.BottomCenter) {
                val shape=RoundedCornerShape(30.dp)
                val translucent=level>0 && android.os.Build.VERSION.SDK_INT>=31
                Column(motion.windowInsetsPadding(controlInsets()).padding(12.dp)
                    .widthIn(max=440.dp).fillMaxWidth().clip(shape)
                    .semantics { paneTitle=if(vm.confirmStop) "Cerrar Xfce" else "Controles de Xfce" }
                    .background(Brush.linearGradient(listOf(
                        lerp(panel,accent,.10f).copy(alpha=if(translucent) .88f else 1f),
                        base.copy(alpha=if(translucent) .91f else 1f))))
                    .border(1.dp,Brush.linearGradient(listOf(white.copy(alpha=.30f),rimLight,accent.copy(alpha=.22f))),shape)
                    .verticalScroll(rememberScrollState()).padding(18.dp),
                    horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(13.dp)) {
                    if(vm.confirmStop) {
                        Label("¿Cerrar el escritorio?",20,white,true)
                        Label("Guarda primero tus documentos. Se cerrarán todas las ventanas de Xfce. La terminal seguirá disponible.",15,muted)
                        Action("Cerrar Xfce",true) {
                            menu=false; vm.confirmStop=false; closing=true
                            vm.stopDesktop(session)
                        }
                        Action("Cancelar") { vm.confirmStop=false; menu=false }
                    } else {
                        MobileControls(view,relative,mode,
                            setPointer={ relative=it; prefs.edit { putBoolean("trackpad",it) } },
                            setSize={ mode=it; prefs.edit { putInt("scale",it) } },
                            dock=dock, setDock={ dock=it; hidden=it==1; prefs.edit { putInt("dock",it) } },
                            left=left, setLeft={ left=it; prefs.edit { putBoolean("left",it) } },
                            speed=speed, setSpeed={ speed=it; prefs.edit { putInt("speed",it) } },
                            clip=clip, comfort=Comfort(share,awake,sound) { key,on ->
                                when(key) { "clipboard" -> share=on; "awake" -> awake=on; "sound" -> sound=on }
                                prefs.edit { putBoolean(key,on) }
                            },
                            action={ menu=false; view?.requestFocus(); session.write(it+"\n") },
                            dismiss={ menu=false; view?.requestFocus() }, terminal=::leave,
                            stop={ vm.confirmStop=true }, search={ menu=false; openPhoneApps() })

                    }
                }
            }
        }
    }
}
