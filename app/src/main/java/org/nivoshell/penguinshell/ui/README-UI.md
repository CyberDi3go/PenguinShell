# Interfaz actual de PenguinShell Móvil

La terminal ocupa toda la pantalla. Las opciones de cabecera de las copias anteriores se reconocen por compatibilidad y no activan servicios. El gesto de mantener dos dedos y la orden `settings` abren Ajustes. La barra flotante pertenece a Xfce. En ella, el menú de controles reúne las opciones de la sesión, la pantalla y el puntero.

## Archivo de diseño

Las notas siguientes documentan el desarrollo de versiones anteriores. Algunas pantallas y contratos, incluida la cabecera y su proveedor de estado, se han retirado.

# Capa UI — Terminal Launcher (fases 1 y 2)

Paquete `org.nivoshell.penguinshell.ui`. Kotlin + Compose (solo `foundation`,
sin Material), `FontFamily.Monospace`, sin dependencias nuevas.

## Pantallas

| Pantalla | Archivo | Se abre con |
|---|---|---|
| Terminal (salida, prompt, entrada, sugerencias) | `terminal/TerminalScreen.kt`, `terminal/InputLine.kt` | por defecto |
| Ajustes (usuario/equipo, tema con vista previa, letra, launcher por defecto, salida de emergencia) | `settings/SettingsScreen.kt` | `EngineEvent.OpenSettings` |
| Manual | `manual/ManualScreen.kt` | `EngineEvent.OpenManual(topic)` |
| Modo seguro ("Reiniciar terminal" / "Salir a Android") | `safemode/SafeModeScreens.kt` | el motor no arranca, falla 3 veces seguidas o el arranque anterior murió a medias (`SafeModeGuard`) |
| Primer arranque (rootfs) | `FirstRunScreen(theme, status, progress)` en `safemode/SafeModeScreens.kt` | solo UI, aún sin conectar |

- Botón de pánico (casita, arriba a la derecha, 48 dp) encima de TODAS las pantallas,
  también en modo seguro. Llama a `EmergencyExit.openHomeChooser` directamente (nunca
  vía motor); si lanza, cae a `components/EmergencyFallback` (chooser HOME →
  `ACTION_HOME_SETTINGS` → `ACTION_SETTINGS`).
- Atrás nunca sale del launcher; en ajustes/manual vuelve a la terminal. Pulsar Home
  con la app abierta vuelve a la terminal.
- Gestos: deslizar arriba/abajo sobre la línea de entrada = historial; chip `↻ !!` =
  repetir última orden; pellizco en la salida = tamaño de letra (10–28 sp, se guarda en
  `SettingsStore`); mantener pulsada una línea = copiarla (aviso "Línea copiada").
- Teclado físico: TAB, Intro, ↑/↓, Ctrl+C (corta la orden), Ctrl+L (limpia).
- Temas en `theme/TerminalThemes.kt`: `verde`, `ambar`, `dracula`, `nord`.
- ANSI en `ansi/AnsiParser.kt`: 0/1/2/3/4/7, 30-37, 39, 40-47, 49, 90-97, 100-107,
  38/48;5;n y 38/48;2;r;g;b. El resto de CSI/OSC se descarta.

## Cambiar los falsos por las implementaciones reales (LOGICA)

Todo pasa por **un solo archivo**: `ui/AppDependencies.kt`.

```kotlin
fun createSettingsStore(context: Context): SettingsStore = SettingsStoreImpl(...)
fun createEngine(context: Context, settings: SettingsStore, emergencyExit: EmergencyExit): TerminalEngine = ...
val emergencyExit: EmergencyExit get() = EmergencyExitImpl()
fun manualText(topic: String?): String = ...   // texto de `man`, puede llevar ANSI
```

Después se puede borrar `ui/fake/` (ojo: `FakeSettingsStore(null)` se usa como store en
memoria hasta que el real está listo y `FakeEmergencyExit` como valor por defecto en
`TerminalViewModel`; cambiar esas dos referencias si se borra la carpeta).

## Contrato de uso que asume la UI (puntos para LOGICA)

1. `createSettingsStore` y `createEngine` se llaman **fuera del hilo principal**
   (`Dispatchers.Default`). Si lanzan, la UI entra en modo seguro.
2. `execute(line)` se recoge en el hilo principal: el trabajo pesado debe ir con
   `flowOn(Dispatchers.IO/Default)` dentro del motor. Las excepciones se capturan y se
   pintan como error; 3 seguidas → modo seguro. La UI cancela el Flow con Ctrl+C / `^C`.
   Las órdenes se ejecutan en cola, una detrás de otra.
3. `complete(partial)` se llama en `Dispatchers.Default` (con 60 ms de debounce): debe
   ser seguro entre hilos. Puede devolver palabras sueltas (sustituyen a la última
   palabra) o líneas completas (si empiezan por todo lo escrito y hay varias palabras).
4. `history()` se llama en el hilo principal: que sea barato (copia de lista).
5. `prompt` debe reflejar los cambios de usuario/equipo de `SettingsStore` (el falso lo
   hace escuchando `settings`).
6. El comando `home`/`salir` no tiene `EngineEvent`: el motor llama a su
   `EmergencyExit` con el contexto de aplicación, así que necesita
   `FLAG_ACTIVITY_NEW_TASK` (como `EmergencyFallback`).
7. `SetTheme` con id desconocido → la UI pinta el error y no cambia de tema.
8. `FirstRunScreen` no está conectada: el contrato no tiene estado de preparación del
   rootfs. Propuesta para fase 3: `val setup: StateFlow<SetupState>` (progreso 0..1 o
   indeterminado + texto) en `TerminalEngine`, a acordar en el grupo.

## Fase 2 — novedades de la UI

