// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.settings

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import org.nivoshell.penguinshell.ui.palette.*
import org.nivoshell.penguinshell.ui.AppDependencies
import org.nivoshell.penguinshell.ui.linux.LinuxStatusSummary
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.nivoshell.penguinshell.ui.TerminalViewModel
import org.nivoshell.penguinshell.ui.theme.*

private val mist = GlassInk.soft
private val night = GlassInk.night
private val mint: Color @Composable get() = LocalTint.current

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ArchiveHeading(title: String, format: String) {
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)) {
        SectionTitle(title)
        Type(format, 12, mist, FontWeight.Medium, Modifier
            .background(GlassInk.well, RoundedCornerShape(7.dp))
            .padding(horizontal = 8.dp, vertical = 3.dp), mono = true)
    }
}

@Composable
private fun TransferProgress(vm: TerminalViewModel, fallback: String) {
    // Don't announce every byte-count update. The result is a polite live region.
    Column(Modifier.fillMaxWidth().background(GlassInk.well, RoundedCornerShape(16.dp)).padding(12.dp),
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
internal fun LinuxOptions(vm: TerminalViewModel, tab: StudioTab) {
    val provider=AppDependencies.linuxProvider
    val scope=rememberCoroutineScope()
    var idle by remember { mutableIntStateOf(0) }
    var restart by remember { mutableStateOf(false) }
    var idleSaveFailed by remember { mutableStateOf(false) }
    LaunchedEffect(vm) {
        vm.refreshNet()
        idle = withContext(Dispatchers.IO) { provider.idleMinutes() }
        // La primera vez el tamaño se mide en segundo plano.
        repeat(6) {
            delay(1500)
            if (vm.linuxStatus?.usedBytes != 0L) return@LaunchedEffect
            vm.refreshNet()
        }
    }
    val status=vm.linuxStatus
    val exporting=vm.filesExportBusy
    val busy=vm.fullBackupBusy || exporting
    val announcement=Modifier.semantics { liveRegion=LiveRegionMode.Polite }
    if (tab == StudioTab.Session) Glass(StudioSection.Session) {
        SectionTitle("Debian y Xfce")
        if(status!=null) {
            Type(listOf(status.distro,status.version,if (status.usedBytes > 0) LinuxStatusSummary.formatBytes(status.usedBytes) else "").filter {it.isNotBlank()}.joinToString("  ·  "),15,mist)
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
    if (tab == StudioTab.Files) {
        val context = LocalContext.current
        Glass(StudioSection.Exchange) {
            SectionTitle("Android y Debian")
            Column {
                LinkRow("Pasar archivos de un lado a otro") { openFiles(context, vm, verify = false) }
                LinkRow("Comprobar un archivo con SHA-256") { openFiles(context, vm, verify = true) }
            }
        }
    }
    if (tab == StudioTab.Files) Glass(StudioSection.Files) {
        ArchiveHeading("Exportar la carpeta personal", "ZIP")
        Type("Los archivos visibles que comparten la terminal y Xfce, sin elementos ocultos ni enlaces. Guarda antes tus cambios.", 14, mist)
        CautionNotice("El ZIP se guarda sin cifrar. Elige un destino privado.")
        if (exporting) TransferProgress(vm, "Exportando archivos…")
        else Chip("Exportar carpeta ZIP", primary = true, modifier = Modifier.fillMaxWidth(),
            enabled = !busy, click = vm::requestFilesExport)
        vm.filesExportMessage?.let { Type(it,14,mist,modifier=announcement) }
    }
    if (tab == StudioTab.Backup) Glass(StudioSection.Backup) {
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

/** The file panel is private and opens over the settings. It never opens in the middle of another operation. */
internal fun openFiles(context: Context, vm: TerminalViewModel, verify: Boolean) {
    if (vm.canOpenWork()) vm.openWork(if (verify) WorkPage.Verify else WorkPage.Files)
    else Toast.makeText(context, "Termina la operación en curso para abrir Archivos.", Toast.LENGTH_SHORT).show()
}

@Composable
internal fun OpenDesktop(vm: TerminalViewModel, primary: Boolean = false,
                         button: @Composable (title: String, enabled: Boolean, click: () -> Unit) -> Unit = { title, enabled, click ->
                             Chip(title, primary, Modifier.fillMaxWidth(), enabled, click)
                         }) {
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val title = when {
        vm.desktopSession != null -> "Continuar en Xfce"
        else -> "Abrir Xfce"
    }
    val ready = !vm.fullBackupBusy && !vm.installingDesktop && !vm.linuxPassword && vm.pendingConfirm == null
    button(title, ready) {
        focus.clearFocus()
        keyboard?.hide()
        vm.closePanels()
        vm.openDesktop()
    }
}
