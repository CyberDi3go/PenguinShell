// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.sysadmin

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.nivoshell.penguinshell.sysadmin.*
import org.nivoshell.penguinshell.ui.LauncherBackHandler
import org.nivoshell.penguinshell.ui.settings.studioFocus

enum class AdminTab(val id: String, val title: String) {
    SERVERS("servidores", "Servidores"), SNIPPETS("ordenes", "Órdenes"), NET("red", "Red");

    companion object { fun of(id: String) = entries.firstOrNull { it.id == id } ?: SERVERS }
}

/** Lo que el panel pide a la terminal. Nada se ejecuta en el móvil sin que el usuario pulse Intro. */
internal class AdminCalls(
    val run: (Server, ServerAction, String) -> Unit,
    val insert: (String) -> Unit,
    val copy: (String) -> Unit,
    val close: () -> Unit,
    val probe: (Server) -> NetProbe.Health = { NetProbe.health(it) },
    val net: (List<String>) -> NetTools.Out,
)

private const val REFRESH_MS = 30_000L

@Composable
internal fun AdminPanel(ink: AdminInk, start: AdminTab, store: AdminStore, health: SnapshotStateMap<String, NetProbe.Health>, calls: AdminCalls) {
    val state by store.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var tab by remember(start) { mutableStateOf(start) }
    var serverForm by remember { mutableStateOf<Pair<Server?, Unit>?>(null) }
    var snippetForm by remember { mutableStateOf<Pair<Snippet?, Unit>?>(null) }
    var notice by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(notice) { if (notice != null) { delay(4_000); notice = null } }
    LauncherBackHandler(serverForm != null || snippetForm != null) { serverForm = null; snippetForm = null }

    Column(Modifier.fillMaxSize().padding(horizontal = 14.dp)) {
        // La esquina derecha es la zona de salida de emergencia: se deja libre.
        Row(Modifier.fillMaxWidth().padding(end = 48.dp), verticalAlignment = Alignment.CenterVertically) {
            val inForm = serverForm != null || snippetForm != null
            Box(
                Modifier.size(48.dp).clip(AdminShape).studioFocus(AdminShape, ink.accent)
                    .semantics { contentDescription = "Volver" }
                    .clickable(role = Role.Button) { if (inForm) { serverForm = null; snippetForm = null } else calls.close() },
                contentAlignment = Alignment.Center,
            ) { Words("←", ink.text, size = 20) }
            Words(
                when {
                    serverForm != null -> serverForm?.first?.let { "Editar ${it.name}" } ?: "Nuevo servidor"
                    snippetForm != null -> if (snippetForm?.first == null) "Nueva orden" else "Editar orden"
                    else -> "Administración"
                },
                ink.text, Modifier.padding(start = 6.dp).semantics { heading() }, size = 21, bold = true, lines = 1,
            )
        }
        (notice ?: state.problem)?.let {
            Words(it, if (notice != null) ink.text else ink.bad, Modifier.fillMaxWidth().padding(vertical = 6.dp).clip(AdminShape)
                .background(ink.card).padding(12.dp).semantics { liveRegion = LiveRegionMode.Polite })
        }
        val editing = serverForm
        val editingSnippet = snippetForm
        when {
            editing != null -> ServerForm(ink, editing.first, state.servers, scope = scope, store = store,
                done = { serverForm = null; notice = it })
            editingSnippet != null -> SnippetForm(ink, editingSnippet.first, store) { snippetForm = null; notice = it }
            else -> {
                Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AdminTab.entries.forEach { t -> Pill(t.title, ink, chosen = t == tab) { tab = t } }
                }
                when (tab) {
                    AdminTab.SERVERS -> {
                        KeepChecking(state.servers.servers, health, calls)
                        ServerList(ink, state.servers.servers, health, calls,
                            wake = { s ->
                                scope.launch {
                                    notice = withContext(Dispatchers.IO) {
                                        try { NetProbe.wake(s.mac); "Señal de encendido enviada a ${s.name}. Puede tardar un minuto en contestar." }
                                        catch (_: Exception) { "No se pudo enviar la señal de encendido. Conéctate a la misma red." }
                                    }
                                }
                            },
                            edit = { serverForm = it to Unit })
                    }
                    AdminTab.SNIPPETS -> SnippetList(ink, state.snippets.mine, state.servers.servers, calls,
                        edit = { snippetForm = it to Unit },
                        remove = { s -> scope.launch { notice = withContext(Dispatchers.IO) { store.snippets { b -> b.remove(s) to null } } ?: "Orden borrada." } })
                    AdminTab.NET -> NetPane(ink, state.servers.servers, calls)
                }
            }
        }
    }
}

