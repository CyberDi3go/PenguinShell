// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.settings

import android.graphics.Rect
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import androidx.compose.foundation.Image
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import org.nivoshell.penguinshell.core.AppMatcher.App

/** The apps that are opened most and are not on Home, in one row within reach of the thumb. */
@Composable
internal fun HandyApps(apps: List<App>, artwork: (App) -> Drawable, onLaunch: (App, Rect) -> Unit, onOptions: (App) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, top = 8.dp, bottom = 2.dp),
        horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
        for (app in apps) key(app.packageName) {
            val place = remember { arrayOfNulls<LayoutCoordinates>(1) }
            Box(Modifier.size(56.dp).pressBounce(depth = .12f).clip(CircleShape).studioFocus(CircleShape)
                .combinedClickable(role = Role.Button, onLongClickLabel = "Opciones de la aplicación", onLongClick = { onOptions(app) }) {
                    val at = place[0]?.takeIf { it.isAttached }?.boundsInWindow()
                    onLaunch(app, if (at == null) Rect() else Rect(at.left.toInt(), at.top.toInt(), at.right.toInt(), at.bottom.toInt()))
                }.semantics { contentDescription = app.label }, contentAlignment = Alignment.Center) {
                val bitmap = (artwork(app) as? BitmapDrawable)?.bitmap
                if (bitmap != null) Image(remember(bitmap) { bitmap.asImageBitmap() }, null,
                    Modifier.size(46.dp).onGloballyPositioned { place[0] = it })
            }
        }
    }
}