| Pieza | Archivo |
|---|---|
| Cabecera (estado, hora, batería, notificaciones) | `terminal/HeaderBar.kt` |
| Ctrl+R (búsqueda inversa en historial) | `terminal/InputLine.kt` (`SearchLine`) + `TerminalViewModel` |
| Paleta de órdenes | `palette/CommandPalette.kt` (pantalla `Screen.Palette`) |
| Barra de favoritos | `terminal/TerminalScreen.kt` (`FavoritesBar`) |
| Gesto de pánico de tres dedos | `components/Gestures.kt` (`threeFingerLongPress`) |
| Ajustes nuevos (cabecera, salida, favoritos, copia de seguridad, gestos) | `settings/SettingsExtras.kt` |
| fastfetch propio (formateador puro) | `fastfetch/DeviceInfo.kt`, `fastfetch/DeviceInfoCollector.kt`, `fastfetch/FastfetchFormatter.kt`, `fastfetch/TerminalMetrics.kt` |
| Preferencias propias de la UI (ajuste de líneas) | `UiPrefs.kt` |

- **Cabecera**: una línea monoespaciada. A la izquierda el estado del motor; a la derecha
  `HH:mm` (o `h:mm a` según el ajuste de 24 h del sistema), `bat 85%+` (`+` = cargando)
  y `notif N` solo si está activado y el dato no es null. Cada widget recoge su propio
  estado (el reloj se despierta una vez por minuto): no recompone la lista de salida.
  Deja 56 dp libres a la derecha para el botón de pánico.
- **Ctrl+R**: tecla física Ctrl+R o chip `^R`. Línea `(reverse-i-search)'consulta': coincidencia`.
  Intro ejecuta; Ctrl+R otra vez busca una más antigua; Esc, Ctrl+G, Ctrl+C o atrás cancelan;
  flechas/TAB dejan la coincidencia en la línea para editarla.
- **Paleta**: chip `☰` o mantener pulsado el prompt (también acción de accesibilidad en la
  línea de órdenes). Lista buscable de órdenes habituales + favoritos. Tocar ejecuta; las
  que piden argumentos (`open`, `theme`, `man`…) se escriben en la línea; el botón ✎ escribe
  sin ejecutar.
- **Favoritos**: fila de chips `★ nombre` sobre las sugerencias (solo si hay). Cada chip
  ejecuta `open <favorito>` por `engine.execute`, como si se escribiera. Se gestionan en
  ajustes (añadir con validación, subir/bajar, quitar; máx. 12, 48 caracteres, letras,
  números, espacio y `._+-`).
- **Pánico con tres dedos**: tres dedos quietos ~800 ms en cualquier pantalla llaman a
  `EmergencyExit.openHomeChooser` directamente (con respaldo `EmergencyFallback`), nunca
  vía motor. No consume eventos hasta dispararse: scroll, pellizco y toques siguen igual;
  si los dedos se mueven o se levanta uno antes, se cancela. Está explicado en Ajustes → Gestos.
- **Salida ancha**: ajuste «Partir líneas largas». Desactivado → la lista se ensancha a la
  línea más ancha (máx. 400 columnas) con scroll horizontal y sin partir, para arte ASCII.
  ANSI soportado: 0/1/2/3/4/7/22/23/24/27, 30-37/90-97, 40-47/100-107, 39/49,
  38;5;n / 48;5;n (256) y 38;2;r;g;b / 48;2;r;g;b (color real).
- **Copia de seguridad**: solo el backup único de F4 (ajustes + home + distro) abre el
  selector del sistema; ver más abajo. `config import` / `config export file` ya no lo usan.

## Cambios del contrato (solo añadidos, con valores por defecto)

```kotlin
data class TerminalSettings(
    ..., // campos de fase 1 sin cambios
    val showClock: Boolean = true,
    val showBattery: Boolean = true,
    val showNotifications: Boolean = false,
    val favorites: List<String> = emptyList(),
)
data class HeaderStatus(val batteryPercent: Int? = null, val charging: Boolean = false, val notificationCount: Int? = null)
interface StatusProvider { val status: StateFlow<HeaderStatus> }
interface BackupService {
    suspend fun export(): Result<String>
    suspend fun import(uri: android.net.Uri): Result<Unit>
}
```

`AppDependencies` tiene dos puntos nuevos; si devuelven `null` o lanzan, la UI usa los falsos
de `ui/fake/`. Estado a 23-nov 13:28: LOGICA ya los ha conectado a
`StatusProviderImpl` y `BackupServiceImpl`, y `SettingsStoreImpl` ya guarda los campos nuevos:

```kotlin
fun createStatusProvider(context: Context): StatusProvider? = StatusProviderImpl(context)
fun createBackupService(context: Context, settings: SettingsStore): BackupService? = BackupServiceImpl(...)
```

## Qué tiene que hacer LOGICA (fase 2)

1. **StatusProvider**: batería (el falso usa el broadcast «sticky» `ACTION_BATTERY_CHANGED`,
   sin permiso). El número de notificaciones exige un `NotificationListenerService` con
   acceso concedido por el usuario en Ajustes del sistema: es decisión de LOGICA (y de
   QA/ARQUITECTO, porque añade un servicio declarado en el manifiesto). Mientras no
   exista, `notificationCount = null` y la UI no pinta nada. Conectarlo en
   `AppDependencies.createStatusProvider`. `status` debe ser un StateFlow barato;
   la UI lo recoge solo con la app visible.
2. **BackupService**: `export()` devuelve un texto para el usuario (p. ej. dónde quedó el
   fichero); `import(uri)` lee el documento con `contentResolver` (sin permisos) y aplica
   los ajustes vía `SettingsStore`. Ambos se llaman en el hilo principal desde una
   corrutina: el trabajo de disco debe ir en `Dispatchers.IO` dentro. Conectar en
   `AppDependencies.createBackupService`.
