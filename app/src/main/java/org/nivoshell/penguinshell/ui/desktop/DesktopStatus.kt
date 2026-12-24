// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.desktop

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.*
import org.nivoshell.penguinshell.ui.LocalAnimationsEnabled

/** Opening, closing and errors. A null step means there is nothing to wait for.
 * It only draws when a real step is reached, so Debian has the processor to itself. */
@Composable
internal fun Status(title: String, text: String, step: Int?, leave: () -> Unit,
                    retry: (() -> Unit)? = null, resetStart: (() -> Unit)? = null, cancel: (() -> Unit)? = null) {
    Box(Modifier.fillMaxSize().background(base), contentAlignment = Alignment.Center) {
        Column(Modifier.windowInsetsPadding(controlInsets()).widthIn(max = 420.dp)
            .verticalScroll(rememberScrollState()).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Label(title, 20)
                Label(text, 14, muted)
            }
            if (step != null) StepLine(step)
            Spacer(Modifier.height(10.dp))
            if (retry != null) Action("Reintentar", solid = true, onClick = retry)
            Action(RETURN_LABEL, onClick = leave)
            if (resetStart != null) Action("Iniciar siempre en la terminal", onClick = resetStart)
            if (cancel != null) Action("Cancelar inicio", true, onClick = cancel)
        }
    }
}

@Composable
private fun StepLine(step: Int) {
    val ink = LocalInk.current
    val done = animateFloatAsState((step + 1) / 5f,
        if (LocalAnimationsEnabled.current) tween(200) else snap(), label = "Paso de la apertura")
    Spacer(Modifier.padding(top = 12.dp).size(128.dp, 2.dp).semantics {
        progressBarRangeInfo = ProgressBarRangeInfo(step + 1f, 0f..5f, 4)
        contentDescription = "Paso ${step + 1} de 5"
    }.drawBehind {
        drawRect(white.copy(alpha = .12f))
        drawRect(ink, size = Size(size.width * done.value, size.height))
    })
}
