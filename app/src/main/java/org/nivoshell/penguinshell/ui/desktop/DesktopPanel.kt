// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.desktop

import org.nivoshell.penguinshell.ui.settings.sheet
import org.nivoshell.penguinshell.ui.settings.GlassInk
import org.nivoshell.penguinshell.ui.settings.chipShape
import org.nivoshell.penguinshell.ui.settings.pressBounce
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.SecureFlagPolicy
import org.nivoshell.penguinshell.ui.settings.carried
import org.nivoshell.penguinshell.ui.settings.rememberSheetMotion
import org.nivoshell.penguinshell.ui.LocalAnimationsEnabled

internal const val RETURN_LABEL = "Volver al inicio"
internal const val SEARCH_LABEL = "Buscar apps y programas"

/** Everything the panel can ask for. The host decides how each one is done. */
internal class PanelActions(
    /** A fixed word for the guest, see start-xfce. Closes the panel. */
    val guest: (String) -> Unit,
    /** Same, for changes that are better seen one after another. */
    val adjust: (String) -> Unit,
    val chord: (Int, Int, Int) -> Unit,
    val copy: () -> Unit,
    val paste: () -> Unit,
    val texts: () -> Unit,
    val picture: () -> Unit,
    val magnify: () -> Unit,
    val fit: () -> Unit,
    val search: () -> Unit,
    val leave: () -> Unit,
    val stop: () -> Unit,
    val dismiss: () -> Unit,
    /** Hertz of the screen, and pictures per second that Debian reached lately. */
    val hertz: Int = 60,
    val reached: () -> Int = { 0 },
)

private const val SUPER = 0xffeb

@Composable
private fun Round(glyph: Glyph, label: String, click: () -> Unit) {
    Box(Modifier.size(48.dp).pressBounce(depth = .10f).clip(CircleShape).clickable(role = Role.Button, onClick = click)
        .semantics { contentDescription = label }, contentAlignment = Alignment.Center) {
        GlyphIcon(glyph, muted, 20.dp)
    }
}

/** Plain panel at the bottom. It follows the finger from anywhere and closes with it. */
@Composable
internal fun ControlSheet(title: String,
                          dismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val body = rememberSheetMotion(dismiss = dismiss)
    BoxWithConstraints(Modifier.windowInsetsPadding(controlInsets()).padding(horizontal = 10.dp, vertical = 8.dp),
        contentAlignment = Alignment.BottomCenter) {
        val low = maxHeight < 480.dp
        Column(Modifier.widthIn(max = if (low) 720.dp else 480.dp).fillMaxWidth()
            .heightIn(max = maxHeight * if (low) 1f else .86f)
            .carried(body)
            .sheet()
            // The empty parts of the panel must not close it.
            .clickable(remember { MutableInteractionSource() }, null) {}
            .semantics { paneTitle = title }) {
            Box(Modifier.fillMaxWidth().height(if (low) 18.dp else 26.dp)
                .semantics { contentDescription = "Cerrar panel"; onClick { dismiss(); true } },
                contentAlignment = Alignment.Center) {
                Box(Modifier.size(32.dp, 3.dp).background(white.copy(alpha = .22f), CircleShape))
            }
            Column(Modifier.padding(start = 13.dp, end = 13.dp, bottom = 13.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp), content = content)
        }
    }
}

@Composable
internal fun ColumnScope.DesktopPanel(options: DesktopOptions, act: PanelActions) {
    val names = listOf("Sesión", "Ventanas", "Pantalla", "Control")
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        // One line where it fits. Otherwise the pages get the whole width below.
        val together = maxWidth.value >= 460 * LocalDensity.current.fontScale
        val pages = @Composable { Choices(names, options.tab, tabs = true) { options.tab = it } }
        Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Round(Glyph.Home, RETURN_LABEL, act.leave)
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    if (together) pages() else Label("Xfce", 16)
                }
                Round(Glyph.Close, "Listo", act.dismiss)
            }
            if (!together) pages()
        }
    }
    val animate = LocalAnimationsEnabled.current
    AnimatedContent(options.tab, Modifier.weight(1f, fill = false), transitionSpec = {
        (if (animate) fadeIn(tween(110)) togetherWith fadeOut(tween(70))
            else EnterTransition.None togetherWith ExitTransition.None).using(null)
    }, contentAlignment = Alignment.TopCenter, label = "Páginas de Xfce") { tab ->
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            when (tab) {
                0 -> SessionPage(act)
                1 -> WindowsPage(act)
                2 -> ScreenPage(options, act)
                else -> ControlPage(options, act)
            }
        }
    }
}

