/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.ui.fake

import android.net.Uri
import org.nivoshell.penguinshell.api.BackupService

/** Copia de seguridad provisional: siempre falla con «no implementado». */
object FakeBackupService : BackupService {
    override suspend fun export(): Result<String> =
        Result.failure(UnsupportedOperationException("not implemented"))

    override suspend fun import(uri: Uri): Result<Unit> =
        Result.failure(UnsupportedOperationException("not implemented"))
}
