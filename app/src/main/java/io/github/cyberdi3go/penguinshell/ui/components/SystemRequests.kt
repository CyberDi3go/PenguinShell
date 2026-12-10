/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.ui.components

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import io.github.cyberdi3go.penguinshell.ui.PermissionRequest
import io.github.cyberdi3go.penguinshell.ui.TerminalViewModel

/**
 * Peticiones al sistema que nacen de órdenes del motor:
 * - permisos en el momento de uso (lista cerrada en TerminalViewModel.ALLOWED_PERMISSIONS);
 * - SAF solo para el backup único (CreateDocument gzip / OpenDocument).
 * Se compone en la raíz para que los resultados lleguen aunque cambie la pantalla.
 * Nunca pide nada al arrancar: solo reacciona a una petición pendiente.
 */
@Composable
fun SystemRequests(vm: TerminalViewModel) {
    val context = LocalContext.current
    var inFlight by remember { mutableStateOf<PermissionRequest?>(null) }
 // Sobrevive a la recreación (rotación con el diálogo abierto): evita relanzar el
 // diálogo o el selector y deja que el resultado llegue a la petición del ViewModel.
    var permDialogOpen by rememberSaveable { mutableStateOf(false) }

    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        permDialogOpen = false
        val req = inFlight ?: vm.pendingPermission ?: return@rememberLauncherForActivityResult
        inFlight = null
        val activity = context.findActivity()
 // Denegado y sin "rationale" tras pedirlo = denegado de forma permanente (o por política).
        val permanent = !granted && activity != null &&
            !activity.shouldShowRequestPermissionRationale(req.permission)
        vm.onPermissionResult(req, granted, permanent)
    }

    val pending = vm.pendingPermission
    LaunchedEffect(pending) {
        val req = pending ?: return@LaunchedEffect
        if (inFlight != null || permDialogOpen) return@LaunchedEffect
        when {
            ContextCompat.checkSelfPermission(context, req.permission) == PackageManager.PERMISSION_GRANTED ->
                vm.onPermissionResult(req, granted = true, permanentlyDenied = false)
            !isDeclared(context, req.permission) ->
                vm.onPermissionResult(req, granted = false, permanentlyDenied = false, notDeclared = true)
            else -> {
                inFlight = req
                permDialogOpen = true
                try {
                    permLauncher.launch(req.permission)
                } catch (_: Throwable) {
                    inFlight = null
                    permDialogOpen = false
                    vm.onPermissionResult(req, granted = false, permanentlyDenied = false)
                }
            }
        }
    }

 // copia de seguridad única (ajustes + home + distro) vía selector del sistema.
 // Sin permisos de almacenamiento, sin carpeta fija y sin persistir permisos del URI.
    var backupExportOpen by rememberSaveable { mutableStateOf(false) }
    var backupImportOpen by rememberSaveable { mutableStateOf(false) }
    val backupExportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/gzip")) { uri ->
        backupExportOpen = false
        vm.onBackupExportDestination(uri)
    }
    val backupImportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        backupImportOpen = false
        vm.onBackupImportPicked(uri)
    }
    val backupExportName = vm.pendingBackupExport
    LaunchedEffect(backupExportName) {
        val name = backupExportName ?: return@LaunchedEffect
        if (backupExportOpen) return@LaunchedEffect
        backupExportOpen = true
        try {
            backupExportLauncher.launch(name)
        } catch (_: Throwable) {
            backupExportOpen = false
            vm.onBackupExportDestination(null)
        }
    }
    val pickBackupImport = vm.pickBackupImport
    LaunchedEffect(pickBackupImport) {
        if (!pickBackupImport) return@LaunchedEffect
        if (backupImportOpen) return@LaunchedEffect
        backupImportOpen = true
        try {
            backupImportLauncher.launch(arrayOf("application/gzip", "application/x-gzip", "application/octet-stream", "*/*"))
        } catch (_: Throwable) {
            backupImportOpen = false
            vm.onBackupImportPicked(null)
        }
    }
}

/** Sin el permiso en el manifiesto Android lo deniega sin diálogo: se avisa en vez de pedirlo. */
private fun isDeclared(context: Context, permission: String): Boolean = try {
    val info = context.packageManager.getPackageInfo(context.packageName, PackageManager.GET_PERMISSIONS)
    info.requestedPermissions?.contains(permission) == true
} catch (_: Throwable) {
    false
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
