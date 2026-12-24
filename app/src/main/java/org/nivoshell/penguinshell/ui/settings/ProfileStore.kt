// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.settings

import android.content.Context
import android.util.AtomicFile
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.nivoshell.penguinshell.api.TerminalSettings
import org.nivoshell.penguinshell.core.CommandsBootstrap
import org.nivoshell.penguinshell.data.ConfigParser
import org.nivoshell.penguinshell.data.LocalStore
import org.nivoshell.penguinshell.ui.TerminalViewModel
import java.io.File

/** Up to eight profiles in private storage, read the first time a screen or a gesture asks for them. */
internal class ProfileStore(context: Context) {
    private val prefs = context.getSharedPreferences("studio", Context.MODE_PRIVATE)
    private val file = AtomicFile(File(context.filesDir, "profiles.conf"))
    private val gate = Mutex()

    /** Null until the first read. Updated on the main thread. */
    var list by mutableStateOf<List<LauncherProfile>?>(null)
        private set
    var active by mutableStateOf(prefs.getString("profile", null))
        private set

    /** What an accidental change can still return to. Kept in memory only. */
    var undo by mutableStateOf<LauncherSnapshot?>(null)

    suspend fun ensure(): List<LauncherProfile> = gate.withLock {
        list ?: withContext(Dispatchers.IO) { read() }.also { list = it }
    }

