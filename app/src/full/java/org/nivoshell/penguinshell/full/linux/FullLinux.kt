package org.nivoshell.penguinshell.full.linux

import android.content.Context
import org.nivoshell.penguinshell.api.DesktopSetup
import org.nivoshell.penguinshell.api.LinuxProvider
import org.nivoshell.penguinshell.api.LinuxStatus
import org.nivoshell.penguinshell.api.SessionPredictor
import org.nivoshell.penguinshell.api.ShellSession
import org.nivoshell.penguinshell.ui.AppDependencies
import java.io.File

/**
 * Linux de la FULL: implementa el [LinuxProvider] de la UI y el backend de `linux`.
 * Una sola operación a la vez (sesión, instalación o reinstalación).
 */
// Solo guarda applicationContext (y el instalador con él): no hay fuga de Activity.
@android.annotation.SuppressLint("StaticFieldLeak")
object FullLinux : LinuxProvider, LinuxCommand.Backend {
    @Volatile private var app: Context? = null
    @Volatile private var installer: RootfsInstaller? = null
    @Volatile private var mode = LinuxCommand.Mode.SHELL
    @Volatile private var active: ShellSession? = null
 /** Directorio padre del log (`noBackupFilesDir` o `filesDir/no-backup` en tests). */
    @Volatile private var logRoot: File? = null

 /**
 * idempotente. Lo llama la app al arrancar (FullExtension.attach) y la UI otra vez como
 * red de seguridad antes de cada orden Linux (también tras recrear la Activity).
 */
    @Synchronized
    override fun attach(context: Context) {
        val c = context.applicationContext ?: context
        if (app == null) attachDirs(c.filesDir, c.cacheDir, c.noBackupFilesDir)
        app = c
        AppDependencies.linuxProvider = this
 // estado del prompt (Compose) y oferta única de paquetes para la UI.
        AppDependencies.linuxPromptState = ComposeLinuxPrompt
        AppDependencies.packageOffer = FullPackageOffer
        refreshIdleState()
    }

 /** La parte sin Android de [attach] (tests JVM en frío). */
    @Synchronized
    internal fun attachDirs(filesDir: File, cacheDir: File, noBackupDir: File? = null) {
        if (logRoot == null) logRoot = noBackupDir ?: File(filesDir, "no-backup")
        if (store == null) {
            val st = DistroStore(File(filesDir, "linux"))
 // Debian → distros/debian (renames atómicos, idempotente) y restos de un import cortado.
            runCatching { st.migrateLegacy() }
            runCatching { BackupEngine(st.linuxDir).recoverLeftovers() }
 // marca y distro activa coherentes (un solo origen de verdad: DistroStore).
            runCatching { st.heal() }
            store = st
            installer = installerFor(filesDir, cacheDir, st.active)
            dirs = filesDir to cacheDir
            managed = ManagedLinux(st.linuxDir).also { m -> m.onStateChanged = { ComposeLinuxPrompt.update(it) } }
            refreshIdleState()
        }
        AppDependencies.linuxProvider = this
    }

    @Volatile private var dirs: Pair<File, File>? = null
 /** terminal única (shell bajo demanda, estado, caché del PATH, ajustes). */
    @Volatile internal var managed: ManagedLinux? = null

 /** Solo tests JVM: vuelve al estado «en frío». */
    @Synchronized
    internal fun detachForTest() {
        store = null; installer = null; dirs = null; app = null; active = null; lastSetupError = null; managed = null
        passwd.cancel(); passwd.cancel()
        passwdSpecOverride = null
        dropCaches()
        AppDependencies.linuxProvider = org.nivoshell.penguinshell.api.NoLinuxProvider
    }

    @Volatile private var store: DistroStore? = null
 /** `linux install <id>` / installDistro(id): distro del próximo open() en modo INSTALL (null = la activa). */
    @Volatile private var pendingInstall: String? = null

    private fun installerFor(c: Context, id: String): RootfsInstaller = installerFor(c.filesDir, c.cacheDir, id)

    private fun installerFor(filesDir: File, cacheDir: File, id: String): RootfsInstaller {
        val spec = RootfsSpec.byId(id) ?: RootfsSpec.DEBIAN
 // Lista cerrada de hosts HTTPS propia de cada distro.
        return RootfsInstaller(filesDir, cacheDir, SecureDownloader(HostPolicy(spec.allowedHosts)), spec, assetsProvider = { app?.assets })
    }

    override val isInstalled: Boolean get() = installer?.isInstalled == true
    override val activeName: String get() = installer?.spec?.name ?: RootfsSpec.DEBIAN.name
 /** F4: copia en curso (exportar o importar). Mientras dura no se abre Linux ni se instala. */
    @Volatile private var backupRunning = false
    override val isBusy: Boolean get() = active?.isRunning?.value == true || backupRunning || passwd.isActive

 /** algo vivo que el servicio en primer plano debe proteger (sesión, copia, passwd o PESTAÑAS). */
    val alive: Boolean get() = isBusy || tabInfo.isNotEmpty() || addingPrograms

 // ---------------------------------------------------------------- `linux passwd`

 /** El aviso final («Password changed.» o el error) sale por los eventos de siempre; la UI no lo repite. */
    private val passwd = PasswdService(notice = { t ->
        runCatching { managed?.events?.tryEmit(org.nivoshell.penguinshell.api.LinuxEvent.Notice(t)) }
    })

    override val passwdFlow: kotlinx.coroutines.flow.StateFlow<org.nivoshell.penguinshell.api.PasswdFlow>
        get() = passwd.flow

    override fun onDeviceLockResult(result: org.nivoshell.penguinshell.api.DeviceLockResult) =
        passwd.onDeviceLockResult(result)

    override fun onNewPassword(password: CharArray, confirmation: CharArray): String? =
        passwd.onNewPassword(password, confirmation)

    override fun cancelPasswd() = passwd.cancel()

    override val passwdActive: Boolean get() = passwd.isActive

 /** Solo tests JVM: sustituye el proot `-0` de `linux passwd` (sin contexto Android). */
    @Volatile internal var passwdSpecOverride: ((String) -> ProotCommand.Spec)? = null

 /** `linux passwd`: null = empezado (la UI confirma el bloqueo); si no, el motivo para la terminal. */
    override fun startPasswd(): String? {
        val inst = installer ?: return "linux passwd: no disponible"
        if (!inst.isInstalled) return "linux: ${activeName} no está instalado. Escribe 'linux install'."
        val user = LinuxUser.read(inst.distroDir)
        val log = linuxLog(inst)
        return passwd.start(PasswdService.Target(
            rootfs = inst.rootfs,
            user = user,
            specFor = { script ->
                passwdSpecOverride?.invoke(script) ?: run {
                    val c = app ?: throw java.io.IOException("no está listo")
                    val tmp = ProotCommand.tmpDir(c.cacheDir)
                    runCatching { tmp.mkdirs(); ownerOnly(tmp) }
                    ProotCommand.build(File(c.applicationInfo.nativeLibraryDir), inst.rootfs, tmp, user = null, script = script,
                        netOffFile = netOffFile(inst))
                }
            },
            linuxStopped = { active?.isRunning?.value != true && managed?.shell?.isRunning?.value != true && !backupRunning && tabInfo.isEmpty() && !addingPrograms },
            log = { text: String -> runCatching { log.append("=== linux passwd ${now()} ===\n$text") } },
        ))
    }

    private fun passwdBusyText() = "linux: hay un cambio de contraseña en marcha ('linux passwd'). Termínalo o cancélalo antes."

    override fun prepare(mode: LinuxCommand.Mode) {
        this.mode = mode
    }

    override fun remove() {
        check(!isBusy && tabInfo.isEmpty() && !addingPrograms) { "busy" }
        installer?.remove()
    }

    override fun available(): Boolean = store != null

