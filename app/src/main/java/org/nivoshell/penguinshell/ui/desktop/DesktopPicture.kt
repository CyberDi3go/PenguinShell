// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.desktop

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.os.Environment
import android.provider.MediaStore
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Saves a picture of Xfce or of the terminal in the gallery, without any storage permission.
 * It holds the launcher alone: no Android notifications, location or device name. */
internal object DesktopPicture {
    const val FOLDER = "Xfce"

    fun name(time: Date, label: String = FOLDER): String = "$label " + SimpleDateFormat("yyyy-MM-dd HH.mm.ss", Locale.ROOT).format(time) + ".png"

    /** [label] names both the folder and the file. */
    fun save(context: Context, picture: Bitmap, label: String = FOLDER): Boolean {
        val store = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, name(Date(), label))
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/" + label)
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val uri = runCatching { store.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) }.getOrNull() ?: return false
        return try {
            val done = store.openOutputStream(uri)?.use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }
            if (done != true) throw IOException()
            store.update(uri, ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }, null, null) == 1
        } catch (_: Exception) {
            runCatching { store.delete(uri, null, null) } // Never leave half a picture behind.
            false
        }
    }
}
