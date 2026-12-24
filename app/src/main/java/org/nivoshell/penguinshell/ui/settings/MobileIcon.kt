// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.settings

import android.app.ActivityManager
import android.content.Context
import android.content.pm.LauncherActivityInfo
import android.content.pm.LauncherApps
import android.graphics.Bitmap
import android.graphics.BlendMode
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import android.os.Process
import android.os.SystemClock
import android.os.UserHandle
import android.os.UserManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.nivoshell.penguinshell.core.AppKey
import org.nivoshell.penguinshell.core.AppMatcher.App
import kotlin.math.roundToInt

/** One queue per plan. Switching between Home, the drawer and search never restarts it. */
@Composable
internal fun rememberMobileIcons(
    index: VisibleAppIndex,
    generation: Int,
    cache: MobileCatalog<Drawable>,
    active: Boolean,
    priority: List<App> = emptyList(),
    minimal: Boolean = true,
    tint: Int? = null,
    pack: String = "",
): MobileArtwork<Drawable> {
    val context = LocalContext.current.applicationContext
    val config = LocalConfiguration.current
    val dpi = config.densityDpi
    val style = listOf(dpi, config.uiMode, config.locales, minimal, tint, pack)
    val lowRam = remember(context) {
        context.getSystemService(ActivityManager::class.java)?.isLowRamDevice == true
    }
    val plan = remember(index, priority, dpi, lowRam) { MobileIconPlan(index.apps, priority, dpi, lowRam) }
    val initials = remember(plan, context) { InitialDiscs(context, plan.initialEdge) }
    val artwork = remember(plan, generation, style, cache, initials) {
        MobileArtwork(cache, style, plan.edges, initials::get)
    }

    LaunchedEffect(artwork, active) {
        if (!active) return@LaunchedEffect
        cache.prepare(plan.edges.keys, style, plan.edges)
        val ticket = cache.revision
        val pending = plan.edges.keys.filter { cache[it] == null }
        if (pending.isEmpty()) return@LaunchedEffect
        val loader = withContext(Dispatchers.IO) {
            IconLoader(context, dpi, minimal, pending.size > 18, tint, IconPack.load(context, pack))
        }
        var position = 0
        while (position < pending.size) {
            val pins = pending[position] in plan.pins
            val limit = if (position == 0) 4 else if (pins) 8 else 20
            val batch = withContext(Dispatchers.IO) {
                val loaded = mutableMapOf<String, Drawable>()
                val start = SystemClock.uptimeMillis()
                val end = minOf(position + limit, pending.size)
                while (position < end) {
                    ensureActive()
                    val id = pending[position]
                    // Publish the last few favorites before starting any other app.
                    if (pins && id !in plan.pins) break
                    position++
                    loader.icon(id, plan.edges.getValue(id))?.let { loaded[id] = it }
                    if (loaded.size >= 4 && SystemClock.uptimeMillis() - start >= 24) break
                }
                loaded
            }
            if (ticket != cache.revision) return@LaunchedEffect
            artwork.publish(ticket, batch)
        }
        initials.release()
    }
    return artwork
}

/** No package queries on the UI thread, including a cold swipe during startup. */
private class InitialDiscs(private val context: Context, private val edge: Int) {
    private val ready = mutableMapOf<MobileInitial, Drawable>()
    private val finish by lazy(LazyThreadSafetyMode.NONE) { IconFinish(edge) }
    private val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        isFakeBoldText = true
        textSize = edge * .53f
    }

    fun release() = ready.clear()

    operator fun get(app: App): Drawable {
        val initial = MobileInitial.of(app)
        return ready.getOrPut(initial) {
            val image = Bitmap.createBitmap(edge, edge, Bitmap.Config.ARGB_8888)
            val half = edge * .5f
            Canvas(image).apply {
                ink.color = initial.color
                drawCircle(half, half, half, ink)
                finish.draw(this)
                ink.color = Color.WHITE
                drawText(initial.letter, half, half - (ink.ascent() + ink.descent()) / 2f, ink)
                if (initial.work) {
                    // A tiny briefcase distinguishes a work launch target until
                    // the Android-badged drawable replaces this temporary disc.
                    scale(edge / 40f, edge / 40f)
                    ink.color = 0xff193859.toInt()
                    drawCircle(32f, 32f, 8f, ink)
                    ink.color = Color.WHITE
                    drawRoundRect(27f, 30f, 37f, 36f, 1f, 1f, ink)
                    drawRect(30f, 28f, 34f, 30f, ink)
                }
            }
            BitmapDrawable(context.resources, image).apply { paint.isFilterBitmap = true }
        }
    }
}