    @Volatile private var guestPredictor: Pair<File, SessionPredictor>? = null

 /** predicción local dentro de Debian (PATH del rootfs, historial de bash, subcomandos, rutas). */
    override val predictor: SessionPredictor?
        get() {
            val inst = installer ?: return null
            guestPredictor?.let { (r, p) -> if (r == inst.rootfs) return p }
            val fs = guestFs(inst)
            val dir = inst.distroDir
            val m = managed
            val p = LinuxPredictor(commands = { m?.pathCache(inst.rootfs, inst.distroDir)?.names() ?: fs.commands() }, history = {
                fs.history(LinuxUser.read(dir)?.let { LinuxUser.home(it) + "/.bash_history" } ?: GuestFs.HISTORY)
            }, list = fs::list)
            guestPredictor = inst.rootfs to p
            return p
        }

 // ---------------------------------------------------------------- usuario (F1)

 /** último fallo del alta (clase + mensaje; nunca la contraseña ni el hash). */
    @Volatile override var lastSetupError: String? = null
        private set

 /** Sin pasada de proot pendiente: el alta se hace entera en [setFirstBootPassword]. */
    override val needsFirstBootPassword: Boolean
        get() = needsUser()

    private fun needsUser(): Boolean = installer?.let { it.isInstalled && LinuxUser.read(it.distroDir) == null } == true

 /** Compatibilidad: sin nombre, el de una copia importada o el del launcher saneado. */
    override fun setFirstBootPassword(pw: CharArray): Boolean {
        val inst = installer
        val name = inst?.let { LinuxUser.readSetup(it.distroDir) } ?: LinuxUser.sanitize(app?.let { launcherUser(it) })
        return setFirstBootPassword(name, pw)
    }

 /**
 * alta completa sin red, sin useradd/chpasswd y sin proot ([GuestAccounts]): hash
 * sha512-crypt con sal de SecureRandom, /etc/passwd, group, gshadow y shadow (0600) por
 * temporal + rename atómico, home y root bloqueado. Guarda [LinuxUser] en cuanto va bien y deja
 * pendiente la pasada de paquetes (sudo, ca-certificates). Bloquea (hash): fuera del hilo
 * principal. No pone a cero [pw] (lo hace quien llama); sí todas sus copias.
 */
    @Synchronized
    override fun setFirstBootPassword(user: String, pw: CharArray): Boolean {
        lastSetupError = null
        var bytes: ByteArray? = null
        return try {
            val inst = installer ?: throw GuestAccounts.SetupException("Linux no está listo")
            if (!inst.isInstalled) throw GuestAccounts.SetupException("${inst.spec.name} no está instalado")
            if (!LinuxUser.isValid(user)) throw GuestAccounts.SetupException("nombre de usuario no válido: '$user'")
            if (!LinuxUser.validPassword(pw)) throw GuestAccounts.SetupException(
                "contraseña no válida: " + (org.nivoshell.penguinshell.core.PasswordRules.reject(pw) ?: "no aceptada"))
            if (backupRunning || active?.isRunning?.value == true) throw GuestAccounts.SetupException("Linux está ocupado")
            bytes = LinuxUser.passwordLine(pw).let { line -> line.copyOf(line.size - 1).also { line.fill(0) } }
            val hash = Sha512Crypt.hash(bytes, Sha512Crypt.newSalt())
            bytes.fill(0)
            GuestAccounts.create(inst.rootfs, user, hash, inst.spec.family.adminGroup)
            LinuxUser.write(inst.distroDir, user)
            LinuxUser.clearSetup(inst.distroDir)
            if (File(inst.rootfs, "usr/bin/sudo").canExecute() &&
                File(inst.rootfs, "etc/ssl/certs/ca-certificates.crt").isFile) {
                LinuxUser.clearPackagesPending(inst.distroDir)
            } else LinuxUser.markPackagesPending(inst.distroDir)
            dropCaches()
            true
        } catch (e: Throwable) {
            lastSetupError = LinuxUser.describe(e)
            false
        } finally {
            bytes?.fill(0)
        }
    }

    override fun echoEnabled(): Boolean? = active?.let { runCatching { it.echoEnabled() }.getOrNull() }

 /** `history clear` también olvida el último cwd (no se restaura al reabrir). */
    override fun clearSavedCwd() { runCatching { managed?.prefs?.cwd = null } }

    @Volatile private var usedCache: Pair<Long, Long>? = null // (cuándo, bytes)

    override fun status(): LinuxStatus? {
        val inst = installer ?: return null
        if (!inst.isInstalled) return null
        val now = System.currentTimeMillis()
        val cached = usedCache
        if (cached == null || now - cached.first > 60_000) {
            usedCache = now to (cached?.second ?: 0L)
            Thread({ usedCache = System.currentTimeMillis() to runCatching { FileTree.sizeOf(inst.rootfs) }.getOrDefault(0L) }, "linux-du")
                .apply { isDaemon = true }.start()
        }
        return LinuxStatus(
            user = LinuxUser.read(inst.distroDir),
            networkOn = !netOffFile(inst).exists(),
            usedBytes = usedCache?.second ?: 0L,
            distro = inst.spec.name,
            version = inst.spec.version,
        )
    }

    private fun netOffFile(inst: RootfsInstaller) = NetSwitch(inst.linuxDir).control

    override fun networkEnabled(): Boolean? = installer?.let { NetSwitch(it.linuxDir).enabled }

    override fun setNetwork(on: Boolean) {
        val inst = installer ?: throw java.io.IOException("no está listo")
        inst.linuxDir.mkdirs()
        NetSwitch(inst.linuxDir).set(on)
    }

    private fun launcherUser(c: Context): String? = runCatching {
        org.nivoshell.penguinshell.data.SettingsStoreImpl(c).settings.value.user
    }.getOrNull()

    @Synchronized
    override fun open(): ShellSession? {
        val c = app ?: return null
        val inst = installer ?: return null
        if (passwd.isActive) return messageSession(passwdBusyText())
        if (isBusy) return null
        val m = mode
        mode = LinuxCommand.Mode.SHELL
        if (m != LinuxCommand.Mode.SHELL && tabInfo.isNotEmpty()) return null
        val session: ShellSession = when (m) {
            LinuxCommand.Mode.SHELL -> {
                if (!inst.isInstalled) return null
                val user = LinuxUser.read(inst.distroDir)
                if (user != null && !LinuxUser.packagesPending(inst.distroDir) && managed != null) openManaged(c, inst, user)
                else openShell(c, inst)
            }
            LinuxCommand.Mode.INSTALL -> {
                val target = pendingInstall?.let { installerFor(c, it) } ?: inst
                pendingInstall = null
 // instalada pero sin marcar → se repara sin borrar ni descargar nada.
                if (store?.let { runCatching { it.heal() }.getOrDefault(false) } == true) dropCaches()
                if (target.isInstalled) return null
                installTask(target, reinstall = false)
            }
            LinuxCommand.Mode.RESET -> installTask(inst, reinstall = true)
        }
        if (session.isRunning.value) {
            active = session
            runCatching { LinuxService.start(c) }
        }
        return session
    }

    override fun hasGuestCommand(name: String): Boolean {
        if (name.isEmpty() || '/' in name) return false
        val inst = installer ?: return false
        if (!inst.isInstalled) return false
        val m = managed ?: return runCatching { guestFs(inst).commands().contains(name) }.getOrDefault(false)
        return runCatching { m.pathCache(inst.rootfs, inst.distroDir).contains(name) }.getOrDefault(false)
    }

    @Volatile private var fsCache: Pair<File, GuestFs>? = null
    private fun guestFs(inst: RootfsInstaller): GuestFs =
        fsCache?.takeIf { it.first == inst.rootfs }?.second ?: GuestFs(inst.rootfs).also { fsCache = inst.rootfs to it }