3. **SettingsStore**: guardar y cargar los campos nuevos (`showClock`, `showBattery`,
   `showNotifications`, `favorites`). La UI escribe en ellos con `update { it.copy(...) }`.
4. **Favoritos**: la UI ejecuta `open <favorito>` tal cual (el favorito puede tener
   espacios; `open` une los argumentos). Las órdenes `fav` del motor deben usar
   `settings.favorites` (no una lista aparte) para que ajustes, barra y paleta coincidan.
5. **fastfetch**: registrar la orden `fastfetch` y emitir
   `EngineEvent.Output(FastfetchFormatter.render(info, TerminalThemes.byId(settings.themeId), TerminalMetrics.columns.value))`.
   `DeviceInfo` se rellena solo con APIs públicas, sin permisos nuevos: `Build`,
   `ActivityManager.MemoryInfo`, `StatFs` del almacenamiento privado, batería «sticky»,
   `SystemClock.elapsedRealtime()`, `System.getProperty("os.version")`, `displayMetrics`,
   `PackageManager.getPackageInfo(packageName)` (propio paquete). Referencia:
   `ui/fake/FakeDeviceInfo.kt`. Campos null no se pintan. Con menos de ~42 columnas el
   formateador apila logo y datos; los valores largos se recortan con «…» para no partir
   la alineación. El logo es original (monitor-terminal con antenas).
6. Los nombres de la paleta (`palette/CommandPalette.kt`, `PaletteCatalog.common`) son
   órdenes que ya existen en el motor; si cambia alguna, avisar para actualizar la lista.

## Permisos en el momento de uso y captura (`RequestPermission`, `CaptureTerminal`)

Contrato (añadido, sin romper nada):

```kotlin
data class RequestPermission(val permission: String, val retryLine: String? = null) : EngineEvent
data object CaptureTerminal : EngineEvent
```

**RequestPermission** (lo gestiona `components/SystemRequests.kt` + `TerminalViewModel`):
- Lista cerrada en la UI (`TerminalViewModel.ALLOWED_PERMISSIONS`): solo
  `android.permission.POST_NOTIFICATIONS`. Cualquier otro valor se ignora y se pinta un
  error corto, sin abrir ningún diálogo.
- Nunca se pide nada al arrancar: solo cuando una orden emite el evento.
- Android < 13 (API < 33): se trata como concedido sin diálogo.
- Si ya está concedido, no hay diálogo. Si el manifiesto no lo declara, no se pide y se avisa.
- Una sola petición a la vez: las que llegan con otra pendiente se ignoran.
- Concedido + `retryLine` → la UI la ejecuta otra vez por el motor, **una sola vez**. Si ese
  reintento vuelve a emitir `RequestPermission`, se ignora y se pinta «no disponible»
  (no hay bucles).
- Denegado → aviso en la salida. Si además Android ya no volverá a preguntar
  (sin *rationale* tras pedirlo), se añade la pista para activarlo en Ajustes del sistema.
- **Manifiesto**: la UI NO añade `<uses-permission android:name="android.permission.POST_NOTIFICATIONS"/>`.
  Es decisión de LOGICA/BUILD. Lo declara `src/main` para `timer` y la Full lo quita: allí
  `timer` no lo pide y solo lleva la cuenta atrás.

**CaptureTerminal** (`screenshot`), `config import` y `config export file`:
- La excepción de SAF no se amplía: solo el backup único abre el selector
  (`CreateDocument("application/gzip")` / `OpenDocument()`).
- Si el motor emite estos eventos, la UI no abre selector y pinta
  `Not available. Use backup export/import.` Los ajustes van en el backup. La captura
  se ha quitado (sin compartir).

Demos en el motor falso: `notify-test`, `perm-test <permiso>` (comprueba la lista cerrada).

## Pendiente (no hecho todavía)

- Widgets de cabecera más allá de hora/batería/notificaciones.
- No se ha probado en emulador ni en dispositivo: solo compilación. El formateador de
  fastfetch se probó en JVM (80 y 40 columnas) con datos inventados.

## 1.0.1

Sin contador de notificaciones: Play Protect bloquea instalar APK de fuera de la tienda que declaran un NotificationListenerService. Se quitan el ajuste, el widget `notif N` de la cabecera y `notif` de la paleta. `showNotifications` y `notificationCount` siguen en el contrato y no se usan. Vuelve en la 2.0.

## 1.1.0

Interfaz rehecha, minimalista (PLAN.md §21). Sin botones fijos: en pantalla solo la salida y
la línea de órdenes, sobre fondo liso. Capturas del diseño en `disenio-1.1.0/` (raíz del proyecto).

### Diseño

- **Tema por defecto `minimo`**: fondo negro puro `#000000`, texto `#D4D4D4`, tenue `#8A8A8A`,
  un solo acento `#7FD1B9` (prompt, cursor, selección) y error `#F28B82`. Contraste sobre negro:
  14,2:1 / 6,1:1 / 11,7:1 (AA). **`minimo-claro`**: fondo `#FAFAF7`, texto `#1F2328`, tenue
  `#6B6F76`, acento `#0F7B6C` (15,1:1 / 4,8:1 / 4,9:1). `verde`, `ambar`, `dracula` y `nord`
  siguen, con cursor = prompt (un acento).
- **Tipografía**: JetBrains Mono NL 2.304 (OFL-1.1), solo regular y negrita, en `res/font/`
  (`components/TermComponents.kt`, `TermFont`). Licencia en `third_party/jetbrains-mono/OFL.txt`
  y en `THIRD_PARTY_NOTICES.md`.
- **Medidas**: márgenes laterales de 20 dp, interlineado 1,4, la línea de órdenes pegada abajo.
  Toques de al menos 48 dp.
