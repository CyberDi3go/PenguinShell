// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.settings

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Resources
import android.graphics.drawable.Drawable
import android.util.Xml
import org.nivoshell.penguinshell.core.IconPackKey
import org.xmlpull.v1.XmlPullParser

internal data class IconPackChoice(val id: String, val name: String)

/** The part of the ADW appfilter format that maps an activity to a drawable. */
internal object AppFilter {
    const val MAX_ITEMS = 60_000
    private val drawable = Regex("[A-Za-z0-9_]{1,120}")

    /** `ComponentInfo{package/class}` to `package/class`, with a relative class expanded. */
    fun component(raw: String?): String? {
        val text = raw?.trim() ?: return null
        val open = text.indexOf('{')
        val close = text.lastIndexOf('}')
        if (open < 0 || close <= open || text.length > 400) return null
        val body = text.substring(open + 1, close)
        val slash = body.indexOf('/')
        if (slash <= 0 || slash == body.lastIndex) return null
        val owner = body.substring(0, slash).trim()
        val name = body.substring(slash + 1).trim()
        if (owner.isEmpty() || name.isEmpty()) return null
        return owner + "/" + if (name.startsWith('.')) owner + name else name
    }

    fun image(raw: String?): String? = raw?.trim()?.takeIf(drawable::matches)

    fun parse(xml: XmlPullParser): Map<String, String> {
        val result = HashMap<String, String>()
        var event = xml.eventType
        while (event != XmlPullParser.END_DOCUMENT && result.size < MAX_ITEMS) {
            if (event == XmlPullParser.START_TAG && xml.name == "item") {
                val component = component(xml.getAttributeValue(null, "component"))
                val image = image(xml.getAttributeValue(null, "drawable"))
                // Packs list the preferred drawable first.
                if (component != null && image != null) result.putIfAbsent(component, image)
            }
            event = xml.next()
        }
        return result
    }
}

/**
 * Resources of another installed app. Only its images are read. No code from
 * the pack runs, and anything missing or malformed falls back to the app's icon.
 */
internal class IconPack private constructor(
    private val id: String, private val updated: Long,
    private val resources: Resources, private val images: Map<String, String>
) {
    fun icon(component: ComponentName, dpi: Int): Drawable? {
        val name = images[component.packageName + "/" + component.className] ?: return null
        return try {
            @Suppress("DiscouragedApi")
            val resource = resources.getIdentifier(name, "drawable", id)
            if (resource == 0) null else resources.getDrawableForDensity(resource, dpi, null)
        } catch (_: Exception) {
            null
        } catch (_: OutOfMemoryError) {
            null
        }
    }

    companion object {
        private val actions = listOf("org.adw.launcher.THEMES", "com.novalauncher.THEME", "com.gau.go.launcherex.theme")
        @Volatile private var recent: IconPack? = null

        /** Call from a worker. The last pack stays parsed while it is the selected one. */
        fun load(context: Context, id: String): IconPack? {
            if (IconPackKey.parse(id).isNullOrEmpty()) {
                recent = null
                return null
            }
            return try {
                val manager = context.packageManager
                val updated = manager.getPackageInfo(id, 0).lastUpdateTime
                recent?.takeIf { it.id == id && it.updated == updated } ?: run {
                    val resources = manager.getResourcesForApplication(id)
                    IconPack(id, updated, resources, read(resources, id)).also { recent = it }
                }
            } catch (_: Exception) {
                null
            }
        }

        @Suppress("DiscouragedApi")
        private fun read(resources: Resources, id: String): Map<String, String> {
            val compiled = resources.getIdentifier("appfilter", "xml", id)
            if (compiled != 0) return resources.getXml(compiled).use(AppFilter::parse)
            return resources.assets.open("appfilter.xml").use { input ->
                val parser = Xml.newPullParser()
                parser.setInput(input, null)
                AppFilter.parse(parser)
            }
        }

        fun installed(context: Context): List<IconPackChoice> {
            val manager = context.packageManager
            return actions.flatMap { action ->
                try { manager.queryIntentActivities(Intent(action), 0) } catch (_: RuntimeException) { emptyList() }
            }.mapNotNull { it.activityInfo?.applicationInfo }
                .distinctBy { it.packageName }
                .filter { !IconPackKey.parse(it.packageName).isNullOrEmpty() }
                .map { IconPackChoice(it.packageName, manager.getApplicationLabel(it).toString().trim().take(60).ifEmpty { it.packageName }) }
                .sortedBy { it.name.lowercase() }
        }

        fun name(context: Context, id: String): String? = try {
            val manager = context.packageManager
            manager.getApplicationLabel(manager.getApplicationInfo(id, 0)).toString().trim().take(60).ifEmpty { id }
        } catch (_: Exception) {
            null
        }
    }
}
