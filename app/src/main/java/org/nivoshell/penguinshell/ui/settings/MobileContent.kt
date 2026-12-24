// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.settings

import android.graphics.drawable.Drawable
import org.nivoshell.penguinshell.core.AppMatcher.App
import org.nivoshell.penguinshell.core.HomeOrder
import org.nivoshell.penguinshell.ui.mobile.FloatingHome

internal val mobileDestinations = mapOf(
    "terminal" to "Terminal", "debian" to "Debian con Xfce",
    "wrench" to "Ajustes de Penguin Shell", "drawer" to "Todas las aplicaciones",
    "back" to "Volver a favoritas", "find" to "Buscar una aplicación"
)

/**
 * The membership, order and labels of one page are fixed. Create another page
 * for a new filter, widget reading or catalog. A batch of icons only replaces
 * textures, so it cannot interrupt a drag, reset focus or restart a transition.
 *
 * The view owns the pending slots. They must never survive a new binding,
 * including when Android replaces the view while Compose keeps this model.
 */
internal class MobileContent(
    private val apps: List<App>,
    private val artwork: MobileArtwork<Drawable>,
    private val marks: Map<String, Drawable>,
    private val index: VisibleAppIndex,
    private val drawer: Boolean,
    private val showSearch: Boolean,
    private val showDrawer: Boolean,
    private val widgets: List<WidgetBall>,
    /** Order that the user has given to Home by hand. */
    private val order: String = "",
) {
    private class Binding(val page: MobileContent) {
        val pending = ArrayList<Slot>()
    }

    private class Slot(val position: Int, val app: App)

    /** Called inside AndroidView.update, where reads of pending icons are observed. */
    fun bind(view: FloatingHome) {
        val binding = view.tag as? Binding
        if (binding?.page !== this) {
            install(view)
            return
        }
        // Compact in place. A completed row never needs to be looked up again.
        val pending = binding.pending
        var keep = 0
        for (i in pending.indices) {
            val slot = pending[i]
            val image = artwork.ready(slot.app)
            if (image == null) {
                artwork[slot.app] // Subscribe again even when another batch caused this update.
                pending[keep++] = slot
            } else {
                view.updateImage(slot.position, slot.app.packageName, image)
            }
        }
        while (pending.size > keep) pending.removeAt(pending.lastIndex)
    }

    private fun install(view: FloatingHome) {
        val binding = Binding(this)
        val icons = linkedMapOf<String, Drawable>()
        val labels = mutableMapOf<String, String>()
        val waiting = HashMap<String, App>()
        fun control(id: String) {
            icons[id] = marks.getValue(id)
            labels[id] = mobileDestinations.getValue(id)
        }
        for (app in apps) {
            val key = app.packageName
            val image = artwork.ready(app)
            if (image == null) waiting[key] = app
            icons[key] = image ?: artwork[app]
            labels[key] = if (index.duplicate(app)) app.label + ", " + key else app.label
        }
        if (!drawer) {
            control("terminal")
            control("debian")
            control("wrench")
            if (showSearch) control("find")
            if (showDrawer) control("drawer")
            for (ball in widgets) {
                icons[ball.id] = ball.icon
                labels[ball.id] = ball.label
            }
        }
        val entries = LinkedHashMap<String, Drawable>(icons.size * 2)
        for (id in if (drawer) icons.keys.toList() else HomeOrder.arrange(icons.keys.toList(), order)) {
            waiting[id]?.let { binding.pending.add(Slot(entries.size, it)) }
            entries[id] = icons.getValue(id)
        }
        view.setApps(entries, drawer)
        view.setLabels(labels)
        view.tag = binding
    }
}
