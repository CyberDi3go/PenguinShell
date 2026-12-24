// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.nivoshell.penguinshell.api.TerminalSettings
import org.nivoshell.penguinshell.core.HomeAction
import org.nivoshell.penguinshell.core.HomeGesture

private val hint = Color(0xffbbc7dc)
private val well = Color(0xff080e19)
private val rowShape = RoundedCornerShape(14.dp)

private typealias Change = ((TerminalSettings) -> TerminalSettings) -> Unit

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun GestureOptions(s: TerminalSettings, start: HomeGesture? = null, update: Change) {
    val accent = LocalTint.current
    var open by remember { mutableStateOf(start) }
    Column(Modifier.fillMaxWidth().background(well, RoundedCornerShape(18.dp)).padding(4.dp)) {
        for (gesture in HomeGesture.entries) key(gesture) {
            val current = gesture.action(s)
            val expanded = open == gesture
            Row(Modifier.fillMaxWidth().clip(rowShape).studioFocus(rowShape)
                .semantics { stateDescription = if (expanded) "Desplegado" else "Plegado" }
                .clickable(role = Role.Button) { open = if (expanded) null else gesture }
                .heightIn(min = 48.dp).padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Type(gesture.title, 15, weight = FontWeight.Medium, modifier = Modifier.weight(1f).padding(end = 10.dp))
                Type(current.title, 14, if (current == HomeAction.None) hint else accent, FontWeight.SemiBold)
            }
            if (expanded) FlowRow(Modifier.fillMaxWidth().selectableGroup().padding(start = 8.dp, end = 8.dp, bottom = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                for (action in HomeAction.entries) {
                    val chosen = action == current
                    Box(Modifier.clip(rowShape).background(if (chosen) accent else Color.White.copy(alpha = .08f))
                        .studioFocus(rowShape, if (chosen) well else accent)
                        .selectable(chosen, role = Role.RadioButton) {
                            update { gesture.write(it, action.token) }
                            open = null
                        }.heightIn(min = 48.dp).padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
                        Type(action.title, 14, if (chosen) well else Color(0xfff3f5ff), FontWeight.Medium)
                    }
                }
            }
        }
    }
    if (!HomeGesture.reachesDrawer(s))
        CautionNotice("Ningún gesto abre el cajón. Activa su botón aquí debajo para llegar a todas tus apps.")
}

@Composable
internal fun IconStyleOptions(s: TerminalSettings, update: Change) {
    val context = LocalContext.current
    Type("Estilo", 14, hint)
    val style = if (s.mobileTintIcons) 2 else if (s.mobileMinimalIcons) 1 else 0
    Segments(listOf("Original", "Simple", "Un color"), style) { next ->
        // The simplified choice stays saved underneath the single color.
        update { if (next == 2) it.copy(mobileTintIcons = true) else it.copy(mobileTintIcons = false, mobileMinimalIcons = next == 1) }
    }
    Type(when (style) {
        2 -> "Todos los iconos usan tonos de tu color de acento. Cámbialo en Fondo."
        1 -> "Usa el símbolo sobre un círculo a juego cuando la aplicación lo permite."
        else -> "Conserva el diseño original recortado en círculo."
    }, 13, hint)

    var choosing by remember { mutableStateOf(false) }
    val name by produceState<String?>(null, s.mobileIconPack) {
        value = if (s.mobileIconPack.isEmpty()) null else
            withContext(Dispatchers.IO) { IconPack.name(context, s.mobileIconPack) } ?: "No instalado"
    }
    Chip("Paquete de iconos · " + if (s.mobileIconPack.isEmpty()) "Ninguno" else name ?: "…",
        modifier = Modifier.fillMaxWidth()) { choosing = true }
    if (choosing) PackChooser(s.mobileIconPack) { pack ->
        choosing = false
        if (pack != null) update { it.copy(mobileIconPack = pack) }
    }
}

@Composable
private fun PackChooser(current: String, pick: (String?) -> Unit) {
    val context = LocalContext.current
    val packs by produceState<List<IconPackChoice>?>(null, context) {
        value = withContext(Dispatchers.IO) { IconPack.installed(context) }
    }
    Dialog(onDismissRequest = { pick(null) }) {
        org.nivoshell.penguinshell.LauncherDialogBars()
        PackList(packs, current, pick)
    }
}

@Composable
internal fun PackList(packs: List<IconPackChoice>?, current: String, pick: (String?) -> Unit) {
    Column(Modifier.fillMaxWidth().heightIn(max = 540.dp)
        .background(Color(0xff101928), RoundedCornerShape(24.dp)).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionTitle("Paquete de iconos")
        Type("Se usan sus imágenes en las apps que incluye. Las demás conservan su icono.", 13, hint)
        when {
            packs == null -> Type("Buscando paquetes…", 14, hint)
            packs.isEmpty() -> Type("No tienes ninguno instalado. Instala uno compatible con ADW o Nova y vuelve aquí.", 14, hint)
        }
        LazyColumn(Modifier.weight(1f, fill = false), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (current.isNotEmpty()) item { Chip("Quitar el paquete", modifier = Modifier.fillMaxWidth()) { pick("") } }
            items(packs.orEmpty(), key = { it.id }) { pack ->
                Chip(if (pack.id == current) pack.name + " · En uso" else pack.name,
                    primary = pack.id == current, modifier = Modifier.fillMaxWidth()) { pick(pack.id) }
            }
        }
        Chip("Cancelar", modifier = Modifier.fillMaxWidth()) { pick(null) }
    }
}
