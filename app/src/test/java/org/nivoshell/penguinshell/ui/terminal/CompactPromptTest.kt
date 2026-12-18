// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.terminal

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CompactPromptTest {
    @Test fun currentAndSubmittedPromptsUseTheSameDirectoryAndMode() {
        for (linux in listOf(false, true)) {
            for (compact in listOf(false, true)) {
                val typed = PromptSource.resolve(
                    "guest", "phone", linux, "", bashIdle = true,
                    root = false, cwd = "~/docs", compact = compact,
                )
                val submitted = UnifiedPrompt.format(
                    UnifiedPrompt.Inputs("guest", "phone", linux, "~/docs", root = false, compact = compact)
                )
                assertFalse(typed.plain)
                assertEquals(if (compact) "~/docs › " else "guest@phone:~/docs $ ", typed.text)
                assertEquals(submitted, typed.text)
            }
        }
    }

    @Test fun compactPromptRetainsRootIndicatorUntilLinuxStops() {
        fun render(linux: Boolean) = PromptSource.resolve(
            "guest", "phone", linux, "", bashIdle = true, root = true, compact = true,
        ).text
        assertEquals("~# ", render(true))
        assertEquals("~ › ", render(false))
    }

    @Test fun programPromptsAreNeverReplacedWithLauncherText() {
        for (raw in listOf("Password: ", ">>> ", "guest@phone:~ $ ", "")) {
            val line = PromptSource.resolve("guest", "phone", true, raw, bashIdle = false, compact = true)
            assertTrue(line.plain)
            assertEquals(raw, line.text)
        }
    }

    @Test fun compactPromptKeepsAnUnmarkedShellsDirectory() {
        val line = PromptSource.resolve("guest", "phone", true, "root@phone:/tmp# ", compact = true)
        assertFalse(line.plain)
        assertEquals("/tmp# ", line.text)
    }

    @Test fun compactPromptSanitizesAndTruncatesPaths() {
        val path = "\u001b[31m/tmp\n/" + "dir/".repeat(80) + "end\u202e"
        val line = PromptSource.resolve("guest", "phone", false, "", cwd = path, compact = true)
        assertTrue(line.text.startsWith("…/"))
        assertTrue(line.text.endsWith("/end › "))
        assertTrue(line.text.length <= UnifiedPrompt.MAX_CWD + 3)
        assertFalse(line.text.any(PromptText::isControl))
        assertEquals("/tmp › ", PromptSource.resolve("guest", "phone", false, "",
            cwd = "\u001b[31m/tmp\n\u202e", compact = true).text)
    }
}
