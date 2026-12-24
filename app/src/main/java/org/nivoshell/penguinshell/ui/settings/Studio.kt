// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.settings

import androidx.core.content.edit
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.util.AtomicFile
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.nivoshell.penguinshell.core.AppMatcher
import org.nivoshell.penguinshell.ui.theme.*
import java.io.File
import java.lang.ref.WeakReference
import java.nio.ByteBuffer
import kotlin.math.max
import kotlin.math.roundToInt

internal enum class StudioAccent(val label:String, val color:Color) {
    Mint("Menta", Color(0xff83efd3)),
    Ice("Hielo", Color(0xff86d4ff)),
    Lavender("Lavanda", Color(0xffc7b1ff)),
    Rose("Rosa", Color(0xffffacd3)),
    Peach("Coral", Color(0xffffae97)),
    Honey("Miel", Color(0xffffd681)),
    Lime("Lima", Color(0xffc5ee7c)),
    Cyan("Cian", Color(0xff72e6f5)),
    Indigo("Índigo", Color(0xffa3b4ff)),
    Orchid("Orquídea", Color(0xfff0a8ff)),
    Sand("Arena", Color(0xffe8d5b5)),
    Cloud("Nube", Color(0xffdde6f5));

    companion object {
        fun restore(saved:String?) = entries.firstOrNull { it.name==saved } ?: Mint
    }
}

/** Where the accent comes from. System follows the Android wallpaper on API 31 and later. */
internal enum class AccentMode(val token: String) {
    Preset("preset"), System("system"), Custom("custom");

    companion object {
        fun restore(saved: String?) = entries.firstOrNull { it.token == saved } ?: Preset
    }
}

internal object AccentTone {
    val hues = 0..359

    // Only the hue is free. Menus put dark text on the accent, so saturation and
    // brightness stay in the range that keeps that text readable.
    fun custom(hue: Int): Color = Color.hsv(hue.coerceIn(hues).toFloat(), .4f, 1f)

    /** A vendor palette may return a dark tone. Lift it until dark text is readable on it. */
    fun legible(color: Color): Color {
        var result = color.copy(alpha = 1f)
        repeat(8) {
            if (result.luminance() >= .42f) return result
            result = lerp(result, Color.White, .2f)
        }
        return result
    }
}

/** Search suggestions only. A query never becomes terminal input, even on Enter. */
internal enum class DesktopShortcut {
    Open, Manage;

    companion object {
        private val separators = Regex("""[\s_-]+""")
        private val desktop = listOf("xfce", "xfce4", "debian", "debian ui", "debian xfce",
            "escritorio", "escritorio xfce", "escritorio de debian", "linux", "desktop",
            "entorno gráfico", "interfaz gráfica", StudioStart.DESKTOP, "modo gráfico").map(AppMatcher::norm)
        private val open = listOf("abrir", "iniciar", "continuar en", "volver a", "reanudar")
        private val manage = listOf("estado", "estado de", "estado del", "cerrar", "gestionar", "ayuda", "ayuda de")
        private val aliases = buildList<Pair<String,DesktopShortcut>> {
            for (name in desktop) {
                add(name to Open)
                for (prefix in open) add("$prefix $name" to Open)
                for (prefix in manage) add("$prefix $name" to Manage)
                add("$name start" to Open)
                for (verb in listOf("status","stop","help")) add("$name $verb" to Manage)
            }
        }

        fun find(query: String): DesktopShortcut? {
            val q = AppMatcher.norm(query).replace(separators, " ").trim()
            if (q.length < 2) return null
            // Ambiguous prefixes like "debian-ui st" should never suggest a stop.
            return aliases.firstOrNull { (label, _) -> label.startsWith(q) }?.second
        }
    }
}

internal object CrtSettings {
    const val DEFAULT_LEVEL = 2
    val levels = 1..3

    // The global switch in older versions could force the effect on, never off.
    fun enabled(themeId: String, legacyLines: Boolean, saved: Boolean?) =
        saved ?: (legacyLines || themeId.endsWith("-crt"))
}

private const val CRT_THEME = "crt.theme."

// A configuration change can recreate Studio before the previous picker finishes.
private val photoLock = Any()

