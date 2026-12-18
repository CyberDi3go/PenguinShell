// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.nivoshell.penguinshell.ui.components.TermFont
import org.nivoshell.penguinshell.ui.terminal.CrtOverlay
import org.nivoshell.penguinshell.ui.terminal.CrtStyle
import org.nivoshell.penguinshell.ui.theme.TerminalTheme

/** Show a single pass whenever the user changes a setting. No real shell data. */
@Composable
internal fun CrtPreview(strength: Int, speed: Int, theme: TerminalTheme) {
    var visible by remember { mutableStateOf(false) }
    Box(
        Modifier.fillMaxWidth().height(64.dp).clip(RoundedCornerShape(14.dp))
            .background(theme.background).onGloballyPositioned { visible = it.boundsInWindow().height > 0f },
        contentAlignment = Alignment.CenterStart,
    ) {
        BasicText("~ $  xfce", Modifier.padding(horizontal = 16.dp),
            style = TextStyle(color = theme.prompt, fontSize = 17.sp, fontFamily = TermFont))
        if (visible) CrtOverlay(theme, Modifier.matchParentSize(), CrtStyle(strength, speed), preview = true)
    }
}