@Composable
private fun SessionPage(act: PanelActions) {
    fun open(glyph: Glyph, label: String, verb: String) = TileSpec(glyph, label) { act.guest(verb) }
    Section("Abrir") {
        Tiles(TileSpec(Glyph.Search, "Buscar apps", act.search), open(Glyph.Menu, "Menú de Xfce", "apps"),
            open(Glyph.Folder, "Archivos", "files"), open(Glyph.Terminal, "Terminal", "console"),
            open(Glyph.Quad, "4 terminales", "quad"), TileSpec(Glyph.Camera, "Captura", act.picture))
    }
    Section("Administrar sistemas") {
        Tiles(open(Glyph.Server, "Servidores SSH", "ssh"), open(Glyph.Activity, "Procesos", "tasks"),
            open(Glyph.Kits, "Instalar herramientas", "kits"))
    }
    Section("Texto entre Debian y Android") {
        Tiles(TileSpec(Glyph.Copy, "Copiar selección", act.copy), TileSpec(Glyph.Paste, "Pegar", act.paste),
            TileSpec(Glyph.Texts, "Mis textos", act.texts))
    }
    Action("Cerrar Xfce…", true, Modifier.fillMaxWidth(), onClick = act.stop)
}

/** A small map of the screen. Each part places the active window there. */
@Composable
private fun WindowMap(act: PanelActions) {
    data class Place(val label: String, val sym: Int, val area: Rect)
    val whole = Rect(0f, 0f, 1f, 1f)
    val places = listOf(
        Place("Arriba a la izquierda", 0xff95, Rect(0f, 0f, .5f, .5f)), Place("Mitad superior", 0xff97, Rect(0f, 0f, 1f, .5f)),
        Place("Arriba a la derecha", 0xff9a, Rect(.5f, 0f, 1f, .5f)), Place("Mitad izquierda", 0xff96, Rect(0f, 0f, .5f, 1f)),
        Place("Maximizar", 0, whole), Place("Mitad derecha", 0xff98, Rect(.5f, 0f, 1f, 1f)),
        Place("Abajo a la izquierda", 0xff9c, Rect(0f, .5f, .5f, 1f)), Place("Mitad inferior", 0xff99, Rect(0f, .5f, 1f, 1f)),
        Place("Abajo a la derecha", 0xff9b, Rect(.5f, .5f, 1f, 1f)))
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        places.chunked(3).forEach { line ->
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                line.forEach { place ->
                    Box(Modifier.weight(1f).height(50.dp).clip(RoundedCornerShape(14.dp)).clickable(role = Role.Button) {
                            if (place.sym == 0) act.chord(ALT, 0, 0xffc7) else act.chord(SUPER, 0, place.sym)
                        }.semantics { contentDescription = place.label }, contentAlignment = Alignment.Center) {
                        Canvas(Modifier.size(42.dp, 27.dp)) {
                            val round = CornerRadius(4.dp.toPx())
                            drawRoundRect(white.copy(alpha = .28f), cornerRadius = round, style = Stroke(1.4.dp.toPx()))
                            val gap = 3.dp.toPx()
                            val inner = Size(size.width - 2 * gap, size.height - 2 * gap)
                            drawRoundRect(white.copy(alpha = .8f), Offset(gap + inner.width * place.area.left, gap + inner.height * place.area.top),
                                Size(inner.width * place.area.width, inner.height * place.area.height), CornerRadius(2.dp.toPx()))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WindowsPage(act: PanelActions) {
    fun key(glyph: Glyph, label: String, sym: Int, mod: Int = ALT, second: Int = 0) =
        TileSpec(glyph, label) { act.chord(mod, second, sym) }
    fun open(glyph: Glyph, label: String, verb: String) = TileSpec(glyph, label) { act.guest(verb) }
    Section("Colocar la ventana activa") { WindowMap(act) }
    Section("Todas las ventanas") {
        Tiles(open(Glyph.Quad, "En mosaico", "grid"), open(Glyph.Windows, "Ver la lista", "windows"),
            key(Glyph.Home, "Ver el fondo", 0x64, CTRL, ALT))
    }
    Section("Ventana activa") {
        Tiles(key(Glyph.Pin, "Siempre encima", 0xffc9), key(Glyph.Grow, "Pantalla completa", 0xffc8),
            key(Glyph.Shrink, "Minimizar", 0xffc6), key(Glyph.Move, "Mover", 0xffc4),
            key(Glyph.Resize, "Cambiar tamaño", 0xffc5), key(Glyph.Close, "Cerrar", 0xffc1))
    }
    Section("Escritorios", "Con tres dedos hacia los lados también cambias de escritorio.") {
        Tiles(key(Glyph.Previous, "Anterior", 0xff51, CTRL, ALT), key(Glyph.Next, "Siguiente", 0xff53, CTRL, ALT),
            key(Glyph.Previous, "Llevar ventana al anterior", 0xff50, CTRL, ALT),
            key(Glyph.Next, "Llevar ventana al siguiente", 0xff57, CTRL, ALT))
    }
    Section("Atajos de teclado") {
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (key in shortcuts) KeyButton(key) { act.chord(key.mod, key.second, key.sym) }
        }
    }
}

@Composable
private fun ScreenPage(options: DesktopOptions, act: PanelActions) {
    Section("Tamaño del contenido", "También puedes pellizcar con dos dedos para ampliar.") {
        Choices(listOf("Grande", "Auto", "Más espacio"), options.scale + 1) { options.scale = it - 1 }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Action("Lupa", modifier = Modifier.weight(1f), onClick = act.magnify)
            Action("Ver todo", modifier = Modifier.weight(1f), onClick = act.fit)
        }
    }
    Section("Orientación en el modo PC") {
        Choices(listOf("Automática", "Horizontal", "Vertical"), options.orientation) { options.orientation = it }
    }
    Section("Estilo de Xfce", "Cambia ventanas, panel y terminal al momento.") {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for ((name, verb, colors) in listOf(
                Triple("Penguin", "style-penguin", listOf(Color(0xff0b1420), Color(0xff131f2d), mint)),
                Triple("Oscuro", "style-dark", listOf(Color(0xff000000), Color(0xff353535), Color(0xff5a93d8))),
                Triple("Claro", "style-light", listOf(Color(0xfffbfcfd), Color(0xffdfe3e6), Color(0xff2f6fc0)))))
                StyleCard(name, colors, Modifier.weight(1f)) { act.adjust(verb) }
        }
        Label("Botones de las ventanas", 14, muted, align = TextAlign.Start, modifier = Modifier.padding(start = 3.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Action("Normales", modifier = Modifier.weight(1f)) { act.adjust("buttons-normal") }
            Action("Grandes", modifier = Modifier.weight(1f)) { act.adjust("buttons-large") }
        }
    }
    Section("Fondo del escritorio") {
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for ((name, verb, color) in listOf(
                Triple("Marea", "wall-tide", Color(0xff57cecc)), Triple("Dunas", "wall-dusk", Color(0xffeb8373)),
                Triple("Aurora", "wall-aurora", Color(0xff565bc3)), Triple("Eclipse", "wall-eclipse", Color(0xff444777)),
                Triple("Original", "wall-wallpaper", Color(0xff21778b)))) {
                Column(Modifier.width(72.dp).clip(RoundedCornerShape(14.dp)).clickable(role = Role.Button) { act.adjust(verb) }
                    .padding(6.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(Modifier.fillMaxWidth().height(36.dp).background(color, RoundedCornerShape(8.dp)))
                    Label(name, 13, muted)
                }
            }
        }
    }
    val reached = remember { act.reached() }
    Section("Fluidez") {
        Choices(listOf("Ahorro", "Equilibrio", "Fluido", "Máximo"), options.speed) { options.speed = it }
        Label("Hasta ${DesktopWire.FrameGate.framesPerSecond(options.speed, act.hertz)} imágenes por segundo" + when (options.speed) {
            0 -> ". La que menos batería gasta."
            1 -> ", y 60 mientras tocas o escribes."
            2 -> "."
            else -> ", los hercios de tu pantalla. Gasta más batería, y lo que se alcanza depende del programa."
        } + if (reached > 0) " En el último minuto ha llegado a $reached." else "",
            13, muted, align = TextAlign.Start, modifier = Modifier.padding(horizontal = 3.dp))
        val context = LocalContext.current
        if (remember { DesktopGpu.available(context) }) {
            val gpu by DesktopGpu.state.collectAsState()
            Toggle("3D con el chip del móvil", gpuDetail(options.gpu, gpu), options.gpu) { options.gpu = it }
        }
        Toggle("Pantalla siempre encendida", "Solo mientras ves el escritorio.", options.awake) { options.awake = it }
    }
    Action("Todos los ajustes de Xfce", modifier = Modifier.fillMaxWidth()) { act.guest("settings") }
}

internal fun gpuDetail(on: Boolean, state: GpuState): String = when {
    !on -> "Lo dibuja el procesador, mucho más despacio."
    state is GpuState.Starting -> "Preparando el chip gráfico."
    state is GpuState.Ready -> "Dibuja ${state.chip}. Si un programa se ve mal, apaga esto y ábrelo otra vez."
    state == GpuState.Off(true) -> "El chip gráfico ha fallado y dibuja el procesador. Apágalo y enciéndelo para volver a probar."
    state is GpuState.Off -> "Este móvil no lo permite, así que dibuja el procesador."
    else -> "Mucho más rápido que con el procesador."
}

@Composable
private fun StyleCard(name: String, colors: List<Color>, modifier: Modifier, pick: () -> Unit) {
    Column(modifier.clip(RoundedCornerShape(14.dp)).clickable(role = Role.Button, onClick = pick).padding(6.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        // A tiny window: title bar, selected row and three buttons.
        Canvas(Modifier.fillMaxWidth().height(46.dp).clip(RoundedCornerShape(9.dp))) {
            val bar = size.height * .3f
            drawRect(colors[0])
            drawRect(colors[1], size = Size(size.width, bar))
            for (n in 1..3) drawCircle(colors[2], 2.2.dp.toPx(), Offset(size.width - n * 8.dp.toPx(), bar / 2))
            val x = 7.dp.toPx()
            val ink = if (colors[0].luminance() > .5f) Color(0xff1e2a36) else white
            drawRoundRect(colors[2], Offset(x, bar + 6.dp.toPx()), Size(size.width * .56f, 6.dp.toPx()), CornerRadius(x))
            drawRoundRect(ink.copy(alpha = .5f), Offset(x, bar + 17.dp.toPx()), Size(size.width * .38f, 4.dp.toPx()), CornerRadius(x))
        }
        Label(name, 13, muted)
    }
}

@Composable
private fun ControlPage(options: DesktopOptions, act: PanelActions) {
    Section("Puntero", if (options.trackpad) "Desliza para mover, toca para hacer clic y toca con dos dedos para el clic derecho. " +
        "Mantén pulsado, o toca dos veces, para arrastrar."
        else "Toca para hacer clic. Mantén pulsado para el menú contextual. Arrastra para mover o seleccionar.") {
        Choices(listOf("Panel táctil", "Toque directo"), if (options.trackpad) 0 else 1) { options.trackpad = it == 0 }
        if (options.trackpad) {
            Label("Velocidad", 14, muted, align = TextAlign.Start, modifier = Modifier.padding(start = 3.dp))
            Choices(listOf("Lenta", "Normal", "Rápida", "Máxima"), options.pointerSpeed) { options.pointerSpeed = it }
        }
        Label("Tamaño", 14, muted, align = TextAlign.Start, modifier = Modifier.padding(start = 3.dp))
        Choices(listOf("Normal", "Grande", "Enorme"), options.pointerSize) { options.pointerSize = it }
        Toggle("Marcar cada clic", "Un círculo breve donde tocas.", options.clickFeedback) { options.clickFeedback = it }
        Toggle("Invertir el desplazamiento", "Con dos dedos, el contenido va al contrario.", options.invertScroll) { options.invertScroll = it }
    }
    Section("Gestos con tres dedos", "A los lados cambias de escritorio. Hacia arriba ves las ventanas y hacia abajo el fondo. " +
        "Un toque hace el clic central. El botón del S Pen hace clic derecho.") { }
    val connected by DesktopPads.connected.collectAsState()
    Section("Mando", when {
        connected.isEmpty() -> "Conecta uno por Bluetooth o por cable. Vale casi cualquiera."
        options.gamepad == DesktopPads.PROGRAMS -> "El mando solo llega a los programas que lo usan."
        options.gamepad == DesktopPads.DESKTOP -> "El mando siempre mueve el puntero."
        else -> "Si un programa usa el mando, es para él. Si no, la palanca izquierda mueve el puntero, A hace clic, B clic derecho, " +
            "X abre el teclado e Y el menú."
    }) {
        connected.forEach { Label(it, 14, muted, align = TextAlign.Start, modifier = Modifier.padding(start = 3.dp)) }
        Choices(listOf("Automático", "Solo programas", "Solo puntero"), options.gamepad) { options.gamepad = it }
        var trying by remember { mutableStateOf(false) }
        DisposableEffect(trying) {
            if (trying) { DesktopPads.test(true); act.adjust("pad") }
            onDispose { if (trying) DesktopPads.test(false) }
        }
        if (trying) PadCheck(connected)
        Action(if (trying) "Terminar la prueba" else "Probar el mando", modifier = Modifier.fillMaxWidth()) { trying = !trying }
    }
    Section("Entre Debian y Android") {
        Toggle("Portapapeles automático", if (options.clipboard) "Lo copiado en un lado se pega en el otro. No copies contraseñas."
            else "El texto solo pasa cuando pulsas Copiar o Pegar.", options.clipboard) { options.clipboard = it }
        Toggle("Ofrecer enlaces", "Si Debian no tiene navegador, te pregunta antes de abrir la web aquí.", options.links) { options.links = it }
        Toggle("Sonido de Debian", "Se oye en el móvil. Nunca usa el micrófono.", options.sound) { options.sound = it }
        Action("Volumen y sonido", modifier = Modifier.fillMaxWidth()) { act.guest("sound") }
    }
    Section("Barra de herramientas", if (options.dock == 1) "Toca la pestaña del borde para recuperar los controles." else null) {
        Choices(listOf("Flotante", "Oculta", "Fija"), options.dock) { options.dock = it }
        if (options.dock != 2) Choices(listOf("Izquierda", "Derecha"), if (options.left) 0 else 1) { options.left = it == 0 }
    }
    Section("Abrir archivos e iconos") {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Action("Con un toque", modifier = Modifier.weight(1f)) { act.adjust("single") }
            Action("Con dos toques", modifier = Modifier.weight(1f)) { act.adjust("double") }
        }
    }
}

/** Follows a button from the controller to Debian, so that the step that fails is in sight. */
@Composable
private fun PadCheck(connected: List<String>) {
    val check by DesktopPads.check.collectAsState()
    Column(Modifier.fillMaxWidth().padding(horizontal = 3.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        PadStep("Android reconoce el mando", connected.isNotEmpty(), when {
            check.failure != null -> "El modo PC no ha podido preparar los mandos. Cierra Xfce y vuelve a abrirlo."
            connected.isNotEmpty() -> connected.joinToString()
            check.others.isNotEmpty() -> "Android ve ${check.others.joinToString()}, pero no como un mando."
            else -> "No hay ninguno. Conéctalo en los ajustes de Bluetooth de Android o por cable."
        })
        PadStep("Llegan los botones", check.heard,
            check.pressed.joinToString().ifEmpty { "Pulsa cualquier botón o mueve una palanca." })
        PadStep("Debian lo recibe", check.debian,
            if (check.debian) "Los programas de Debian pueden usarlo." else "Tarda unos segundos en responder.")
        PadStep("Programas que lo usan ahora", check.users.isNotEmpty(),
            check.users.joinToString().ifEmpty { "Ninguno. Si tienes uno abierto y no sale aquí, no ha encontrado el mando." })
    }
}

@Composable
private fun PadStep(title: String, done: Boolean, detail: String) {
    Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) { stateDescription = if (done) "Correcto" else "Pendiente" },
        horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.padding(top = 5.dp).size(9.dp).background(if (done) mint else white.copy(alpha = .22f), CircleShape))
        Column(Modifier.weight(1f)) {
            Label(title, 14, align = TextAlign.Start)
            Label(detail, 13, muted, align = TextAlign.Start, lines = 3)
        }
    }
}

/** A link requested by a program in Debian. It never opens without an answer. */
@Composable
internal fun LinkRequest(url: String, open: () -> Unit, copy: () -> Unit, dismiss: () -> Unit) {
    Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 5.dp), verticalArrangement = Arrangement.spacedBy(11.dp)) {
        Label("Un programa de Debian quiere abrir esta web en Android", 15, muted, align = TextAlign.Start)
        Label(DesktopLinks.host(url), 19, white, align = TextAlign.Start)
        Label(url, 13, muted, align = TextAlign.Start, lines = 4)
        if (url.startsWith("http:", true)) Label("La conexión con esta web no va cifrada.", 13, danger, align = TextAlign.Start)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Action("Abrir", modifier = Modifier.weight(1f), solid = true, onClick = open)
            Action("Copiar", modifier = Modifier.weight(1f), onClick = copy)
            Action("Ignorar", modifier = Modifier.weight(1f), onClick = dismiss)
        }
    }
}