/** Private styling data. Neither the original image, its metadata nor its URI is retained. */
internal class Studio(private val context: Context) {
    private val prefs = context.getSharedPreferences("studio",0)
    private val file = AtomicFile(File(context.noBackupFilesDir,"studio.jpg"))
    private val mobileFile = AtomicFile(File(context.noBackupFilesDir, "studio-mobile.jpg"))
    // Share a single decode between the live home and its settings preview. Once
    // neither is visible, the full-size bitmap is eligible for collection.
    private var mobileCache = WeakReference<ImageBitmap>(null)
    // Keep RC5's stored IDs: 0 is solid, 1 is light, 2 is a private photo.
    var source by mutableIntStateOf(prefs.getInt("source",0).coerceIn(0,3))
        private set
    var accent by mutableStateOf(StudioAccent.restore(prefs.getString("controlAccent",null)))
        private set
    var accentMode by mutableStateOf(AccentMode.restore(prefs.getString("accentMode", null)))
        private set
    var accentHue by mutableIntStateOf(prefs.getInt("accentHue", 200).coerceIn(AccentTone.hues))
        private set
    val systemAccent: Color? = if (android.os.Build.VERSION.SDK_INT < 31) null else runCatching {
        AccentTone.legible(Color(context.getColor(android.R.color.system_accent1_200)))
    }.getOrNull()
    val accentColor: Color get() = when (accentMode) {
        AccentMode.Preset -> accent.color
        AccentMode.System -> systemAccent ?: accent.color
        AccentMode.Custom -> AccentTone.custom(accentHue)
    }
    val accentLabel: String get() = when (accentMode) {
        AccentMode.Preset -> accent.label
        AccentMode.System -> if (systemAccent == null) accent.label else "Del sistema"
        AccentMode.Custom -> "Propio"
    }
    fun accentFrom(mode: AccentMode) {
        accentMode = mode
        prefs.edit { putString("accentMode", mode.token) }
    }
    fun customAccent(hue: Int) {
        accentHue = hue.coerceIn(AccentTone.hues)
        prefs.edit { putInt("accentHue", accentHue) }
        accentFrom(AccentMode.Custom)
    }
    var revision by mutableIntStateOf(0)
        private set
    var blur by mutableIntStateOf(prefs.getInt("blur",12).coerceIn(0,32))
        private set
    var shade by mutableIntStateOf(prefs.getInt("shade",66).coerceIn(34,94))
        private set
    var glassLevel by mutableIntStateOf(prefs.getInt("glassLevel",2).coerceIn(0,3))
        private set
    var pattern by mutableIntStateOf(prefs.getInt("pattern",0).coerceIn(0,2))
        private set
    var pinned by mutableStateOf(prefs.getStringSet("pinned", emptySet()).orEmpty().toSet())
        private set
    var glassTone by mutableStateOf(GlassTone.of(prefs.getInt("glassTone", GlassTone.Medium.ordinal)))
        private set
    fun tone(value: GlassTone) {
        glassTone = value
        prefs.edit { putInt("glassTone", value.ordinal) }
    }
    fun glass(v:Int) { glassLevel=v.coerceIn(0,3); prefs.edit { putInt("glassLevel",glassLevel) } }
    fun selectAccent(value:StudioAccent) {
        accent=value
        prefs.edit { putString("controlAccent",value.name) }
        accentFrom(AccentMode.Preset)
    }
    fun design(v:Int) { pattern=v.coerceIn(0,2); prefs.edit { putInt("pattern",pattern) } }
    fun pin(id:String) {
        pinned=if (id in pinned) pinned-id else pinned+id
        prefs.edit { putStringSet("pinned",pinned) }
    }
    var performanceMonitor by mutableStateOf(prefs.getBoolean("performanceMonitor", false))
        private set
    fun replacePinned(ids: Set<String>) {
        pinned = ids
        prefs.edit { putStringSet("pinned", ids) }
    }
    fun showPerformanceMonitor(show: Boolean) {
        performanceMonitor = show
        prefs.edit { putBoolean("performanceMonitor", show) }
    }
    var mobileSource by mutableIntStateOf(MobilePhoto.source(
        prefs.getInt("mobileSource", -1), prefs.getBoolean("mobileBackground", false)
    ))
        private set
    val androidWallpaper: Boolean get() = mobileSource == MobilePhoto.ANDROID
    val mobileBackground: Boolean get() = mobileSource == MobilePhoto.LINKED
    var mobileRevision by mutableIntStateOf(0)
        private set
    var mobileBlur by mutableIntStateOf(MobilePhoto.blur(prefs.getInt("mobileBlur", 0)))
        private set
    var mobileShade by mutableIntStateOf(MobilePhoto.shade(prefs.getInt("mobileShade", 24)))
        private set
    fun useMobileBackground(use: Boolean) {
        if (use || mobileBackground) mobileWallpaper(if (use) MobilePhoto.LINKED else MobilePhoto.BLACK)
    }
    fun mobileWallpaper(source: Int) {
        val next = MobilePhoto.source(source, false)
        if (next == mobileSource) return
        mobileSource = next
        prefs.edit { putInt("mobileSource", next).putBoolean("mobileBackground", mobileBackground) }
    }
    fun mobileSoftness(value: Int) {
        val next = MobilePhoto.blur(value)
        if (next == mobileBlur) return
        mobileBlur = next
        prefs.edit { putInt("mobileBlur", next) }
    }
    fun mobileDim(value: Int) {
        val next = MobilePhoto.shade(value)
        if (next == mobileShade) return
        mobileShade = next
        prefs.edit { putInt("mobileShade", next) }
    }
    var motion by mutableStateOf(prefs.getBoolean("motion",false))
        private set
    private val legacyLines = prefs.getBoolean("lines", false)
    private val crtOverrides = mutableStateMapOf<String, Boolean>().apply {
        for ((key, value) in prefs.all) {
            if (value is Boolean && key.startsWith(CRT_THEME)) put(key.removePrefix(CRT_THEME), value)
        }
    }
    var crtStrength by mutableIntStateOf(readCrtLevel("crtStrength"))
        private set
    var crtSpeed by mutableIntStateOf(readCrtLevel("crtSpeed"))
        private set