- **Prompt** estilo Linux `usuario@equipo:~$` (`set prompt corto` → `~ ›`).
- **Sugerencias** (`TerminalEngine.suggest`, en orden: salidas `exit/home/salir/android`, órdenes
  y alias, apps como `open <nombre>`): la primera como texto fantasma tenue en la misma línea;
  debajo, una fila de texto tenue sin chips. Las apps se enseñan solo por su nombre. Si coinciden
  2+ apps, lista «varias apps coinciden, elige una» (no se insinúa ninguna).
- **Pista** tenue en la línea vacía: «escribe una app o help» (`GestureMap.EMPTY_LINE_HINT`,
  `set hint off`).
- **Cabecera** apagada por defecto; `set header on` → una línea tenue «15:42 · 84 %».
- **Arranque mínimo**: pantalla vacía. Solo lo que dé `engine.startupMessages()` (leyenda de
  gestos del primer arranque y aviso de configuración rota), como líneas tenues, una vez.
- **Paneles** (paleta, ajustes, manual): mismo fondo, texto plano, fundido de 150 ms al
  abrir y al cerrar, sin rebote. La salida nueva se funde 150 ms por bloque (no por línea;
  se omite si el bloque tiene más de 200 líneas). `set anim off` y «Quitar animaciones»
  del sistema (`ANIMATOR_DURATION_SCALE == 0`) apagan cursor, paneles y fundido; nunca
  retrasan la escritura ni el pánico. El campo es `TerminalSettings.anim`.
- **Ajustes**: filas de texto con el valor y su orden (`set …`, `config …`). Tocar una fila
  escribe la orden en la línea; se aplica con Intro. Excepción: «Salida de emergencia» actúa ya.
- **Importar / exportar configuración** (`config import`, `config export file`): ya no abren
  SAF. La UI responde `Not available. Use backup export/import.`
- **fastfetch**: robot ASCII **original de este proyecto** (18 líneas, cúpula, antenas, ojos,
  cuerpo, brazos separados y piernas; ver también `THIRD_PARTY_NOTICES.md`, donde se mantiene
  la atribución CC BY 3.0 del robot de Android de Google). Verde Android `#3DDC84` en `minimo`
  (11,8:1 sobre negro) y `#1C7A46` en `minimo-claro` (5,1:1 sobre `#FAFAF7`). A la derecha:
  `user@host`, guiones, OS, Host, Kernel, Uptime, Packages, Shell, CPU y Memory, etiquetas en
  verde y barra de colores al final. Si no cabe al lado (pantalla estrecha o letra al máximo),
  los datos pasan debajo. Packages cuenta las apps lanzables por la consulta MAIN/LAUNCHER,
  sin `QUERY_ALL_PACKAGES` y sin la caché del motor.
- **Modo seguro**: sin cambios, con sus botones visibles (es la pantalla de emergencia).

### Gestos (todos con su orden equivalente y acción de TalkBack)

Constantes en `core.GestureMap` (no se duplican en la UI).

| Gesto | Dónde | Acción | Equivalente |
|---|---|---|---|
| Deslizar → | franja de la línea de órdenes | aceptar la sugerencia | TAB |
| Deslizar ← | franja de la línea | borrar la última palabra | Ctrl+W |
| Deslizar ↑ / ↓ | franja de la línea | historial | ↑ / ↓, `history` |
| Mantener pulsado, 1 dedo | fondo o salida | paleta («Copiar esta línea» arriba si se pulsó una línea; favoritos; ajustes; buscar en historial; órdenes). Espera `PALETTE_DELAY_MS` (150 ms) o el umbral de pulsación larga; si llega otro dedo se cancela | `palette` |
| Doble toque | fondo o salida | limpiar la pantalla | `clear`, Ctrl+L |
| Pellizco (2 dedos) | salida | tamaño de letra (se guarda sin Intro) | `set font <n>` |
| Mantener pulsado | línea de órdenes | seleccionar texto (sistema) | — |
| Tocar sugerencia | fila / lista | app → se abre; orden → solo se escribe (`GestureMap.onSuggestionTap`: Run/Fill) | Intro |
| **Pánico**: 3 dedos quietos 800 ms | cualquier pantalla, también con teclado abierto u orden colgada | selector de launcher | `exit`, `home`, `salir`, `android` |
| **Pánico de respaldo**: mantener 1,5 s | zona invisible de 48 dp, esquina superior derecha, por debajo de la barra de estado y del recorte (`statusBars ∪ displayCutout`), también en horizontal | selector de launcher | ídem |

- El pánico vive en la capa de UI (`TerminalApp`, `components/Gestures.kt` y
  `components/MinimalGestures.kt`) y llama a `EmergencyExit.openHomeChooser` con
  `EmergencyFallback` de respaldo. Nunca pasa por el motor.
- Bordes: la línea de órdenes respeta `WindowInsets.systemGestures` a los lados y nunca queda en
  los últimos 48 dp de abajo (o la zona de gestos del sistema, si es mayor). Ningún gesto empieza
  en un borde. Hay que probarlo en el móvil con navegación por gestos.
- TalkBack: la línea de órdenes tiene las acciones «Salir a otro launcher», «Paleta», «Ajustes»,
  completar, borrar palabra, historial, limpiar y buscar. La zona de la esquina expone una acción
  de pulsación larga «Salir a otro launcher».

### Archivos

| Pieza | Archivo |
|---|---|
| Estado y acciones de la terminal (sin Android, para capturas) | `terminal/TerminalUi.kt` |
| Terminal sin estado + conexión al ViewModel | `terminal/TerminalScreen.kt` (`TerminalContent`, `TerminalScreen`) |
| Línea de órdenes, texto fantasma, gestos de la línea, Ctrl+R | `terminal/InputLine.kt` |
| Gestos de la salida y zona de pánico | `components/MinimalGestures.kt` |
| Paleta | `palette/CommandPalette.kt` |
| Ajustes | `settings/SettingsScreen.kt`, `settings/FavoriteValidator.kt` |
| Raíz, paneles y pánico | `TerminalApp.kt` |
| Capturas (Paparazzi, solo tests) | `src/test/.../ui/snap/DesignSnapshots.kt`, `LargeFontSnapshots.kt` |

