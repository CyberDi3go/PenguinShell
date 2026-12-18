// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.settings

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.background
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.core.content.edit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.nivoshell.penguinshell.BuildConfig

private val hint = Color(0xffbbc7dc)

@Composable
internal fun MobileWidgetOptions() {
    val context = LocalContext.current
    val current = widgetSelection()
    SectionTitle("Widgets")
    Type("Arrastra las esferas para lanzarlas. Mantienen su tamaño al tocarlas.", 13, hint)
    for (card in WidgetCard.entries) {
        Toggle(card.title, card in current.cards) { enabled ->
            context.widgetSettings().edit { putBoolean(card.name, enabled) }
        }
    }
    if (WidgetCard.Phone in current.cards) {
        Type("El móvil muestra la RAM usada y total. El 100 % de CPU abarca todos los núcleos. Si Android restringe esta lectura, aparece N/D.", 13, hint)
    }
    if (WidgetCard.Launcher in current.cards) {
        Type("El launcher muestra su memoria residente y su CPU. El 100 % equivale a un núcleo y puede superarse.", 13, hint)
    }
    if (WidgetCard.Power in current.cards) {
        Type("La temperatura es la de la batería si Android la comunica.", 13, hint)
    }
    if (WidgetCard.Music in current.cards) {
        Type("Toca anterior, reproducir o pausar y siguiente para controlar el reproductor activo de Android sin dar acceso a tus notificaciones.", 13, hint)
    }
    if (BuildConfig.FLAVOR != "full") return
    Type("Puedes añadir hasta dos widgets de tus apps. Muestran una vista previa en Inicio. Para interactuar con ellos, pulsa Usar aquí.", 13, hint)
    for (id in current.ids) key(id) {
        val info = remember(id) {
            runCatching { AppWidgetManager.getInstance(context).getAppWidgetInfo(id) }.getOrNull()
        }
        val label = remember(info) {
            runCatching { info?.labelFor(context) }.getOrNull() ?: "Widget no disponible"
        }
        if (info != null) {
            var using by remember(id) { mutableStateOf(false) }
            Chip("Usar · $label", modifier = Modifier.fillMaxWidth()) { using = true }
            if (using) ProviderControls(id, info) { using = false }
        }
        Chip("Quitar · $label", modifier = Modifier.fillMaxWidth()) { removeWidget(context, id) }
    }
    if (current.nextSlot != null) {
        var choosing by remember { mutableStateOf(false) }
        Chip("Añadir widget de Android", modifier = Modifier.fillMaxWidth()) { choosing = true }
        if (choosing) WidgetChooser { provider ->
            choosing = false
            if (provider != null) runCatching { context.startActivity(widgetSetupIntent(context, provider)) }
                .onFailure { Toast.makeText(context, "No se pudo abrir la configuración.", Toast.LENGTH_SHORT).show() }
        }
    }
}

private data class Choice(val name: String, val provider: ComponentName, val width: Int, val height: Int)

private fun AppWidgetProviderInfo.labelFor(context: Context): String =
    loadLabel(context.packageManager)?.trim()?.takeIf(String::isNotBlank)?.take(65) ?: provider.packageName

@Composable
private fun WidgetChooser(pick: (ComponentName?) -> Unit) {
    val context = LocalContext.current
    val choices by produceState<List<Choice>?>(null, context) {
        value = withContext(Dispatchers.IO) {
            val scale = context.resources.displayMetrics.density
            runCatching {
                AppWidgetManager.getInstance(context).installedProviders
                    .filter { it.widgetCategory and AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN != 0 &&
                        it.widgetFeatures and AppWidgetProviderInfo.WIDGET_FEATURE_HIDE_FROM_PICKER == 0 }
                    .mapNotNull { info ->
                        runCatching {
                            Choice(info.labelFor(context), info.provider,
                                (info.minWidth / scale).toInt(), (info.minHeight / scale).toInt())
                        }.getOrNull()
                    }.sortedBy { it.name.lowercase() }
            }.getOrDefault(emptyList())
        }
    }
    Dialog(onDismissRequest = { pick(null) }) {
        org.nivoshell.penguinshell.LauncherDialogBars()
        Column(Modifier.fillMaxWidth().heightIn(max = 540.dp)
            .background(Color(0xff101928), RoundedCornerShape(24.dp)).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SectionTitle("Widgets de Android")
            Type("Los formatos cuadrados y compactos se leen mejor en las esferas. Android puede pedirte autorización.", 13, hint)
            val providers = choices
            when {
                providers == null -> Type("Buscando widgets…")
                providers.isEmpty() -> Type("No hay widgets disponibles para esta pantalla.")
                else -> LazyColumn(Modifier.weight(1f, fill = false),
                    verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(providers) { item ->
                        Chip(item.name + "  ·  " + item.width + " × " + item.height + " dp",
                            modifier = Modifier.fillMaxWidth()) { pick(item.provider) }
                    }
                }
            }
            Chip("Cancelar", modifier = Modifier.fillMaxWidth()) { pick(null) }
        }
    }
}