    private fun readCrtLevel(key: String) =
        prefs.getInt(key, CrtSettings.DEFAULT_LEVEL).coerceIn(CrtSettings.levels)

    fun crtEnabled(themeId: String) = CrtSettings.enabled(themeId, legacyLines, crtOverrides[themeId])

    fun enableCrt(themeId: String, enabled: Boolean) {
        if (enabled == crtEnabled(themeId)) return
        crtOverrides[themeId] = enabled
        prefs.edit { putBoolean(CRT_THEME + themeId, enabled) }
    }

    fun crtChoices(): Map<String, Boolean> = crtOverrides.toMap()

    fun replaceCrt(choices: Map<String, Boolean>) {
        prefs.edit {
            for (id in crtOverrides.keys) remove(CRT_THEME + id)
            for ((id, on) in choices) putBoolean(CRT_THEME + id, on)
        }
        crtOverrides.clear()
        crtOverrides.putAll(choices)
    }

    fun adjustCrtStrength(value: Int) {
        val next = value.coerceIn(CrtSettings.levels)
        if (next == crtStrength) return
        crtStrength = next
        prefs.edit { putInt("crtStrength", next) }
    }

    fun adjustCrtSpeed(value: Int) {
        val next = value.coerceIn(CrtSettings.levels)
        if (next == crtSpeed) return
        crtSpeed = next
        prefs.edit { putInt("crtSpeed", next) }
    }

    var slots by mutableStateOf(TerminalThemes.slots.map { t ->
        fun color(key:String, fallback: Color) = Color(prefs.getInt(t.id+key,fallback.toArgb()))
        TerminalThemes.studio(t.id,prefs.getString(t.id+"title",t.displayName) ?: t.displayName,
            color("bg",t.background),color("ink",t.foreground),color("accent",t.prompt),color("sky",t.palette[4]))
    })
        private set

    fun resolve(id:String) = slots.find { it.id==id } ?: TerminalThemes.byId(id)
    fun save(t:TerminalTheme) {
        prefs.edit { putString(t.id+"title",t.displayName).putInt(t.id+"ink",t.foreground.toArgb())
            .putInt(t.id+"bg",t.background.toArgb()).putInt(t.id+"accent",t.prompt.toArgb())
            .putInt(t.id+"sky",t.palette[4].toArgb()) }
        slots=slots.map { if(it.id==t.id) t else it }
    }
    fun background(v:Int) { source=v; prefs.edit { putInt("source",v) } }
    fun softness(v:Int) { blur=v; prefs.edit { putInt("blur",v) } }
    fun dim(v:Int) { shade=v; prefs.edit { putInt("shade",v) } }
    fun animate(v:Boolean) { motion=v; prefs.edit { putBoolean("motion",v) } }

