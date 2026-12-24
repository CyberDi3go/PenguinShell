// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.settings

import org.nivoshell.penguinshell.ui.LauncherBackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import org.nivoshell.penguinshell.ui.LocalAnimationsEnabled
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.CornerRadius
import org.nivoshell.penguinshell.core.AppMatcher
import org.nivoshell.penguinshell.core.AppKey
import org.nivoshell.penguinshell.core.HomeGesture
import org.nivoshell.penguinshell.core.NameRules
import org.nivoshell.penguinshell.data.ConfigSchema
import org.nivoshell.penguinshell.data.SettingsStoreImpl
import org.nivoshell.penguinshell.ui.palette.*
import org.nivoshell.penguinshell.ui.Screen
import org.nivoshell.penguinshell.ui.AppDependencies
import org.nivoshell.penguinshell.ui.linux.LinuxStatusSummary
import org.nivoshell.penguinshell.ui.terminal.PrivateIme
import org.nivoshell.penguinshell.ui.terminal.PromptInput
import org.nivoshell.penguinshell.ui.terminal.keypadEnter
import org.nivoshell.penguinshell.ui.terminal.resolvePromptColor
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.nivoshell.penguinshell.BuildConfig
import org.nivoshell.penguinshell.api.TerminalSettings
import org.nivoshell.penguinshell.ui.TerminalViewModel
import org.nivoshell.penguinshell.ui.theme.*

private val snow=Color(0xfff3f5ff)
private val mist=Color(0xffbbc7dc)
private val glass=Color(0xb0152031)
internal val LocalTint=staticCompositionLocalOf { StudioAccent.Mint.color }
private val mint:Color @Composable get()=LocalTint.current
private val night=Color(0xff080e19)
private val stroke=Color.White.copy(alpha=.13f)

// Blur is applied once to the terminal behind the panel by TerminalApp.
// The cards share these brushes and do not render or blur offscreen layers.
private val paneFill=Brush.linearGradient(listOf(Color(0xc0233042),Color(0xaf142031),Color(0xcf101928)))
private val rim=Brush.linearGradient(listOf(Color(0x43ffffff),Color(0x10ffffff),Color(0x20ffffff)))
private val paneShape=RoundedCornerShape(23.dp)
private fun Modifier.hand(enabled: Boolean=true) = if (enabled) pointerHoverIcon(PointerIcon.Hand) else this
private fun Modifier.pane()=clip(paneShape).background(paneFill).border(1.dp,rim,paneShape)

@Composable
internal fun Type(text:String,size:Int=15,color:Color=snow,weight:FontWeight=FontWeight.Normal,
                 modifier:Modifier=Modifier,mono:Boolean=false) {
    BasicText(text,modifier,style=TextStyle(color=color,fontSize=size.sp,lineHeight=(size+5).sp,
        fontWeight=weight,fontFamily=if(mono) FontFamily.Monospace else FontFamily.SansSerif))
}

@Composable
internal fun Glass(section: StudioSection? = null, content:@Composable ColumnScope.()->Unit) {
    Column(Modifier.fillMaxWidth().pane().studioAnchor(section, paneShape).padding(16.dp),
        verticalArrangement=Arrangement.spacedBy(12.dp),content=content)
}

@Composable
internal fun Chip(title:String,primary:Boolean=false,modifier:Modifier=Modifier,enabled:Boolean=true,click:()->Unit) {
    // Primary actions are buttons, never a permanent "selected" state for TalkBack.
    val shape=RoundedCornerShape(16.dp)
    val color=when { !enabled -> mist.copy(alpha=.58f); primary -> night; else -> snow }
    val fill=when { !enabled -> Color.White.copy(alpha=.04f); primary -> mint; else -> Color.White.copy(alpha=.08f) }
    Box(modifier.clip(shape).background(fill)
        .studioFocus(shape, if (primary) night else mint)
        .hand(enabled).clickable(enabled=enabled,role=Role.Button,onClick=click).heightIn(min=48.dp).padding(horizontal=13.dp,vertical=8.dp),
        contentAlignment=Alignment.Center) {
        BasicText(title,style=TextStyle(color=color,fontSize=14.sp,lineHeight=19.sp,
            fontWeight=FontWeight.SemiBold,textAlign=TextAlign.Center))
    }
}

@Composable
internal fun SectionTitle(title: String) {
    Type(title,18,snow,FontWeight.SemiBold,Modifier.semantics { heading() })
}

