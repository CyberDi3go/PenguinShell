// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.settings

/** Available space in dp, after system bars and the keyboard. Use window
 * dimensions rather than orientation so split screen follows the same rules. */
internal object StudioLayout {
    fun showInitial(width: Float, scale: Float) = scale <= 1.5f && width >= 148f + 144f * scale

    fun compactSearch(width: Float, height: Float, scale: Float): Boolean =
        height < 300f + 94f * (scale - 1f).coerceAtLeast(0f) || (width >= 480f && height < 420f)

    fun compactDialog(height: Float, scale: Float) =
        height < 260f + 86f * (scale - 1f).coerceAtLeast(0f)

    // Keep room for the editor, its clear button and, on Apps, the back button.
    fun iconDone(width: Float, scale: Float, back: Boolean) =
        width < 178f + 76f * scale + (if (back) 54f else 0f)

    // Three 48 dp actions and two gaps, with enough space left to read the name.
    fun stackedFavorite(width: Float, scale: Float) = width < 164f + 118f * scale
}
