/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.data

import android.content.Context
import android.util.AtomicFile
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException

/**
 * Almacén local privado (filesDir, sin copia de seguridad, sin red).
 * Notas, tareas, alias, favoritos e historial persistente en un único JSON
 * escrito de forma atómica. Hilo seguro con un candado sencillo.
 */
class LocalStore private constructor(context: Context) {

    data class Todo(val text: String, val done: Boolean)

    private val file = AtomicFile(File(context.applicationContext.filesDir, "terminal_data.json"))
    private val lock = Any()

 /**
 * el historial vive aparte, en `noBackupFilesDir` (fuera de cualquier copia), con
 * escritura atómica y sin seguir enlaces. Ya no se guarda en `terminal_data.json`.
 */
    val historyStore = org.nivoshell.penguinshell.core.HistoryStore(
        File(context.applicationContext.noBackupFilesDir, org.nivoshell.penguinshell.core.HistoryStore.FILE_NAME),
    )

    private val notes = ArrayList<String>()
    private val todos = ArrayList<Todo>()
    private val aliases = LinkedHashMap<String, String>()
    private val tags = LinkedHashMap<String, MutableList<String>>()
    private val hidden = LinkedHashSet<String>()
    private val usage = LinkedHashMap<String, org.nivoshell.penguinshell.core.AppPrefs.Usage>()

 /** true si `terminal_data.json` aún traía el historial antiguo: se reescribe sin él tras cargar. */
    private var legacyPurge = false

    private var storageReadable = true

    init {
        load()
        if (legacyPurge) synchronized(lock) { save() }
    }

    // A notebook action validates the displayed index against the current lists.
    // Stage at most one write and roll back both lists if the file cannot be committed.
    private var editingNotebook = false

    internal fun <T> withNotebookLock(block: LocalStore.() -> T): T = synchronized(lock) {
        if (!storageReadable) throw IOException("Cuaderno no disponible")
        check(!editingNotebook)
        val oldNotes = notes.toList()
        val oldTasks = todos.toList()
        editingNotebook = true
        try {
            val result = block()
            if (oldNotes != notes || oldTasks != todos) persist()
            result
        } catch (failure: Exception) {
            notes.clear()
            notes.addAll(oldNotes)
            todos.clear()
            todos.addAll(oldTasks)
            throw failure
        } finally {
            editingNotebook = false
        }
    }

 // --- Notas ---
    fun notes(): List<String> = synchronized(lock) { notes.toList() }
    fun addNote(t: String) = mutate { notes += t.take(MAX_TEXT) ; trim(notes, MAX_ITEMS) }
    fun removeNote(i: Int): Boolean = mutateIf { i in notes.indices && notes.removeAt(i).let { true } }
    fun clearNotes() = mutate { notes.clear() }

 // --- Tareas ---
    fun todos(): List<Todo> = synchronized(lock) { todos.toList() }
    fun addTodo(t: String) = mutate { todos += Todo(t.take(MAX_TEXT), false); trim(todos, MAX_ITEMS) }
    fun setTodoDone(i: Int, done: Boolean): Boolean =
        mutateIf { if (i in todos.indices) { todos[i] = todos[i].copy(done = done); true } else false }
    fun removeTodo(i: Int): Boolean = mutateIf { i in todos.indices && todos.removeAt(i).let { true } }
    fun clearTodos(onlyDone: Boolean) = mutate { if (onlyDone) todos.removeAll { it.done } else todos.clear() }

 // --- 1.2.10: grupos de apps ---
    fun tags(): Map<String, List<String>> = synchronized(lock) { tags.mapValues { it.value.toList() } }
 /** null si va bien; si no, el mensaje de error. */
    fun addTag(group: String, pkg: String): String? = synchronized(lock) {
        val err = org.nivoshell.penguinshell.core.AppTags.add(tags, group, pkg)
        if (err == null) save()
        err
    }
    fun removeTag(group: String, pkg: String): Boolean =
        mutateIf { org.nivoshell.penguinshell.core.AppTags.remove(tags, group, pkg) }
    fun deleteTagGroup(group: String): Boolean = mutateIf { tags.remove(group.trim().lowercase()) != null }
 /** 1.2.11: sustituye un grupo entero (desde `config import`); vacío = borrarlo. */
    fun setTagGroup(group: String, pkgs: List<String>) = mutate {
        val g = org.nivoshell.penguinshell.core.AppTags.normName(group) ?: return@mutate
        val clean = org.nivoshell.penguinshell.core.AppTags.sanitize(mapOf(g to pkgs))[g]
        if (clean == null) tags.remove(g)
        else if (g in tags || tags.size < org.nivoshell.penguinshell.core.AppTags.MAX_GROUPS) tags[g] = clean
    }
    fun importTags(t: Map<String, List<String>>) = mutate {
        tags.clear(); tags.putAll(org.nivoshell.penguinshell.core.AppTags.sanitize(t))
    }