Se quitan `terminal/HeaderBar.kt`, `settings/SettingsExtras.kt`, el botón de la casita
(`PanicButton`), los chips (TAB, ☰, ^R, ↻ !!, ^C) y la barra de favoritos.

### Capturas

Los tests de captura (Paparazzi) **no se ejecutan** en `./gradlew test` a menos que se
pase `-Pdesign` (el plugin puede fallar de forma intermitente en layoutlib). Generar:

`./gradlew :app:recordPaparazziDebug -Pdesign --tests '*DesignSnapshots.t05*'`

y copiar `app/src/test/snapshots/images/*.png` a `disenio-1.1.0/` y
a la carpeta de capturas `../capturas-1.1.0/` (junto al repo). Paparazzi 2.0.0-alpha05 (Apache-2.0) solo entra
en tests: el árbol `releaseRuntimeClasspath` no cambia.

### Pendiente

- Sin probar en dispositivo ni emulador: gestos, insets, TalkBack y teclado son solo código y
  capturas.

## 1.3.0 (UI)

- Temas nuevos: `gruvbox`, `catppuccin-mocha`, `catppuccin-latte`, `tokyo-night`, `solarized-dark`,
  `solarized-light`, `phosphor`, `cyberpunk` (además de los 6 anteriores). Cada tema tiene 16 ANSI,
  cursor, `selection` y `suggestion`. Texto >= 4,5:1; prompt, error y sugerencia >= 3:1 (lo prueba `Batch130UiTest`).
- `theme` / `theme list`: vista previa de cada tema con sus colores (`ThemePreview`, ANSI 24 bits). `*` = actual.
- ~~Fila de teclas extra y sugerencias tocables~~: retiradas 
- Medidas (`TerminalLayout`): margen 4/12/24 dp según ancho; interlineado 1,45-1,3 según el tamaño de letra.

## 2.0.0-alpha1: sesión Linux en la terminal (UI ↔ LÓGICA)

**Interfaces (PLAN-2.0.md §7.1):** `api/ShellSession.kt` → `ShellSession`, `LinuxProvider` y
`NoLinuxProvider` (no-op, `available() = false`).

**Inyección del proveedor (hook para `full`):** `AppDependencies.linuxProvider` (`@Volatile var`,
por defecto `NoLinuxProvider`). LÓGICA asigna su implementación desde `src/full/` antes de que se use
`linux`, p. ej. al registrar sus órdenes en el punto de extensión:

```kotlin
AppDependencies.linuxProvider = FullLinuxProvider(context)
```

`play` no tiene que hacer nada.

**Cómo entra la UI en modo sesión (dos opciones):**
1. Lo normal: la orden `linux` emite `EngineEvent.OpenLinux`. El ViewModel llama, fuera del hilo
   principal, a `AppDependencies.linuxProvider.available()` y `open()`. Si no hay proveedor o `open()`
   devuelve null (o lanza), pinta «Linux is not available in this build.».
2. Directo: `TerminalViewModel.openLinux(session: ShellSession)` (y `closeLinux()` para cerrarla).

**Lo que asume la UI de la sesión:**
- `open()` puede tardar (se llama en `Dispatchers.Default`). Devuelve la sesión ya arrancada
  (`isRunning = true`). Si llega a false, la UI espera como mucho 5 s a que pase a true.
- `write()` se llama en el hilo principal y no debe bloquear.
- `output` puede traer ANSI/VT: la UI lo quita (`ui/linux/AnsiStripper`) y arma líneas
  (`SessionLineAssembler`: `\n`, `\r`, `\b`, tab a 8, `CSI K` y `CSI 2J`).
- `resize(cols, rows)` se llama al abrir y cada vez que cambia el tamaño (`TerminalMetrics`).
- Cuando `isRunning` pasa a false (o `output` lanza), la UI llama a `close()`, pinta
  «[Linux session ended]» y vuelve a la shell del launcher.

**Entrada en modo sesión:** la línea local se manda con Intro (`texto + "\n"`). Tab = `"\t"`,
ESC = `"\u001b"`, flechas = `ESC[A/B/C/D`, Ctrl fijo + letra = carácter de control (`código & 0x1f`,
Ctrl+C = 0x03, Ctrl+D = 0x04). Lo escrito y aún sin mandar va delante de la tecla. `|`, `-` y `/`
se escriben en la línea local. Ctrl+L y el doble toque limpian la pantalla y mandan `^L`. La línea
en curso del shell (su prompt) se pinta como prompt, sin colores del launcher. Mientras dura la
sesión no hay sugerencias ni predicción, y arriba a la izquierda se ve el indicador «● Linux»
(TalkBack: «Linux session running»).

**Retroceso en modo sesión ():** con texto local, borra en la línea local. Con la línea
local vacía manda DEL (`"\u007f"`, `SessionKeys.BACKSPACE`) al pty, p. ej. tras completar con Tab en
bash. Teclado físico: `Key.Backspace` en `onPreviewKeyEvent`. Teclado en pantalla (muchos IME no mandan
tecla en un campo vacío): solo en modo sesión, el campo lleva delante un centinela invisible (U+200B,
`ui/linux/SessionSentinel`); si se borra con la línea vacía, se manda DEL y se repone. El centinela no
llega al ViewModel ni se envía, no se pinta (`SentinelTransformation`) y el cursor no puede quedar
delante. Fuera de la sesión el campo es el de siempre.