    override fun runInShell(command: String): ShellSession? = runInShell(command, false)

    @Synchronized
    override fun runInShell(command: String, rootSwitch: Boolean): ShellSession? {
        val inst = installer ?: return null
        if (!inst.isInstalled || needsFirstBootPassword) return null
        if (LinuxUser.packagesPending(inst.distroDir)) {
 // tras el alta, una sola pasada de root para sudo y ca-certificates; la orden no se manda ahí.
            if (active?.isRunning?.value == true) return null
            mode = LinuxCommand.Mode.SHELL
            val setup = open() ?: return null
            if (command.isBlank() || !setup.isRunning.value) return setup
 // Al terminar bien el alta, se abre la sesión normal y se ejecuta la orden pedida.
            lateinit var chain: ChainSession
            chain = ChainSession(setup) {
                synchronized(this) {
                    if (active === chain || active === setup) active = null
                    if (needsUser() || LinuxUser.packagesPending(inst.distroDir)) null
                    else { mode = LinuxCommand.Mode.SHELL; open() }
                }?.also { if (it.isRunning.value) it.write(command.trimEnd('\n', '\r') + "\n") }
            }
            active = chain
            return chain
        }
        val cur = active
        val session = when {
            cur is ShellController && cur.isRunning.value -> cur
            cur is ProotShellSession && cur.isRunning.value -> cur
            cur != null && cur.isRunning.value -> return null // instalando o reinstalando
            else -> { mode = LinuxCommand.Mode.SHELL; open() ?: return null }
        }
        val cmd = command.trimEnd('\n', '\r')
        if (cmd.isNotBlank() && session.isRunning.value) {
            if (session is ShellController) session.submit(cmd, rootSwitch) else session.write(cmd + "\n")
        }
        return session
    }

    override fun restartSession(): ShellSession? {
        val old = active
        if (old != null) {
            old.close()
            val end = System.currentTimeMillis() + 5_000
            while (old.isRunning.value && System.currentTimeMillis() < end) Thread.sleep(50)
            if (old.isRunning.value) return null
            if (active === old) active = null
        }
        synchronized(this) { mode = LinuxCommand.Mode.SHELL }
        return open()
    }

 /** Acción «Close Linux» de la notificación (también las pestañas). */
    fun closeActive() {
        active?.close()
        tabInfo.keys.toList().forEach { runCatching { it.close() } }
    }

 // ---------------------------------------------------------------- pestañas

 /** Una pestaña extra viva: su hueco (`slot`) y cuándo se escribió / salió algo por última vez. */
    private class TabInfo(val slot: Int, now: Long) {
        @Volatile var lastInput = now
        @Volatile var lastOutput = now
    }

    private val tabInfo = java.util.concurrent.ConcurrentHashMap<ShellSession, TabInfo>()
    private val tabOpenLock = Any()
    @Volatile private var tabIdleTicker: java.util.concurrent.ScheduledExecutorService? = null

    override val openTabs: Int get() = tabInfo.size

 /** Para el servicio y las notificaciones: pestañas extra vivas y si la sesión principal también. */
    fun tabCount(): Int = tabInfo.size
    fun mainRunning(): Boolean = active?.isRunning?.value == true

    /** Whatever uses Debian now. The recovery of a closed app must wait for all of it. */
    private fun anyLive(): Boolean = mainRunning() || tabInfo.isNotEmpty() || addingPrograms

    override fun tabUnavailableReason(): String? {
        val inst = installer ?: return "tab: Linux no está disponible"
        if (!inst.isInstalled) return "tab: instala Debian primero ('linux install')"
        if (LinuxUser.read(inst.distroDir) == null || LinuxUser.packagesPending(inst.distroDir)) return "tab: abre Linux una vez primero (escribe 'linux')"
        if (passwd.isActive || backupRunning) return "tab: ocupado, prueba otra vez en un momento"
        val cur = active
        if (cur != null && cur.isRunning.value && cur !is ShellController && cur !is ProotShellSession) return "tab: hay una instalación en marcha"
        return null
    }

    private fun sessionLife(c: Context, inst: RootfsInstaller) = SessionLife(
        inst.distroDir, {
            val cache = c.cacheDir
            listOf(ProotCommand.tmpDir(cache)).filter { ProotCommand.safeTmpDir(cache, it) } + ProotCommand.allTabTmpDirs(cache)
        },
        android.os.Process.myUid(), android.os.Process.myPid(),
    )

 /** Quita una pestaña terminada: su temporal, la marca (solo si no queda nada), el servicio y la notificación. */
    private fun tabEnded(c: Context, inst: RootfsInstaller, s: ShellSession, slot: Int, token: Any) {
        ProotGate.releaseTab(inst.rootfs, token)
        if (slot == DESKTOP) {
            val dir = File(c.filesDir,"desk")
            if (ProotCommand.safeTmpDir(c.filesDir,dir)) {
                val shm=File(dir,"shm")
                if (ProotCommand.safeTmpDir(dir,shm)) runCatching { FileTree.deleteRecursively(shm) }
                for (file in listOf("viewer-key","display.sock","ready","bus","version"))
                    runCatching { java.nio.file.Files.deleteIfExists(File(dir,file).toPath()) }
            }
        }
        tabInfo.remove(s)
        runCatching { LinuxRecovery.cleanTmp(ProotCommand.tabTmpDir(c.cacheDir, slot), c.cacheDir) }
        val live = anyLive()
        runCatching { sessionLife(c, inst).end(live) }
        if (tabInfo.isEmpty()) stopTabTicker()
        if (!live) runCatching { LinuxService.stop() } else runCatching { LinuxService.start(c) }
    }

    private const val DESKTOP = 99
    override fun desktopInstalled() = isInstalled
    override fun currentDesktop(): ShellSession? =
        tabInfo.entries.firstOrNull { it.value.slot == DESKTOP && it.key.isRunning.value }?.key

    /** Slot 99 is reserved. The tab gate prevents destructive operations during a session. */
    @Synchronized
    override fun openDesktop(): ShellSession? {
        currentDesktop()?.let { return it }
        return startTab(DESKTOP, 80, 24)?.also { addPrograms(it) }
    }

    @Volatile private var addingPrograms = false
    private val setup = kotlinx.coroutines.flow.MutableStateFlow<DesktopSetup?>(null)
    override val desktopSetup: kotlinx.coroutines.flow.StateFlow<DesktopSetup?> get() = setup

    /** Sound and Firefox, beside the desktop that has just opened and only while they are missing. */
    private fun addPrograms(session: ShellSession) {
        val c = app ?: return
        val inst = installer ?: return
        if (addingPrograms || DesktopPrograms.missing(inst.rootfs).isEmpty()) return
        if (c.assets.list("")?.contains(DesktopPrograms.ARCHIVE) != true) return
        addingPrograms = true
        setup.value = null
        Thread({
            val desk = File(c.filesDir, "desk")
            val token = Any()
            var held = false
            try {
                // The desktop opens first, with the whole phone for itself.
                val limit = System.currentTimeMillis() + 120_000
                while (session.isRunning.value && !File(desk, "ready").exists() && System.currentTimeMillis() < limit) Thread.sleep(500)
                if (!session.isRunning.value) return@Thread
                Thread.sleep(2_000)
                held = ProotGate.tryAcquireTab(inst.rootfs, token)
                if (!held) return@Thread
                val tmp = File(c.cacheDir, ProotCommand.TAB_TMP_PREFIX + "-programs")
                tmp.mkdirs(); ownerOnly(tmp)
                val log = linuxLog(inst)
                DesktopPrograms.install(inst.rootfs, c.filesDir.usableSpace,
                    unpack = { c.assets.open(DesktopPrograms.ARCHIVE, android.content.res.AssetManager.ACCESS_STREAMING)
                        .use { DesktopPrograms.unpack(it, desk) } },
                    run = { part ->
                        val spec = ProotCommand.build(File(c.applicationInfo.nativeLibraryDir), inst.rootfs, tmp, user = null,
                            script = DesktopPrograms.script(part), desktopDir = desk, host = currentHost())
                        ExtrasProcess.run(spec, log = { text -> log.append("=== Desktop programs, $part ${now()} ===\n$text") })
                    },
                    added = { currentDesktop()?.write("programs\n") },
                    tell = { setup.value = it })
            } catch (e: Exception) {
                runCatching { linuxLog(inst).append("=== Desktop programs ${now()} ===\n" + LinuxUser.describe(e) + "\n") }
            } finally {
                runCatching { DesktopPrograms.clean(desk) }
                if (held) ProotGate.releaseTab(inst.rootfs, token)
                addingPrograms = false
                // The desktop may have been closed before the end.
                if (!anyLive()) {
                    runCatching { sessionLife(c, inst).end(false) }
                    runCatching { LinuxService.stop() }
                }
            }
        }, "desktop-programs").apply { isDaemon = true }.start()
    }