 // --- Alias ---
 // 1.2.13: apps ocultas y uso local.
    fun hidden(): Set<String> = synchronized(lock) { hidden.toSet() }
    fun hide(key: String): Boolean = mutateIf {
        org.nivoshell.penguinshell.core.AppPrefs.sanitizeHidden(listOf(key)).firstOrNull()?.let { k ->
            hidden.size < org.nivoshell.penguinshell.core.AppPrefs.MAX_HIDDEN && hidden.add(k)
        } ?: false
    }
    fun unhide(key: String): Boolean = mutateIf { hidden.remove(key.trim()) }
    fun importHidden(list: Collection<String>) = mutate { hidden.clear(); hidden += org.nivoshell.penguinshell.core.AppPrefs.sanitizeHidden(list) }
    fun usage(): Map<String, org.nivoshell.penguinshell.core.AppPrefs.Usage> = synchronized(lock) { usage.toMap() }
    fun recordLaunch(key: String, now: Long = System.currentTimeMillis()) = mutate { org.nivoshell.penguinshell.core.AppPrefs.record(usage, key, now) }
    fun clearUsage() = mutate { usage.clear() }

    fun aliases(): Map<String, String> = synchronized(lock) { aliases.toMap() }
    fun alias(name: String): String? = synchronized(lock) { aliases[name] }
    fun setAlias(name: String, value: String) = mutate { aliases[name] = value.take(MAX_TEXT) }
    fun removeAlias(name: String): Boolean = mutateIf { aliases.remove(name) != null }

 /** Importación desde copia: sustituye solo lo que venga; los alias que tapen comandos se filtran fuera. */
    fun importData(aliases: Map<String, String>?, notes: List<String>?, todos: List<Todo>?) = mutate {
        aliases?.let { a ->
            this.aliases.clear()
            a.entries.take(200).forEach { (k, v) -> if (k.length in 1..32) this.aliases[k] = v.take(MAX_TEXT) }
        }
        notes?.let { n -> this.notes.clear(); this.notes += n.take(MAX_ITEMS).map { it.take(MAX_TEXT) } }
        todos?.let { t -> this.todos.clear(); this.todos += t.take(MAX_ITEMS).map { it.copy(text = it.text.take(MAX_TEXT)) } }
    }

 // --- Historial persistente ---
    fun history(): List<String> = historyStore.entries()
 /** true si se guardó (las líneas con espacio inicial, vacías o con eco apagado no entran: [HistoryRules]). */
    fun appendHistory(line: String, raw: String = line): Boolean = historyStore.append(line, raw)
    fun clearHistory() = historyStore.clear()

    private fun <T> trim(list: MutableList<T>, max: Int) {
        if (list.size > max) list.subList(0, list.size - max).clear()
    }

    private inline fun mutate(block: () -> Unit) = synchronized(lock) { block(); save() }

    private inline fun mutateIf(block: () -> Boolean): Boolean = synchronized(lock) {
        val changed = block()
        if (changed) save()
        changed
    }