**Falsos y tests:** `ui/fake/FakeShellSession` (y `linux` en `FakeEngine`). Tests en
`test/.../ui/linux/LinuxSessionTest.kt` y `SessionBackspaceTest.kt`. Captura `t11_sesion_linux` en `DesignSnapshots` (solo con `-Pdesign`).

## gestos en la línea, sin fila de teclas

- Fuera `ExtraKeysBar.kt` (ESC TAB CTRL | - / flechas) y los chips de sugerencias sobre el teclado.
  Queda solo la predicción en gris tras el cursor (`SuggestionView.ghost` + `GhostTransformation`).
- Gestos sobre la franja de la línea de órdenes (`InputLine`), clasificados por `LineGestureTracker`
  (`terminal/LineGestures.kt`, lógica pura con `LineGesturesTest`):
  - **Arrastre horizontal que empieza sobre el texto escrito**: mueve el cursor un carácter por
    cada ancho de letra (`onMoveCursor`). Sobre el texto = dentro del alto del texto y hasta un
    carácter después del final de la última línea.
  - **Fling rápido a la derecha** (aunque empiece sobre el texto, >= ~25 umbrales/s y >= 32 dp):
    se deshace lo que se movió el cursor y cuenta como **Tab** (acepta la predicción o completa).
  - **Deslizar a la derecha fuera del texto** (o con la línea vacía, o en la zona de salida): Tab.
    **A la izquierda fuera del texto**: borrar palabra (Ctrl+W), como en la 1.2.
  - **Arriba / abajo**: historial anterior / siguiente (`HistoryCursor`), repetible sin soltar.
  - **Mantener pulsado sin moverse** (0,8 × el tiempo de pulsación larga del sistema): Ctrl fijo
    (`onToggleCtrl`, vibración corta). La siguiente letra del teclado va con Ctrl (C, L, A, E, U, K,
    W, R; en la sesión Linux cualquier letra, por `SessionKeys.ctrl`). Si el sistema llega a
    seleccionar texto, se deshace la selección al soltar.
- Indicador: un `ctrl` pequeño con el color del prompt arriba a la derecha de la línea mientras
  Ctrl está armado. Se oculta con `set ctrl-hint off` (o el ajuste "Show ctrl mark"); `set extra-keys`
  sigue valiendo como alias. Se guarda en `TerminalSettings.extraKeys` (mismo campo, sin migración).
- Sesión Linux: Tab, historial y Ctrl+letra van al pty por `SessionKeys`; el cursor mueve la línea
  local y, si está vacía, manda flechas ←/→ al pty (máx. 16 por paso).
- TalkBack: acciones de semántica en la línea (Tab, historial anterior/siguiente, Ctrl fijo, además de
  las de antes). `stateDescription` dice "Ctrl armed" y la predicción. Mientras `running` la línea
  sigue con `clearAndSetSemantics {}` (sin acciones).
- Pendiente conocido: con la línea vacía, Android puede enseñar "Paste" tras la pulsación larga
  (es el menú del propio campo de texto); Ctrl se arma igual.

## predicción en gris dentro de la sesión Linux

**Contrato nuevo (`api/SessionPredictor.kt`):**

```kotlin
fun interface SessionPredictor {
    fun predict(line: String, cwd: String?): String?
}

interface LinuxProvider {
    fun available(): Boolean
    fun open(): ShellSession?
    val predictor: SessionPredictor? get() = null   // nuevo, con valor por defecto
}
```

- `line`: la línea local tal cual (aún no enviada al pty). `cwd`: directorio actual de la sesión
  según el último OSC 7, o `null` si no ha llegado ninguno.
- Devuelve **solo el sufijo** que falta (lo que se pinta en gris), o `null`. Se llama fuera del hilo
  principal (`Dispatchers.Default`, con debounce de 60 ms) en cada cambio de la línea: tiene que ser
  rápido, local y sin red. Si lanza una excepción, cuenta como «sin predicción».
- La UI descarta sufijos vacíos, de más de 4000 caracteres o con caracteres de control.

**Orden (`ui/linux/DefaultSessionPredictor.kt`):** `CompositeSessionPredictor(provider.predictor,
historial)`: primero el de LÓGICA; si da `null`, el historial en memoria de la sesión actual
(`DefaultSessionPredictor`, lo más reciente primero, por prefijo, máx. 500 líneas). Con la línea vacía
o en blanco no se predice. El predictor se lee de `AppDependencies.linuxProvider.predictor` al abrir
cada sesión.

**Cómo implementarlo en `full` (LÓGICA):**

1. En `FullLinux`: `override val predictor: SessionPredictor? get() = miPredictor` (o un `val`).
2. Escanear **una vez** (al abrir la sesión o al primer `predict`, nunca en cada pulsación)
   `/usr/bin`, `/bin`, `/usr/sbin` y `/sbin` **del rootfs** (rutas del host bajo `filesDir`, no las de
   Android), guardar los nombres ordenados y completar el primer token por prefijo. Re-escanear solo
   si cambia el mtime de esos directorios (tras `apt install`).
3. Historial persistente en `filesDir/linux/history` y la tabla de subcomandos (`apt update`…),
   también de LÓGICA. Las líneas que se envían con Intro llegan al historial en memoria de la UI; si
   LÓGICA quiere persistirlas, puede leerlas del `~/.bash_history` del rootfs.
4. Rutas: si el último token parece una ruta (contiene `/`, empieza por `~` o `.`, o el primer token
   es `cd`, `cat`, `ls`, `nano`…), resolverla contra `cwd` (traducido al rootfs) y completar con las
   entradas del directorio (añadir `/` a los directorios). Sin `cwd`, usar `/root`.
5. Línea que acaba en espacio: si hay tabla de subcomandos para el primer token, sugerir el primero.