    private fun desktopDirectory(c: Context): File {
        val dir = File(c.filesDir, "desk")
        if (!dir.exists()) check(dir.mkdir())
        check(ProotCommand.safeTmpDir(c.filesDir, dir))
        ownerOnly(dir)
        dir.listFiles()?.filter { it.name.matches(Regex("r[.][a-zA-Z0-9]{6}")) }?.forEach {
            if (ProotCommand.safeTmpDir(dir, it)) FileTree.deleteRecursively(it)
        }
        for (name in listOf("ready", "stage-bus", "stage-display", "stage-shell", "stage-panel",
            "viewer-key", "display.sock", "stop", "failed", "bus", "complete")) {
            java.nio.file.Files.deleteIfExists(File(dir, name).toPath())
        }
        for (name in listOf("start-xfce", "session-xfce", "actions-xfce", "icons-xfce", "office-xfce",
            "backdrop-xfce", "panel-xfce", "admin-xfce", "sound-xfce", "browse-xfce", "style-xfce",
            "games-xfce", "game-xfce", "pad-test.py", "ps-pad.so",
            "programs-xfce", "dress-xfce", "firefox.js",
            "arrange.py", "penguin.css", "terminal.xml",
            "dusk.svg", "tide.svg", "aurora.svg", "eclipse.svg", "panel.xml", "xsettings.xml", "wallpaper.svg", "xfwm4.xml")) {
            val tmp = File.createTempFile("prepare", ".part", dir)
            try {
                c.assets.open("desk/$name").use { input -> tmp.outputStream().use { input.copyTo(it) } }
                check(tmp.renameTo(File(dir, name)))
            } finally { tmp.delete() }
        }
        // The guest needs a writable POSIX shared memory directory even when
        // Android has no /dev/shm. It lives only for this desktop, outside backups.
        val memory = File(dir, "shm")
        if (memory.exists()) {
            check(ProotCommand.safeTmpDir(dir, memory))
            FileTree.deleteRecursively(memory)
        }
        check(memory.mkdir() && ProotCommand.safeTmpDir(dir, memory))
        ownerOnly(memory)
        // Game controllers. The app creates one socket here for each one, see PadServer.
        val pads = File(dir, "input")
        if (pads.exists()) {
            check(ProotCommand.safeTmpDir(dir, pads))
            FileTree.deleteRecursively(pads)
        }
        check(pads.mkdir() && ProotCommand.safeTmpDir(dir, pads))
        ownerOnly(pads)
        // Keep /proc/self (especially status, maps and fd) live. Only supply
        // the missing version line. Never include device or build identifiers.
        val release = Regex("""^[0-9]+[.][0-9]+(?:[.][0-9]+)?""")
            .find(System.getProperty("os.version").orEmpty())?.value ?: "0.0"
        Bootstrap.writeAtomic(File(dir,"version"), "Linux version $release (Debian) #1 SMP\n", "r--------")
        val catalog = "packages-arm64.txt"
        if (c.assets.list("")?.contains(catalog) == true) {
            val tmp = File.createTempFile("catalog", ".part", dir)
            try {
                c.assets.open(catalog).use { input -> tmp.outputStream().use { input.copyTo(it) } }
                check(tmp.renameTo(File(dir, catalog)))
            } finally { tmp.delete() }
        }
        return dir
    }

    @Synchronized
    override fun openTab(index: Int, cols: Int, rows: Int): ShellSession? =
        startTab(index.coerceIn(1, DESKTOP - 1), cols, rows)

    @Synchronized
    override fun openTab(index: Int, cols: Int, rows: Int, script: String?): ShellSession? =
        startTab(index.coerceIn(1, DESKTOP - 1), cols, rows, script)

    override fun writeSshConfig(text: String): String? {
        val inst = installer ?: return "Debian no está disponible."
        tabUnavailableReason()?.let { return it }
        val user = LinuxUser.read(inst.distroDir) ?: return "Falta crear tu usuario de Debian. Escribe: linux"
        return SshFiles.write(inst.rootfs, user, text)
    }

    /** Lo que une Debian con el móvil: las órdenes de Android y las medidas de `/proc` que Android esconde. */
    private fun phoneBinds(c: Context, inst: RootfsInstaller, desktop: Boolean = false): List<String> {
        runCatching { AndroidBridge.watch(inst.rootfs) }
        return runCatching { GuestProc.binds(c.noBackupFilesDir, desktop) }.getOrDefault(emptyList())
    }

    /** Las herramientas de esta versión ya están escritas en Debian (una vez por arranque de la app). */
    private var toolsReady = false

    private fun startTab(index: Int, cols: Int, rows: Int, script: String? = null): ShellSession? {
        val c = app ?: return null
        val inst = installer ?: return null
        if (tabUnavailableReason() != null) return null
        val user = LinuxUser.read(inst.distroDir) ?: return null
        val slot = index.coerceIn(1, 99)
        synchronized(tabOpenLock) {
            if (tabInfo.values.any { it.slot == slot }) return null
            // Tras actualizar la app se puede abrir una pestaña antes que la terminal principal:
            // sus herramientas (`red`, `tl-need`, `lsapps`…) tienen que ser ya las de esta versión.
            if (!toolsReady) toolsReady = runCatching { Bootstrap.apply(inst.rootfs, family = inst.spec.family, host = currentHost()) }.isSuccess
            val nativeDir = File(c.applicationInfo.nativeLibraryDir)
 // proot-tmp propio por pestaña.
            val tmp = ProotCommand.tabTmpDir(c.cacheDir, slot)
            val desk = if (slot == DESKTOP) desktopDirectory(c) else null
            val spec = ProotCommand.build(nativeDir, inst.rootfs, tmp, user = user,
                script = if (desk == null) script else "exec /bin/bash /mnt/desk/start-xfce",
                desktopDir = desk, procBinds = phoneBinds(c, inst, desktop = desk != null), extraGuestEnv = listOf(
                    "HISTFILE=" + LinuxUser.home(user) + "/.bash_history_tab" + slot,
 // prompt bicolor de las pestañas, con el `$` en rojo tras un fallo.
                    "PROMPT_COMMAND=" + currentTheme().let {
                        org.nivoshell.penguinshell.core.PromptFormat.tabPromptCommand(currentHost(), it.tabAccent, it.tabFail)
                    },
                ),
                netOffFile = netOffFile(inst), host = currentHost(), shared = sharedDir(c))
            val token = Any()
            if (!ProotGate.tryAcquireTab(inst.rootfs, token)) return null
            val log = linuxLog(inst)
            return try {
 // primera sesión viva (ni principal ni pestañas) tras un cierre sucio: limpieza; si no, solo la marca.
                val live = anyLive()
                runCatching { sessionLife(c, inst).begin(live) }
                if (!live) managed?.let { prepareRootfs(inst, it.prefs, user, currentHost(), log) }
                tmp.mkdirs(); ownerOnly(tmp)
                val info = TabInfo(slot, System.currentTimeMillis())
                ProotShellSession(NativePty, spec, emitOutput = desk == null, onExitReport = { code, ms, tail ->
                    if (code != 0 && desk == null) runCatching { log.append(LinuxDiagnostics.logText(now(), device(c), spec, files(nativeDir, inst), code, ms, tail)) }
                    null
                }, onChunk = { _, _ -> info.lastOutput = System.currentTimeMillis() },
                    onInput = { info.lastInput = System.currentTimeMillis() },
                    onError = { e -> runCatching { log.append("=== Linux tab internal error ${now()} ===\n" + LinuxUser.describe(e) + "\n") } }) { s ->
                    tabEnded(c, inst, s, slot, token)
                }.also { s ->
                    tabInfo[s] = info
                    s.start(cols = cols.coerceIn(ShellController.MIN_COLS, ShellController.MAX_COLS), rows = rows.coerceIn(ShellController.MIN_ROWS, ShellController.MAX_ROWS))
                    startTabTicker(c)
                    runCatching { LinuxService.start(c) }
                }
            } catch (e: Throwable) {
                ProotGate.releaseTab(inst.rootfs, token)
                tabInfo.entries.removeIf { it.value.slot == slot }
                if (!anyLive()) runCatching { sessionLife(c, inst).end(false) }
                runCatching { log.append("=== Linux tab start failed ${now()} ===\n" + LinuxUser.describe(e) + "\n") }
                null
            }
        }
    }

