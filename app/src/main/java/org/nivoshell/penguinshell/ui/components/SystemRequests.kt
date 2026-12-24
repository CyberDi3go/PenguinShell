/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.ui.components

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import org.nivoshell.penguinshell.ui.PermissionRequest
import org.nivoshell.penguinshell.ui.TerminalViewModel

/**
 * Peticiones al sistema que nacen de órdenes del motor:
 * - permisos en el momento de uso (lista cerrada en TerminalViewModel.ALLOWED_PERMISSIONS);
 * - la copia de la ventana de `screenshot` y los selectores de `config export file` y `config import`;
 * - SAF para el ZIP de documentos y la copia de Debian (CreateDocument / OpenDocument).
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
    var filesExportOpen by rememberSaveable { mutableStateOf(false) }
    val filesExportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        filesExportOpen = false
        vm.onFilesExportDestination(uri)
    }
    val filesExportName = vm.pendingFilesExport
    LaunchedEffect(filesExportName) {
        val name = filesExportName ?: return@LaunchedEffect
        if (filesExportOpen) return@LaunchedEffect
        filesExportOpen = true
        try {
            filesExportLauncher.launch(name)
        } catch (_: Exception) {
            filesExportOpen = false
            vm.onFilesExportDestination(null)
        }
    }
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

    var configExportOpen by rememberSaveable { mutableStateOf(false) }
    val configExportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        configExportOpen = false
        vm.onConfigExportDestination(uri)
    }
    val configExport = vm.pendingConfigExport
    LaunchedEffect(configExport) {
        val name = configExport?.first ?: return@LaunchedEffect
        if (configExportOpen) return@LaunchedEffect
        configExportOpen = true
        try {
            configExportLauncher.launch(name)
        } catch (_: Exception) {
            configExportOpen = false
            vm.onConfigExportDestination(null)
        }
    }
    var configImportOpen by rememberSaveable { mutableStateOf(false) }
    val configImportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        configImportOpen = false
        vm.onConfigImportPicked(uri)
    }
    val pickConfigImport = vm.pickConfigImport
    LaunchedEffect(pickConfigImport) {
        if (!pickConfigImport || configImportOpen) return@LaunchedEffect
        configImportOpen = true
        try {
            configImportLauncher.launch(arrayOf("text/plain", "application/octet-stream", "*/*"))
        } catch (_: Exception) {
            configImportOpen = false
            vm.onConfigImportPicked(null)
        }
    }

    // A capture from before a rotation is not taken again.
    var captured by remember { mutableIntStateOf(vm.captureTick) }
    LaunchedEffect(vm.captureTick) {
        if (vm.captureTick == captured) return@LaunchedEffect
        captured = vm.captureTick
        // Let the frame with the command reach the screen first.
        repeat(2) { withFrameNanos { } }
        val window = context.findActivity()?.window ?: return@LaunchedEffect vm.saveCapture(null)
        copyWindow(window, vm::saveCapture)
    }
}

/** The window as it is on screen, or null. PixelCopy also reads what the GPU draws. */
private fun copyWindow(window: android.view.Window, done: (android.graphics.Bitmap?) -> Unit) {
    val view = window.decorView
    val picture = try {
        android.graphics.Bitmap.createBitmap(view.width, view.height, android.graphics.Bitmap.Config.ARGB_8888)
    } catch (_: Throwable) {
        return done(null)
    }
    try {
        android.view.PixelCopy.request(window, picture, { result ->
            if (result == android.view.PixelCopy.SUCCESS) done(picture) else { picture.recycle(); done(null) }
        }, android.os.Handler(android.os.Looper.getMainLooper()))
    } catch (_: IllegalArgumentException) {
        picture.recycle()
        done(null)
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