**OSC 7 (directorio actual):** `AnsiStripper(onOsc = …)` entrega el contenido de cada OSC aunque
llegue partido entre trozos, y nunca se ve en pantalla. `Osc7.parse` acepta `7;file://host/ruta`
(BEL, ST 0x9C o `ESC \`), hace percent-decoding UTF-8 y devuelve la ruta absoluta;
`LinuxSessionController.cwd` guarda la última. Bash de Debian **no** emite OSC 7 por defecto: LÓGICA
puede añadir al `.bashrc` del rootfs algo como
`PROMPT_COMMAND='printf "\033]7;file://%s%s\007" "$HOSTNAME" "$PWD"'` (idealmente con `$PWD`
percent-encoded). Sin OSC 7, `cwd` es `null`.

**Comportamiento en la sesión:**

- El sufijo se pinta en gris tras el cursor con el mismo render del modo normal (`SuggestionView.ghost`
  + `GhostTransformation`): el ViewModel guarda `prediction = línea + sufijo`.
- **Tab / deslizar a la derecha** (`acceptSuggestion` → `LinuxSessionController.acceptOrTab`): si hay
  predicción visible, se escribe en la línea local y **no** se manda `\t`; si no, se manda
  `línea + \t` al pty como antes.
- **Intro** (`LinuxSessionController.enter`): la línea pasa al historial de la sesión, se manda con
  `\n` y la línea local se vacía.
- **Ctrl-C** (`LinuxSessionController.interrupt`): la línea local se vacía sin mandarla y solo va
  0x03 al pty.
- **Suspensión** (`predictionSuspended`): en cuanto se manda al pty una flecha (CSI o SS3) o un `\t`
  (Tab sin predicción), readline puede haber cambiado la línea y la local ya no la refleja, así que
  no se predice ni se pinta nada hasta el siguiente Intro o Ctrl-C (o `\r`). Mientras tanto, Tab
  sigue mandando `\t`. Si en un mismo envío hay varios, cuenta el último.
- Orden: primero el predictor de LÓGICA (que ya prioriza historial persistente, rootfs, subcomandos
  y rutas) y, como respaldo, el historial en memoria.
- TalkBack: `stateDescription` anuncia "prediction: …" como en el modo normal; mientras `running`, la
  línea sigue con `clearAndSetSemantics {}`.
- Tests: `test/.../ui/linux/SessionPredictorTest.kt`.

## contraseñas en la sesión Linux

- Hook en `ShellSession` (`api/ShellSession.kt`): `fun echoEnabled(): Boolean? = null`. LÓGICA lo
  implementa con `tcgetattr` sobre el master (flag `ECHO`): `false` = eco apagado, `true` = normal,
  `null` = no se sabe. Puede llamarse desde cualquier hilo y debe ser inmediato.
- Si es `null`, se usa una heurística por la línea en curso (`LinuxSessionController.isPasswordPrompt`):
  termina en `password for <x>:`, `contraseña para <x>:`, `Password:` (cubre `New password:` y
  `Retype new password:`) o `Contraseña:`, sin distinguir mayúsculas. Dura hasta el siguiente Intro o Ctrl-C.
- Con `LinuxSessionController.passwordMode` activo, la línea se ve con puntos
  (`PasswordVisualTransformation`, teclado `KeyboardType.Password`), sin predicción, y Tab no hace
  nada. Intro la manda al pty sin guardarla en ningún historial y Ctrl-C la descarta; las dos vacían
  la línea local. TalkBack solo dice "Password input" (`password()` en la semántica). No se registra
  en ningún log.
- Tests: `test/.../ui/linux/PasswordModeTest.kt`.

## completa (UI): F0 y F1

- **B1, selección pegada:** `terminal/SelectionGuard.kt` (lógica pura). `TerminalContent` cierra el
  menú flotante (`LocalTextToolbar.hide()`) y colapsa la selección de la línea cuando llega salida
  nueva, al escribir, al hacer scroll y al tocar la zona de salida.
- **B3, gestos arriba/abajo:** `components/SwipeSpeed.kt`, con `SwipeSpeed` (slow, normal o fast) y
  `VerticalStepCurve`, que fija el umbral del primer paso, el recorrido amortiguado de los siguientes
  y un tiempo mínimo entre pasos. Lo usan `VerticalHistorySwipeDetector` y `LineGestureTracker`. Se
  guarda en `UiPrefs` (`swipe_speed`) y se cambia en Ajustes, en "Swipe speed". Por defecto es
  `normal` (44 dp para el primer paso, 60 dp para los siguientes y 170 ms entre pasos). `fast` es lo
  de antes.
- **Modo oculto:** se activa con `ShellSession.echoEnabled() == false`, o con el prompt de contraseña
  (`LinuxSessionController.isPasswordPrompt`) si es null. En ese caso la línea es un `EditText` de la
  plataforma (`linux/SecretField.kt`):
  - Va con `TYPE_TEXT_VARIATION_PASSWORD` e `IME_FLAG_NO_PERSONALIZED_LEARNING`, sin autofill, con
    `isSaveEnabled = false` y sin menú de copiar ni pegar.
  - Se lee con `getChars` a un `CharArray` (`SecretInput.submit`), se pasa a bytes UTF-8 + `\n`
    (`sendSecret`) y luego se ponen a cero los arrays y se hace `Editable.clear()`.
  - No hay predicción ni historial, y TalkBack solo dice "Password input".
- **Asistente de primer arranque:** `linux/LinuxSetupWizard.kt`, con dos `SecretField`. Valida con
  `PasswordSetupRules` y saca el usuario de `LinuxUserName.sanitize(ajuste user)`.
- **Pendiente de LÓGICA (contratos que escribe LÓGICA en `api/`):**
  - `LinuxProvider.setFirstBootPassword(pw: CharArray): Boolean`. Hoy
    `TerminalViewModel.deliverFirstBootPassword` devuelve false.
  - `LinuxProvider.echoEnabled(): Boolean?`. La UI usa hoy `ShellSession.echoEnabled()`.
  - Una escritura de bytes en el pty. `LinuxSessionController.writeSecretBytes` aún crea un `String`
    temporal.
  - El disparador del asistente (`openLinuxSetup()`), que va con `status()` o el primer arranque.

## completa (UI): F2

- **Fila de teclas extra** (`terminal/ExtraKeysRow.kt`): Esc, Tab, Ctrl de un solo uso, flechas,
  `|`, `/` y `~`. Sale con el teclado visible y siempre en pantalla completa. Cada tecla tiene su
  contentDescription y usa los colores del tema.
  - En la sesión Linux, Esc y las flechas van al pty y pasan por `controller.send`, así que se aplica
    la suspensión de la predicción.
  - Tab se comporta como el gesto: si hay predicción la acepta y, si no, manda `\t`.
  - En pantalla completa, si la aplicación activa DECCKM, las flechas se mandan como `ESC O x`.
- **Línea coloreada y launcher unificado** (`terminal/InputRoute.kt` → `core/LineRouter.route`):
  `LAUNCHER` en primer plano, `LINUX` en el color del prompt y `UNKNOWN` en `theme.suggestion`.
  Las órdenes `LINUX` del prompt van a `LinuxProvider.runInShell` (y abren la sesión si no estaba);
  con la sesión ya abierta, las subórdenes `linux red|install|…` siguen llegando al launcher para
  que `linux red off` saque el diálogo de reinicio. Un solo historial (`sharedHistory`).
- **Pantalla completa** (`linux/VtScreen.kt`):
  - `AltScreenSplitter` separa los tramos de `ESC[?1049h`/`l` (también 1047 y 47) aunque lleguen
    partidos entre trozos.
  - `VtScreen` es la rejilla VT mínima y `VtScreenView` la pinta.
  - El tamaño medido va a `resizeScreen`, que redimensiona la rejilla y el pty; al salir se vuelve
    al tamaño normal.
  - Mientras dura no hay predicción, lo tecleado va crudo y letra a letra, e Intro manda `\r`.
- **Red:** `status()?.networkOn` alimenta un indicador pequeño "net on/off".
  - Después de `linux red|net off` en el launcher, si hay una sesión abierta, sale el diálogo
    "Restart the session now?" (Yes por defecto).
  - Yes llama a `restartSession()` en IO: si devuelve null sale "Could not restart the Linux
    session" y, si va bien, se engancha la sesión nueva.

## completa (UI): F3 y F4

- **F3, selector de distros** (`linux/DistroSelectorScreen` en `LinuxPanels.kt` + `DistroUiModel`
  en `LinuxModels.kt`): la lista la decide `LinuxProvider.distros()` (id, name, installed, active,
  sizeBytes). La UI no inventa ni quita entradas. Instalar pide confirmación y abre la
  `ShellSession` de progreso de `installDistro(id)`; cambiar pide confirmación y llama
  `switchDistro(id)` en IO (false = error). Ajustes ya no muestra una lista fija de nombres.
- **F4, panel de estado** (`LinuxStatusPanel`): lee `LinuxProvider.status()` (`distro`, `version`,
  `user`, `networkOn`, `usedBytes`) y estado de sesión. Se abre tocando el indicador `● Linux` /
  `net` o desde Ajustes → `Linux status`.
- **F4, copias de seguridad únicas** (`Export backup` / `Import backup`): selector del sistema
  (`CreateDocument("application/gzip")` / `OpenDocument()` en `SystemRequests.kt`), sin permisos
  nuevos, sin carpeta fija ni `takePersistableUriPermission`. La UI abre y cierra el stream con
  `contentResolver.openOutputStream/openInputStream(uri)` en `use {}` y llama
  `exportBackup(out, launcherSettings)` / `importBackup(input)` en IO. Al importar aplica los
  ajustes devueltos y, como `needsFirstBootPassword` pasa a true, reabre el asistente de
  contraseña. Antes de importar, `BackupImportConfirmDialog` (**Cancel** por defecto).
- **F4, comandos peligrosos**: antes de ejecutar una orden del launcher o una enviada a Linux
  desde el prompt, `DangerDetector.check(command)`; si hay motivo, `requestDangerConfirmation`
  (**Cancel** por defecto). No se pregunta en tecleo crudo de pantalla completa ni en modo
  contraseña.
- **Icono adaptativo** (`res/drawable/ic_launcher_foreground.xml`, `ic_launcher_monochrome.xml`,
  `ic_launcher_background.xml`, `res/mipmap-anydpi/ic_launcher*.xml`): vectorial `>_` con cursor
  dentro de la zona segura y capa monocroma propia, sin tocar el manifiesto.

- **Teclado bajo demanda** (`SoftKeyboardPolicy`, `TerminalScreen`, `InputLine`): , el teclado
  se abre al tocar cualquier parte del terminal (salida, rejilla VT y línea de órdenes). Se oculta al hacer scroll o con atrás (un toque en la salida ya no lo cierra). No hay `requestFocus` ni
  `showSoftInput` al arrancar, al volver (`onResume`), al cambiar de pantalla o de sesión
  ni al cerrar un diálogo. `windowSoftInputMode` sigue en el manifiesto (`adjustResize`).
  La fila extra es más baja y discreta (~32 dp, texto 11 sp, fondo sutil, sin borde grueso) y se sigue mostrando mientras el IME está visible. El campo de contraseña F1
  solo pide foco si el flujo está activo y el diálogo lo exige (asistente); en la línea de
  la sesión el usuario lo toca.
- **Sugerencias con etiqueta real** (`SuggestionView.items` + `SuggestionsRow`): la fila
  enseña la etiqueta entera («Cámara», «McDonald's»); al tocar se usa la línea que devolvió
  el motor. La predicción en gris del prompt es solo de comandos, no de nombres de apps (`Suggester.predict`).