 /** una pestaña ociosa (bash libre, sin procesos, minutos de [idleMinutes]) se cierra sola, en silencio. */
    private fun startTabTicker(c: Context) {
        if (tabIdleTicker != null) return
        synchronized(tabOpenLock) {
            if (tabIdleTicker != null) return
            tabIdleTicker = java.util.concurrent.Executors.newSingleThreadScheduledExecutor { r -> Thread(r, "linux-tab-idle").apply { isDaemon = true } }
                .also { ex -> ex.scheduleWithFixedDelay({ runCatching { sweepIdleTabs() } }, TabIdle.CHECK_MS, TabIdle.CHECK_MS, java.util.concurrent.TimeUnit.MILLISECONDS) }
        }
    }

    private fun stopTabTicker() {
        tabIdleTicker?.let { runCatching { it.shutdownNow() } }
        tabIdleTicker = null
    }

    @Volatile private var appForeground = true
    @Volatile private var visibleSlot: Int? = null
    @Volatile private var backgroundedAt = 0L

    internal fun sweepIdleTabs(now: Long = System.currentTimeMillis(), scan: ProcScan = ProcScan()) {
        val minutes = idleMinutes()
        val watch = TabIdle.Watch(appForeground, visibleSlot, backgroundedAt.takeIf { it > 0L })
        for ((session, info) in tabInfo) {
            if (info.slot == DESKTOP) continue
            val pid = (session as? ProotShellSession)?.pid ?: continue
            if (!TabIdle.mayClose(now, info.lastInput, info.lastOutput, minutes, true, info.slot, watch)) continue
            if (scan.tabIdle(pid)) runCatching { session.close() }
        }
    }

 /** La UI avisa de que miró / tocó la pestaña [slot] (cambiar a ella, teclear): no está ociosa. */
    override fun touchTab(slot: Int) {
        val now = System.currentTimeMillis()
        tabInfo.values.firstOrNull { it.slot == slot }?.let { it.lastInput = now }
    }

 /** pestaña a la vista y si la app está en primer plano (reposo: no cerrar la visible en primer plano). */
    override fun setTabWatch(foreground: Boolean, visibleSlot: Int?) {
        val was = appForeground
        appForeground = foreground
        this.visibleSlot = visibleSlot
        if (!foreground && was) backgroundedAt = System.currentTimeMillis()
        if (foreground) {
            if (!was) backgroundedAt = 0L
            visibleSlot?.let { touchTab(it) }
        }
    }

 // ---------------------------------------------------------------- distros (F3)

    private fun dropCaches() { fsCache = null; guestPredictor = null; usedCache = null; managed?.dropCache(); refreshIdleState() }

    @Volatile private var sizeCache: Map<String, Long> = emptyMap()
    @Volatile private var sizeAt = 0L

    override fun distros(): List<org.nivoshell.penguinshell.api.DistroInfo> {
        val st = store ?: return emptyList()
        val now = System.currentTimeMillis()
        if (now - sizeAt > 60_000) {
            sizeAt = now
            Thread({
                sizeCache = RootfsSpec.ALL.filter { st.isInstalled(it.id) }
                    .associate { it.id to runCatching { FileTree.sizeOf(st.rootfs(it.id)) }.getOrDefault(0L) }
            }, "linux-du").apply { isDaemon = true }.start()
        }
        val act = installer?.spec?.id ?: st.active
        return RootfsSpec.ALL.map { d ->
            val inst = st.isInstalled(d.id)
            org.nivoshell.penguinshell.api.DistroInfo(
                id = d.id, name = "${d.name} ${d.version}", installed = inst, active = d.id == act,
 // Instalada: lo que ocupa; si no, lo que se descargaría.
                sizeBytes = if (inst) sizeCache[d.id] ?: 0L else d.sizeBytes,
            )
        }
    }

    override fun prepareInstall(id: String?) { pendingInstall = id?.takeIf { RootfsSpec.byId(it) != null } }

    override fun legacyDistros(): List<String> = runCatching { store?.legacyInstalled() }.getOrNull().orEmpty()

    @Synchronized
    override fun removeLegacy(): List<String> {
        if (isBusy) return emptyList()
        return store?.removeLegacy().orEmpty()
    }

    @Synchronized
    override fun installDistro(id: String): ShellSession? {
        if (RootfsSpec.byId(id) == null || isBusy) return null
        val st = store ?: return null
        if (st.isInstalled(id)) return null
        prepareInstall(id)
        mode = LinuxCommand.Mode.INSTALL
        return open()
    }

 /** Cambia la distro activa. Se niega (false) con una sesión, una instalación o una copia en marcha. */
    @Synchronized
    override fun switchDistro(id: String): Boolean {
        val c = app ?: return false
        val st = store ?: return false
        if (!st.switchTo(id, busy = isBusy)) return false
        installer = installerFor(c, id)
        mode = LinuxCommand.Mode.SHELL
        dropCaches()
        return true
    }

 // ---------------------------------------------------------------- copias (F4)

 /** Android: modo real (setuid/setgid incluidos) con lstat/chmod. */
    private object AndroidFileModes : FileModes {
        // Os.readlink y lstat lanzan ErrnoException, a diferencia de las lecturas con NIO.
        // La interfaz solo necesita saber si Android denegó la lectura, nunca la ruta.
        private inline fun <T> read(block: () -> T): T = try {
            block()
        } catch (e: android.system.ErrnoException) {
            when (e.errno) {
                android.system.OsConstants.EACCES, android.system.OsConstants.EPERM ->
                    throw java.nio.file.AccessDeniedException("Debian")
                else -> throw e
            }
        }

        override fun get(p: java.nio.file.Path): Int = read { android.system.Os.lstat(p.toString()).st_mode and 0xFFF }
        override fun set(p: java.nio.file.Path, mode: Int) = android.system.Os.chmod(p.toString(), mode and 0xFFF)
        override fun readLink(path: java.nio.file.Path): String = read { android.system.Os.readlink(path.toString()) }
    }

