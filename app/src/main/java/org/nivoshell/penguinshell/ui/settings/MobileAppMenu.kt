// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.settings

import androidx.compose.ui.graphics.TransformOrigin
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import android.os.Process
import android.os.UserManager
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.nivoshell.penguinshell.core.AppKey
import org.nivoshell.penguinshell.core.AppMatcher
import org.nivoshell.penguinshell.ui.LocalAnimationsEnabled
import kotlin.math.roundToInt

/** Only the information button routes to system settings, in the selected profile. */
private suspend fun showMobileDetails(context: Context, key: String): Boolean {
    val parts = AppKey.parse(key) ?: return false
    val launcher = context.getSystemService(LauncherApps::class.java) ?: return false
    val target = withContext(Dispatchers.IO) {
        val serial = parts.serial
        val user = if (serial == null) Process.myUserHandle() else {
            val users = context.getSystemService(UserManager::class.java) ?: return@withContext null
            val profile = users.getUserForSerialNumber(serial) ?: return@withContext null
            if (profile == Process.myUserHandle() || users.isQuietModeEnabled(profile)) return@withContext null
            profile
        }
        if (user !in launcher.profiles) return@withContext null
        launcher.getActivityList(parts.pkg, user).firstOrNull {
            it.user == user && it.componentName.packageName == parts.pkg &&
                (parts.activity == null || it.componentName.className == parts.activity) &&
                launcher.isActivityEnabled(it.componentName, user)
        }
    } ?: return false
    launcher.startAppDetailsActivity(target.componentName, target.user, null, null)
    return true
}

/**
 * Ask only the recorded installer. No implicit market intent, arbitrary URLs,
 * fallback to an unrelated store or forwarding work identifiers across profiles.
 */