@Composable
internal fun Segments(labels:List<String>,selection:Int,pick:(Int)->Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val longest=labels.maxOf {it.length}
        val cellWidth=(21f + 7.6f*longest*LocalDensity.current.fontScale).dp
        val count=when {
            maxWidth>=cellWidth*labels.size -> labels.size
            labels.size==4 && maxWidth>=cellWidth*2 -> 2
            else -> 1
        }
        Column(Modifier.fillMaxWidth().selectableGroup().background(night,RoundedCornerShape(19.dp)).padding(4.dp),
            verticalArrangement=Arrangement.spacedBy(4.dp)) {
            labels.chunked(count).forEachIndexed { row,group ->
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(5.dp)) {
                    group.forEachIndexed { col,title ->
                        val index=row*count+col
                        val chosen=index==selection
                        Box(Modifier.weight(1f).clip(RoundedCornerShape(15.dp))
                            .background(if(chosen) mint.copy(alpha=.17f) else Color.Transparent)
                            .studioFocus(RoundedCornerShape(15.dp)).hand().selectable(chosen,role=Role.RadioButton) { pick(index) }
                            .heightIn(min=48.dp).padding(horizontal=5.dp,vertical=6.dp),
                            contentAlignment=Alignment.Center) {
                            BasicText(title,style=TextStyle(color=if(chosen) mint else mist,fontSize=14.sp,
                                lineHeight=19.sp,fontWeight=if(chosen) FontWeight.Bold else FontWeight.Medium,
                                textAlign=TextAlign.Center))
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun Toggle(title:String,on:Boolean,change:(Boolean)->Unit) {
    val accent = mint
    val position = animateFloatAsState(
        targetValue = if (on) 1f else 0f,
        animationSpec = if (LocalAnimationsEnabled.current) tween(150) else snap(),
        label = "Interruptor"
    )
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).studioFocus(RoundedCornerShape(12.dp)).hand()
        .toggleable(value = on, role = Role.Switch, onValueChange = change)
        .heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        Type(title,15,snow,FontWeight.Medium,Modifier.weight(1f).padding(end=12.dp))
        Canvas(Modifier.size(46.dp,28.dp)) {
            val radius = size.height / 2
            val progress = position.value
            drawRoundRect(lerp(Color(0xff44506a), accent, progress), cornerRadius = CornerRadius(radius))
            val track = size.width - size.height
            val x = radius + track * if (layoutDirection == LayoutDirection.Rtl) 1f-progress else progress
            drawCircle(lerp(snow, night, progress), radius - 3.dp.toPx(), Offset(x, radius))
        }
    }
}

@Composable
internal fun Step(title:String,value:Int,unit:String,range:IntRange,step:Int=1,change:(Int)->Unit) {
    val label="$value$unit"
    val longest=maxOf(range.first.toString().length, range.last.toString().length)+unit.length
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        // Keep the tap targets and the width of the value stable as its digit count changes.
        val scale=LocalDensity.current.fontScale
        val labelWidth=(longest*9f*scale+12f).dp
        val valueAbove = maxWidth < labelWidth + 96.dp
        val stack = valueAbove || maxWidth < labelWidth + 104.dp + (title.length * 7f * scale).dp
        @Composable
        fun Controls() {
            Row(Modifier.background(night,RoundedCornerShape(16.dp)),
                verticalAlignment=Alignment.CenterVertically) {
                @Composable
                fun Adjust(increase: Boolean) {
                    val enabled=if(increase) value<range.last else value>range.first
                    val ink=if(enabled) mint else mist.copy(alpha=.35f)
                    Canvas(Modifier.size(48.dp).clip(RoundedCornerShape(16.dp))
                        .semantics { contentDescription=if(increase) "Aumentar $title" else "Reducir $title" }
                        .studioFocus(RoundedCornerShape(16.dp)).hand(enabled).clickable(enabled=enabled,role=Role.Button) {
                            change((if(increase) value+step else value-step).coerceIn(range))
                        }) {
                        val half=7.dp.toPx()
                        val dx=Offset(half,0f)
                        val dy=Offset(0f,half)
                        drawLine(ink,center-dx,center+dx,2.dp.toPx(),StrokeCap.Round)
                        if(increase) drawLine(ink,center-dy,center+dy,2.dp.toPx(),StrokeCap.Round)
                    }
                }
                Adjust(false)
                if (!valueAbove) BasicText(label,Modifier.width(labelWidth).padding(vertical=4.dp)
                    .semantics { liveRegion=LiveRegionMode.Polite },
                    style=TextStyle(color=snow,fontWeight=FontWeight.SemiBold,fontSize=14.sp,
                        lineHeight=19.sp,textAlign=TextAlign.Center))
                Adjust(true)
            }
        }
        if(stack) Column(verticalArrangement=Arrangement.spacedBy(6.dp)) {
            Type(title,15,snow,FontWeight.Medium)
            if (valueAbove) Type(label, 15, mint, FontWeight.SemiBold,
                Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            Controls()
        } else Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
            Type(title,15,snow,FontWeight.Medium,Modifier.weight(1f).padding(end=8.dp))
            Controls()
        }
    }
}

@Composable
private fun Themes(options:List<TerminalTheme>,current:String,select:(TerminalTheme)->Unit) {
    val width=(136f*LocalDensity.current.fontScale.coerceIn(1f,1.65f)).dp
    val initial = options.indexOfFirst { it.id == current }.coerceAtLeast(0)
    val list = rememberLazyListState(initialFirstVisibleItemIndex = initial)
    LazyRow(Modifier.selectableGroup(), state = list, horizontalArrangement=Arrangement.spacedBy(10.dp)) {
        items(options,key={it.id}) { t ->
            val shape=RoundedCornerShape(19.dp)
            val chosen=current==t.id
            Column(Modifier.width(width).clip(shape).background(t.background)
                .border(if(chosen) 2.dp else 1.dp,if(chosen) mint else stroke,shape)
                .studioFocus(shape, t.foreground).hand().selectable(chosen,role=Role.RadioButton){select(t)}
                .padding(14.dp),verticalArrangement=Arrangement.spacedBy(7.dp)) {
                Row(Modifier.fillMaxWidth().clearAndSetSemantics { },verticalAlignment=Alignment.CenterVertically) {
                    Type("❯_",19,t.prompt,FontWeight.Bold,mono=true)
                    Spacer(Modifier.weight(1f))
                    if(chosen) CheckMark(t.prompt)
                }
                Type(t.displayName,14,t.foreground,FontWeight.SemiBold)
                Row(horizontalArrangement=Arrangement.spacedBy(4.dp)) {
                    for(i in listOf(14,4,5,3,1)) Box(Modifier.size(13.dp).background(t.palette[i],CircleShape))
                }
            }
        }
    }
}

@Composable
internal fun CheckMark(color: Color) {
    Canvas(Modifier.size(18.dp)) {
        val u=size.width/18
        drawLine(color,Offset(3*u,9*u),Offset(7*u,13*u),2.3f*u,StrokeCap.Round)
        drawLine(color,Offset(7*u,13*u),Offset(15*u,5*u),2.3f*u,StrokeCap.Round)
    }
}

@Composable
private fun Swatches(label:String,options:List<Color>,value:Color,change:(Color)->Unit) {
    Type(label,14,mist)
    val colors=remember(options) { options.distinctBy { it.toArgb() } }
    LazyRow(Modifier.fillMaxWidth().selectableGroup()) {
        items(colors,key={ it.toArgb() }) { c ->
            val chosen=c==value
            Box(Modifier.size(48.dp).semantics{
                contentDescription=label+" #"+Integer.toHexString(c.toArgb()).takeLast(6)
            }.clip(CircleShape).studioFocus(CircleShape).hand().selectable(chosen,role=Role.RadioButton){change(c)}.padding(4.dp)
                .border(if(chosen) 2.dp else 1.dp,if(chosen) mint else stroke,CircleShape)
                .padding(4.dp).background(c,CircleShape), contentAlignment = Alignment.Center) {
                if (chosen) CheckMark(if (c.luminance() > .35f) night else snow)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Editor(studio:Studio,select:(TerminalTheme)->Unit) {
    var slot by remember { mutableIntStateOf(0) }
    Segments(listOf("01","02","03"),slot) {slot=it}
    val original=studio.slots[slot]
    var title by remember(original) { mutableStateOf(original.displayName) }
    var bg by remember(original) { mutableStateOf(original.background) }
    var ink by remember(original) { mutableStateOf(original.foreground) }
    var accent by remember(original) { mutableStateOf(original.prompt) }
    var sky by remember(original) { mutableStateOf(original.palette[4]) }
    val colors = remember { TerminalThemes.editions + TerminalThemes.collections }
    val shades = remember { colors.map { it.prompt } + listOf(Color.White, Color(0xffffcc33), Color(0xff33ff33)) }
    Type("Nombre del tema", 14, mist)
    SettingField("Nombre del tema",title) { title=it.filter { c -> c.isLetterOrDigit() || c in " -_" }.take(18) }
    FlowRow(Modifier.fillMaxWidth().background(bg,RoundedCornerShape(12.dp)).padding(16.dp),
        horizontalArrangement=Arrangement.spacedBy(8.dp)) {
        Type("~ ❯",15,accent,mono=true)
        Type("cd",15,ink,mono=true)
        Type("Documentos",15,sky,mono=true)
    }
    Swatches("Fondo",listOf(Color.Black)+colors.map{it.background},bg) {bg=it}
    Swatches("Texto",colors.map{it.foreground}+Color.White,ink) {ink=it}
    Swatches("Cursor y prompt",shades,accent) {accent=it}
    Swatches("Directorios",colors.map{it.palette[4]}+shades,sky) {sky=it}
    Chip("Guardar y aplicar",true,Modifier.fillMaxWidth()) {
        val theme=TerminalThemes.studio(original.id,title.trim().ifEmpty{"Personal "+(slot+1)},bg,ink,accent,sky)
        studio.save(theme)
        select(theme)
    }
}

@Composable
private fun AccentPicker(studio:Studio) {
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
        Type("Color de acento",15,snow,FontWeight.Medium,Modifier.weight(1f))
        Type(studio.accentLabel,14,mint,FontWeight.SemiBold)
    }
    BoxWithConstraints(Modifier.fillMaxWidth().selectableGroup()) {
        val columns=when { maxWidth>=288.dp -> 6; maxWidth>=144.dp -> 3; else -> 2 }
        Column {
            StudioAccent.entries.chunked(columns).forEach { group ->
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceEvenly) {
                    group.forEach { option ->
                        val chosen=studio.accentMode==AccentMode.Preset && studio.accent==option
                        Box(Modifier.size(48.dp).clip(CircleShape)
                            .semantics{contentDescription=option.label}
                            .studioFocus(CircleShape).hand().selectable(chosen,role=Role.RadioButton){studio.selectAccent(option)}
                            .padding(3.dp).border(if(chosen) 2.dp else 1.dp,if(chosen) option.color else stroke,CircleShape)
                            .padding(5.dp).background(option.color,CircleShape),contentAlignment=Alignment.Center) {
                            if(chosen) CheckMark(night)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AccentSources(studio: Studio) {
    val modes = if (studio.systemAccent == null) listOf(AccentMode.Preset, AccentMode.Custom) else AccentMode.entries
    val names = mapOf(AccentMode.Preset to "Muestras", AccentMode.System to "Sistema", AccentMode.Custom to "Propio")
    Segments(modes.map(names::getValue), modes.indexOf(studio.accentMode).coerceAtLeast(0)) { studio.accentFrom(modes[it]) }
    when (studio.accentMode) {
        AccentMode.Preset -> Unit
        AccentMode.System -> Type("Sigue los colores que Android saca de tu fondo de pantalla.", 13, mist)
        AccentMode.Custom -> {
            var draft by remember(studio.accentHue) { mutableStateOf<Int?>(null) }
            val hue = draft ?: studio.accentHue
            Spacer(Modifier.fillMaxWidth().padding(horizontal = 24.dp).height(12.dp)
                .background(Brush.horizontalGradient((0..6).map { AccentTone.custom((it * 60).coerceAtMost(359)) }), CircleShape))
            CompositionLocalProvider(LocalTint provides AccentTone.custom(hue)) {
                MobileSlider("Tono del acento", hue, "°", AccentTone.hues, draft, { draft = it }, save = studio::customAccent)
            }
            Type("Mueve el control para elegir el tono. El brillo se ajusta solo para que los textos se lean.", 13, mist)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BackgroundPage(studio:Studio,theme:TerminalTheme,settings:TerminalSettings,vm:TerminalViewModel) {
    val scope=rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf(false) }
    val photo by produceState(false,studio.revision) { value=studio.hasPhoto() }
    val picker=rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if(uri!=null) scope.launch {
            busy=true
            error=!studio.importPhoto(uri)
            busy=false
        }
    }
    Glass(StudioSection.Menus) {
        SectionTitle(if (BuildConfig.FLAVOR == "full") "Menús y barra de Xfce" else "Menús")
        AccentPicker(studio)
        AccentSources(studio)
        if(android.os.Build.VERSION.SDK_INT>=31) {
            Step("Desenfoque",studio.glassLevel,"",0..3,1,studio::glass)
        }
        Toggle("Animaciones",settings.anim) { on -> vm.updateSettings { it.copy(anim=on) } }
    }
    CrtOptions(studio, theme)
    Glass(StudioSection.Background) {
        SectionTitle("Fondo de terminal")
        val sources=listOf(0,3,1,2)
        Segments(listOf("Liso","Aurora","Luz","Foto"),sources.indexOf(studio.source)) { index ->
            val source=sources[index]
            if(!busy && source==2) {
                try { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
                catch (_:android.content.ActivityNotFoundException) {error=true}
            } else if(!busy) { error=false; studio.background(source) }
        }
        if(busy || error || studio.source==2) Type(when {
            busy -> "Preparando imagen…"
            error -> "No se pudo leer la imagen. Prueba con un JPEG o PNG de hasta 16 MiB."
            else -> "La foto se guarda en el móvil, sin los metadatos del original."
        },13,if(error) Color(0xffffb3ac) else mist)
        if(studio.source==1) Segments(listOf("Bruma","Prisma","Halo"),studio.pattern,studio::design)
        if(studio.source!=0) {
            if(studio.source==2 || (studio.source==1 && studio.pattern==0)) Step(if(studio.source==2) "Desenfoque de la foto" else "Radio de luz",studio.blur,"",0..32,4,studio::softness)
            Step("Oscuridad",studio.shade,"%",34..94,4,studio::dim)
            if(settings.anim) Toggle("Movimiento al ejecutar",studio.motion,studio::animate)
        }
        if(!busy && photo) {
            if(studio.source!=2) Chip("Usar foto guardada") {studio.background(2)}
            var confirm by remember {mutableStateOf(false)}
            if(!confirm) Chip("Eliminar foto guardada…"){confirm=true}
            else {
                Type("Se eliminará la copia privada de la foto.",14,mist)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Chip("Cancelar") { confirm = false }
                    Chip("Eliminar") { scope.launch { studio.remove() } }
                }
            }
        }
    }
}

@Composable
private fun CrtOptions(studio: Studio, theme: TerminalTheme) {
    val enabled = studio.crtEnabled(theme.id)
    Glass(StudioSection.Crt) {
        SectionTitle("Monitor CRT")
        Toggle("Líneas CRT", enabled) { studio.enableCrt(theme.id, it) }
        Type("La activación se guarda por tema.", 13, mist)
        if (enabled) {
            CrtPreview(studio.crtStrength, studio.crtSpeed, theme)
            Step("Intensidad", studio.crtStrength, "", CrtSettings.levels, change = studio::adjustCrtStrength)
            Step("Velocidad", studio.crtSpeed, "", CrtSettings.levels, change = studio::adjustCrtSpeed)
            Type("El barrido se pausa con el ahorro de batería o al desactivar las animaciones.", 13, mist)
        }
    }
}

@Composable
private fun Mark(section:StudioPage) {
    val accent=mint
    val shape=RoundedCornerShape(14.dp)
    Canvas(Modifier.size(40.dp).background(accent.copy(alpha=.115f),shape)
        .border(1.dp,accent.copy(alpha=.14f),shape).padding(10.dp)) {
        val u=size.width/24f
        val pen=Stroke(width=u*1.9f,cap=StrokeCap.Round,join=StrokeJoin.Round)
        fun line(x:Int,y:Int,r:Int,b:Int)=drawLine(accent,Offset(u*x,u*y),Offset(u*r,u*b),pen.width,StrokeCap.Round)
        fun rect(x:Int,y:Int,w:Int,h:Int)=drawRoundRect(accent,Offset(u*x,u*y),Size(u*w,u*h),CornerRadius(2*u),pen)
        when(section) {
            StudioPage.Mobile -> {
                drawCircle(accent, 4.5f*u, Offset(7*u, 15*u), style = pen)
                drawCircle(accent, 3.5f*u, Offset(16.5f*u, 6.5f*u), style = pen)
                drawCircle(accent, 2.5f*u, Offset(18.5f*u, 18*u))
            }
            StudioPage.Documents -> {
                rect(2, 7, 20, 13)
                line(3, 7, 3, 4); line(3, 4, 10, 4); line(10, 4, 13, 7)
                line(8, 14, 11, 17); line(11, 17, 16, 11)
            }
            StudioPage.Apps -> for(y in listOf(2,14)) for(x in listOf(2,14)) rect(x,y,8,8)
            StudioPage.Look -> {
                drawCircle(accent,6*u,Offset(8*u,9*u),style=pen)
                drawCircle(accent,6*u,Offset(16*u,9*u),style=pen)
                drawCircle(accent,6*u,Offset(12*u,16*u),style=pen)
            }
            StudioPage.Wall -> {
                rect(2,3,20,18)
                line(3,18,9,12); line(9,12,13,16); line(13,16,18,11); line(18,11,22,15)
                drawCircle(accent,1.8f*u,Offset(8*u,8*u))
            }
            StudioPage.Type -> { line(3,5,10,12); line(10,12,3,19); line(12,19,21,19) }
            StudioPage.Linux -> { rect(2,3,20,14); line(12,17,12,21); line(8,21,16,21) }
            StudioPage.Profiles -> {
                rect(2, 7, 15, 14)
                line(7, 3, 20, 3); line(22, 5, 22, 16)
                line(6, 14, 9, 17); line(9, 17, 13, 11)
            }
            StudioPage.Home -> { line(15,4,7,12); line(7,12,15,20) }
        }
    }
}

@Composable
internal fun SettingField(
    label: String, value: String, next: Boolean = false, invalid: Boolean = false, change: (String) -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val shape=RoundedCornerShape(14.dp)
    PrivateIme {
        BasicTextField(value, change,
            Modifier.fillMaxWidth().onFocusChanged { focused=it.isFocused }
                .background(night,shape)
                .border(1.dp, if (invalid) Color(0xffffb3ac) else if (focused) mint else stroke, shape)
                .heightIn(min=48.dp).padding(15.dp).semantics {
                    contentDescription = label
                    if (invalid) this.error("Revisa el campo $label")
                },
            singleLine=true,cursorBrush=SolidColor(mint),textStyle=TextStyle(color=snow,fontSize=16.sp),
            keyboardOptions = KeyboardOptions(
                autoCorrectEnabled = false, imeAction = if (next) ImeAction.Next else ImeAction.Done
            ))
    }
}

@Composable
private fun SearchField(
    value: String,
    hint: String,
    requester: FocusRequester,
    compact: Boolean,
    onSubmit: () -> Unit,
    edit: (String) -> Unit
) {
    val shape = RoundedCornerShape(18.dp)
    var focused by remember { mutableStateOf(false) }
    val outline = if (focused) mint.copy(alpha = .82f) else stroke
    val icon = if (focused) mint else mist
    Row(Modifier.fillMaxWidth().clip(shape).background(night.copy(alpha = .68f))
        .border(if (focused) 2.dp else 1.dp, outline, shape)
        .heightIn(min = if (compact) 48.dp else 54.dp)
        .padding(start = if (compact) 8.dp else 15.dp, end = if (value.isEmpty()) 12.dp else 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (compact) 6.dp else 10.dp)) {
        if (!compact || value.isEmpty()) Canvas(Modifier.size(19.dp)) {
            val u = size.width / 20
            drawCircle(icon, 6.6f * u, Offset(8.7f * u, 8.7f * u), style = Stroke(u * 1.8f))
            drawLine(icon, Offset(14 * u, 14 * u), Offset(19 * u, 19 * u), u * 2f, StrokeCap.Round)
        }
        PrivateIme {
            BasicTextField(
                value, { edit(PromptInput.singleLine(it.take(80))) },
                Modifier.weight(1f).focusRequester(requester).onFocusChanged { focused = it.isFocused }
                    .semantics { contentDescription = hint }
                    .keypadEnter(submit = onSubmit)
                    .onPreviewKeyEvent { event ->
                        if (event.key != Key.Enter && event.key != Key.NumPadEnter) return@onPreviewKeyEvent false
                        if (event.type == KeyEventType.KeyDown && event.nativeKeyEvent.repeatCount == 0)
                            onSubmit()
                        true
                    }
                    .heightIn(min = 48.dp).padding(vertical = if (compact) 8.dp else 12.dp),
                singleLine = true,
                cursorBrush = SolidColor(mint),
                textStyle = TextStyle(color = snow, fontSize = 16.sp),
                keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { onSubmit() }),
                decorationBox = { field ->
                    Box(contentAlignment = Alignment.CenterStart) {
                        if (value.isEmpty()) BasicText(
                            hint, style = TextStyle(color = mist, fontSize = 15.sp),
                            maxLines = 1, overflow = TextOverflow.Ellipsis
                        )
                        field()
                    }
                }
            )
        }
        if (value.isNotEmpty()) ClearSearchButton(mint) {
            edit("")
            requester.requestFocus()
        }
    }
}

@Composable
private fun Preview(theme:TerminalTheme, studio:Studio, settings:TerminalSettings, image:ImageBitmap?) {
    val shape=RoundedCornerShape(22.dp)
    Box(Modifier.fillMaxWidth().clip(shape).background(theme.background).border(1.dp,stroke,shape)) {
        Box(Modifier.matchParentSize()) { StudioBackground(studio,theme,image,0,false) }
        Column(Modifier.fillMaxWidth().padding(18.dp),verticalArrangement=Arrangement.spacedBy(5.dp)) {
            Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(5.dp)) {
                for (i in listOf(1,3,2)) Box(Modifier.size(8.dp).background(theme.palette[i],CircleShape))
                Spacer(Modifier.weight(1f))
                Type(theme.displayName,13,theme.foreground,FontWeight.SemiBold)
            }
            // The preview always uses sample text, even when a session is running.
            val prompt=if(settings.promptStyle=="corto") "~ ❯" else "user@android:~ $"
            Type(prompt,settings.fontSizeSp.toInt(),resolvePromptColor(settings.promptColor,theme),FontWeight.Bold,mono=true)
            Type(if (BuildConfig.FLAVOR == "full") "Debian   /   Xfce" else "Penguin Shell",
                settings.fontSizeSp.toInt(),theme.foreground,mono=true)
        }
    }
}

@Composable
private fun Gallery(studio:Studio, theme:TerminalTheme, select:(TerminalTheme)->Unit) {
    var editor by remember { mutableStateOf(false) }
    val pinned=studio.pinned
    val pool=remember(studio.slots){TerminalThemes.all.map { studio.resolve(it.id) }}
    val saved=remember(pool,pinned) { pool.filter {it.id in pinned} }
    Chip(if(theme.id in pinned) "Quitar de favoritos" else "Fijar tema actual",
        modifier=Modifier.fillMaxWidth().studioAnchor(StudioSection.Themes, RoundedCornerShape(16.dp))) {studio.pin(theme.id)}
    if(saved.isNotEmpty()) {
        SectionTitle("Favoritos")
        Themes(saved,theme.id,select)
    }
    val groups=listOf("Costa","Luz cálida","Estudio","Colección inicial","OLED y clásicos")
    val rows=remember { TerminalThemes.collections.chunked(6)+listOf(TerminalThemes.editions,TerminalThemes.all.take(10)) }
    for((i,group) in groups.withIndex()) {
        SectionTitle(group)
        Themes(rows[i],theme.id,select)
    }
    Glass(StudioSection.Custom) {
        SectionTitle("Mis temas")
        Themes(studio.slots,theme.id,select)
        Chip(if(editor) "Cerrar editor" else "Personalizar colores",modifier=Modifier.fillMaxWidth()) {editor=!editor}
        if(editor) Editor(studio,select)
    }
}

@Composable
private fun TerminalOptions(vm:TerminalViewModel,s:TerminalSettings,t:TerminalTheme) {
    Glass(StudioSection.Reading) {
        SectionTitle("Lectura")
        Step("Tamaño",s.fontSizeSp.toInt()," sp",10..28) { n -> vm.updateSettings { it.copy(fontSizeSp=n.toFloat()) } }
        Step("Líneas guardadas",s.scrollback,"",500..20000,500) { n -> vm.updateSettings { it.copy(scrollback=n) } }
        Toggle("Ajustar líneas largas",s.wrap) {v->vm.updateSettings{it.copy(wrap=v)}}
        Toggle("Prompt corto",s.promptStyle=="corto") {v->vm.updateSettings{it.copy(promptStyle=if(v) "corto" else "largo")}}
        Toggle("Sugerencias al escribir",s.showHint) {v->vm.updateSettings{it.copy(showHint=v)}}
    }
    Glass(StudioSection.Input) {
        SectionTitle("Entrada y gestos")
        Toggle("Indicador de Ctrl",s.extraKeys,vm::setExtraKeys)
        Toggle("Vibración breve",s.haptic) {v->vm.updateSettings{it.copy(haptic=v)}}
        Toggle("Ocultar navegación",s.hideNavBar,vm::setHideNavBar)
        Type("Mantener un dedo sobre una línea",14,mist)
        val gestures=listOf("copy","clear","none")
        Segments(listOf("Copiar","Limpiar","Nada"),gestures.indexOf(s.gestureLongPress)) { i->
            vm.updateSettings{it.copy(gestureLongPress=gestures[i])}
        }
        Chip("Historial · "+listOf("Lento","Normal","Rápido")[vm.swipeSpeed.ordinal]) {vm.cycleSwipeSpeed()}
        Type("Mantén dos dedos para abrir Ajustes y tres para volver a Android.",13,mist)
    }
    Glass(StudioSection.Identity) {
        SectionTitle("Identidad de la terminal")
        var user by remember(s.user){mutableStateOf(s.user)}
        var host by remember(s.host){mutableStateOf(s.host)}
        val name=HostnameRule.normalize(host)
        val userOk = NameRules.isValid(user.trim())
        val hostOk = NameRules.isValid(name) && HostnameRule.isValid(name)
        Type("Usuario", 14, mist)
        SettingField("Usuario", user, next = true, invalid = !userOk) { user = it.take(NameRules.MAX) }
        if (!userOk) Type("Usa letras de la A a la Z, números, puntos y guiones. Evita un punto o guion al principio.",
            13, Color(0xffffb3ac))
        Type("Equipo", 14, mist)
        SettingField("Equipo", host, invalid = !hostOk) { host = it.take(NameRules.MAX) }
        if (!hostOk) Type("Usa letras de la A a la Z y números. Puedes intercalar guiones.",
            13, Color(0xffffb3ac))
        if (userOk && hostOk && (user.trim() != s.user || name != s.host)) {
            Chip("Guardar identidad", true, Modifier.fillMaxWidth()) { vm.setIdentity(user.trim(), name) }
        }
        Type("Color del prompt",14,mist)
        val position = SettingsStoreImpl.PROMPT_COLORS.indexOf(s.promptColor).coerceAtLeast(0)
        LazyRow(Modifier.selectableGroup(), state = rememberLazyListState(position),
            horizontalArrangement=Arrangement.spacedBy(6.dp)) {
            items(SettingsStoreImpl.PROMPT_COLORS) { choice ->
                val labels=listOf("Tema","Verde","Blanco","Cian","Ámbar","Azul","Magenta","Rojo")
                val selected=choice==s.promptColor
                Column(Modifier.clip(RoundedCornerShape(15.dp)).background(if(selected) Color.White.copy(alpha=.14f) else night)
                    .studioFocus().hand().selectable(selected, role = Role.RadioButton) { vm.setPromptColor(choice) }
                    .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                    .padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    val color = resolvePromptColor(choice, t)
                    Box(Modifier.size(22.dp).background(color, CircleShape), contentAlignment = Alignment.Center) {
                        if (selected) CheckMark(if (color.luminance() > .35f) night else snow)
                    }
                    Type(labels[SettingsStoreImpl.PROMPT_COLORS.indexOf(choice)],13)
                }
            }
        }
    }
}

@Composable
internal fun StatusBadge(text: String, active: Boolean) {
    val ink = if (active) mint else mist
    Row(Modifier.background(ink.copy(alpha = .09f), RoundedCornerShape(12.dp))
        .padding(horizontal = 10.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(7.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(7.dp).background(ink, CircleShape))
        Type(text, 13, ink, FontWeight.Medium)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ArchiveHeading(title: String, format: String) {
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)) {
        SectionTitle(title)
        Type(format, 12, mint, FontWeight.SemiBold, Modifier
            .background(mint.copy(alpha = .1f), RoundedCornerShape(7.dp))
            .padding(horizontal = 8.dp, vertical = 3.dp), mono = true)
    }
}

@Composable
internal fun CautionNotice(message: String) {
    val caution = Color(0xffffd6a1)
    Row(Modifier.fillMaxWidth().background(caution.copy(alpha = .075f), RoundedCornerShape(13.dp))
        .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(9.dp)) {
        Canvas(Modifier.padding(top = 2.dp).size(16.dp)) {
            val r = size.minDimension / 2
            drawCircle(caution, r * .9f, style = Stroke(r * .17f))
            drawLine(caution, Offset(r, r * .54f), Offset(r, r * 1.08f), r * .2f, StrokeCap.Round)
            drawCircle(caution, r * .115f, Offset(r, r * 1.46f))
        }
        Type(message, 14, caution, FontWeight.Medium)
    }
}

@Composable
private fun TransferProgress(vm: TerminalViewModel, fallback: String) {
    // Don't announce every byte-count update. The result is a polite live region.
    Column(Modifier.fillMaxWidth().background(night, RoundedCornerShape(16.dp)).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Type(vm.transferLabel ?: fallback, 14, mint, FontWeight.SemiBold,
            Modifier.semantics { progressBarRangeInfo = ProgressBarRangeInfo.Indeterminate })
        if (vm.canCancelExport) {
            Chip("Cancelar exportación", modifier = Modifier.fillMaxWidth()) { vm.cancelExport() }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LinuxOptions(vm:TerminalViewModel) {
    val provider=AppDependencies.linuxProvider
    val scope=rememberCoroutineScope()
    var idle by remember { mutableIntStateOf(0) }
    var restart by remember { mutableStateOf(false) }
    var idleSaveFailed by remember { mutableStateOf(false) }
    LaunchedEffect(vm) {
        vm.refreshNet()
        idle = withContext(Dispatchers.IO) { provider.idleMinutes() }
    }
    val status=vm.linuxStatus
    val exporting=vm.filesExportBusy
    val busy=vm.fullBackupBusy || exporting
    val announcement=Modifier.semantics { liveRegion=LiveRegionMode.Polite }
    Glass(StudioSection.Session) {
        SectionTitle("Debian y Xfce")
        if(status!=null) {
            Type(listOf(status.distro,status.version,LinuxStatusSummary.formatBytes(status.usedBytes)).filter {it.isNotBlank()}.joinToString("  ·  "),15,mist)
        }
        val open = vm.desktopSession != null
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)) {
            StatusBadge(if (open) "Escritorio abierto" else "Escritorio cerrado", open)
            status?.let { StatusBadge(if (it.networkOn) "Red activa" else "Red desactivada", it.networkOn) }
        }
        if(!busy) {
            OpenDesktop(vm, primary = true)
            if (open) Chip("Cerrar Xfce…", modifier = Modifier.fillMaxWidth()) { vm.closePanels(); vm.openDesktop(stop=true) }
            for(item in vm.distros) {
                if(!item.active) Chip((if(item.installed) "Usar " else "Instalar ")+item.name){vm.onDistroSelected(item)}
            }
            vm.distroMessage?.let { Type(it,14,mist) }
            if(idle>0) {
                Step("Reposo de terminal",idle," min",1..30) { n ->
                    scope.launch {
                        idleSaveFailed = !withContext(Dispatchers.IO) { provider.setIdleMinutes(n) }
                        if (!idleSaveFailed) idle = n
                    }
                }
                if (idleSaveFailed) Type("No se pudo guardar el tiempo de reposo.", 14,
                    Color(0xffffb3ac), modifier = announcement)
                Type("Solo se detienen sesiones inactivas sin tareas en curso.",13,mist)
            }
            if(vm.linuxActive) {
                if(!restart) Chip("Reiniciar terminal Linux…", modifier = Modifier.fillMaxWidth()) {restart=true}
                else {
                    CautionNotice("La sesión de terminal se cerrará. Guarda tu trabajo antes de continuar.")
                    FlowRow(horizontalArrangement=Arrangement.spacedBy(8.dp), verticalArrangement=Arrangement.spacedBy(8.dp)) {
                        Chip("Cancelar"){restart=false}
                        Chip("Reiniciar"){vm.closePanels();vm.restartLinuxSession()}
                    }
                }
            }
        }
    }
    Glass(StudioSection.Files) {
        ArchiveHeading("Carpeta personal", "ZIP")
        Type("Guarda tus cambios. Se exportan los archivos visibles de la carpeta personal que comparten la terminal y Xfce. Se omiten los elementos ocultos y los enlaces.", 14, mist)
        CautionNotice("El ZIP se guarda sin cifrar. Elige un destino privado.")
        if (exporting) TransferProgress(vm, "Exportando archivos…")
        else Chip("Exportar carpeta ZIP", primary = true, modifier = Modifier.fillMaxWidth(),
            enabled = !busy, click = vm::requestFilesExport)
        vm.filesExportMessage?.let { Type(it,14,mist,modifier=announcement) }
    }
    Glass(StudioSection.Backup) {
        ArchiveHeading("Copia de seguridad", "TAR.GZ")
        Type("Permite restaurar Debian y los ajustes de Penguin Shell.",14,mist)
        CautionNotice("Puede contener claves e historial sin cifrar. Importa solo copias de confianza.")
        if (vm.fullBackupBusy && !exporting) TransferProgress(vm, "Procesando la copia…")
        else if(vm.desktopSession!=null) {
            Type("Guarda tus documentos y cierra Xfce antes de exportar o importar una copia.",14,mist)
        } else if(!busy) {
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val inline = maxWidth >= (68 + 140 * LocalDensity.current.fontScale).dp
                FlowRow(Modifier.fillMaxWidth(), maxItemsInEachRow = if (inline) 2 else 1,
                    horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Chip("Exportar", modifier = Modifier.weight(1f), click = vm::requestBackupExport)
                    Chip("Importar", modifier = Modifier.weight(1f), click = vm::requestBackupImport)
                }
            }
        }
        vm.fullBackupMessage?.let {Type(it,14,mist,modifier=announcement)}
    }
}

// Keep terminal utilities searchable without a second list of settings.
private val descriptions = mapOf(
    "Ctrl+R" to "Buscar en el historial", "help" to "Ayuda", "man" to "Manual",
    "hide" to "Ocultar una aplicación", "unhide" to "Mostrar una aplicación oculta",
    "clear" to "Limpiar pantalla", "doctor" to "Diagnóstico"
)
private val commands by lazy {
    (PaletteCatalog.uiEntries() + PaletteCatalog.common).mapNotNull { entry ->
        descriptions[entry.command]?.let { label -> entry to AppMatcher.norm(entry.command + " " + label) }
    }
}

@Composable
internal fun AppRow(
    app: AppMatcher.App,
    vm: TerminalViewModel,
    s: TerminalSettings,
    catalog: VisibleAppIndex,
    showInitial: Boolean,
    compact: Boolean = false,
    launch: (AppMatcher.App) -> Unit = vm::launchVisibleApp
) {
    val duplicate = catalog.duplicate(app)
    val favorite = remember(catalog, app, s.favorites) { s.favorites.any { catalog.favorite(it) == app } }
    val canPin = remember(catalog, app, s.favorites) {
        favorite || (s.favorites.size < FavoriteValidator.MAX_COUNT && app.packageName.length <= 200 &&
            AppKey.isValid(app.packageName)) || catalog.pinKey(app, s.favorites) != null
    }
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(glass).padding(horizontal = 5.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f).studioFocus().hand().clickable(role = Role.Button) { launch(app) }
            .heightIn(min = if (compact) 48.dp else 58.dp).padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (showInitial) Box(
                Modifier.size(34.dp).background(mint.copy(alpha = .12f), CircleShape).clearAndSetSemantics { },
                contentAlignment = Alignment.Center
            ) {
                val initial = app.label.firstOrNull { it.isLetterOrDigit() }?.uppercaseChar() ?: '•'
                Type(initial.toString(), 16, mint, FontWeight.Bold)
            }
            Column(Modifier.weight(1f)) {
                Type(app.label, 16, snow, FontWeight.Medium)
                if (duplicate) Type(app.packageName, 12, mist)
            }
        }
        if (canPin) {
            val ink = if (favorite) mint else mist
            val label = if (duplicate) app.label + ", " + app.packageName else app.label
            Canvas(Modifier.size(48.dp).clip(CircleShape).studioFocus(CircleShape).hand().semantics {
                selected = favorite
                contentDescription = (if (favorite) "Desfijar " else "Fijar ") + label
            }.clickable(role = Role.Button) {
                vm.updateSettings { current ->
                    val keys = current.favorites
                    val changed = catalog.toggleMobile(app, keys)
                    current.copy(favorites = if (changed != keys) changed else catalog.toggle(app, keys))
                }
            }.padding(13.dp)) {
                val u = size.minDimension / 24f
                val star = Path().apply {
                    moveTo(12*u, 2*u)
                    lineTo(15*u, 8.5f*u)
                    lineTo(22*u, 9.5f*u)
                    lineTo(17*u, 14.5f*u)
                    lineTo(18.2f*u, 21.5f*u)
                    lineTo(12*u, 18*u)
                    lineTo(5.8f*u, 21.5f*u)
                    lineTo(7*u, 14.5f*u)
                    lineTo(2*u, 9.5f*u)
                    lineTo(9*u, 8.5f*u)
                    close()
                }
                if (favorite) drawPath(star, ink)
                else drawPath(star, ink, style = Stroke(width = 1.8f*u, join = StrokeJoin.Round))
            }
        }
    }
}

@Composable
internal fun rememberVisibleApps(
    vm: TerminalViewModel,
    enabled: Boolean = true,
    order: String? = null
): VisibleAppIndex? {
    val index by produceState<VisibleAppIndex?>(null, vm, enabled, order) {
        value = null
        if (enabled) {
            val apps = vm.visibleApps()
            value = withContext(Dispatchers.Default) { VisibleAppIndex(apps) }
        }
    }
    return index
}

@Composable
private fun StartupCard(vm: TerminalViewModel, shortcut: DesktopShortcut?) {
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val desktop = vm.startInDesktop
    fun dismissInput() {
        focus.clearFocus()
        keyboard?.hide()
    }
    Glass {
        SectionTitle(StudioStart.TITLE)
        StartupPicker(vm.startupMode, mint, night, snow) { choice ->
            dismissInput()
            if (choice != vm.startupMode) vm.setStartupMode(choice)
        }
        Type("Al abrir Penguin Shell o al pulsar Inicio si es tu launcher predeterminado.", 13, mist)
        if (vm.mobileVisible) {
            Chip("Ir a la terminal", modifier = Modifier.fillMaxWidth()) {
                dismissInput()
                vm.openTerminal()
            }
        } else {
            Chip("Abrir Móvil ahora", primary = vm.startupMode == StartMode.MOBILE,
                modifier = Modifier.fillMaxWidth(), enabled = vm.canOpenMobile()) {
                dismissInput()
                vm.openMobile()
            }
        }
        if (StudioStart.showDesktopAction(desktop, shortcut)) OpenDesktop(vm, immediate = true)
    }
}

@Composable
private fun OpenDesktop(vm: TerminalViewModel, primary: Boolean = false, immediate: Boolean = false) {
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val title = when {
        vm.desktopSession != null -> "Continuar en Xfce"
        immediate -> "Abrir Xfce ahora"
        else -> "Abrir Xfce"
    }
    val ready = !vm.fullBackupBusy && !vm.installingDesktop && !vm.linuxPassword && vm.pendingConfirm == null
    Chip(title, primary, Modifier.fillMaxWidth(), enabled = ready) {
        focus.clearFocus()
        keyboard?.hide()
        vm.closePanels()
        vm.openDesktop()
    }
}

// Keep the results and their position while visiting a section. Nothing here is
// saveable, so searches go away as soon as the settings sheet is dismissed.
@Stable
private class IndexState(section: StudioSection? = null) {
    var group by mutableStateOf(AppGroup.from(section))
        private set
    val requester = FocusRequester()
    val list = LazyListState()
    var query by mutableStateOf("")
        private set

    fun edit(value: String) {
        if (value == query) return
        query = value
        list.requestScrollToItem(0)
    }

    fun select(next: AppGroup) {
        if (group == next) return
        group = next
        query = ""
        list.requestScrollToItem(0)
    }
}

@Composable
private fun ResultHeading(title: String, count: Int) {
    Row(Modifier.fillMaxWidth().padding(start = 4.dp, top = 5.dp).semantics(mergeDescendants = true) { heading() },
        horizontalArrangement = Arrangement.spacedBy(9.dp), verticalAlignment = Alignment.CenterVertically) {
        Type(title, 15, mist, FontWeight.SemiBold)
        Type(count.toString(), 13, mint, FontWeight.SemiBold,
            Modifier.background(mint.copy(alpha = .10f), CircleShape).padding(horizontal = 8.dp, vertical = 2.dp))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AppGroups(selected: AppGroup, change: (AppGroup) -> Unit) {
    val accent = mint
    // Keep every group reachable with enlarged text. Unlike two stacked
    // segmented pickers, the group and the ordering control look distinct.
    FlowRow(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)) {
        AppGroup.entries.forEach { group ->
            val active = group == selected
            Box(Modifier.clip(CircleShape).background(if (active) accent else glass)
                .studioFocus(CircleShape, if (active) night else accent).hand()
                .selectable(selected = active, role = Role.Tab) { change(group) }
                .heightIn(min = 48.dp).padding(horizontal = 13.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center) {
                Type(group.title, 14, if (active) night else snow, FontWeight.SemiBold)
            }
        }
    }
}

@Composable
internal fun SectionGroups(categories: List<StudioSearch.Result>, summary: (StudioPage) -> String, go: (StudioSearch.Result) -> Unit) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        for ((title, pages) in StudioPage.groups) {
            val rows = pages.mapNotNull { page -> categories.find { it.page == page } }
                .map { it.copy(detail = summary(it.page)) }
            if (rows.isEmpty()) continue
            Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Type(title, 14, mist, FontWeight.SemiBold, Modifier.padding(start = 4.dp).semantics { heading() })
                SectionLinks(rows, go)
            }
        }
    }
}

@Composable
private fun SectionLinks(categories: List<StudioSearch.Result>, go: (StudioSearch.Result) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth().pane()) {
        val scale = LocalDensity.current.fontScale
        val narrow = maxWidth < (110 + 128 * scale).dp
        val inset = if (narrow) 12.dp else 15.dp
        Column {
            for ((i, result) in categories.withIndex()) {
                val section = result.page
                if (i > 0) Spacer(Modifier.padding(start = if (narrow) inset else 68.dp, end = inset)
                    .fillMaxWidth().height(1.dp).background(stroke))
                Row(Modifier.fillMaxWidth().studioFocus().hand().clickable(role = Role.Button) { go(result) }
                    .heightIn(min = 56.dp).padding(horizontal = inset, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(if (narrow) 6.dp else 13.dp)) {
                    if (!narrow) Mark(section)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Type(section.title, 16, snow, FontWeight.SemiBold)
                        Type(result.detail, 13, if (result.section == null) mist else mint)
                    }
                    val accent = mint
                    Canvas(Modifier.size(18.dp)) {
                        val u = size.width / 18f
                        val dx = if (layoutDirection == LayoutDirection.Rtl) -2.5f * u else 2.5f * u
                        val tip = Offset(center.x + dx, center.y)
                        drawLine(accent, Offset(center.x - dx, 4*u), tip, 1.9f*u, StrokeCap.Round)
                        drawLine(accent, Offset(center.x - dx, 14*u), tip, 1.9f*u, StrokeCap.Round)
                    }
                }
            }
        }
    }
}

@Composable
private fun DoneButton(iconOnly: Boolean, done: () -> Unit) {
    if (iconOnly) {
        Box(Modifier.size(48.dp).clip(CircleShape).background(mint).studioFocus(CircleShape, night)
            .semantics { contentDescription = "Listo" }.hand().clickable(role = Role.Button, onClick = done),
            contentAlignment = Alignment.Center) { CheckMark(night) }
    } else Chip("Listo", true, click = done)
}

@Composable
private fun FavoriteControl(description: String, delta: Int, enabled: Boolean, click: () -> Unit) {
    val ink = if (!enabled) mist.copy(alpha = .35f) else if (delta == 0) mist else mint
    Canvas(Modifier.size(48.dp).clip(RoundedCornerShape(14.dp)).background(Color.White.copy(alpha = .065f))
        .studioFocus().hand(enabled).semantics { contentDescription = description }
        .clickable(enabled = enabled, role = Role.Button, onClick = click)) {
        val pen = 2.dp.toPx()
        val x = Offset(6.dp.toPx(), 0f)
        val y = Offset(0f, 6.dp.toPx())
        if (delta == 0) {
            drawLine(ink, center - x - y, center + x + y, pen, StrokeCap.Round)
            drawLine(ink, center - x + y, center + x - y, pen, StrokeCap.Round)
        } else {
            val dy = y * delta.toFloat()
            val tip = center + dy
            drawLine(ink, center - dy, tip, pen, StrokeCap.Round)
            drawLine(ink, center - x, tip, pen, StrokeCap.Round)
            drawLine(ink, center + x, tip, pen, StrokeCap.Round)
        }
    }
}

@Composable
private fun FavoriteRow(
    entry: AppMatcher.App?, duplicate: Boolean, position: Int, count: Int, stacked: Boolean,
    launch: (AppMatcher.App) -> Unit, move: (Int) -> Unit, remove: () -> Unit
) {
    val label = entry?.label ?: "Favorita " + (position + 1)
    @Composable fun Name(modifier: Modifier) {
        Column(modifier.clip(RoundedCornerShape(14.dp)).studioFocus().hand(entry != null)
            .clickable(enabled = entry != null, role = Role.Button) { entry?.let(launch) }
            .heightIn(min = 48.dp).padding(horizontal = 10.dp), verticalArrangement = Arrangement.Center) {
            Type(entry?.label ?: "No disponible", 14, snow)
            if (duplicate && entry != null) Type(entry.packageName, 12, mist)
        }
    }
    @Composable fun Controls() {
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            FavoriteControl("Subir $label", -1, position > 0) { move(-1) }
            FavoriteControl("Bajar $label", 1, position < count - 1) { move(1) }
            FavoriteControl("Quitar $label de favoritas", 0, true, remove)
        }
    }
    if (stacked) Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Name(Modifier.fillMaxWidth())
        Controls()
    } else Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Name(Modifier.weight(1f))
        Controls()
    }
}

@Composable
private fun ColumnScope.Index(
    vm: TerminalViewModel, s: TerminalSettings, studio: Studio, page: StudioPage, compact: Boolean,
    index: IndexState, wide: Boolean, width: Float, go: (StudioPage, StudioSection?) -> Unit, exit: () -> Unit
) {
    val focus=LocalFocusManager.current
    val keyboard=LocalSoftwareKeyboardController.current
    val query = index.query
    val scale = LocalDensity.current.fontScale
    val showInitial = StudioLayout.showInitial(width, scale)
    val stacked = StudioLayout.stackedFavorite(width, scale)
    val q=remember(query){AppMatcher.norm(query)}
    val home=page==StudioPage.Home
    val appsPage=page==StudioPage.Apps
    val hidden = appsPage && index.group == AppGroup.Hidden
    val favorites = appsPage && index.group == AppGroup.Favorites
    val context = androidx.compose.ui.platform.LocalContext.current
    // The settings landing page never enumerates apps. The separate hidden
    // catalog is read only after an explicit selection on the Apps page.
    val needApps = (appsPage && !hidden) || (home && q.isNotEmpty())
    val catalog = rememberVisibleApps(vm, needApps, s.appSort)
    val matches = remember(catalog, needApps, q, favorites, s.favorites) {
        when {
            !needApps || catalog == null || (favorites && q.isEmpty()) -> emptyList()
            favorites -> {
                val found = catalog.matching(q).toHashSet()
                catalog.favorites(s.favorites).filter { it in found }
            }
            else -> catalog.matching(q)
        }
    }
    val monitor = home && (q.isEmpty() || (q.length >= 2 &&
        listOf("monitor de rendimiento", "rendimiento", "cpu", "ram", "memoria", "debug",
            "depuracion", "consumo", "modo debug", "monitor flotante").any { it.startsWith(q) }))
    val startup=remember(home,q) { home && BuildConfig.FLAVOR=="full" && StudioStart.matches(q) }
    val desktop=remember(page,q) {
        if(BuildConfig.FLAVOR!="full" || !home || q.isEmpty()) null else DesktopShortcut.find(q)
    }
    val categories = remember(home, q, desktop) {
        if (home) StudioSearch.results(q, BuildConfig.FLAVOR == "full", desktop) else emptyList()
    }
    val picks=remember(page,q){
        if(!home || q.isEmpty()) emptyList()
        else commands.mapNotNull { (entry,index) -> entry.takeIf { q in index } }
    }
    val sideBySide = wide && startup && q.isEmpty() && vm.paletteLine == null
    // Keep the mobile controls visible above the startup choices when entering
    // from the wrench. Terminal and search keep their established order.
    val categoriesFirst = !sideBySide && home && q.isEmpty() && vm.mobileVisible
    LaunchedEffect(home, studio) { if (home) studio.profiles.ensure() }
    val themeName = studio.resolve(s.themeId).displayName
    fun summary(target: StudioPage) = StudioSummary.of(target, s, themeName, studio.accentLabel, studio.profiles.active)
    fun open(result: StudioSearch.Result) {
        if (result.page != StudioPage.Documents) {
            go(result.page, result.section)
            return
        }
        focus.clearFocus()
        keyboard?.hide()
        if (vm.canOpenWork()) {
            vm.openWork(if (result.section == StudioSection.Verify) WorkPage.Verify else WorkPage.Files)
        } else {
            android.widget.Toast.makeText(context, "Termina la operación en curso para abrir Archivos.",
                android.widget.Toast.LENGTH_SHORT).show()
        }
    }
    // A text input connection can outlive several queries. Read the currently
    // displayed result on Enter, and ignore an edit still awaiting composition.
    val destination by rememberUpdatedState(
        StudioSearch.forEnter(
            query, categories, appsReady = catalog != null,
            hasOtherResults = startup || monitor || desktop != null || picks.isNotEmpty() || matches.isNotEmpty()
        )?.let { StudioSearch.Destination(query, it) }
    )
    LauncherBackHandler(enabled = query.isNotEmpty()) { index.edit("") }
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,
        horizontalArrangement=Arrangement.spacedBy(6.dp)) {
        if(compact && !home) BackButton { go(StudioPage.Home, null) }
        Box(Modifier.weight(1f)) {
            SearchField(query,when {
                compact -> "Buscar"
                hidden -> "Buscar entre las ocultas"
                favorites -> "Buscar entre las favoritas"
                appsPage -> "Buscar aplicaciones"
                else -> "Buscar apps, ajustes o comandos"
            }, requester = index.requester, compact = compact, onSubmit = {
                val result = destination?.resolve(index.query)
                if (result != null) open(result) else keyboard?.hide()
            }, edit = index::edit)
        }
        if (compact) DoneButton(StudioLayout.iconDone(width, scale, !home)) {
            focus.clearFocus()
            keyboard?.hide()
            vm.closePanels()
        }
    }
    LazyColumn(Modifier.fillMaxWidth().weight(1f),state=index.list,
        verticalArrangement=Arrangement.spacedBy(9.dp),contentPadding=PaddingValues(bottom=20.dp)) {
        if (categoriesFirst) item(key = "categories") { SectionGroups(categories, ::summary, ::open) }
        if (sideBySide) item(key = "startup") {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    StartupCard(vm, desktop)
                    Chip("Elegir pantalla de inicio de Android", modifier = Modifier.fillMaxWidth(), click = exit)
                }
                Box(Modifier.weight(1f)) { SectionGroups(categories, ::summary, ::open) }
            }
        }
        else if (startup) item(key = "startup") { StartupCard(vm, desktop) }
        else if (desktop == DesktopShortcut.Open) item(key = "desktop") { OpenDesktop(vm, primary = true) }
        if (home && q.isEmpty() && vm.paletteLine != null) item(key = "copy") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Chip("Copiar línea seleccionada", modifier = Modifier.fillMaxWidth()) {
                    vm.onPalettePick(PaletteEntry("copy", "", kind = PaletteKind.CopyLine))
                }
                Chip("Copiar toda la salida de esa orden", modifier = Modifier.fillMaxWidth()) {
                    vm.onPalettePick(PaletteEntry("copy-all", "", kind = PaletteKind.CopyLine))
                }
            }
        }
        if (!categoriesFirst && !sideBySide && categories.isNotEmpty()) item(key = "categories") {
            if (q.isEmpty()) SectionGroups(categories, ::summary, ::open) else SectionLinks(categories, ::open)
        }
        if (monitor) item(key = "performance") {
            Glass {
                Toggle("Monitor de rendimiento", studio.performanceMonitor) { enabled ->
                    focus.clearFocus()
                    keyboard?.hide()
                    studio.showPerformanceMonitor(enabled)
                }
                Type("CPU y RAM del móvil y del launcher por separado. N/D indica que Android no da acceso a la CPU global. Arrastra el panel para moverlo y tócalo para plegarlo.", 13, mist)
                if (studio.performanceMonitor) {
                    Type("El 100 % equivale a un núcleo. La RAM incluye páginas compartidas. La memoria Java ya forma parte del proceso. No se suman los procesos de Debian.", 13, mist)
                }
            }
        }
        if (appsPage && q.isEmpty()) item(key = "group") {
            AppGroups(index.group) { group ->
                focus.clearFocus()
                keyboard?.hide()
                index.select(group)
            }
        }
        if (hidden) item(key = "hidden") { Glass { HiddenApps(q) } }
        else if (appsPage && q.isEmpty() && !favorites) item(key = "order") {
            val order = listOf("name", "recent", "frequent")
            Segments(listOf("Nombre", "Recientes", "Frecuentes"), order.indexOf(s.appSort)) { i ->
                vm.updateSettings { it.copy(appSort = order[i]) }
            }
            val count = s.favorites.size
            val message = if (count < FavoriteValidator.MAX_COUNT)
                "Pulsa la estrella para añadir una favorita. $count de " + FavoriteValidator.MAX_COUNT
            else "Tienes $count favoritas. Quita una para añadir otra."
            Type(message, 14, mist, modifier = Modifier.padding(8.dp))
        }
        if (favorites && q.isEmpty() && catalog != null) {
            if (s.favorites.isEmpty()) item("no-favorites") {
                Type("Pulsa la estrella en Todas para añadir una favorita.", 14, mist, modifier = Modifier.padding(8.dp))
            }
            items(s.favorites, key = { "favorite-" + it }) { name ->
                val entry = catalog.favorite(name)
                FavoriteRow(entry, entry != null && catalog.duplicate(entry),
                    s.favorites.indexOf(name), s.favorites.size, stacked,
                    launch = vm::launchVisibleApp,
                    move = { delta ->
                        vm.updateSettings { current ->
                            val keys = current.favorites
                            current.copy(favorites = FavoriteValidator.move(keys, keys.indexOf(name), delta))
                        }
                    },
                    remove = { vm.updateSettings { it.copy(favorites = it.favorites - name) } }
                )
            }
        }
        if (needApps && catalog == null) item("loading") {
            Type("Cargando aplicaciones…", 14, mist, modifier = Modifier.padding(8.dp))
        }
        if (home && matches.isNotEmpty()) item(key = "apps-title") {
            ResultHeading("Aplicaciones", matches.size)
        }
        if (catalog != null) items(matches, key = { "app-" + it.packageName }) { app ->
            AppRow(app, vm, s, catalog, showInitial, compact)
        }
        if(home && q.isEmpty() && !sideBySide) item {
            Chip("Elegir pantalla de inicio de Android", modifier = Modifier.fillMaxWidth(), click = exit)
        }
        if (picks.isNotEmpty()) item(key = "cmd-title") { ResultHeading("Comandos", picks.size) }
        items(picks,key={"cmd-"+it.command}) {e->
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(17.dp)).background(glass)
                .studioFocus().hand().clickable(role=Role.Button){vm.onPalettePick(e)}.heightIn(min=54.dp).padding(14.dp),
                verticalAlignment=Alignment.CenterVertically) {
                Type(descriptions.getValue(e.command),15,snow,modifier=Modifier.weight(1f))
                Type(e.command,14,mint,mono=true)
            }
        }
        if (!hidden && q.isNotEmpty() && !startup && !monitor && desktop == null && categories.isEmpty() &&
            picks.isEmpty() && matches.isEmpty() && catalog != null) {
            item(key = "empty") {
                Glass {
                    Type("Sin coincidencias", 16, snow, FontWeight.SemiBold,
                        Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                    Type(if (appsPage) "Prueba con parte del nombre de la app o de su paquete."
                        else "Prueba con una palabra del ajuste, una app o un comando.", 14, mist)
                }
            }
        }
    }
}