private class IconLoader(
    private val context: Context,
    private val dpi: Int,
    private val minimal: Boolean,
    private val bulk: Boolean,
    private val tint: Int?,
    private val pack: IconPack?
) {
    private val launcher = context.getSystemService(LauncherApps::class.java)
    private val users = context.getSystemService(UserManager::class.java)
    private val byProfile = mutableMapOf<UserHandle, Map<String, List<LauncherActivityInfo>>>()
    private val renderers = mutableMapOf<Int, MobileIconRenderer>()

    // Large drawers need one package query per profile, not one IPC per app.
    private fun resolveActivity(parts: AppKey.Parts, user: UserHandle): LauncherActivityInfo? {
        val list = if (bulk) {
            byProfile.getOrPut(user) {
                launcher?.getActivityList(null, user).orEmpty().groupBy { it.componentName.packageName }
            }[parts.pkg]
        } else launcher?.getActivityList(parts.pkg, user)
        return list?.firstOrNull {
            it.user == user && it.componentName.packageName == parts.pkg &&
                (parts.activity == null || it.componentName.className == parts.activity)
        }
    }

    fun icon(key: String, edge: Int): Drawable? {
        val parts = AppKey.parse(key) ?: return null
        return try {
            val serial = parts.serial
            val user = if (serial != null) {
                val manager = users ?: return null
                val profile = manager.getUserForSerialNumber(serial) ?: return null
                if (profile == Process.myUserHandle() || manager.isQuietModeEnabled(profile)) return null
                profile
            } else Process.myUserHandle()
            val activity = try {
                resolveActivity(parts, user)
            } catch (_: SecurityException) {
                null
            }
            val themed = activity?.let { pack?.icon(it.componentName, dpi) }
            val icon = when {
                themed != null -> themed
                activity != null -> activity.getIcon(dpi)
                // Never substitute a personal icon for a work app, or a
                // package icon for a distinct launcher activity.
                serial != null || parts.activity != null -> return null
                else -> context.packageManager.getApplicationIcon(parts.pkg)
            }.mutate()
            // Apply the launcher mask before Android adds the work-profile badge.
            val renderer = renderers.getOrPut(edge) { MobileIconRenderer(edge, minimal, tint) }
            val bitmap = renderer.render(icon, contain = themed != null)
            val result = BitmapDrawable(context.resources, bitmap).apply { paint.isFilterBitmap = true }
            if (serial == null) return result
            // Some OEMs return a LayerDrawable. Flatten it once off the UI thread.
            val badged = context.packageManager.getUserBadgedIcon(result, user)
            if (badged is BitmapDrawable) badged else {
                val marked = Bitmap.createBitmap(edge, edge, Bitmap.Config.ARGB_8888)
                badged.setBounds(0, 0, edge, edge)
                badged.draw(Canvas(marked))
                BitmapDrawable(context.resources, marked)
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // Profile locked, package gone or a malformed drawable.
            null
        }
    }
}

/**
 * The home and drawer receive finished bitmaps. Each loader reuses its mask,
 * pixel buffer and paint, with no app artwork retained outside the bounded cache.
 */
internal class MobileIconRenderer(private val edge: Int, minimal: Boolean, private val tint: Int? = null) {
    // One color replaces the simplified style. It needs the complete artwork.
    private val minimal = minimal && tint == null
    private val samples = IntArray(edge * edge)
    private val outside = Path().apply {
        fillType = Path.FillType.INVERSE_EVEN_ODD
        addCircle(edge * .5f, edge * .5f, edge * .5f, Path.Direction.CW)
    }
    private val clear = Paint(Paint.ANTI_ALIAS_FLAG).apply { blendMode = BlendMode.CLEAR }
    private val finish = IconFinish(edge)

    /** [contain] shrinks loose artwork from an icon pack until the circle no longer cuts it. */
    fun render(icon: Drawable, contain: Boolean = false): Bitmap {
        val bitmap = Bitmap.createBitmap(edge, edge, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        if (tint != null && drawSymbol(icon, canvas, bitmap, tint)) return seal(canvas, bitmap, MobileGlyph.shadow(tint))
        val glyph = if (icon is AdaptiveIconDrawable) {
            try {
                drawAdaptive(icon, canvas, bitmap)
            } catch (_: RuntimeException) {
                // A vendor may supply a drawable that cannot render independently.
                null
            }
        } else null
        val color = glyph ?: drawOriginal(icon, canvas, bitmap, contain)
        if (tint != null) {
            bitmap.getPixels(samples, 0, edge, 0, 0, edge, edge)
            MobileGlyph.duotone(samples, edge, tint)
            bitmap.setPixels(samples, 0, edge, 0, 0, edge, edge)
            return seal(canvas, bitmap, MobileGlyph.shadow(tint))
        }
        return seal(canvas, bitmap, if (minimal) MobileGlyph.disc(color) else MobileGlyph.plate(color))
    }

    private fun seal(canvas: Canvas, bitmap: Bitmap, backing: Int): Bitmap {
        // DST_OVER only fills transparent pixels. In particular, keep the full
        // publisher background in the original style and back every legacy icon.
        canvas.drawColor(backing, BlendMode.DST_OVER)
        // The original style stays exactly as the app published it.
        if (minimal || tint != null) finish.draw(canvas)
        canvas.drawPath(outside, clear)
        return bitmap
    }

    /** The symbol that the app provides for Android's themed icons, when there is one. */
    private fun drawSymbol(icon: Drawable, canvas: Canvas, bitmap: Bitmap, ink: Int): Boolean {
        if (Build.VERSION.SDK_INT < 33 || icon !is AdaptiveIconDrawable) return false
        val layer = icon.monochrome ?: return false
        try {
            val margin = (edge * .18f).roundToInt()
            layer.setBounds(-margin, -margin, edge + margin, edge + margin)
            layer.draw(canvas)
            bitmap.getPixels(samples, 0, edge, 0, 0, edge, edge)
            if (MobileGlyph.classify(samples, edge, true) == MobileGlyph.Silhouette) {
                canvas.drawColor(ink, BlendMode.SRC_IN)
                return true
            }
        } catch (_: RuntimeException) {
            // Fall back to the regular layers below.
        }
        bitmap.eraseColor(Color.TRANSPARENT)
        return false
    }

    private fun drawOriginal(icon: Drawable, canvas: Canvas, bitmap: Bitmap, contain: Boolean): Int {
        bitmap.eraseColor(Color.TRANSPARENT)
        val width = icon.intrinsicWidth.coerceAtLeast(1)
        val height = icon.intrinsicHeight.coerceAtLeast(1)
        val scale = edge.toFloat() / maxOf(width, height)
        val x = ((edge - width * scale) / 2f).roundToInt()
        val y = ((edge - height * scale) / 2f).roundToInt()
        icon.setBounds(x, y, edge - x, edge - y)
        icon.draw(canvas)
        bitmap.getPixels(samples, 0, edge, 0, 0, edge, edge)
        if (!expandPlate(icon, canvas, bitmap) && contain) {
            val scale = MobileGlyph.containScale(samples, edge)
            if (scale < 1f) redraw(icon, canvas, bitmap, scale)
        }
        return MobileGlyph.artColor(samples, edge)
    }

    // Redraw the source directly so scaling a plate costs no additional texture.
    // This precedes both our circular mask and the system work-profile badge.
    private fun expandPlate(layer: Drawable, canvas: Canvas, bitmap: Bitmap): Boolean {
        val scale = MobileGlyph.plateScale(samples, edge)
        if (scale <= 1f) return false
        redraw(layer, canvas, bitmap, scale)
        return true
    }

    private fun redraw(layer: Drawable, canvas: Canvas, bitmap: Bitmap, scale: Float) {
        bitmap.eraseColor(Color.TRANSPARENT)
        val checkpoint = canvas.save()
        try {
            canvas.scale(scale, scale, edge * .5f, edge * .5f)
            layer.draw(canvas)
        } finally {
            canvas.restoreToCount(checkpoint)
        }
    }

    private fun drawAdaptive(icon: AdaptiveIconDrawable, canvas: Canvas, bitmap: Bitmap): Int? {
        val bleed = (edge * .25f).roundToInt()
        fun renderLayer(layer: Drawable?, monochrome: Boolean): Int? {
            if (layer == null) return null
            // Android normally shows 72 dp of the 108 dp adaptive layer.
            // Retain a little extra padding inside our own colored disc.
            val margin = if (minimal) (edge * .18f).roundToInt() else bleed
            bitmap.eraseColor(Color.TRANSPARENT)
            layer.setBounds(-margin, -margin, edge + margin, edge + margin)
            layer.draw(canvas)
            bitmap.getPixels(samples, 0, edge, 0, 0, edge, edge)
            if (!monochrome && expandPlate(layer, canvas, bitmap))
                return MobileGlyph.artColor(samples, edge)
            if (!minimal) return null
            return when (MobileGlyph.classify(samples, edge, monochrome)) {
                MobileGlyph.Complete -> null
                MobileGlyph.Original -> MobileGlyph.artColor(samples, edge)
                MobileGlyph.Silhouette -> {
                    val tint = MobileGlyph.tint((icon.background as? ColorDrawable)?.color)
                    canvas.drawColor(tint, BlendMode.SRC_IN)
                    tint
                }
            }
        }
        // Inspect the foreground before an opaque background hides its padding.
        renderLayer(icon.foreground, false)?.let { return it }
        if (minimal && Build.VERSION.SDK_INT >= 33)
            renderLayer(icon.monochrome, true)?.let { return it }

        // Compose original layers without the manufacturer's launcher mask.
        // The circular clip in render() must be the only outer silhouette.
        bitmap.eraseColor(Color.TRANSPARENT)
        fun draw(layer: Drawable?) {
            if (layer == null) return
            layer.setBounds(-bleed, -bleed, edge + bleed, edge + bleed)
            layer.draw(canvas)
        }
        draw(icon.background)
        draw(icon.foreground)
        bitmap.getPixels(samples, 0, edge, 0, 0, edge, edge)
        return MobileGlyph.artColor(samples, edge)
    }
}