    private fun read(): List<LauncherProfile> {
        if (!file.baseFile.exists()) return emptyList()
        return try {
            val result = SettingsFile.parse(file.readFully(), stored = true)
            if (result is SettingsFile.Result.Ok) result.bundle.profiles.orEmpty() else {
                // Keep the unreadable original. The next save must not destroy it.
                file.baseFile.copyTo(File(file.baseFile.path + ".broken"), overwrite = true)
                emptyList()
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    /** False when Android could not write the file. The previous list stays in place. */
    suspend fun replace(next: List<LauncherProfile>): Boolean = gate.withLock {
        val saved = withContext(Dispatchers.IO) {
            try {
                val bytes = SettingsFile.render(SettingsBundle("", profiles = next)).toByteArray()
                val out = file.startWrite()
                try {
                    out.write(bytes)
                    file.finishWrite(out)
                } catch (failure: Exception) {
                    file.failWrite(out)
                    throw failure
                }
                true
            } catch (_: Exception) {
                false
            }
        }
        if (saved) list = next
        saved
    }

    var shifts by mutableStateOf(ProfileShift.parse(prefs.getString("shifts", null)))
        private set

    fun replaceShifts(next: List<ProfileShift>) {
        shifts = next
        prefs.edit { putString("shifts", ProfileShift.render(next)).remove("shiftDone") }
    }

    /** The turn that already changed the profile. A manual change during it is respected. */
    var shiftDone: String?
        get() = prefs.getString("shiftDone", null)
        set(value) = prefs.edit { putString("shiftDone", value) }

    fun use(name: String?) {
        active = name
        prefs.edit { putString("profile", name) }
    }
}

/** Exact state before a profile, an import or a reset. */
internal class LauncherSnapshot(
    val reason: String, val settings: TerminalSettings, val style: Map<String, String>,
    val aliases: Map<String, String>, val tags: Map<String, List<String>>, val hidden: Set<String>,
    val profiles: List<LauncherProfile>, val active: String?
)

/** Changes to the whole launcher. Each one can be undone while the app stays open. */
internal class LauncherSetup(context: Context, private val vm: TerminalViewModel, private val studio: Studio) {
    private val app = context.applicationContext
    private val profiles get() = studio.profiles
    private suspend fun store() = withContext(Dispatchers.IO) { LocalStore.get(app) }

    private suspend fun remember(reason: String) {
        val store = store()
        profiles.undo = LauncherSnapshot(reason, vm.settings.value, studio.style(),
            store.aliases(), store.tags(), store.hidden(), profiles.ensure(), profiles.active)
    }

    suspend fun save(name: String): Boolean {
        val current = profiles.ensure()
        val profile = LauncherProfile.of(name, vm.settings.value, studio.style())
        val next = if (current.any { it.name == name }) current.map { if (it.name == name) profile else it }
            else current + profile
        if (next.size > LauncherProfile.MAX || !profiles.replace(next)) return false
        profiles.use(name)
        return true
    }

    suspend fun remove(profile: LauncherProfile): Boolean {
        if (!profiles.replace(profiles.ensure().filter { it.name != profile.name })) return false
        if (profiles.active == profile.name) profiles.use(null)
        if (profiles.shifts.any { it.profile == profile.name })
            profiles.replaceShifts(profiles.shifts.filter { it.profile != profile.name })
        return true
    }

    suspend fun use(profile: LauncherProfile): Boolean {
        // Check before touching anything.
        val next = profile.settings(vm.settings.value) ?: return false
        remember("cambio a " + profile.name)
        vm.updateSettings { current -> next.copy(user = current.user, host = current.host) }
        studio.applyStyle(profile.style)
        profiles.use(profile.name)
        return true
    }

    /** For the gesture. Returns the new name, or null without a different profile to use. */
    suspend fun next(): String? {
        val all = profiles.ensure()
        if (all.isEmpty()) return null
        val position = all.indexOfFirst { it.name == profiles.active }
        val profile = all[(position + 1) % all.size]
        return profile.name.takeIf { use(profile) }
    }

    /**
     * Changes to the profile of the current turn, once per turn. Unsaved changes are never
     * overwritten: without a clean saved profile in use there is nothing to go back to.
     */
    suspend fun followShift(now: java.time.LocalDateTime = java.time.LocalDateTime.now()): String? {
        if (profiles.shifts.isEmpty()) return null
        val turn = ProfileShift.current(profiles.shifts, now)
        if (turn == null) {
            if (profiles.shiftDone != null) profiles.shiftDone = null
            return null
        }
        if (turn.id == profiles.shiftDone) return null
        val all = profiles.ensure()
        val target = all.find { it.name == turn.shift.profile } ?: return null
        val active = all.find { it.name == profiles.active } ?: return null
        if (!active.matches(vm.settings.value, studio.style())) return null
        profiles.shiftDone = turn.id
        return if (active.name == target.name || !use(target)) null else target.name
    }

    suspend fun wear(look: ReadyLook) {
        remember("estilo " + look.title)
        vm.updateSettings { look.applyTo(it) }
        look.applyTo(studio)
    }

    suspend fun resetMobile() {
        remember("restablecimiento")
        vm.updateSettings { it.withDefaultMobile() }
        studio.mobileWallpaper(MobilePhoto.BLACK)
    }

    suspend fun export(): ByteArray {
        val all = profiles.ensure()
        val store = store()
        val config = ConfigParser.render(vm.settings.value, store.aliases(), store.tags())
        return SettingsFile.render(SettingsBundle(config, studio.style(), store.hidden().toList(), all)).toByteArray()
    }

    suspend fun read(bytes: ByteArray): SettingsFile.Result {
        val aliases = store().aliases()
        return withContext(Dispatchers.Default) {
            val commands = CommandsBootstrap.appRegistry()
            SettingsFile.parse(bytes, { commands.find(it) != null }, aliases)
        }
    }

    suspend fun summary(file: SettingsFile.Result.Ok): SettingsFile.Summary {
        val store = store()
        return SettingsFile.summary(file, vm.settings.value, studio.style(), store.aliases(), store.hidden(), profiles.ensure())
    }

    /** Aliases, groups and hidden apps are added. Importing a file never reveals a hidden app. */
    suspend fun import(file: SettingsFile.Result.Ok): Boolean {
        val current = profiles.ensure()
        val incoming = file.bundle.profiles.orEmpty()
        val merged = current.map { old -> incoming.find { it.name == old.name } ?: old } +
            incoming.filter { new -> current.none { it.name == new.name } }
        if (merged.size > LauncherProfile.MAX) return false
        remember("importación")
        if (merged != current && !profiles.replace(merged)) return false
        val store = store()
        withContext(Dispatchers.IO) {
            for ((name, command) in file.config.aliases) store.setAlias(name, command)
            for ((name, apps) in file.config.tags) store.setTagGroup(name, apps)
            file.bundle.hidden?.let { store.importHidden(store.hidden() + it) }
        }
        vm.updateSettings { file.config.applyTo(it) }
        studio.applyStyle(file.bundle.style)
        profiles.use(null)
        return true
    }

    /** Favorites, names, personal themes, aliases, hidden apps and profiles are kept. */
    suspend fun reset() {
        remember("restablecimiento")
        vm.updateSettings { TerminalSettings(user = it.user, host = it.host, favorites = it.favorites) }
        studio.applyStyle(StudioStyle.factory)
        profiles.use(null)
    }

    suspend fun undo(): Boolean {
        val before = profiles.undo ?: return false
        if (before.profiles != profiles.ensure() && !profiles.replace(before.profiles)) return false
        val store = store()
        withContext(Dispatchers.IO) {
            // Skip a list that did not change. Each call rewrites the whole file.
            if (store.aliases() != before.aliases) store.importData(before.aliases, null, null)
            if (store.tags() != before.tags) store.importTags(before.tags)
            if (store.hidden() != before.hidden) store.importHidden(before.hidden)
        }
        vm.updateSettings { before.settings }
        studio.applyStyle(before.style)
        profiles.use(before.active)
        profiles.undo = null
        return true
    }
}
