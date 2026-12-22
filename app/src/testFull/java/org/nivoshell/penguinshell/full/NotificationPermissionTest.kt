/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.full

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.nivoshell.penguinshell.core.CommandsBootstrap
import org.nivoshell.penguinshell.ui.TerminalViewModel
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/** «notify» y «timer» necesitan POST_NOTIFICATIONS en la Full a partir de Android 13. */
class NotificationPermissionTest {

    private val permission = "android.permission.POST_NOTIFICATIONS"

    private fun file(path: String) = listOf(File("../$path"), File(path)).first { it.exists() }

    /** Valores de tools:node de cada declaración del permiso ("" si no lleva ninguno). */
    private fun declarations(sourceSet: String): List<String> {
        val root = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }
            .newDocumentBuilder().parse(file("app/src/$sourceSet/AndroidManifest.xml")).documentElement
        val nodes = root.getElementsByTagName("uses-permission")
        return (0 until nodes.length).map { nodes.item(it) as Element }
            .filter { it.getAttributeNS("http://schemas.android.com/apk/res/android", "name") == permission }
            .map { it.getAttributeNS("http://schemas.android.com/tools", "node") }
    }

    @Test fun fullConservaElPermisoDeclaradoEnMain() {
        assertEquals(listOf(""), declarations("main"))
        assertTrue("La Full no debe quitar $permission", declarations("full").none { it.startsWith("remove") })
    }

    @Test fun lasOrdenesExistenYLaUiPuedePedirElPermiso() {
        val registry = CommandsBootstrap.buildRegistry()
        assertTrue(registry.find("notify") != null && registry.find("timer") != null)
        assertTrue(permission in TerminalViewModel.ALLOWED_PERMISSIONS)
    }

    @Test fun laVerificacionDeLaApkAdmiteElPermiso() {
        assertTrue(file("packaging/verify.py").readLines().single { it.startsWith("allowed=") }.contains("'$permission'"))
        assertTrue(file("compilar-full-release.sh").readLines().single { it.startsWith("ALLOWED_RE=") }.contains("|POST_NOTIFICATIONS|"))
    }
}