/** Saved commands. A dialog has its own keyboard, so the desktop behind keeps its size. */
@Composable
internal fun QuickTextsDialog(options: DesktopOptions, accent: Color, write: (String) -> Unit, dismiss: () -> Unit) {
    var draft by remember { mutableStateOf("") }
    fun save() { options.texts = QuickTexts.add(options.texts, draft); draft = "" }
    // Like the notebook, these texts stay out of screenshots and recent apps.
    Dialog(dismiss, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false,
        securePolicy = SecureFlagPolicy.SecureOn)) {
        org.nivoshell.penguinshell.LauncherDialogBars()
        CompositionLocalProvider(LocalInk provides inkOf(accent)) {
            // The keyboard is part of these insets, so the panel always ends above it.
            BoxWithConstraints(Modifier.fillMaxSize().clickable(remember { MutableInteractionSource() }, null, onClick = dismiss)
                .safeDrawingPadding().padding(8.dp), contentAlignment = Alignment.BottomCenter) {
                val low = maxHeight < 300.dp
                Column(Modifier.widthIn(max = if (low) 720.dp else 480.dp).fillMaxWidth().sheet()
                    .clickable(remember { MutableInteractionSource() }, null) {}.padding(if (low) 8.dp else 16.dp)
                    .semantics { paneTitle = "Mis textos" }, verticalArrangement = Arrangement.spacedBy(if (low) 6.dp else 11.dp)) {
                    // With a keyboard in landscape there is room for the field and the list alone.
                    if (!low) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Label("Mis textos", 17, white, false, TextAlign.Start, Modifier.weight(1f).semantics { heading() })
                            Round(Glyph.Close, "Cerrar", dismiss)
                        }
                        Label("Toca uno para escribirlo donde esté el cursor de Debian. Nunca pulsa Intro por ti. No guardes contraseñas aquí.",
                            13, muted, align = TextAlign.Start)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        BasicTextField(draft, { draft = it.replace('\n', ' ').take(QuickTexts.LONGEST) }, Modifier.weight(1f)
                            .clip(chipShape).background(GlassInk.well).padding(horizontal = 14.dp, vertical = 14.dp)
                            .semantics { contentDescription = "Texto nuevo" },
                            singleLine = true, cursorBrush = SolidColor(LocalInk.current),
                            textStyle = TextStyle(color = white, fontSize = 15.sp, fontFamily = FontFamily.Monospace),
                            keyboardOptions = KeyboardOptions(KeyboardCapitalization.None, autoCorrectEnabled = false, imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(onDone = { save() }),
                            decorationBox = { field ->
                                Box { if (draft.isEmpty()) Label("Por ejemplo: df -h", 15, muted, align = TextAlign.Start); field() }
                            })
                        Action("Guardar", solid = draft.isNotBlank()) { save() }
                    }
                    if (options.texts.isNotEmpty()) Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        options.texts.forEach { text ->
                            key(text) {
                                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)),
                                    verticalAlignment = Alignment.CenterVertically) {
                                    Box(Modifier.weight(1f).clickable(role = Role.Button) { write(text) }.heightIn(min = 50.dp)
                                        .padding(horizontal = 14.dp, vertical = 8.dp), contentAlignment = Alignment.CenterStart) {
                                        BasicText(text, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                            style = TextStyle(color = white, fontSize = 14.sp, fontFamily = FontFamily.Monospace))
                                    }
                                    Round(Glyph.Close, "Borrar $text") { options.texts = options.texts - text }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