@Composable
private fun BackButton(onBack:()->Unit) {
    Box(Modifier.size(48.dp).clip(CircleShape).semantics{contentDescription="Atrás"}
        .studioFocus(CircleShape).hand().clickable(role=Role.Button,onClick=onBack),contentAlignment=Alignment.Center) { Mark(StudioPage.Home) }
}

private val PageEasing = CubicBezierEasing(.2f, .8f, .2f, 1f)

/**
 * The destination replaces the old page immediately. Only its display layer moves,
 * so there is never a second search field, photo picker or Linux status collector.
 * Opening the whole sheet is animated separately by the host.
 */
@Composable
private fun Modifier.pageMotion(page: StudioPage, animate: Boolean): Modifier {
    var running by remember(page) { mutableStateOf(animate) }
    if (!running) return this
    val progress = remember(page) { Animatable(0f) }
    LaunchedEffect(progress, animate) {
        if (animate) progress.animateTo(1f, tween(165, easing = PageEasing))
        running = false
    }
    if (!animate) return this
    val leftToRight = LocalLayoutDirection.current == LayoutDirection.Ltr
    val direction = if ((page == StudioPage.Home) == leftToRight) -1f else 1f
    return graphicsLayer {
        val remaining = 1f - progress.value
        translationX = direction * remaining * 16.dp.toPx()
        alpha = 1f - remaining * .36f
    }
}