    @Synchronized
    private fun beginBackup(importing: Boolean, documentsOnly: Boolean = false): RootfsInstaller {
        val inst = installer ?: throw java.io.IOException("Linux no está listo.")
        if (backupRunning) throw java.io.IOException("Hay otra copia en marcha.")
        if (passwd.isActive) throw java.io.IOException(passwdBusyText())
        val cur = active
        if (cur != null && cur.isRunning.value) {
 // Exportar con la shell abierta se permite (lo que se esté escribiendo puede quedar a medias).
            if (cur !is ProotShellSession && cur !is ShellController) throw java.io.IOException("Hay una instalación de Linux en marcha. Prueba otra vez cuando termine.")
            if (importing) throw java.io.IOException("Cierra antes la sesión de Linux ('exit').")
        }
        if (!documentsOnly && addingPrograms) throw java.io.IOException("Debian está añadiendo programas. Prueba otra vez en unos minutos.")
        if (!documentsOnly && currentDesktop() != null) throw java.io.IOException("Cierra el escritorio antes de copiar Debian.")
        if (importing && tabInfo.isNotEmpty()) throw java.io.IOException("Cierra antes las otras pestañas ('tab close').")
        if (!importing && !inst.isInstalled) throw java.io.IOException("Linux no está instalado.")
        backupRunning = true
        return inst
    }

    override fun <T> withDocuments(block: (org.nivoshell.penguinshell.api.HomeDocuments) -> T): T {
        val inst = beginBackup(importing = false, documentsOnly = true)
        return try {
            val user = LinuxUser.read(inst.distroDir) ?: throw java.io.IOException()
            block(HomeExchange(inst.distroDir.toPath(), user))
        } finally {
            backupRunning = false
        }
    }

    override fun exportUserFiles(out: java.io.OutputStream): Result<Int> = runCatching {
        val inst = beginBackup(importing = false, documentsOnly = true)
        try {
            val user = LinuxUser.read(inst.distroDir) ?: throw java.io.IOException("sin usuario")
            HomeZip.export(inst.distroDir.toPath(), user, out)
        } finally {
            backupRunning = false
        }
    }

    override fun exportBackup(out: java.io.OutputStream, launcherSettings: ByteArray): Result<Unit> = runCatching {
        val inst = beginBackup(importing = false)
        try {
            BackupEngine(inst.linuxDir, modes = AndroidFileModes).export(out, launcherSettings, inst.spec.id)
            Unit
        } finally {
            backupRunning = false
        }
    }

    override fun importBackup(input: java.io.InputStream): Result<ByteArray> = runCatching {
        val owner = Any()
        val inst = beginBackup(importing = true)
        try {
            // Una sesión puede estar cerrándose aunque su interfaz ya haya desaparecido.
            if (!ProotGate.tryAcquire(inst.rootfs, owner)) throw java.io.IOException("Debian sigue ocupado. Espera al cierre de la sesión.")
            inst.linuxDir.mkdirs()
            runCatching {
                java.nio.file.Files.setPosixFilePermissions(inst.linuxDir.toPath(), java.nio.file.attribute.PosixFilePermissions.fromString("rwx------"))
            }
            val res = BackupEngine(inst.linuxDir, modes = AndroidFileModes).import(input)
 // La distro de la copia pasa a ser la activa.
            app?.let { c -> installer = installerFor(c, res.manifest.distro) }
 // Rootfs nuevo: cachés fuera. LinuxUser ya está borrado, así que needsFirstBootPassword = true
 // y la próxima apertura pasa por el alta (usuario + chpasswd por stdin, root bloqueado).
            dropCaches()
            res.settings
        } finally {
            // release solo retira la reserva de este propietario.
            ProotGate.release(inst.rootfs, owner)
            backupRunning = false
        }
    }

    private fun ended(session: ShellSession) {
        if (active === session) active = null
        installer?.let { ProotGate.release(it.rootfs, session) }
 // la marca de «en marcha» y el servicio siguen mientras quede la principal o alguna pestaña.
        val live = anyLive()
        val c = app
        val inst = installer
        if (c != null && inst != null) runCatching { sessionLife(c, inst).end(live) }
        if (!live) runCatching { LinuxService.stop() } else app?.let { cc -> runCatching { LinuxService.start(cc) } }
        if (session is ShellController) managed?.detachShell(session)
        refreshIdleState()
    }

 // ---------------------------------------------------------------- terminal única

 /** el tema activo (colorea el `usuario@equipo` y el `$` fallido del PS1 de las pestañas). */
    private fun currentTheme() = org.nivoshell.penguinshell.ui.theme.TerminalThemes.byId(
        app?.let { c -> runCatching { org.nivoshell.penguinshell.data.SettingsStoreImpl(c).settings.value.themeId }.getOrNull() },
    )

    private fun currentHost(): String = ManagedLinux.host(app?.let { c ->
        runCatching { org.nivoshell.penguinshell.data.SettingsStoreImpl(c).settings.value.host }.getOrNull()
    })

 /** Estado sin shell viva (parado / sin instalar), salvo que haya una shell gestionada. */
    private fun refreshIdleState() {
        val m = managed ?: return
        if (m.shell?.isRunning?.value == true) return
        val inst = installer
        val installed = inst?.isInstalled == true
        m.idleState(installed, inst?.let { LinuxUser.read(it.distroDir) }, currentHost())
    }

 /** carpeta externa propia de la app (sin permisos) que se ve en /mnt/shared; null si no hay almacenamiento. */
    private fun sharedDir(c: Context): File? = runCatching {
        val base = c.getExternalFilesDir(null) ?: return null
        val dir = File(base, "shared")
        if (!java.nio.file.Files.exists(dir.toPath(), java.nio.file.LinkOption.NOFOLLOW_LINKS)) dir.mkdirs()
 // directorio real (no enlace) y su ruta canónica dentro de la carpeta externa de la app.
        dir.takeIf { ProotCommand.safeSharedDir(base, it) }
    }.getOrNull()