private suspend fun showMobileStore(context: Context, key: String): Boolean {
    val parts = AppKey.parse(key)?.takeIf { it.serial == null } ?: return false
    val pkg = parts.pkg
    val installer = withContext(Dispatchers.IO) {
        val pm = context.packageManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            pm.getInstallSourceInfo(pkg).installingPackageName
        } else {
            @Suppress("DEPRECATION")
            pm.getInstallerPackageName(pkg)
        }
    } ?: return false
    if (AppKey.parse(installer)?.pkg != installer || installer == context.packageName) return false
    fun open(intent: Intent): Boolean = try {
        context.startActivity(intent.setPackage(installer).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (_: ActivityNotFoundException) {
        false
    }
    if (open(Intent(Intent.ACTION_SHOW_APP_INFO).putExtra(Intent.EXTRA_PACKAGE_NAME, pkg))) return true
    // Older stores may only publish their detail URI.
    val uri = if (installer == "com.sec.android.app.samsungapps") {
        Uri.Builder().scheme("samsungapps").authority("ProductDetail").appendPath(pkg).build()
    } else {
        Uri.Builder().scheme("market").authority("details").appendQueryParameter("id", pkg).build()
    }
    return open(Intent(Intent.ACTION_VIEW, uri))
}

@Composable
internal fun MobileAppMenu(
    app: AppMatcher.App,
    icon: Drawable?,
    favorite: Boolean,
    accent: Color,
    onFavorite: () -> Unit,
    onHide: () -> Unit,
    onUninstall: () -> Unit,
    onDismiss: () -> Unit,
    shortcuts: List<Pair<String, String>> = emptyList(),
    onShortcut: (String) -> Unit = {},
    onGroup: (() -> Unit)? = null,
    origin: TransformOrigin = TransformOrigin.Center
) {
    val context = LocalContext.current
    val parts = remember(app.packageName) { AppKey.parse(app.packageName) }
    val label = remember(app) {
        app.label.filterNot { it.isISOControl() || it.category == CharCategory.FORMAT }
            .trim().ifEmpty { parts?.pkg ?: app.packageName }
    }
    // Never carry a positive decision over to the next package or profile.
    var removable by remember(context, app.packageName) { mutableStateOf(false) }
    LaunchedEffect(context, app.packageName) {
        removable = mobileUninstallTarget(context, app.packageName) != null
    }
    val animated = LocalAnimationsEnabled.current
    val progress = remember(app.packageName, animated) { Animatable(if (animated) 0f else 1f) }
    var closing by remember(app.packageName) { mutableStateOf(false) }
    var busy by remember(app.packageName) { mutableStateOf(false) }
    var message by remember(app.packageName) { mutableStateOf<String?>(null) }
    val dismiss by rememberUpdatedState(onDismiss)
    val scope = rememberCoroutineScope()
    val body = rememberSheetMotion(hostAnimates = false) { dismiss() }
    LaunchedEffect(progress) {
        if (animated) progress.animateTo(1f, GlassMotion.arrive())
    }
    fun close(action: () -> Unit = dismiss) {
        if (closing) return
        closing = true
        if (!animated || busy) action() else scope.launch {
            progress.animateTo(0f, GlassMotion.leave())
            action()
        }
    }
    fun open(store: Boolean) {
        if (busy || closing) return
        busy = true
        message = null
        scope.launch {
            val opened = try {
                if (store) showMobileStore(context, app.packageName)
                else showMobileDetails(context, app.packageName)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                false
            }
            if (opened) dismiss() else {
                busy = false
                message = if (store) "No hay una tienda de origen disponible para esta app."
                    else "No se pudo abrir la ficha. Comprueba que la app siga instalada y el perfil esté activo."
            }
        }
    }
    // A separate modal window keeps the release of the original long press
    // from becoming a click on an action. Back, Escape and outside taps dismiss.
    Dialog(
        onDismissRequest = { close() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        org.nivoshell.penguinshell.LauncherDialogBars()
        MobileActionCard(
            label = label,
            packageName = parts?.pkg ?: app.packageName,
            profile = parts?.serial,
            icon = icon,
            favorite = favorite,
            accent = accent,
            removable = removable,
            enabled = !busy && !closing,
            message = message,
            progress = { progress.value },
            onFavorite = { close(onFavorite) },
            onHide = { close(onHide) },
            onInfo = { open(false) },
            onStore = { open(true) },
            onUninstall = {
                if (removable && !busy && !closing) {
                    busy = true
                    onUninstall()
                }
            },
            onClose = { close() },
            shortcuts = shortcuts,
            onShortcut = { id -> close { onShortcut(id) } },
            onGroup = onGroup?.let { group -> { close(group) } },
            origin = origin,
            body = body
        )
    }
}

/** Presentation kept independent of Android launch and package services for layout tests. */
@Composable
internal fun MobileActionCard(
    label: String,
    packageName: String,
    profile: Long?,
    icon: Drawable?,
    favorite: Boolean,
    accent: Color,
    removable: Boolean,
    enabled: Boolean,
    message: String?,
    progress: () -> Float,
    onFavorite: () -> Unit,
    onHide: () -> Unit,
    onInfo: () -> Unit,
    onStore: () -> Unit,
    onUninstall: () -> Unit,
    onClose: () -> Unit,
    shortcuts: List<Pair<String, String>> = emptyList(),
    onShortcut: (String) -> Unit = {},
    onGroup: (() -> Unit)? = null,
    origin: TransformOrigin = TransformOrigin.Center,
    body: SheetMotion? = null
) {
    val quiet = GlassInk.soft
    val coral = GlassInk.alert
    val animated = LocalAnimationsEnabled.current
    Column(
        Modifier.widthIn(max = 426.dp).fillMaxWidth().padding(16.dp)
            .then(if (body != null) Modifier.carried(body) else Modifier)
            .sheet {
                // It grows out of the ball that opened it.
                val t = progress()
                transformOrigin = origin
                scaleX = .72f + .28f * t
                scaleY = scaleX
                alpha = (t * 2.4f).coerceIn(0f, 1f)
            }
            .semantics { paneTitle = "Opciones de aplicación" }
            .onPreviewKeyEvent {
                val key = it.nativeKeyEvent
                if (key.keyCode != android.view.KeyEvent.KEYCODE_ESCAPE) false else {
                    if (key.action == android.view.KeyEvent.ACTION_UP && !key.isCanceled) onClose()
                    true
                }
            }
            .verticalScroll(rememberScrollState()).padding(12.dp)
    ) {
        // The close control always belongs to the header. An asynchronous
        // removal check can never replace a dismiss button with Uninstall.
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val large = maxWidth < 292.dp * LocalDensity.current.fontScale
            val wrappedPackage = remember(packageName) { packageName.replace(".", ".\u200b") }
            @Composable
            fun Identifier() {
                BasicText(wrappedPackage, Modifier.clearAndSetSemantics { contentDescription = packageName },
                    style = TextStyle(color = quiet, fontSize = 13.sp, lineHeight = 17.sp))
                if (profile != null) BasicText("Perfil de trabajo · $profile",
                    style = TextStyle(color = accent, fontSize = 13.sp, lineHeight = 17.sp))
            }
            Column(Modifier.fillMaxWidth().padding(start = 8.dp, top = 7.dp, bottom = 17.dp)) {
                Row(Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(if (large) 8.dp else 13.dp)
                ) {
                    if (icon != null) {
                        val art = Modifier.size(if (large) 44.dp else 54.dp).graphicsLayer {
                            scaleX = .7f + .3f * progress()
                            scaleY = scaleX
                        }
                        if (icon is BitmapDrawable) {
                            Image(remember(icon) { icon.bitmap.asImageBitmap() }, null, art)
                        } else Canvas(art.clip(CircleShape)) {
                            drawIntoCanvas {
                                val original = icon.copyBounds()
                                try {
                                    icon.setBounds(0, 0, size.width.roundToInt(), size.height.roundToInt())
                                    icon.draw(it.nativeCanvas)
                                } finally {
                                    icon.bounds = original
                                }
                            }
                        }
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        BasicText(label, Modifier.semantics { heading() }, maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            style = TextStyle(color = Color.White, fontSize = if (large) 19.sp else 21.sp,
                                lineHeight = 25.sp, fontWeight = FontWeight.SemiBold))
                        if (!large) Identifier()
                    }
                    MobileDismissButton("Cerrar", accent, animated, onClose)
                }
                if (large) {
                    Spacer(Modifier.height(9.dp))
                    Identifier()
                }
            }
        }
        BoxWithConstraints(Modifier.fillMaxWidth().arrive(progress, .10f)) {
            val together = maxWidth >= 304.dp * LocalDensity.current.fontScale
            val star = if (favorite) MenuGlyph.Pinned else MenuGlyph.Star
            val pinLabel = if (favorite) "Quitar de favoritas" else "Añadir a favoritas"
            if (together) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    QuickAction(Modifier.weight(1.13f), star, pinLabel, accent, enabled, onFavorite)
                    QuickAction(Modifier.weight(.87f), MenuGlyph.Hide, "Ocultar app", Color(0xffd5deed), enabled, onHide)
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    MenuAction(star, pinLabel, accent, enabled, onFavorite)
                    MenuAction(MenuGlyph.Hide, "Ocultar aplicación", quiet, enabled, onHide)
                }
            }
        }
        if (shortcuts.isNotEmpty()) Column(Modifier.fillMaxWidth().arrive(progress, .18f).padding(top = 12.dp)) {
            BasicText("Accesos rápidos", Modifier.padding(start = 12.dp, bottom = 5.dp).semantics { heading() },
                style = TextStyle(color = quiet, fontSize = 13.sp, fontWeight = FontWeight.Medium))
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Color.White.copy(.05f))) {
                for ((id, title) in shortcuts.take(MAX_MENU_SHORTCUTS))
                    MenuAction(MenuGlyph.Bolt, title, quiet, enabled) { onShortcut(id) }
            }
        }
        Column(Modifier.arrive(progress, .26f)) {
            Spacer(Modifier.height(9.dp))
            if (onGroup != null) MenuAction(MenuGlyph.Group, "Poner en un grupo", quiet, enabled, onGroup)
            MenuAction(MenuGlyph.Info, "Información de la app", quiet, enabled, onInfo)
            if (profile == null) MenuAction(MenuGlyph.Store, "Ver en la tienda de origen",
                quiet, enabled, onStore)
            if (message != null) {
                BasicText(message, Modifier.padding(12.dp).semantics { liveRegion = LiveRegionMode.Polite },
                    style = TextStyle(color = coral, fontSize = 14.sp, lineHeight = 19.sp))
            }
        }
        if (removable && profile == null) {
            Spacer(Modifier.height(8.dp))
            Box(Modifier.arrive(progress, .34f)) {
                MenuAction(MenuGlyph.Bin, "Desinstalar", coral, enabled, onUninstall)
            }
        }
    }
}

