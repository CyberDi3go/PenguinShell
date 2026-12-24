// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import org.nivoshell.penguinshell.core.NameRules
import org.nivoshell.penguinshell.data.SettingsStoreImpl
import org.nivoshell.penguinshell.ui.palette.*
import org.nivoshell.penguinshell.ui.components.SwipeSpeed
import org.nivoshell.penguinshell.ui.terminal.resolvePromptColor
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.key.key
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import kotlinx.coroutines.launch
import org.nivoshell.penguinshell.BuildConfig
import org.nivoshell.penguinshell.api.TerminalSettings
import org.nivoshell.penguinshell.ui.TerminalViewModel
import org.nivoshell.penguinshell.ui.theme.*

private val snow = GlassInk.text
private val mist = GlassInk.soft
private val night = GlassInk.night
private val stroke = GlassInk.line
private val mint: Color @Composable get() = LocalTint.current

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
                .border(if(chosen) 1.5.dp else 1.dp,if(chosen) snow else stroke,shape)
                .studioFocus(shape, t.foreground).hand().selectable(chosen,role=Role.RadioButton){select(t)}
                .padding(14.dp),verticalArrangement=Arrangement.spacedBy(7.dp)) {
                Row(Modifier.fillMaxWidth().clearAndSetSemantics { },verticalAlignment=Alignment.CenterVertically) {
                    Type("❯_",19,t.prompt,FontWeight.Bold,mono=true)
                    Spacer(Modifier.weight(1f))
                    if(chosen) CheckMark(t.prompt)
                }
                Type(t.displayName,14,t.foreground,FontWeight.Medium)
                Row(horizontalArrangement=Arrangement.spacedBy(4.dp)) {
                    for(i in listOf(14,4,5,3,1)) Box(Modifier.size(8.dp).background(t.palette[i],CircleShape))
                }
            }
        }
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
private fun Preview(theme:TerminalTheme, studio:Studio, settings:TerminalSettings, image:ImageBitmap?) {
    val shape=RoundedCornerShape(22.dp)
    Box(Modifier.fillMaxWidth().clip(shape).background(theme.background).border(1.dp,stroke,shape)) {
        Box(Modifier.matchParentSize()) { StudioBackground(studio,theme,image,0,false) }
        Column(Modifier.fillMaxWidth().padding(18.dp),verticalArrangement=Arrangement.spacedBy(5.dp)) {
            Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(5.dp)) {
                Type(theme.displayName,13,theme.foreground.copy(alpha=.75f))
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
    Chip(if (theme.id in pinned) "Quitar ${theme.displayName} de favoritos" else "Fijar ${theme.displayName} en favoritos",
        modifier = Modifier.fillMaxWidth().studioAnchor(StudioSection.Themes, chipShape)) { studio.pin(theme.id) }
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TerminalBackground(studio: Studio, theme: TerminalTheme, settings: TerminalSettings, image: ImageBitmap?) {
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
    Glass(StudioSection.Background) {
        SectionTitle("Terminal")
        Preview(theme, studio, settings, image)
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
            if(settings.anim) Toggle("Movimiento al ejecutar", studio.motion) { studio.animate(it) }
        }
        if(!busy && photo) {
            if(studio.source!=2) Chip("Usar foto guardada") {studio.background(2)}
            var confirm by remember {mutableStateOf(false)}
            if(!confirm) Chip("Eliminar foto guardada…"){confirm=true}
            else {
                Type("Se eliminará la copia privada de la foto.",14,mist)
                ChipPair("Cancelar", "Eliminar", onFirst = { confirm = false }) { scope.launch { studio.remove() } }
            }
        }
    }
}

@Composable
private fun CrtOptions(studio: Studio, theme: TerminalTheme) {
    val enabled = studio.crtEnabled(theme.id)
    Glass(StudioSection.Crt) {
        SectionTitle("Monitor CRT")
        Toggle("Líneas CRT", enabled, "Se guarda para el tema ${theme.displayName}.") { studio.enableCrt(theme.id, it) }
        if (enabled) {
            CrtPreview(studio.crtStrength, studio.crtSpeed, theme)
            Step("Intensidad", studio.crtStrength, "", CrtSettings.levels, change = studio::adjustCrtStrength)
            Step("Velocidad", studio.crtSpeed, "", CrtSettings.levels, change = studio::adjustCrtSpeed)
            Type("El barrido se pausa con el ahorro de batería o al desactivar las animaciones.", 13, mist)
        }
    }
}

@Composable
private fun PromptColors(vm: TerminalViewModel, s: TerminalSettings, t: TerminalTheme) {
    Glass(StudioSection.PromptColor) {
        SectionTitle("Color del prompt")
        val position = SettingsStoreImpl.PROMPT_COLORS.indexOf(s.promptColor).coerceAtLeast(0)
        LazyRow(Modifier.selectableGroup(), state = rememberLazyListState(position),
            horizontalArrangement=Arrangement.spacedBy(6.dp)) {
            items(SettingsStoreImpl.PROMPT_COLORS) { choice ->
                val labels=listOf("Tema","Verde","Blanco","Cian","Ámbar","Azul","Magenta","Rojo")
                val selected=choice==s.promptColor
                Column(Modifier.clip(RoundedCornerShape(15.dp)).background(if (selected) GlassInk.chosen else Color.Transparent)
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

/** Everything that colors the terminal. */
@Composable
internal fun TerminalLook(
    vm: TerminalViewModel, s: TerminalSettings, studio: Studio, t: TerminalTheme, image: ImageBitmap?,
    selectTheme: (TerminalTheme) -> Unit
) {
    Preview(t, studio, s, image)
    Gallery(studio, t, selectTheme)
    PromptColors(vm, s, t)
    CrtOptions(studio, t)
}

@Composable
internal fun TerminalPage(
    vm: TerminalViewModel, s: TerminalSettings, studio: Studio, t: TerminalTheme, image: ImageBitmap?, tab: StudioTab
) {
    // One live sample, above everything that changes how the terminal looks.
    if (tab != StudioTab.Input) Preview(t, studio, s, image)
    when (tab) {
        StudioTab.Reading -> Glass(StudioSection.Reading) {
            SectionTitle("Texto")
            Step("Tamaño", s.fontSizeSp.toInt(), " sp", 10..28) { n -> vm.updateSettings { it.copy(fontSizeSp = n.toFloat()) } }
            Step("Líneas guardadas", s.scrollback, "", 500..20000, 500) { n -> vm.updateSettings { it.copy(scrollback = n) } }
            Toggle("Ajustar líneas largas", s.wrap) { v -> vm.updateSettings { it.copy(wrap = v) } }
        }
        StudioTab.Input -> Glass(StudioSection.Input) {
            SectionTitle("Escritura y gestos")
            Toggle("Sugerencias al escribir", s.showHint, "Tab sigue disponible sin ellas.") { v -> vm.updateSettings { it.copy(showHint = v) } }
            Toggle("Indicador de Ctrl", s.extraKeys) { vm.setExtraKeys(it) }
            Type("Mantener un dedo sobre una línea", 14, mist)
            val gestures = listOf("copy", "clear", "none")
            Segments(listOf("Copiar", "Limpiar", "Nada"), gestures.indexOf(s.gestureLongPress)) { i ->
                vm.updateSettings { it.copy(gestureLongPress = gestures[i]) }
            }
            Type("Velocidad del historial al deslizar", 14, mist)
            Segments(listOf("Lento", "Normal", "Rápido"), vm.swipeSpeed.ordinal) { vm.chooseSwipeSpeed(SwipeSpeed.entries[it]) }
            Type("Mantén dos dedos para abrir Ajustes y tres para volver a Android.", 13, mist)
        }
        StudioTab.Identity -> Glass(StudioSection.Identity) {
            SectionTitle("Prompt")
            Toggle("Prompt corto", s.promptStyle == "corto", "Deja más sitio para escribir.") { v ->
                vm.updateSettings { it.copy(promptStyle = if (v) "corto" else "largo") }
            }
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
        }
        else -> Unit
    }
}
