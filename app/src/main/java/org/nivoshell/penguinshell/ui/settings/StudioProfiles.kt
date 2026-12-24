// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.settings

import android.content.ActivityNotFoundException
import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.activity.result.contract.ActivityResultContracts.OpenDocument
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.nivoshell.penguinshell.BuildConfig
import org.nivoshell.penguinshell.api.TerminalSettings
import org.nivoshell.penguinshell.ui.TerminalViewModel
import java.time.LocalDate
import java.time.format.DateTimeFormatter

private val hint = Color(0xffbbc7dc)

/** Runs one change at a time and offers the way back. Shared by ready looks, profiles and the settings file. */
@Composable
internal fun SetupActions(
    studio: Studio, setup: LauncherSetup, content: @Composable (Boolean, (suspend () -> String?) -> Unit) -> Unit
) {
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }

    // A second tap must not replace the point to return to.
    fun run(work: suspend () -> String?) {
        if (busy) return
        busy = true
        message = null
        scope.launch { try { message = work() } finally { busy = false } }
    }

    val undo = studio.profiles.undo
    if (undo != null || message != null) Glass {
        message?.let { Type(it, 14, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }) }
        if (undo != null) Chip("Deshacer " + undo.reason, modifier = Modifier.fillMaxWidth(), enabled = !busy) {
            run { if (setup.undo()) "Todo vuelve a estar como antes." else "No se pudo deshacer el cambio." }
        }
    }
    content(busy, ::run)
}

@Composable
internal fun ProfilesPage(vm: TerminalViewModel, s: TerminalSettings, studio: Studio, tab: StudioTab) {
    val context = LocalContext.current.applicationContext
    val setup = remember(vm, studio) { LauncherSetup(context, vm, studio) }
    LaunchedEffect(studio) { studio.profiles.ensure() }
    SetupActions(studio, setup) { busy, run ->
        when (tab) {
            StudioTab.Profiles -> Glass(StudioSection.Profiles) {
                ProfileList(studio.profiles.list, studio.profiles.active, s, studio.style(), busy,
                    use = { profile -> run {
                        if (setup.use(profile)) "Ahora usas ${profile.name}." else "No se pudo leer el perfil ${profile.name}."
                    } },
                    save = { name -> run {
                        if (setup.save(name)) "Perfil $name guardado." else "No se pudo guardar el perfil."
                    } },
                    remove = { profile -> run {
                        if (setup.remove(profile)) "Perfil ${profile.name} eliminado." else "No se pudo eliminar el perfil."
                    } })
            }
            StudioTab.Schedule -> Glass(StudioSection.Schedule) {
                ScheduleOptions(studio.profiles.list, studio.profiles.shifts, studio.profiles::replaceShifts)
            }
            StudioTab.File -> Glass(StudioSection.SettingsFile) { SettingsTransfer(context, setup, busy, run) }
            StudioTab.Reset -> Glass(StudioSection.Reset) { ResetOptions(BuildConfig.FLAVOR == "full", !busy,
                mobile = { run { setup.resetMobile(); "Ajustes de Móvil restablecidos." } },
                all = { run { setup.reset(); "Ajustes restablecidos." } }) }
            else -> Unit
        }
    }
}