/** The rows follow the same spring a little later, also when it turns back halfway. */
private fun Modifier.arrive(progress: () -> Float, start: Float) = graphicsLayer {
    val t = (progress() - start) / (1f - start)
    translationY = 14.dp.toPx() * (1f - t)
    alpha = t.coerceIn(0f, 1f)
}

internal const val MAX_MENU_SHORTCUTS = 4

private enum class MenuGlyph { Star, Pinned, Hide, Info, Store, Bin, Bolt, Group }

/** Touch and pointer feedback with a single focus target per action. */
@Composable
private fun Modifier.menuPress(
    enabled: Boolean, ink: Color, fill: Color, click: () -> Unit
): Modifier {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val hovered by interaction.collectIsHoveredAsState()
    val scale = animateFloatAsState(if (pressed) .955f else 1f, label = "Pulsación",
        animationSpec = if (!LocalAnimationsEnabled.current) snap()
            else if (pressed) tween(80) else spring(dampingRatio = .48f, stiffness = 560f))
    val shape = RoundedCornerShape(18.dp)
    val highlight = animateFloatAsState(
        when {
            pressed -> .14f
            hovered && enabled -> .08f
            else -> 0f
        },
        animationSpec = if (LocalAnimationsEnabled.current) tween(if (pressed) 70 else 145) else snap(),
        label = "Realce"
    )
    return pressBounce(enabled, 0f).studioFocus(shape, ink)
        .pointerHoverIcon(if (enabled) PointerIcon.Hand else PointerIcon.Default)
        .clickable(interactionSource = interaction, indication = null, enabled = enabled,
            role = Role.Button, onClick = click)
        .graphicsLayer {
            this.shape = shape
            clip = true
            scaleX = scale.value
            scaleY = scaleX
            alpha = if (enabled) 1f else .58f
        }
        .background(fill)
        .drawWithCache { onDrawBehind {
            if (highlight.value > 0) drawRect(ink.copy(highlight.value))
        } }
}