    private fun openManaged(c: Context, inst: RootfsInstaller, user: String): ShellSession {
        val m = managed ?: return openShell(c, inst)
        val nativeDir = File(c.applicationInfo.nativeLibraryDir)
        val tmp = ProotCommand.tmpDir(c.cacheDir)
        val host = currentHost()
        val spec = ProotCommand.build(nativeDir, inst.rootfs, tmp, user = user, netOffFile = netOffFile(inst), host = host, shared = sharedDir(c),
            procBinds = phoneBinds(c, inst))
        val log = linuxLog(inst)
 // nunca dos proot sobre el mismo rootfs (ni reparación con una sesión viva).
 // las pestañas no cuentan (el arranque convive con ellas y se salta la reparación).
        if (ProotGate.exclusiveHeld(inst.rootfs)) {
            return messageSession(if (passwd.isActive) passwdBusyText() else "linux: Linux todavía se está cerrando. Prueba otra vez en un momento.")
        }
        return try {
            lateinit var ctrl: ShellController
            var exitCode = -1
            var exitText: String? = null
            val proot = ProotShellSession(NativePty, spec, onExitReport = { code, ms, tail ->
                exitCode = code
                runCatching { log.append(LinuxDiagnostics.logText(now(), device(c), spec, files(nativeDir, inst), code, ms, tail)) }
                exitText = LinuxDiagnostics.exitMessage(code, ms, tail)
                null
            }, onChunk = { _, t -> ctrl.onRaw(t) },
                onError = { e -> runCatching { log.append("=== Linux internal error ${now()} ===\n" + LinuxUser.describe(e) + "\n") } },
                emitOutput = false) { ctrl.onExit(exitCode, exitText) }
            val fs = guestFs(inst)
            ctrl = ShellController(ProotRaw(proot), AndroidProbe(ProcScan(), android.os.Process.myUid(), android.os.Process.myPid()),
                m.prefs, user, ::currentHost, { p -> fs.resolve(p)?.let { java.nio.file.Files.isDirectory(it) } == true },
                object : ShellController.Listener {
                    override fun onState(state: org.nivoshell.penguinshell.api.LinuxShellState) = m.setState(state)
                    override fun onEvent(event: org.nivoshell.penguinshell.api.LinuxEvent) { m.events.tryEmit(event) }
                    override fun onFirstFree(controller: ShellController) {
                        m.maybeOffer(inst.rootfs, LinuxUser.packagesPending(inst.distroDir), inst.spec.family)
                    }
                    override fun onPackagesChanged() { m.dropCache(); guestPredictor = null }
                    override fun onEnded(controller: ShellController) = ended(controller)
                })
            terminalSize?.let { (cc, rr) -> ctrl.resize(cc, rr) }
            ctrl.prestart()
            m.attachShell(ctrl)
            val owner = ctrl
 // reparación → proot de instalación (si hubo «sí») → shell del usuario.
 // Fuera del hilo principal; mientras, lo tecleado se encola en [ctrl] y no llega a nadie.
            val seq = StartSequence(inst.rootfs, owner,
                repair = {
 // si la sesión anterior murió con la app, huérfanos y temporal fuera, con aviso discreto.
 // arranque en frío (sin pestañas vivas: StartSequence no repara con ellas): limpia también las temporales de pestañas.
                    sessionLife(c, inst).begin(false)?.let { ctrl.notice(it) }
                    Bootstrap.apply(inst.rootfs, family = inst.spec.family, host = host)
                    val prep = prepareRootfs(inst, m.prefs, user, host, log)
                    if (prep.repair == L2sRepair.Result.NO_DPKG_DB) ctrl.notice(L2sRepair.NO_DB_MESSAGE)
                    prep.warning?.let { ctrl.notice(it) }
                    tmp.mkdirs(); ownerOnly(tmp)
                },
                installPending = { m.installPending() },
                install = {
                    ctrl.setPackageInstall(org.nivoshell.penguinshell.api.PackageInstall.Running)
                    ctrl.notice(ManagedLinux.RUNNING_TEXT)
                    val ispec = ProotCommand.build(nativeDir, inst.rootfs, tmp, user = null, script = ShellScripts.EXTRAS_SCRIPT,
                        netOffFile = netOffFile(inst), host = host)
                    ExtrasProcess.run(ispec, log = { text: String -> log.append("=== Optional packages ${now()} ===\n$text") })
                },
                onInstalled = { code ->
                    val st = m.finishInstall(code, inst.rootfs)
                    ctrl.setPackageInstall(st)
                    ctrl.notice(if (st is org.nivoshell.penguinshell.api.PackageInstall.Done) ManagedLinux.DONE_TEXT else ManagedLinux.failText(code))
                },
                startShell = {
                    val (cc, rr) = ctrl.terminalSize ?: terminalSize ?: (80 to 24)
                    proot.start(cols = cc, rows = rr)
                    ctrl.start()
                },
                onFailed = { e ->
                    val why = LinuxUser.describe(e)
                    runCatching { log.append(LinuxDiagnostics.logText(now(), device(c), spec, files(nativeDir, inst), -1, 0, "no arrancó: $why\n")) }
                    ctrl.startFailed("linux: no se puede arrancar ${inst.spec.name} ($why). Escribe 'linux log' para ver los detalles.")
                })
            Thread({
                if (!seq.run()) ctrl.startFailed("linux: Linux todavía se está cerrando. Prueba otra vez en un momento.")
            }, "linux-start").apply { isDaemon = true }.start()
            ctrl
        } catch (e: Throwable) {
            val why = LinuxUser.describe(e)
            runCatching { log.append(LinuxDiagnostics.logText(now(), device(c), spec, files(nativeDir, inst), -1, 0, "no arrancó: $why\n")) }
            messageSession("linux: no se puede arrancar ${inst.spec.name} ($why). Escribe 'linux log' para ver los detalles.")
        }
    }

 /** último tamaño de la rejilla de la UI (el siguiente proot nace con él). */
    @Volatile private var terminalSize: Pair<Int, Int>? = null

    override fun setTerminalSize(cols: Int, rows: Int) {
        if (cols <= 0 || rows <= 0) return
        terminalSize = cols.coerceIn(ShellController.MIN_COLS, ShellController.MAX_COLS) to rows.coerceIn(ShellController.MIN_ROWS, ShellController.MAX_ROWS)
        (active as? ShellController)?.resize(cols, rows)
    }

 /**
 * antes de CADA arranque de proot (Linux parado): reparación l2s y migración única
 * ([LinuxMigration]). Ficheros del host, sin red ni preguntas. Código 3: se avisa y nada se borra.
 */
    private fun prepareRootfs(inst: RootfsInstaller, prefs: LinuxPrefs, user: String, host: String, log: LinuxLog): LinuxMigration.Outcome {
        val o = runCatching { LinuxMigration.beforeStart(inst.rootfs, prefs, user, host, inst.spec.family) }
            .getOrElse { e ->
                runCatching { log.append("=== Linux migration ${now()} ===\n" + LinuxUser.describe(e) + "\n") }
                LinuxMigration.Outcome(L2sRepair.Result.NOTHING, false)
            }
        if (o.repair != L2sRepair.Result.NOTHING || o.migrated || o.warning != null) runCatching {
            val mig = when {
                o.migrated -> "applied"
                o.warning != null -> "omitido: ${o.detail ?: o.warning}"
                else -> "ya estaba hecho"
            }
            log.append("=== Linux prepare ${now()} ===\nl2s repair: ${o.repair}; migration v${LinuxMigration.VERSION}: $mig\n")
        }
        return o
    }

    private class ProotRaw(private val s: ProotShellSession) : RawShell {
        override val pid: Int get() = s.pid
        override fun write(text: String) = s.write(text)
        override fun writeBytes(bytes: ByteArray) = s.writeBytes(bytes)
        override fun echoEnabled(): Boolean? = s.echoEnabled()
        override fun resize(cols: Int, rows: Int) = s.resize(cols, rows)
        override fun signalForeground(sig: Int): Boolean = ForegroundSignal.send(s.pid, sig)
        override fun close() = s.close()
    }

    private class AndroidProbe(private val scan: ProcScan, private val uid: Int, private val myPid: Int) : ProcProbe {
        override fun userBash(prootPid: Int): Int? = scan.userBash(prootPid)
        override fun extraProcesses(known: Set<Int>): Int = scan.extraProcesses(uid, known + myPid)
        override fun rootShell(userBash: Int): List<Int>? = scan.rootShell(userBash)
    }

    override val shellState: kotlinx.coroutines.flow.StateFlow<org.nivoshell.penguinshell.api.LinuxShellState>
        get() = managed?.state ?: org.nivoshell.penguinshell.api.NO_LINUX_STATE

    override val events: kotlinx.coroutines.flow.Flow<org.nivoshell.penguinshell.api.LinuxEvent>
        get() = managed?.events ?: kotlinx.coroutines.flow.emptyFlow()

    override fun noteTyping() { managed?.shell?.noteTyping() }

    override fun guestCommands(): Set<String> {
        val inst = installer ?: return emptySet()
        if (!inst.isInstalled) return emptySet()
        return runCatching { managed?.pathCache(inst.rootfs, inst.distroDir)?.names() }.getOrNull() ?: emptySet()
    }

    override fun setHostname(name: String): Result<Unit> = runCatching {
        require(org.nivoshell.penguinshell.core.HostnameRule.isValid(name)) { "nombre de equipo no válido" }
        val inst = installer
        if (inst != null && inst.isInstalled) Bootstrap.writeHostname(inst.rootfs, name)
        refreshIdleState()
    }

    override fun idleMinutes(): Int = managed?.prefs?.idleMinutes ?: org.nivoshell.penguinshell.core.IdlePolicy.DEFAULT_MINUTES

    override fun setIdleMinutes(minutes: Int): Boolean {
        val m = managed ?: return false
        if (minutes !in org.nivoshell.penguinshell.core.IdlePolicy.MIN_MINUTES..org.nivoshell.penguinshell.core.IdlePolicy.MAX_MINUTES) return false
        return runCatching { m.prefs.idleMinutes = minutes }.isSuccess
    }