@Composable
private fun ResetOptions(full: Boolean, enabled: Boolean, mobile: () -> Unit, all: () -> Unit) {
    var asking by remember { mutableStateOf<String?>(null) }
    @Composable fun Row(name: String, detail: String, run: () -> Unit) {
        Type(name, 16, weight = FontWeight.SemiBold)
        Type(detail, 14, hint)
        if (asking != name) Chip("Restablecer…", modifier = Modifier.fillMaxWidth(), enabled = enabled) { asking = name }
        else ChipPair("Cancelar", "Restablecer", enabled, { asking = null }) {
            asking = null
            run()
        }
    }
    SectionTitle("Restablecer")
    if (full) Row("Solo Móvil", "Iconos, movimiento, gestos, fondo y pantalla vuelven a su estado inicial.", mobile)
    Row("Todo el launcher", "Se conservan tus favoritas, temas personales, perfiles, alias y apps ocultas.", all)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ProfileList(
    profiles: List<LauncherProfile>?, using: String?, s: TerminalSettings, look: Map<String, String>, busy: Boolean,
    use: (LauncherProfile) -> Unit, save: (String) -> Unit, remove: (LauncherProfile) -> Unit
) {
    SectionTitle("Perfiles")
    Type("Cada perfil recuerda tus favoritas, el tema, los iconos, los gestos y las demás opciones.", 14, hint)
    if (profiles == null) {
        Type("Cargando perfiles…", 14, hint)
        return
    }
    var removing by remember(profiles) { mutableStateOf<String?>(null) }
    for (profile in profiles) key(profile.name) {
        val active = using == profile.name
        val same = remember(profile, s, look) { profile.matches(s, look) }
        Column(Modifier.fillMaxWidth().background(GlassInk.well, RoundedCornerShape(18.dp)).padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Type(profile.name, 16, weight = FontWeight.SemiBold, modifier = Modifier.weight(1f).padding(end = 8.dp))
                if (active) StatusBadge(if (same) "En uso" else "Con cambios", same)
            }
            if (removing == profile.name) ChipPair("Cancelar", "Eliminar", !busy, { removing = null }) { remove(profile) }
            else FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!active || !same) Chip(if (active) "Volver al guardado" else "Usar", !active, enabled = !busy) { use(profile) }
                if (active && !same) Chip("Guardar cambios", true, enabled = !busy) { save(profile.name) }
                Chip("Eliminar…", enabled = !busy) { removing = profile.name }
            }
        }
    }
    if (profiles.size >= LauncherProfile.MAX) {
        Type("Tienes ${LauncherProfile.MAX} perfiles. Elimina uno para guardar otro.", 13, hint)
        return
    }
    var draft by remember(profiles.size) { mutableStateOf("") }
    val name = LauncherProfile.cleanName(draft)
    val taken = profiles.any { it.name.equals(name, ignoreCase = true) }
    val invalid = draft.isNotBlank() && (name == null || taken)
    Type("Nombre para guardar lo que tienes ahora", 14, hint)
    val ideas = listOf("Trabajo", "Personal", "Guardia").filter { idea -> profiles.none { it.name.equals(idea, true) } }
    if (ideas.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ideas.forEach { idea -> Chip(idea, enabled = !busy) { draft = idea } }
    }
    SettingField("Nombre del perfil", draft, invalid = invalid) { draft = it.take(LauncherProfile.MAX_NAME) }
    if (invalid) Type(if (taken) "Ya tienes un perfil con ese nombre." else "Empieza por una letra o un número y usa solo letras, números, espacios, puntos y guiones.",
        13, Color(0xffffb3ac))
    Chip("Guardar perfil", true, Modifier.fillMaxWidth(), enabled = !busy && name != null && !taken) { name?.let(save) }
    Type("En Móvil puedes asignar un gesto a Siguiente perfil. Las fotos y los widgets son los mismos en todos.", 13, hint)
}

