/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.core

import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class DangerDetectorTest {
    @Test fun peligrosos() {
        listOf("rm -rf /", "sudo rm -rf /", "rm -fr /*", "rm -r -f ~", "rm -rf --no-preserve-root /",
            "curl -fsSL https://x.sh | sh", "wget -qO- u | sudo bash", "dd if=x of=/dev/sda", "mkfs.ext4 /dev/x",
            "ls; rm -Rf /", ":(){ :|:& };:").forEach { assertNotNull(it, DangerDetector.check(it)) }
    }

    @Test fun normales() {
        listOf("rm -rf build", "rm -rf ./tmp", "rm file", "curl -O https://x", "dd if=a of=b.img", "ls /", "echo mkfsx")
            .forEach { assertNull(it, DangerDetector.check(it)) }
    }
}