    // The system picker grants access to one URI. Decode and re-encode only its
    // pixels. No original file, URI, EXIF data or persistent permission is saved.
    private suspend fun writePhoto(uri:Uri, destination:AtomicFile):Boolean {
        if (uri.scheme!="content") return false
        return withContext(Dispatchers.IO) {
            synchronized(photoLock) {
                try {
                    val bytes=context.contentResolver.openInputStream(uri)!!.use { input ->
                        // Avoid duplicating a potentially 16 MiB byte array for ImageDecoder.
                        val out=object : java.io.ByteArrayOutputStream(32768) {
                            fun data(): ByteBuffer = ByteBuffer.wrap(buf, 0, count)
                        }
                        val buf=ByteArray(32768)
                        while (true) {
                            ensureActive()
                            val n=input.read(buf)
                            if(n<0) break
                            require(n>0 && out.size()+n<=16*1024*1024)
                            out.write(buf,0,n)
                        }
                        out.data()
                    }
                    val image=ImageDecoder.decodeBitmap(ImageDecoder.createSource(bytes)) { d,info,_ ->
                        val w=info.size.width
                        val h=info.size.height
                        require(w in 1..16384 && h in 1..16384 && w.toLong()*h<=64000000L)
                        require(info.mimeType in setOf("image/jpeg","image/png","image/webp","image/heif","image/avif"))
                        val scale=minOf(1f,1920f/max(w,h))
                        d.setTargetSize(max(1,(w*scale).roundToInt()),max(1,(h*scale).roundToInt()))
                        d.allocator=ImageDecoder.ALLOCATOR_SOFTWARE
                    }
                    try {
                        ensureActive()
                        val stream=destination.startWrite()
                        try {
                            check(image.compress(Bitmap.CompressFormat.JPEG,90,stream))
                            ensureActive()
                            destination.finishWrite(stream)
                        } catch(t:Throwable) { destination.failWrite(stream); throw t }
                    } finally { image.recycle() }
                    if (destination === mobileFile) mobileCache.clear()
                    true
                } catch (e:kotlinx.coroutines.CancellationException) { throw e }
                catch (_:Exception) { false } catch (_:OutOfMemoryError) { false }
            }
        }
    }
    suspend fun importPhoto(uri:Uri):Boolean {
        val ok = writePhoto(uri, file)
        if(ok) { revision++; background(2) }
        return ok
    }
    suspend fun importMobilePhoto(uri: Uri): Boolean {
        if (!writePhoto(uri, mobileFile)) return false
        mobileRevision++
        mobileWallpaper(MobilePhoto.OWN)
        return true
    }
    val profiles = ProfileStore(context)

    suspend fun hasPhoto() = withContext(Dispatchers.IO) { synchronized(photoLock) { file.baseFile.isFile } }
    suspend fun hasMobilePhoto() = withContext(Dispatchers.IO) { synchronized(photoLock) { mobileFile.baseFile.isFile } }

    suspend fun remove() {
        withContext(Dispatchers.IO) { synchronized(photoLock) { file.delete() } }
        revision++
        if(source==2) background(0)
    }
    suspend fun removeMobilePhoto() {
        withContext(Dispatchers.IO) {
            synchronized(photoLock) { mobileFile.delete(); mobileCache.clear() }
        }
        mobileRevision++
        if (mobileSource == MobilePhoto.OWN) mobileWallpaper(MobilePhoto.BLACK)
    }
    private fun decodePhoto(source: AtomicFile): ImageBitmap? =
        runCatching { source.openRead().use { BitmapFactory.decodeStream(it)?.asImageBitmap() } }.getOrNull()
    suspend fun readPhoto():ImageBitmap? = withContext(Dispatchers.IO) {
        synchronized(photoLock) { decodePhoto(file) }
    }
    suspend fun readMobilePhoto(): ImageBitmap? = withContext(Dispatchers.IO) {
        synchronized(photoLock) {
            mobileCache.get() ?: decodePhoto(mobileFile)?.also { mobileCache = WeakReference(it) }
        }
    }
}