@Composable
private fun QuickAction(
    modifier: Modifier, glyph: MenuGlyph, label: String, ink: Color, enabled: Boolean, click: () -> Unit
) {
    Column(modifier.menuPress(enabled, ink, Color.White.copy(.055f), click)
        .heightIn(min = 77.dp).padding(horizontal = 6.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally) {
        MenuSymbol(glyph, ink)
        BasicText(label, style = TextStyle(color = ink, fontWeight = FontWeight.SemiBold,
            fontSize = 14.sp, lineHeight = 18.sp))
    }
}

@Composable
private fun MenuAction(glyph: MenuGlyph, label: String, ink: Color, enabled: Boolean, click: () -> Unit) {
    val primary = glyph == MenuGlyph.Star || glyph == MenuGlyph.Pinned || glyph == MenuGlyph.Bin
    val background = if (primary) Color.White.copy(.055f) else Color.Transparent
    Row(Modifier.fillMaxWidth().menuPress(enabled, ink, background, click)
        .heightIn(min = 56.dp).padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(32.dp), contentAlignment = Alignment.Center) {
            MenuSymbol(glyph, ink)
        }
        BasicText(label, Modifier.weight(1f), style = TextStyle(
            color = if (primary) ink else Color(0xfff2f5fc),
            fontWeight = if (primary) FontWeight.SemiBold else FontWeight.Medium,
            fontSize = 15.sp, lineHeight = 20.sp
        ))
        if (glyph == MenuGlyph.Store || glyph == MenuGlyph.Info) Canvas(Modifier.size(14.dp)) {
            val u = size.minDimension / 14
            val color = Color.White.copy(.45f)
            val end = Offset(12*u, 2*u)
            drawLine(color, Offset(2*u, 12*u), end, 1.5f*u, StrokeCap.Round)
            drawLine(color, Offset(4*u, 2*u), end, 1.5f*u, StrokeCap.Round)
            drawLine(color, Offset(12*u, 10*u), end, 1.5f*u, StrokeCap.Round)
        }
    }
}

