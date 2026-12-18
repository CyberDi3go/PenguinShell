// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.settings

import android.app.Activity
import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.os.Bundle
import android.widget.Toast
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.edit
import org.nivoshell.penguinshell.BuildConfig

internal const val HOST_ID = 44
private const val FIRST = "slot_a"
private const val SECOND = "slot_b"
private const val PENDING = "unconfirmed"
private const val PROVIDER = "provider"

internal fun widgetHost(context: Context) = AppWidgetHost(context, HOST_ID)
internal fun Context.widgetSettings(): SharedPreferences =
    getSharedPreferences("mobile_widgets", Context.MODE_PRIVATE)

private fun selection(prefs: SharedPreferences) = WidgetSelection(
    cards = WidgetCard.entries.filterTo(linkedSetOf()) {
        // Upgrading from a mixed pair preserves both readings until individually disabled.
        val inherited = (it == WidgetCard.Phone || it == WidgetCard.Launcher) && prefs.getBoolean("Resources", false)
        prefs.getBoolean(it.name, inherited)
    },
    ids = if (BuildConfig.FLAVOR == "full") listOf(prefs.getInt(FIRST, 0), prefs.getInt(SECOND, 0))
        .filter { it > 0 }.distinct() else emptyList()
)

@Composable
internal fun widgetSelection(): WidgetSelection {
    val prefs = LocalContext.current.widgetSettings()
    var options by remember(prefs) { mutableStateOf(selection(prefs)) }
    DisposableEffect(prefs) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
            options = selection(prefs)
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        options = selection(prefs)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    return options
}

internal fun removeWidget(context: Context, id: Int) {
    val prefs = context.widgetSettings()
    val ids = selection(prefs).ids
    if (id !in ids) return
    try {
        widgetHost(context).deleteAppWidgetId(id)
        prefs.edit {
            putInt(FIRST, ids.firstOrNull { it != id } ?: 0)
            remove(SECOND)
        }
    } catch (_: RuntimeException) {
        Toast.makeText(context, "Android no pudo quitar el widget.", Toast.LENGTH_SHORT).show()
    }
}

internal fun widgetSetupIntent(context: Context, provider: ComponentName) =
    Intent(context, WidgetSetupActivity::class.java).putExtra(PROVIDER, provider.flattenToString())

/**
 * Private, transient bridge to the system bind sheet and Android's configuration
 * IntentSender. A provider can require configuration in an unexported activity.
 * Never accept a widget ID, intent or component returned in a result's extras.
 */
@Suppress("DEPRECATION")
class WidgetSetupActivity : Activity() {
    private val host by lazy { widgetHost(this) }
    private val manager by lazy { AppWidgetManager.getInstance(this) }
    private val prefs by lazy { widgetSettings() }
    private var widget = 0
    private var provider: ComponentName? = null
    private var stage = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        provider = intent.getStringExtra(PROVIDER)?.let { ComponentName.unflattenFromString(it) }
        if (provider == null || selection(prefs).nextSlot == null) return finish()
        if (savedInstanceState != null) {
            widget = savedInstanceState.getInt(PENDING)
            stage = savedInstanceState.getInt("stage")
            if (!pending()) finish()
            return
        }
        try {
            // Recover an interrupted setup from a killed task before allocating another ID.
            val old = prefs.getInt(PENDING, 0)
            if (old > 0 && old !in selection(prefs).ids) host.deleteAppWidgetId(old)
            val chosen = provider ?: return finish()
            widget = host.allocateAppWidgetId()
            if (widget <= 0) return failed()
            prefs.edit { putInt(PENDING, widget) }
            val options = Bundle().apply {
                putInt(AppWidgetManager.OPTION_APPWIDGET_HOST_CATEGORY, AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN)
            }
            if (manager.bindAppWidgetIdIfAllowed(widget, chosen, options)) configure()
            else {
                stage = BIND
                startActivityForResult(Intent(AppWidgetManager.ACTION_APPWIDGET_BIND)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widget)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, chosen)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_OPTIONS, options), BIND)
            }
        } catch (_: RuntimeException) { failed() }
    }

    private fun pending() = widget > 0 && prefs.getInt(PENDING, 0) == widget

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putInt(PENDING, widget)
        outState.putInt("stage", stage)
        super.onSaveInstanceState(outState)
    }

    @Deprecated("System widget configuration reports its result via Activity")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (!pending() || requestCode != stage || resultCode != RESULT_OK) return finish()
        try {
            when (stage) {
                BIND -> configure()
                CONFIGURE -> store()
                else -> failed()
            }
        } catch (_: RuntimeException) { failed() }
    }

    private fun configure() {
        val info = manager.getAppWidgetInfo(widget) ?: return failed()
        if (info.provider != provider) return failed()
        if (info.configure == null) return store()
        stage = CONFIGURE
        host.startAppWidgetConfigureActivityForResult(this, widget, 0, CONFIGURE, null)
    }

    private fun store() {
        if (!pending() || manager.getAppWidgetInfo(widget)?.provider != provider) return failed()
        val slot = selection(prefs).nextSlot ?: return failed()
        prefs.edit {
            putInt(if (slot == 0) FIRST else SECOND, widget)
            remove(PENDING)
        }
        widget = 0
        finish()
    }

    private fun failed() {
        Toast.makeText(this, "Android no pudo añadir el widget.", Toast.LENGTH_SHORT).show()
        finish()
    }

    override fun onDestroy() {
        if (isFinishing && pending()) {
            runCatching { host.deleteAppWidgetId(widget) }.onSuccess { prefs.edit { remove(PENDING) } }
        }
        super.onDestroy()
    }

    private companion object {
        const val BIND = 1
        const val CONFIGURE = 2
    }
}