@Composable
private fun SettingsTransfer(
    context: Context, setup: LauncherSetup, busy: Boolean, run: (suspend () -> String?) -> Unit
) {
    var pending by remember { mutableStateOf<Pair<SettingsFile.Result.Ok, SettingsFile.Summary>?>(null) }
    val creator = rememberLauncherForActivityResult(CreateDocument("text/plain")) { uri ->
        if (uri != null) run {
            val bytes = setup.export()
            val saved = withContext(Dispatchers.IO) { writeDocument(context, uri, bytes) }
            if (saved) "Ajustes guardados en el archivo." else "No se pudo escribir el archivo."
        }
    }
    val opener = rememberLauncherForActivityResult(OpenDocument()) { uri ->
        if (uri != null) run {
            val bytes = withContext(Dispatchers.IO) { readDocument(context, uri) }
            when (val result = bytes?.let { setup.read(it) }) {
                null -> "No se pudo leer el archivo."
                is SettingsFile.Result.Fail -> result.message
                is SettingsFile.Result.Ok -> {
                    val summary = setup.summary(result)
                    if (summary.isEmpty) "El archivo coincide con lo que ya tienes." else {
                        pending = result to summary
                        null
                    }
                }
            }
        }
    }
    fun open(block: () -> Unit) {
        try { block() } catch (_: ActivityNotFoundException) {
            run { "No se pudo abrir el selector de archivos de Android." }
        }
    }

    SectionTitle("Ajustes en un archivo")
    Type("Un texto pequeño para pasar tu configuración a otro móvil o guardarla antes de reinstalar. Las fotos, los widgets, el historial y los archivos de Debian quedan fuera.", 14, hint)
    val current = pending
    if (current == null) {
        CautionNotice("Incluye el nombre de usuario de la terminal, los alias y las apps ocultas sin cifrar.")
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip("Exportar", modifier = Modifier.weight(1f), enabled = !busy) {
                open { creator.launch("penguinshell-ajustes-" + LocalDate.now().format(DateTimeFormatter.BASIC_ISO_DATE) + ".txt") }
            }
            Chip("Importar", modifier = Modifier.weight(1f), enabled = !busy) {
                open { opener.launch(arrayOf("text/plain", "application/octet-stream")) }
            }
        }
    } else {
        val (file, summary) = current
        ImportSummary(summary)
        ChipPair("Cancelar", "Aplicar", !busy, { pending = null }) {
            pending = null
            run {
                if (setup.import(file)) "Ajustes importados."
                else "No se pudieron importar. Puede que superes los ${LauncherProfile.MAX} perfiles."
            }
        }
    }
}

@Composable
internal fun ImportSummary(summary: SettingsFile.Summary) {
    fun count(n: Int, one: String, many: String) = if (n == 1) "1 $one" else "$n $many"
    Column(Modifier.fillMaxWidth().background(GlassInk.well, RoundedCornerShape(18.dp)).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Type("Este archivo cambiará", 15, weight = FontWeight.SemiBold)
        if (summary.options > 0) Type(count(summary.options, "ajuste", "ajustes"), 14, hint)
        if (summary.look > 0) Type(count(summary.look, "opción de aspecto", "opciones de aspecto"), 14, hint)
        if (summary.profiles > 0) Type(count(summary.profiles, "perfil", "perfiles"), 14, hint)
        if (summary.hidden > 0) Type(count(summary.hidden, "app pasará a estar oculta", "apps pasarán a estar ocultas"), 14, hint)
        if (summary.aliases.isNotEmpty()) {
            Type(count(summary.aliases.size, "alias de terminal", "alias de terminal"), 14, hint)
            summary.aliases.entries.take(12).forEach { (name, command) ->
                Type(name + " = " + command.take(160), 13, mono = true)
            }
            if (summary.aliases.size > 12) Type("y " + (summary.aliases.size - 12) + " más", 13, hint)
        }
    }
    if (summary.aliases.isNotEmpty())
        CautionNotice("Un alias ejecuta la orden que ves cuando escribes su nombre. Acéptalos solo si confías en el archivo.")
}

private fun writeDocument(context: Context, uri: Uri, bytes: ByteArray): Boolean = try {
    context.contentResolver.openOutputStream(uri, "wt")?.use { it.write(bytes) } != null
} catch (_: Exception) {
    false
}

/** One byte over the limit is enough for the parser to reject the file. */
private fun readDocument(context: Context, uri: Uri): ByteArray? = try {
    if (uri.scheme != "content") null else context.contentResolver.openInputStream(uri)?.use { input ->
        val out = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        while (out.size() <= SettingsFile.MAX_BYTES) {
            val n = input.read(buffer)
            if (n < 0) break
            out.write(buffer, 0, n)
        }
        out.toByteArray()
    }
} catch (_: Exception) {
    null
}
