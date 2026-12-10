/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.api

/**
 * predicción en gris dentro de la sesión Linux (contrato UI ↔ LÓGICA).
 *
 * [predict] recibe la línea local tal cual (sin enviar aún al pty) y el directorio actual de la
 * sesión ([cwd], sacado del OSC 7 del shell, o null si no se conoce). Devuelve SOLO el sufijo que
 * falta (lo que se pinta en gris tras el cursor), o null si no hay predicción. Se llama fuera del
 * hilo principal; debe ser rápido, local y sin red.
 */
fun interface SessionPredictor {
    fun predict(line: String, cwd: String?): String?
}
