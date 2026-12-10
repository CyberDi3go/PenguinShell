/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.ui.fake

import android.net.Uri
import io.github.cyberdi3go.penguinshell.api.BackupService

/** Copia de seguridad provisional: siempre falla con «no implementado». */
object FakeBackupService : BackupService {
    override suspend fun export(): Result<String> =
        Result.failure(UnsupportedOperationException("not implemented"))

    override suspend fun import(uri: Uri): Result<Unit> =
        Result.failure(UnsupportedOperationException("not implemented"))
}