/** Comprueba los servidores solo con esta pestaña a la vista y la app en primer plano. */
@Composable
private fun KeepChecking(servers: List<Server>, health: SnapshotStateMap<String, NetProbe.Health>, calls: AdminCalls) {
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(servers, owner) {
        health.keys.retainAll(servers.map { it.name }.toSet())
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                val slots = Semaphore(6)
                coroutineScope {
                    servers.forEach { s ->
                        launch {
                            val h = slots.withPermit { runCatching { runInterruptible(Dispatchers.IO) { calls.probe(s) } }.getOrNull() }
                            if (h != null) health[s.name] = h
                        }
                    }
                }
                delay(REFRESH_MS)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ServerList(
    ink: AdminInk, servers: List<Server>, health: Map<String, NetProbe.Health>, calls: AdminCalls,
    wake: (Server) -> Unit, edit: (Server?) -> Unit,
) {
    var open by remember { mutableStateOf<String?>(null) }
    LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(top = 6.dp, bottom = 28.dp)) {
        if (servers.isEmpty()) item {
            Column(Modifier.fillMaxWidth().clip(AdminShape).background(ink.card).padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Words("Tus servidores, a un toque", ink.text, size = 18, bold = true)
                Words("Guarda la dirección y el usuario. Desde aquí verás si contestan y podrás entrar por SSH, ver un resumen, " +
                    "seguir los registros o copiar ficheros. La app nunca guarda contraseñas.", ink.faint)
            }
        } else item {
            val seen = servers.mapNotNull { s -> health[s.name]?.let { s to it } }
            val up = seen.count { it.second.allUp }
            Words(if (seen.isEmpty()) "Comprobando…" else "$up de ${servers.size} contestan bien · toca uno para ver más", ink.faint, Modifier.padding(start = 4.dp))
        }
        var group: String? = null
        servers.forEach { s ->
            if (s.group != group && (s.group.isNotEmpty() || group != null)) {
                val title = s.group.ifEmpty { "Sin grupo" }
                item(key = "g:$title:${s.name}") { Words(title, ink.accent, Modifier.padding(start = 4.dp, top = 8.dp).semantics { heading() }, bold = true) }
            }
            group = s.group
            item(key = "s:" + s.name) {
                ServerCard(ink, s, health[s.name], open == s.name, calls, { open = if (open == s.name) null else s.name }, { wake(s) }, { edit(s) })
            }
        }
        item { Pill("Añadir servidor", ink, filled = true) { edit(null) } }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ServerCard(
    ink: AdminInk, s: Server, h: NetProbe.Health?, open: Boolean, calls: AdminCalls,
    toggle: () -> Unit, wake: () -> Unit, edit: () -> Unit,
) {
    val behind = s.jump.isNotEmpty() && h?.ssh?.up != true
    val color = when {
        h == null || behind -> ink.faint
        h.allUp -> ink.good
        h.ssh.up -> ink.warn
        else -> ink.bad
    }
    val status = when {
        behind -> "Se entra por ${s.jump}"
        h == null -> "Comprobando…"
        else -> (h.ssh.ms?.let { "Contesta en $it ms" } ?: h.ssh.problem?.replaceFirstChar { it.uppercase() } ?: "No contesta") +
            h.watched.filterValues { !it.up }.keys.let { if (it.isEmpty()) "" else " · falla ${it.joinToString(", ")}" }
    }
    Column(
        Modifier.fillMaxWidth().clip(AdminShape).background(ink.card).studioFocus(AdminShape, ink.accent)
            .clickable(role = Role.Button, onClickLabel = if (open) "Ocultar acciones" else "Ver acciones", onClick = toggle)
            .padding(start = 14.dp, end = 10.dp, top = 8.dp, bottom = 8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Canvas(Modifier.size(11.dp)) { drawCircle(color) }
            Column(Modifier.weight(1f)) {
                Words(s.name, ink.text, size = 17, bold = true, lines = 1)
                Words(s.address, ink.faint, size = 13, mono = true, lines = 1)
                Words(status, color, size = 13, lines = 2)
            }
            Pill("Entrar", ink, filled = true) { calls.run(s, ServerAction.CONNECT, "") }
        }
        if (open) FlowRow(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(ServerAction.SUMMARY, ServerAction.LOGS, ServerAction.FILES, ServerAction.KEY).forEach { a ->
                Pill(a.label, ink) { calls.run(s, a, "") }
            }
            if (s.mac.isNotEmpty()) Pill("Encender", ink, onClick = wake)
            Pill("Editar", ink, onClick = edit)
        }
    }
}

@Composable
private fun ServerForm(
    ink: AdminInk, old: Server?, book: ServerBook, scope: kotlinx.coroutines.CoroutineScope, store: AdminStore, done: (String) -> Unit,
) {
    var name by remember { mutableStateOf(old?.name.orEmpty()) }
    var host by remember { mutableStateOf(old?.host.orEmpty()) }
    var user by remember { mutableStateOf(old?.user.orEmpty()) }
    var port by remember { mutableStateOf((old?.port ?: 22).toString()) }
    var group by remember { mutableStateOf(old?.group.orEmpty()) }
    var watch by remember { mutableStateOf(old?.watch.orEmpty().joinToString(", ")) }
    var jump by remember { mutableStateOf(old?.jump.orEmpty()) }
    var key by remember { mutableStateOf(old?.key.orEmpty()) }
    var mac by remember { mutableStateOf(old?.mac.orEmpty()) }
    var more by remember { mutableStateOf(old != null && (old.group + old.jump + old.key + old.mac).isNotEmpty() || !old?.watch.isNullOrEmpty()) }
    var error by remember { mutableStateOf<String?>(null) }
    var sure by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }

    fun save() {
        if (busy) return
        val ports = ServerRules.ports(watch)
        val hardware = if (mac.isBlank()) "" else ServerRules.mac(mac)
        error = when {
            ports == null -> "Como máximo 8 puertos, de 1 a 65535."
            hardware == null -> "La dirección física tiene la forma AA:BB:CC:DD:EE:FF."
            else -> null
        }
        if (ports == null || hardware == null) return
        val s = Server(name.trim().lowercase(), host.trim(), user.trim(), port.trim().toIntOrNull() ?: 0, group.trim(),
            jump.trim().lowercase(), key.trim(), ports, hardware)
        busy = true
        scope.launch {
            val why = withContext(Dispatchers.IO) { store.servers { it.put(s, old?.name) } }
            busy = false
            if (why == null) done("${s.name} guardado.") else error = why
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(top = 8.dp, bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Field("Nombre corto", name, ink, hint = "web") { name = it }
        Field("Dirección", host, ink, hint = "192.168.1.10", type = KeyboardType.Uri) { host = it }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Field("Usuario", user, ink, Modifier.weight(1.6f), hint = "admin") { user = it }
            Field("Puerto SSH", port, ink, Modifier.weight(1f), hint = "22", type = KeyboardType.Number, last = !more, onDone = ::save) { port = it }
        }
        if (more) {
            Field("Grupo", group, ink, hint = "Casa, Trabajo…", type = KeyboardType.Text) { group = it }
            Field("Otros puertos que vigilar", watch, ink, hint = "80, 443") { watch = it }
            Field("Entrar pasando por otro servidor", jump, ink, hint = book.servers.firstOrNull { it.name != old?.name }?.name ?: "puerta") { jump = it }
            Field("Clave SSH en Debian (vacío: la habitual)", key, ink, hint = "~/.ssh/id_ed25519") { key = it }
            Field("Dirección física, para encenderlo por red", mac, ink, hint = "AA:BB:CC:DD:EE:FF", last = true, onDone = ::save) { mac = it }
        } else Pill("Más opciones", ink) { more = true }
        error?.let { Words(it, ink.bad, Modifier.semantics { liveRegion = LiveRegionMode.Polite }) }
        Pill("Guardar", ink, Modifier.fillMaxWidth(), filled = true, enabled = !busy) { save() }
        if (old != null) Pill(if (sure) "Toca otra vez para borrarlo" else "Borrar servidor", ink, Modifier.fillMaxWidth(), color = ink.bad, enabled = !busy) {
            if (!sure) sure = true else {
                busy = true
                scope.launch {
                    val why = withContext(Dispatchers.IO) { store.servers { it.remove(old.name) } }
                    busy = false
                    if (why == null) done("${old.name} borrado. En el propio servidor no cambia nada.") else { error = why; sure = false }
                }
            }
        }
        Words("La contraseña no se guarda: SSH la pedirá al entrar. Con «Instalar clave» dejarás de necesitarla.", ink.faint, size = 13)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SnippetList(
    ink: AdminInk, mine: List<Snippet>, servers: List<Server>, calls: AdminCalls, edit: (Snippet?) -> Unit, remove: (Snippet) -> Unit,
) {
    var open by remember { mutableStateOf<String?>(null) }
    val groups = remember(mine) { listOf("Mis órdenes" to mine) + SnippetBook.INCLUDED }
    LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(top = 6.dp, bottom = 28.dp)) {
        item { Words("Elige una para escribirla en la terminal o mandarla a un servidor. Las incluidas solo consultan.", ink.faint, Modifier.padding(horizontal = 4.dp)) }
        groups.forEachIndexed { g, (title, list) ->
            item(key = "t$g") { Words(title, ink.accent, Modifier.padding(start = 4.dp, top = 8.dp).semantics { heading() }, bold = true) }
            items(list, key = { "$g:${it.title}" }) { s ->
                val id = "$g:${s.title}"
                Column(
                    Modifier.fillMaxWidth().clip(AdminShape).background(ink.card).studioFocus(AdminShape, ink.accent)
                        .clickable(role = Role.Button) { open = if (open == id) null else id }.padding(horizontal = 14.dp, vertical = 10.dp),
                ) {
                    Words(s.title, ink.text, size = 16, bold = true)
                    Words(s.command, ink.faint, size = 13, mono = true, lines = if (open == id) Int.MAX_VALUE else 1)
                    if (open == id) FlowRow(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Pill("Escribir en la terminal", ink, filled = true) { calls.insert(s.command) }
                        servers.take(12).forEach { v -> Pill("En ${v.name}", ink) { calls.run(v, ServerAction.RUN, s.command) } }
                        Pill("Copiar", ink) { calls.copy(s.command) }
                        if (g == 0) {
                            Pill("Editar", ink) { edit(s) }
                            Pill("Borrar", ink, color = ink.bad) { remove(s) }
                        }
                    }
                }
            }
            if (g == 0) item(key = "new") { Pill("Añadir orden", ink) { edit(null) } }
        }
    }
}

@Composable
private fun SnippetForm(ink: AdminInk, old: Snippet?, store: AdminStore, done: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    var title by remember { mutableStateOf(old?.title.orEmpty()) }
    var command by remember { mutableStateOf(old?.command.orEmpty()) }
    var error by remember { mutableStateOf<String?>(null) }
    fun save() {
        scope.launch {
            val why = withContext(Dispatchers.IO) { store.snippets { it.put(Snippet(title, command), old) } }
            if (why == null) done("Orden guardada.") else error = why
        }
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(top = 8.dp, bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Field("Título", title, ink, hint = "Reiniciar la web", type = KeyboardType.Text) { title = it }
        Field("Orden", command, ink, hint = "sudo systemctl restart nginx", last = true, onDone = ::save) { command = it }
        error?.let { Words(it, ink.bad, Modifier.semantics { liveRegion = LiveRegionMode.Polite }) }
        Pill("Guardar", ink, Modifier.fillMaxWidth(), filled = true) { save() }
        Words("No escribas contraseñas en una orden: se guarda tal cual en el móvil.", ink.faint, size = 13)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NetPane(ink: AdminInk, servers: List<Server>, calls: AdminCalls) {
    val scope = rememberCoroutineScope()
    var target by remember { mutableStateOf("") }
    var ports by remember { mutableStateOf("") }
    var out by remember { mutableStateOf<NetTools.Out?>(null) }
    var busy by remember { mutableStateOf(false) }
    var job by remember { mutableStateOf<Job?>(null) }
    fun ask(vararg args: String) {
        job?.cancel()
        busy = true
        out = null
        val mine = scope.launch(start = kotlinx.coroutines.CoroutineStart.LAZY) {
            val r = runInterruptible(Dispatchers.IO) { calls.net(args.filter { it.isNotBlank() }) }
            out = r
            busy = false
        }
        job = mine
        mine.start()
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(top = 6.dp, bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Field("Equipo o web", target, ink, Modifier.weight(1.9f), hint = "ejemplo.com", type = KeyboardType.Uri, last = true,
                onDone = { if (target.isNotBlank()) ask(target.trim()) }) { target = it }
            Field("Puertos", ports, ink, Modifier.weight(1f), hint = "habituales") { ports = it }
        }
        if (servers.isNotEmpty()) Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            servers.take(12).forEach { s -> Pill(s.name, ink) { target = s.host } }
        }
        val ready = target.isNotBlank()
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Pill("Revisar todo", ink, filled = true, enabled = ready) { ask(target.trim()) }
            Pill("Ping", ink, enabled = ready) { ask("ping", target.trim()) }
            Pill("DNS", ink, enabled = ready) { ask("dns", target.trim()) }
            Pill("Puertos", ink, enabled = ready) { ask("puertos", target.trim(), ports.replace(" ", "")) }
            Pill("Certificado", ink, enabled = ready) { ask("cert", target.trim()) }
            Pill("Web", ink, enabled = ready) { ask("web", target.trim()) }
            Pill("Mi red", ink) { ask("ip") }
        }
        val shown = out
        if (busy || shown != null) Column(Modifier.fillMaxWidth().clip(AdminShape).background(ink.card).padding(14.dp)) {
            if (shown == null) Words("Consultando…", ink.faint, Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            else {
                val plain = remember(shown) { shown.lines.joinToString("\n").replace(ANSI, "") }
                SelectionContainer { Words(plain, if (shown.ok || shown.lines.size > 1) ink.text else ink.bad, size = 13, mono = true) }
                Pill("Copiar", ink, Modifier.padding(top = 6.dp)) { calls.copy(plain) }
            }
        }
        Words("Mira solo equipos tuyos o para los que tengas permiso.", ink.faint, size = 13)
    }
}

private val ANSI = Regex("\u001b\\[[0-9;]*m")