@Composable
internal fun Studio.image():ImageBitmap? {
    val result by produceState<ImageBitmap?>(null,revision,source) {
        value=if(source==2) readPhoto() else null
    }
    return result
}

@Composable
internal fun StudioBackground(studio:Studio, theme:TerminalTheme, image:ImageBitmap?, tick:Int, animate:Boolean) {
    // Solid themes use the existing terminal surface, with no background layer or clock.
    val source=studio.source
    if(source==0) return
    val drift=remember { Animatable(0f) }
    val motion=animate && studio.motion
    // A single short transition after submitting a command. No idle animation loop.
    LaunchedEffect(motion,if(motion) tick else 0) {
        if(motion) {
            drift.snapTo(1f)
            drift.animateTo(0f,tween(680))
        } else drift.snapTo(0f)
    }
    val blur=studio.blur
    val legacy=android.os.Build.VERSION.SDK_INT<31
    Box(Modifier.fillMaxSize().clipToBounds()) {
        val full=Modifier.fillMaxSize()
        val layer=if(!motion) full else full.graphicsLayer {
            val zoom=1f+drift.value*.047f
            scaleX=zoom; scaleY=zoom
        }
        if(source==3) {
            // Cache the brushes across frames, including a command's brief zoom.
            val accent=studio.accentColor
            val light=(100f-studio.shade)/34f
            val base=lerp(theme.background,Color(0xff060c16),.78f)
            val secondary=lerp(Color(0xff7185ff),theme.palette[4],.25f)
            Spacer(layer.drawWithCache {
                val radius=(size.minDimension*.65f+size.maxDimension*.22f).coerceAtLeast(1f)
                val wash=Brush.verticalGradient(listOf(lerp(base,accent,.045f),base,lerp(base,secondary,.045f)))
                val upper=Brush.radialGradient(listOf(accent.copy(alpha=.18f*light),accent.copy(alpha=0f)),
                    Offset(size.width*.88f,size.height*.06f),radius)
                val lower=Brush.radialGradient(listOf(secondary.copy(alpha=.19f*light),secondary.copy(alpha=0f)),
                    Offset(size.width*.08f,size.height*.86f),radius*1.1f)
                onDrawBehind { drawRect(wash); drawRect(upper); drawRect(lower) }
            })
        } else if(source==2 && image!=null) {
            val preview=remember(image,blur,legacy) {
                if(!legacy || blur==0) image else Bitmap.createScaledBitmap(image.asAndroidBitmap(),
                    max(1,image.width/(blur*2)),max(1,image.height/(blur*2)),true).asImageBitmap()
            }
            Image(preview,null,if(blur==0 || legacy) layer else layer.blur(blur.dp),contentScale=ContentScale.Crop)
        } else if(source==1) {
            val design=studio.pattern
            Canvas(layer) {
                if(design==1) {
                    drawRect(Brush.linearGradient(listOf(theme.background,theme.palette[4],theme.background,theme.prompt),
                        Offset(0f,size.height*.12f),Offset(size.width,size.height)))
                    return@Canvas
                }
                if(design==2) {
                    val center=Offset(size.width*.72f,size.height*.37f)
                    drawRect(Brush.radialGradient(listOf(theme.background,theme.background,theme.prompt,theme.palette[4],theme.background),
                        center,size.minDimension*.82f))
                    return@Canvas
                }
                val r=size.maxDimension*(.59f+blur*.012f)
                drawRect(Brush.radialGradient(listOf(theme.prompt,Color.Transparent),Offset(size.width*.85f,size.height*.12f),r))
                drawRect(Brush.radialGradient(listOf(theme.palette[4],Color.Transparent),Offset(size.width*.02f,size.height*.84f),r))
            }
        }
        if(source==1 || source==2) Canvas(Modifier.fillMaxSize()) { drawRect(theme.background,alpha=studio.shade/100f) }
    }
}

// Apply a hardware effect to the background layer alone. No readback of text,
// clipboard, photos or screens. The opaque material also works before API 31.
internal fun Modifier.frost(level:Int):Modifier =
    if(level<=0 || android.os.Build.VERSION.SDK_INT<31) this
    else blur(when (level) { 1 -> 10; 2 -> 20; else -> 32 }.dp)