/** One mark for saved favorites in the search sheet and in the app actions. */
@Composable
internal fun FavoriteMark(ink: Color, diameter: Dp, filled: Boolean) {
    Spacer(Modifier.size(diameter).drawWithCache {
        val u = size.minDimension / 24f
        val stroke = Stroke(width = 1.9f * u, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val star = Path().apply {
            moveTo(12*u, 2*u)
            lineTo(15*u, 8*u)
            lineTo(22*u, 9*u)
            lineTo(17*u, 14*u)
            lineTo(18*u, 21*u)
            lineTo(12*u, 18*u)
            lineTo(6*u, 21*u)
            lineTo(7*u, 14*u)
            lineTo(2*u, 9*u)
            lineTo(9*u, 8*u)
            close()
        }
        onDrawBehind {
            if (filled) drawPath(star, ink)
            drawPath(star, ink, style = stroke)
        }
    })
}

@Composable
private fun MenuSymbol(glyph: MenuGlyph, ink: Color) {
    if (glyph == MenuGlyph.Star || glyph == MenuGlyph.Pinned) {
        FavoriteMark(ink, 22.dp, glyph == MenuGlyph.Pinned)
        return
    }
    Canvas(Modifier.size(22.dp)) {
        val u = size.minDimension / 24f
        val stroke = Stroke(width = 1.8f * u, cap = StrokeCap.Round, join = StrokeJoin.Round)
        fun line(x: Int, y: Int, a: Int, b: Int) =
            drawLine(ink, Offset(x*u, y*u), Offset(a*u, b*u), stroke.width, StrokeCap.Round)
        when (glyph) {
            MenuGlyph.Star, MenuGlyph.Pinned -> Unit
            MenuGlyph.Hide -> {
                drawPath(Path().apply {
                    moveTo(2*u, 12*u)
                    quadraticTo(12*u, -1*u, 22*u, 12*u)
                    quadraticTo(12*u, 25*u, 2*u, 12*u)
                    close()
                }, ink, style = stroke)
                drawCircle(ink, 3*u, style = stroke)
                line(3, 3, 21, 21)
            }
            MenuGlyph.Info -> {
                drawCircle(ink, 9*u, style = stroke)
                drawCircle(ink, 1.2f*u, Offset(12*u, 8*u))
                line(12, 12, 12, 16)
            }
            MenuGlyph.Store -> {
                drawPath(Path().apply {
                    moveTo(4*u, 8*u)
                    lineTo(20*u, 8*u)
                    lineTo(21*u, 21*u)
                    lineTo(3*u, 21*u)
                    close()
                }, ink, style = stroke)
                drawPath(Path().apply {
                    moveTo(8*u, 11*u)
                    lineTo(8*u, 7*u)
                    cubicTo(8*u, 1*u, 16*u, 1*u, 16*u, 7*u)
                    lineTo(16*u, 11*u)
                }, ink, style = stroke)
            }
            MenuGlyph.Bolt -> drawPath(Path().apply {
                moveTo(13*u, 2*u)
                lineTo(5*u, 13*u)
                lineTo(11*u, 13*u)
                lineTo(10*u, 22*u)
                lineTo(19*u, 10*u)
                lineTo(13*u, 10*u)
                close()
            }, ink, style = stroke)
            MenuGlyph.Group -> {
                drawCircle(ink, 9.5f*u, style = stroke)
                for (x in listOf(8.6f, 15.4f)) for (y in listOf(8.6f, 15.4f)) drawCircle(ink, 1.9f*u, Offset(x*u, y*u))
            }
            MenuGlyph.Bin -> {
                line(4, 6, 20, 6); line(9, 3, 15, 3)
                line(6, 6, 7, 21); line(7, 21, 17, 21); line(17, 21, 18, 6)
                line(10, 10, 10, 17); line(14, 10, 14, 17)
            }
        }
    }
}
