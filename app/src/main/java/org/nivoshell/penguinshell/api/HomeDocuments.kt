// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.api

import java.io.InputStream
import java.io.OutputStream

/** Opaque keys are live filesystem identities, never serialized or displayed. */
data class HomeEntry(val name: String, val folder: Boolean, val size: Long, val modified: Long, val identity: Any)
data class HomeListing(val path: List<HomeEntry>, val entries: List<HomeEntry>, val limited: Boolean, val homeKey: Any)

interface HomeDocuments {
    fun list(path: List<HomeEntry>, homeKey: Any? = null): HomeListing
    fun save(folder: HomeListing, name: String, input: InputStream, expected: Long, progress: (Long) -> Unit): String
    fun send(folder: HomeListing, entry: HomeEntry, out: OutputStream, progress: (Long) -> Unit)
}

class HomeSpaceException : java.io.IOException()