    private fun load() = synchronized(lock) {
        val text = try {
            val base = file.baseFile
            if (!base.exists() && !File(base.path + ".bak").exists()) return@synchronized
            file.openRead().use {
                if (it.channel.size() > MAX_FILE_BYTES) throw IOException("Datos demasiado grandes")
                String(it.readBytes(), Charsets.UTF_8)
            }
        } catch (_: Exception) {
            storageReadable = false
            return@synchronized
        }
        try {
            val o = JSONObject(text)
            val newNotes = ArrayList<String>()
            val newTodos = ArrayList<Todo>()
            val newAliases = LinkedHashMap<String, String>()
            val legacyHistory = ArrayList<String>()
            o.optJSONArray("notes")?.let { a ->
                val n = minOf(a.length(), MAX_ITEMS)
                for (i in 0 until n) newNotes += a.optString(i).take(MAX_TEXT)
            }
            o.optJSONArray("todos")?.let { a ->
                val n = minOf(a.length(), MAX_ITEMS)
                for (i in 0 until n) {
                    val t = a.optJSONObject(i) ?: continue
                    newTodos += Todo(t.optString("t").take(MAX_TEXT), t.optBoolean("d"))
                }
            }
            o.optJSONObject("aliases")?.let { m ->
                m.keys().asSequence().take(200).forEach { k ->
                    if (k.length in 1..32) newAliases[k] = m.optString(k).take(MAX_TEXT)
                }
            }
            o.optJSONArray("history")?.let { a ->
 // Si hay de más, nos quedamos con las últimas (las más recientes).
                val start = if (a.length() > MAX_HISTORY) a.length() - MAX_HISTORY else 0
                for (i in start until a.length()) legacyHistory += a.optString(i).take(MAX_TEXT)
            }
 // migración única del historial antiguo (filesDir) al almacén privado sin copia.
 // Se filtra con las reglas nuevas y el JSON se reescribe sin él.
            if (o.has("history")) {
                if (historyStore.entries().isEmpty()) legacyHistory.forEach { historyStore.append(it) }
                legacyPurge = true
            }
            val newTags = LinkedHashMap<String, List<String>>()
            o.optJSONObject("tags")?.let { m ->
                m.keys().asSequence().take(100).forEach { k ->
                    val a = m.optJSONArray(k) ?: return@forEach
                    newTags[k] = (0 until minOf(a.length(), 500)).map { a.optString(it) }
                }
            }
            tags.clear(); tags.putAll(org.nivoshell.penguinshell.core.AppTags.sanitize(newTags))
            val newHidden = ArrayList<String>()
            o.optJSONArray("hidden")?.let { a -> for (i in 0 until minOf(a.length(), 1000)) newHidden += a.optString(i) }
            hidden.clear(); hidden += org.nivoshell.penguinshell.core.AppPrefs.sanitizeHidden(newHidden)
            val newUsage = LinkedHashMap<String, org.nivoshell.penguinshell.core.AppPrefs.Usage>()
            o.optJSONObject("usage")?.let { m ->
                m.keys().asSequence().take(1000).forEach { k ->
                    val u = m.optJSONArray(k) ?: return@forEach
                    newUsage[k] = org.nivoshell.penguinshell.core.AppPrefs.Usage(u.optInt(0), u.optLong(1))
                }
            }
            usage.clear(); usage.putAll(org.nivoshell.penguinshell.core.AppPrefs.sanitizeUsage(newUsage))
            notes.clear(); notes += newNotes
            todos.clear(); todos += newTodos
            aliases.clear(); aliases.putAll(newAliases)
        } catch (_: Exception) {
            // Never replace an unreadable file with an empty store.
            storageReadable = false
            notes.clear(); todos.clear(); aliases.clear(); tags.clear()
            hidden.clear(); usage.clear()
        }
    }

    private fun save() {
        if (!editingNotebook && storageReadable) runCatching { persist() }
    }

    private fun persist() {
        val o = JSONObject()
        o.put("v", 1)
        o.put("notes", JSONArray(notes))
        o.put("todos", JSONArray(todos.map { JSONObject().put("t", it.text).put("d", it.done) }))
        o.put("aliases", JSONObject(aliases as Map<*, *>))
        o.put("tags", JSONObject().also { j -> tags.forEach { (k, v) -> j.put(k, JSONArray(v)) } })
        o.put("hidden", JSONArray(hidden.toList()))
        o.put("usage", JSONObject().also { j -> usage.forEach { (k, u) -> j.put(k, JSONArray().put(u.count).put(u.last)) } })
        val encoded = o.toString().toByteArray(Charsets.UTF_8)
        if (encoded.size > MAX_FILE_BYTES) throw IOException("Datos demasiado grandes")
        val out = file.startWrite()
        try {
            out.write(encoded)
            if (editingNotebook) out.fd.sync()
            file.finishWrite(out)
        } catch (failure: Exception) {
            file.failWrite(out)
            throw failure
        }
        // Some Android implementations only log an unsuccessful rename.
        if (editingNotebook && !file.readFully().contentEquals(encoded)) {
            throw IOException("No se pudo confirmar la escritura")
        }
    }

    companion object {
        @Volatile private var instance: LocalStore? = null

 /** Una sola instancia por proceso: motor y copia de seguridad ven los mismos datos. */
        fun get(context: Context): LocalStore =
            instance ?: synchronized(this) { instance ?: LocalStore(context).also { instance = it } }

        const val MAX_TEXT = 2000
        const val MAX_ITEMS = 500
        const val MAX_HISTORY = 1000
        const val MAX_FILE_BYTES = 8L * 1024 * 1024
    }
}