@Composable
internal fun StudioScreen(vm:TerminalViewModel,settings:TerminalSettings,studio:Studio,
                          theme:TerminalTheme,image:ImageBitmap?,screen:Screen,exit:()->Unit) {
    var page by remember {
        mutableStateOf(when {
            vm.requestApps -> StudioPage.Apps
            screen==Screen.LinuxStatus || screen==Screen.Distros -> StudioPage.Linux
            else -> StudioPage.Home
        })
    }
    val focus=LocalFocusManager.current
    val keyboard=LocalSoftwareKeyboardController.current
    val tint=studio.accentColor
    val opaque=studio.glassLevel==0 || android.os.Build.VERSION.SDK_INT<31
    val animations = LocalAnimationsEnabled.current
    val homeIndex = remember { IndexState() }
    val rootFocus = remember { FocusRequester() }
    var selectedSection by remember { mutableStateOf<StudioSection?>(null) }
    val index = if (page == StudioPage.Apps) remember {
        IndexState(selectedSection)
    } else homeIndex
    val pageScroll = remember(page) { ScrollState(0) }
    val jump = remember(page, selectedSection) {
        selectedSection?.takeIf { it.page == page && !page.hasSearch }?.let { StudioJump(it, pageScroll) }
    }
    var transitioned by remember { mutableStateOf(false) }
    fun go(dest: StudioPage, section: StudioSection? = null) {
        if (dest == page) return
        focus.clearFocus()
        keyboard?.hide()
        transitioned = animations
        selectedSection = section
        page = dest
    }
    LaunchedEffect(Unit) { vm.requestApps = false }
    LauncherBackHandler(enabled=page!=StudioPage.Home){go(StudioPage.Home)}
    CompositionLocalProvider(LocalTint provides tint, LocalStudioJump provides jump) {
        BoxWithConstraints(Modifier.fillMaxSize().background(night.copy(alpha=if(opaque) 1f else .75f)),contentAlignment=Alignment.TopCenter) {
            // TerminalApp already reserves the IME inset. On a landscape phone there
            // can be less than 150 dp left for the search field and the results.
            LaunchedEffect(page) {
                focus.clearFocus(force = true)
                rootFocus.requestFocus()
                keyboard?.hide()
            }
            val hasSearch=page.hasSearch
            val scale = LocalDensity.current.fontScale
            val compact = hasSearch && StudioLayout.compactSearch(maxWidth.value, maxHeight.value, scale)
            val inset = if (maxWidth < 356.dp) 10.dp else 16.dp
            val width = (maxWidth - inset * 2).value
            val iconDone = StudioLayout.iconDone(width, scale, page != StudioPage.Home)
            val wide = page == StudioPage.Home && BuildConfig.FLAVOR == "full" &&
                scale <= 1.3f && maxWidth >= (720 * scale.coerceAtLeast(1f)).dp
            val showVersion = page == StudioPage.Home && maxHeight >= 580.dp && maxWidth >= 320.dp && scale <= 1.25f
            val headingSize=if(page==StudioPage.Home) 28 else if(maxWidth<380.dp) 19 else 22
            val headingLines=if(maxHeight<350.dp) 1 else 2
            Spacer(Modifier.fillMaxSize().drawWithCache {
                val radius=(size.minDimension*.95f).coerceAtLeast(1f)
                val a=Brush.radialGradient(listOf(tint.copy(alpha=.21f),tint.copy(alpha=0f)),
                    Offset(size.width*.87f,0f),radius)
                val b=Brush.radialGradient(listOf(theme.palette[4].copy(alpha=.14f),theme.palette[4].copy(alpha=0f)),
                    Offset(0f,size.height*.76f),radius*1.1f)
                onDrawBehind{drawRect(a);drawRect(b)}
            })
            Column(Modifier.widthIn(max=if (wide) 904.dp else 636.dp).fillMaxSize().semantics { paneTitle=page.title }
                .pageMotion(page, transitioned && animations)
                .onPreviewKeyEvent { event ->
                    if (hasSearch && event.isCtrlPressed && event.key == Key.F) {
                        if (event.type == KeyEventType.KeyDown) index.requester.requestFocus()
                        return@onPreviewKeyEvent true
                    }
                    if (event.key!=Key.Escape) return@onPreviewKeyEvent false
                    if (event.type==KeyEventType.KeyUp) {
                        if (hasSearch && index.query.isNotEmpty()) index.edit("")
                        else if (page!=StudioPage.Home) go(StudioPage.Home)
                        else { focus.clearFocus(); keyboard?.hide(); vm.closePanels() }
                    }
                    true
                }
                .focusRequester(rootFocus).focusable()
                .padding(horizontal = inset),
                verticalArrangement=Arrangement.spacedBy(if(compact) 4.dp else 12.dp)) {
                if(!compact) Row(Modifier.fillMaxWidth().padding(top=8.dp),verticalAlignment=Alignment.CenterVertically,
                    horizontalArrangement=Arrangement.spacedBy(9.dp)) {
                    if(page!=StudioPage.Home) BackButton { go(StudioPage.Home) }
                    Column(Modifier.weight(1f)) {
                        if (showVersion) Type("Penguin Shell " + BuildConfig.VERSION_NAME, 13, mint, FontWeight.SemiBold)
                        BasicText(page.title, Modifier.semantics { heading() },
                            style = TextStyle(color = snow, fontSize = headingSize.sp,
                                lineHeight = (headingSize + 4).sp, fontWeight = FontWeight.Bold),
                            maxLines = headingLines, overflow = TextOverflow.Ellipsis)
                    }
                    DoneButton(iconDone) { focus.clearFocus(); keyboard?.hide(); vm.closePanels() }
                }
                key(page) {
                    if(hasSearch)
                        Index(vm, settings, studio, page, compact, index, wide, width, ::go, exit)
                    else Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(pageScroll),
                        verticalArrangement=Arrangement.spacedBy(14.dp)) {
                        if(page!=StudioPage.Linux && page!=StudioPage.Mobile && page!=StudioPage.Profiles) Preview(theme,studio,settings,image)
                        when(page) {
                            StudioPage.Mobile -> MobileOptions(vm, settings, studio, theme, image)
                            StudioPage.Look -> Gallery(studio,theme) {t->vm.updateSettings{it.copy(themeId=t.id)};focus.clearFocus()}
                            StudioPage.Wall -> BackgroundPage(studio,theme,settings,vm)
                            StudioPage.Type -> TerminalOptions(vm,settings,theme)
                            StudioPage.Linux -> LinuxOptions(vm)
                            StudioPage.Profiles -> ProfileOptions(vm, settings, studio)
                            else -> Unit
                        }
                        Spacer(Modifier.height(14.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun MobileOptions(
    vm: TerminalViewModel, s: TerminalSettings, studio: Studio, theme: TerminalTheme, image: ImageBitmap?
) {
    Glass(StudioSection.Icons) {
        SectionTitle("Iconos")
        var sizing by remember(s.mobileIconSize) { mutableStateOf<Int?>(null) }
        fun saveSize(size: Int) {
            sizing = null
            vm.updateSettings { it.copy(mobileIconSize = size) }
        }
        MobilePreview(s.mobileIconSize, s.mobileGravity, sizing, { sizing = it }, ::saveSize,
            intensity = s.mobileIntensity, pauseOnSaver = s.mobilePauseOnSaver, reduceFps = s.mobileReduceFps,
            elasticity = s.mobileElasticity)
        Step("Tamaño de los iconos", sizing ?: s.mobileIconSize, " dp",
            ConfigSchema.MOBILE_ICON_SIZES, change = ::saveSize)
        Type(if (LocalAnimationsEnabled.current) "Arrastra un icono para probar el movimiento. Si falta espacio, se ajusta el tamaño."
            else "Si falta espacio, los iconos se reducen para que quepan todos.", 13, mist)
        IconStyleOptions(s) { change -> vm.updateSettings(change) }
    }
    Glass(StudioSection.Gestures) {
        SectionTitle("Gestos y accesos")
        Type("Elige qué hace cada gesto en un hueco del inicio. Toca uno para cambiarlo.", 14, mist)
        GestureOptions(s) { change -> vm.updateSettings(change) }
        Toggle("Botón del cajón de apps", s.mobileDrawerButton) { on ->
            vm.updateSettings { it.copy(mobileDrawerButton = on) }
        }
        Toggle("Botón de búsqueda", s.mobileSearchButton) { on ->
            vm.updateSettings { it.copy(mobileSearchButton = on) }
        }
    }
    Glass(StudioSection.Widgets) { MobileWidgetOptions() }
    Glass(StudioSection.Wallpaper) {
        MobileWallpaper(studio, theme, image)
    }
    Glass(StudioSection.Motion) {
        SectionTitle("Movimiento")
        MobileMotionStyle(vm, s)
        Type(when {
            !s.anim -> "Activa las animaciones en Fondo para que los iconos se muevan."
            !LocalAnimationsEnabled.current -> "Los iconos permanecen quietos mientras Android tenga las animaciones desactivadas."
            s.mobileShakeSensitivity == 0 && (s.mobileGravity || s.mobileLayout == "free") -> if (s.mobileGravity)
                "Los iconos caen al inclinar el móvil. Arrastra uno para lanzarlo."
                else "Los iconos flotan despacio. Arrastra uno para lanzarlo."
            s.mobileGravity -> "Los iconos caen al inclinar el móvil. Una sacudida los impulsa y al apoyarse se detienen."
            s.mobileLayout == "order" -> "Cada icono tiene su sitio en una cuadrícula y vuelve a él con un muelle. En reposo no gasta batería. El cajón también queda ordenado."
            s.mobileLayout == "orbit" -> "Los iconos recorren carriles alrededor de la pantalla. El cajón queda ordenado para encontrar las apps."
            else -> "Los iconos flotan despacio. Agita el móvil para impulsarlos o arrastra y suelta uno para lanzarlo."
        }, 13, mist)
        MobileMotionControls(vm, s)
        MobileBallControls(vm, s)
        Toggle("Luz en movimiento", s.mobileMotionLight) { on ->
            vm.updateSettings { it.copy(mobileMotionLight = on) }
        }
        Type("Al lanzar un icono deja una estela breve. Los choques se iluminan en el punto de contacto. Se apaga con el ahorro de batería.", 13, mist)
        Toggle("Vibración al chocar", s.mobileCollisionHaptics) { on ->
            vm.updateSettings { it.copy(mobileCollisionHaptics = on) }
        }
        Type("Si Android lo permite, sentirás un toque cuando los iconos choquen entre sí o con los bordes.", 13, mist)
        if (!s.mobilePauseOnSaver) {
            Toggle("Reducir FPS con ahorro de batería", s.mobileReduceFps) { on ->
                vm.updateSettings { it.copy(mobileReduceFps = on) }
            }
            Type(if (s.mobileReduceFps) "Con el ahorro de Android, hasta 30 FPS en movimiento y 15 en flote lento."
                else "Los iconos siguen a buen ritmo con el ahorro de Android. Hasta 60 FPS al moverse y 30 al flotar.", 13, mist)
        }
        Toggle("Pausar con ahorro de batería", s.mobilePauseOnSaver) { on ->
            vm.updateSettings { it.copy(mobilePauseOnSaver = on) }
        }
        if (s.mobilePauseOnSaver) Type("Con el ahorro de Android, los iconos se quedan quietos.", 13, mist)
    }
    Glass(StudioSection.Display) {
        SectionTitle("Pantalla")
        Toggle("Barra de estado de Android", s.mobileStatusBar) { on ->
            vm.updateSettings { it.copy(mobileStatusBar = on) }
        }
        Type(if (s.mobileStatusBar) "Los iconos se mueven por debajo de la hora, la señal y la batería."
            else "Los iconos llegan al borde superior y rodean la cámara.", 13, mist)
        Toggle("Barra de navegación de Android", !s.hideNavBar) { visible ->
            vm.setHideNavBar(!visible)
        }
        Type("La barra inferior comparte el ajuste de la terminal. Un gesto desde el borde puede mostrar las barras unos instantes.", 13, mist)
        Toggle("Rotación automática", s.mobileAutoRotate) { on ->
            vm.updateSettings { it.copy(mobileAutoRotate = on) }
        }
    }
    val defaults = remember { TerminalSettings() }
    val changed = s.mobileIconSize != defaults.mobileIconSize || s.mobileGravity != defaults.mobileGravity ||
        s.mobileAutoRotate != defaults.mobileAutoRotate || s.mobilePauseOnSaver != defaults.mobilePauseOnSaver ||
        s.mobileMinimalIcons != defaults.mobileMinimalIcons || s.mobileIntensity != defaults.mobileIntensity ||
        s.mobileShakeSensitivity != defaults.mobileShakeSensitivity ||
        s.mobileStatusBar != defaults.mobileStatusBar || s.mobileCollisionHaptics != defaults.mobileCollisionHaptics ||
        s.mobileMotionLight != defaults.mobileMotionLight || s.mobileDrawerButton != defaults.mobileDrawerButton ||
        s.mobileSearchButton != defaults.mobileSearchButton || s.mobileReduceFps != defaults.mobileReduceFps ||
        s.withDefaultBalls() != s ||
        s.mobileTintIcons != defaults.mobileTintIcons || s.mobileIconPack != defaults.mobileIconPack ||
        HomeGesture.entries.any { it.read(s) != it.read(defaults) }
    Chip("Restablecer ajustes de Móvil", modifier = Modifier.fillMaxWidth(), enabled = changed) {
        vm.updateSettings { current ->
            val gestures = HomeGesture.entries.fold(current) { s, gesture -> gesture.write(s, gesture.read(defaults)) }
            gestures.copy(mobileTintIcons = defaults.mobileTintIcons, mobileIconPack = defaults.mobileIconPack,
                mobileIconSize = defaults.mobileIconSize, mobileGravity = defaults.mobileGravity,
                mobileAutoRotate = defaults.mobileAutoRotate, mobilePauseOnSaver = defaults.mobilePauseOnSaver,
                mobileMinimalIcons = defaults.mobileMinimalIcons, mobileIntensity = defaults.mobileIntensity,
                mobileShakeSensitivity = defaults.mobileShakeSensitivity,
                mobileStatusBar = defaults.mobileStatusBar, mobileCollisionHaptics = defaults.mobileCollisionHaptics,
                mobileMotionLight = defaults.mobileMotionLight, mobileDrawerButton = defaults.mobileDrawerButton,
                mobileSearchButton = defaults.mobileSearchButton, mobileReduceFps = defaults.mobileReduceFps).withDefaultBalls()
        }
    }
}

/** Hidden package names stay out of the panel until the owner opens this list. */
@Composable
private fun HiddenApps(query: String) {
    val context = androidx.compose.ui.platform.LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    var rows by remember { mutableStateOf<Map<String, String>?>(null) }
    var page by remember(query) { mutableIntStateOf(0) }
    LaunchedEffect(context) {
        rows = withContext(Dispatchers.IO) {
            val hidden = org.nivoshell.penguinshell.data.LocalStore.get(context).hidden()
            if (hidden.isEmpty()) return@withContext emptyMap()
            val apps = runCatching { org.nivoshell.penguinshell.system.AndroidController(context).listApps() }
                .getOrDefault(emptyList()).associate { it.packageName to it.label }
            hidden.sortedBy { AppMatcher.norm(apps[it] ?: it) }.associateWith { key -> apps[key] ?: key }
        }
    }
    val list = remember(rows, query) {
        rows?.filter { (id, name) ->
            query.isEmpty() || query in AppMatcher.norm(name) || id.contains(query, ignoreCase = true)
        }
    }
    val duplicates = remember(rows) {
        rows?.values?.groupingBy { AppMatcher.norm(it) }?.eachCount()?.filterValues { it > 1 }?.keys.orEmpty()
    }
    when {
        list == null -> Type("Cargando…", 14, mist)
        list.isEmpty() && query.isNotEmpty() -> Type("Sin coincidencias entre las ocultas.", 14, mist)
        list.isEmpty() -> Type(if (BuildConfig.FLAVOR == "full")
            "No hay aplicaciones ocultas. Para ocultar una, mantén pulsado su icono en Móvil."
            else "No hay aplicaciones ocultas.", 14, mist)
        else -> {
            Type("Al mostrar una app volverá a aparecer en Penguin Shell.", 14, mist)
            val current = minOf(page, (list.size - 1) / 6)
            val shown = list.entries.drop(current * 6).take(6)
            for ((id, name) in shown) androidx.compose.runtime.key(id) {
                val label = if (AppMatcher.norm(name) in duplicates) "$name · $id" else name
                Chip("Mostrar $label", modifier = Modifier.fillMaxWidth()) {
                    scope.launch {
                        val left = withContext(Dispatchers.IO) {
                            val store = org.nivoshell.penguinshell.data.LocalStore.get(context)
                            store.unhide(id)
                            store.hidden()
                        }
                        rows = rows?.filterKeys { it in left }
                    }
                }
            }
            if (list.size > 6) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Chip("Anterior", modifier = Modifier.weight(1f), enabled = current > 0) { page = current - 1 }
                Chip("Siguiente", modifier = Modifier.weight(1f), enabled = (current + 1) * 6 < list.size) { page = current + 1 }
            }
        }
    }
}