    override fun completeLine(line: String): List<String>? = managed?.shell?.takeIf { it.isRunning.value }?.completeLine(line)
    override fun completeWords(line: String): List<String>? = managed?.shell?.takeIf { it.isRunning.value }?.completeWords(line)

    override fun complete(line: String, cursor: Int): org.nivoshell.penguinshell.api.Completion? =
        managed?.shell?.takeIf { it.isRunning.value }?.complete(line, cursor)

    override fun complete(word: String, kind: org.nivoshell.penguinshell.api.Completion.Kind): List<String>? =
        managed?.shell?.takeIf { it.isRunning.value }?.complete(word, kind)

 /**
 * nada se escribe en la shell del usuario. Sí → se instala en el siguiente
 * arranque (proot aparte, root falso, sin sudo); no → no se vuelve a preguntar.
 */
    override fun answerExtrasOffer(accept: Boolean): ShellSession? {
        managed?.answerOffer(accept)
        return null
    }

    override fun stopShell() { managed?.shell?.stop(org.nivoshell.penguinshell.api.LinuxStopReason.EXIT) }

    private fun linuxLog(inst: RootfsInstaller): LinuxLog =
        LinuxLog(File(logRoot ?: File(inst.linuxDir.parentFile, "no-backup"), LinuxLog.DIR_NAME))

    override fun log(): String? = installer?.let { linuxLog(it).tail() }

    private fun openShell(c: Context, inst: RootfsInstaller): ShellSession {
        val nativeDir = File(c.applicationInfo.nativeLibraryDir)
        val tmp = ProotCommand.tmpDir(c.cacheDir)
        val user = LinuxUser.read(inst.distroDir) ?: return messageSession(
            "linux: pon antes la contraseña de tu usuario de Linux (escribe 'linux' otra vez).")
 // el usuario ya existe (GuestAccounts); falta solo la pasada de paquetes, como root.
        val setupName = if (LinuxUser.packagesPending(inst.distroDir)) user else null
        val spec = if (setupName != null) {
            ProotCommand.build(nativeDir, inst.rootfs, tmp, script = LinuxUser.setupScript(inst.spec.family),
                extraGuestEnv = listOf("TL_USER=$setupName"), netOffFile = netOffFile(inst), host = currentHost())
        } else {
            ProotCommand.build(nativeDir, inst.rootfs, tmp, user = user, netOffFile = netOffFile(inst), host = currentHost(), shared = sharedDir(c),
                procBinds = phoneBinds(c, inst))
        }
        val log = linuxLog(inst)
 // un solo proot por rootfs también en la pasada de alta.
        val token = Any()
        if (!ProotGate.tryAcquire(inst.rootfs, token)) {
            return messageSession(if (passwd.isActive) passwdBusyText() else "linux: Linux todavía se está cerrando. Prueba otra vez en un momento.")
        }
        return try {
            Bootstrap.apply(inst.rootfs, family = inst.spec.family, host = currentHost())
            managed?.let { prepareRootfs(inst, it.prefs, user, currentHost(), log) }
            tmp.mkdirs(); ownerOnly(tmp)
            ProotShellSession(NativePty, spec, onExitReport = { code, ms, tail ->
                if (setupName != null) {
 // Una sola vez, vaya bien o mal: sin bucle y sin deshacer el alta.
                    runCatching { LinuxUser.clearPackagesPending(inst.distroDir) }
                    if (code != 0) runCatching { log.append(LinuxDiagnostics.logText(now(), device(c), spec, files(nativeDir, inst), code, ms, tail)) }
                    LinuxDiagnostics.packagesMessage(setupName, inst.spec.name, code, ms, tail)
                } else {
                    runCatching { log.append(LinuxDiagnostics.logText(now(), device(c), spec, files(nativeDir, inst), code, ms, tail)) }
                    LinuxDiagnostics.exitMessage(code, ms, tail)
                }
            }, onError = { e -> runCatching { log.append("=== Linux internal error ${now()} ===\n" + LinuxUser.describe(e) + "\n") } }) { ProotGate.release(inst.rootfs, token); ended(it) }
                .also { val (cc, rr) = terminalSize ?: (80 to 24); it.start(cols = cc, rows = rr) }
        } catch (e: Throwable) {
            ProotGate.release(inst.rootfs, token)
            val why = LinuxUser.describe(e)
            runCatching { log.append(LinuxDiagnostics.logText(now(), device(c), spec, files(nativeDir, inst), -1, 0, "no arrancó: $why\n")) }
            messageSession("linux: no se puede arrancar ${inst.spec.name} ($why). Escribe 'linux log' para ver los detalles.")
        }
    }

    private fun ownerOnly(dir: File) = runCatching {
        java.nio.file.Files.setPosixFilePermissions(dir.toPath(), java.nio.file.attribute.PosixFilePermissions.fromString("rwx------"))
    }
    private fun now() = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss Z", java.util.Locale.ROOT).format(java.util.Date())

    private fun device(c: Context) = listOf(
        "android: ${android.os.Build.VERSION.RELEASE} (sdk ${android.os.Build.VERSION.SDK_INT}), " +
            "abi: ${android.os.Build.SUPPORTED_ABIS.firstOrNull()}, targetSdk: ${c.applicationInfo.targetSdkVersion}",
    )

    private fun files(nativeDir: File, inst: RootfsInstaller): List<String> {
        val out = mutableListOf<String>()
        for (n in listOf("libproot.so", "libproot-loader.so", "libtalloc.so", "libtlpty.so")) {
            val f = File(nativeDir, n)
            out += "$n: " + if (f.isFile) "${f.length()} bytes" + (if (f.canExecute()) ", exec" else ", NOT exec") else "MISSING"
        }
        for (n in listOf("usr/bin/bash", "usr/bin/env", "bin")) {
            val f = File(inst.rootfs, n)
            out += "rootfs/$n: " + when {
                java.nio.file.Files.isSymbolicLink(f.toPath()) -> "symlink -> " + runCatching { java.nio.file.Files.readSymbolicLink(f.toPath()) }.getOrNull()
                f.isFile -> "${f.length()} bytes"
                f.isDirectory -> "dir"
                else -> "MISSING"
            }
        }
        return out
    }

    private fun installTask(inst: RootfsInstaller, reinstall: Boolean): ShellSession {
        val name = if (reinstall) "linux reset" else "linux install"
        return TaskSession(name, { isCancelled ->
            if (reinstall) {
                print("Borrando ${inst.spec.name}...")
                inst.remove()
            }
            if (isCancelled()) throw java.io.IOException("cancelled")
            var shown = -1
            inst.install { phase, pct ->
                when (phase) {
                    RootfsInstaller.Phase.DOWNLOAD -> if (pct / 10 != shown) {
                        shown = pct / 10
                        print("Verificando Debian local... $pct%")
                    }
                    RootfsInstaller.Phase.VERIFY -> print("Imagen verificada (SHA-256).")
                    RootfsInstaller.Phase.EXTRACT -> if (pct == 0) print("Extrayendo Debian y Xfce…")
                    RootfsInstaller.Phase.CONFIGURE -> if (pct == 0) print("Preparando tu entorno…")
                }
            }
 // La distro recién instalada pasa a ser la activa.
            store?.let { st -> if (st.active != inst.spec.id) { st.setActive(inst.spec.id); installer = inst; dropCaches() } }
            print("Debian instalado. Usa linux o debian-ui.")
        }, onCancel = { inst.cancel() }, onEnded = { ended(it) }).also { it.start() }
    }


    private fun messageSession(text: String): ShellSession =
        TaskSession("linux", { print(text) }, onCancel = {}).also { it.start() }
}
