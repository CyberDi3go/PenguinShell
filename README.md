# PenguinShell

[Español](#español) | [English](#english)

[![Android](https://img.shields.io/badge/Android-10%2B-3DDC84?logo=android&logoColor=white)](#requisitos)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.4-7F52FF?logo=kotlin&logoColor=white)](#compilar-desde-el-c%C3%B3digo)
[![minSdk](https://img.shields.io/badge/minSdk-29-555555)](#requisitos)
[![status](https://img.shields.io/badge/status-beta-yellow)](#estado-de-la-beta)
[![license](https://img.shields.io/badge/license-GPLv3-blue)](#licencia)

---

## Español

<a id="estado-de-la-beta"></a>

**PenguinShell** es un launcher para Android con aspecto de terminal: una pantalla negra, un prompt y órdenes. Sirve para abrir aplicaciones por su nombre y, si quieres, instalar un **Debian 13** real (bash, apt y paquetes) dentro de la app, sin root. La interfaz está en inglés. El prompt por defecto es `user@android`. La versión actual es **1.0.0-beta**.

<!--
### Capturas

<table align="center">
  <tr>
    <td align="center" valign="top">
      <img src="https://github.com/user-attachments/assets/50dc75a5-fbd3-48b8-b927-a7b2578a6d20" width="250" alt="Pantalla de inicio de PenguinShell">
      <br>
      <sub>Inicio</sub>
    </td>
    <td align="center" valign="top">
      <img src="https://github.com/user-attachments/assets/9f1082b4-6e3c-4cd1-b58d-cb62299492ac" width="250" alt="Debian Linux dentro de PenguinShell">
      <br>
      <sub>Linux</sub>
    </td>
    <td align="center" valign="top">
      <img src="https://github.com/user-attachments/assets/dfe48020-4b5e-4141-9860-745eee3ef3bd" width="250" alt="Editor nano en PenguinShell">
      <br>
      <sub>Editor</sub>
    </td>
  </tr>
</table>
-->

### Instalación

<a id="requisitos"></a>

Hace falta **Android 10** o posterior, en un teléfono de **64 bits** (arm64). La interfaz de la app está en inglés.

1. Descarga el APK desde la página **[Releases](https://github.com/CyberDi3go/PenguinShell/releases)** de este repositorio.
2. Instálalo. Si Android lo pide, permite orígenes desconocidos solo para esa instalación.
3. Ábrelo y **prueba la salida de emergencia** antes de usarlo como pantalla de inicio: escribe `exit`, mantén tres dedos o mantén la esquina superior derecha.
4. Para dejarlo como launcher, fíjalo en los ajustes del sistema o escribe `setdefault`.
5. Si quieres Linux, escribe `linux install`, espera a que se descargue y verifique Debian (unos 50 MB) y luego escribe `linux`.

Si tenías instalada una versión de prueba anterior, desinstálala antes (la firma ha cambiado).

### Guía rápida

**Primeros pasos**

- Escribe `help start` para ver la guía de la propia app, `help` para listar las órdenes y `help gestures` para los gestos (`help inicio` y `help gestos` también valen).
- Escribe el nombre de una aplicación para abrirla (por ejemplo `Chrome`). Si no estás seguro, `apps` las lista y `open` las abre por nombre.
- Desliza a la derecha o pulsa Tab para completar. Si aparece una predicción de app, eso rellena el nombre exacto; Intro la abre.
- `settings` abre la pantalla de ajustes. `set` sin argumentos lista las claves.

**Gestos**

Los deslizamientos funcionan en cualquier parte de la pantalla, con el teclado abierto o cerrado.

| Gesto | Qué hace |
| --- | --- |
| Deslizar → | Completar (Tab). Si hay una predicción de app, rellena el nombre; Intro la abre. |
| Deslizar ← | Borra toda la línea de órdenes. |
| Deslizar ↑ / ↓ | Recorre el historial. |
| Mantener una línea de salida | La copia. |
| Mantener la línea de órdenes | Pega (nunca ejecuta). |
| Mantener dos dedos | Abre la paleta de órdenes. |
| Mantener un dedo quieto unos 3 s | Limpia la pantalla (como `clear`). Si se suelta antes, se copia o se pega. |
| Doble toque en la salida | Salta al final y sigue la salida nueva. |
| Pellizco en la salida | Cambia el tamaño de letra (`set font`, de 10 a 28). |
| Mantener tres dedos 0,8 s, o la esquina superior derecha 1,5 s | Salida de emergencia a otro launcher. |

En programas a pantalla completa (nano, vim, etc.) los deslizamientos no hacen nada. Atrás envía Ctrl+C; dos veces en 2 segundos detiene el programa; tres veces lo mata. La fila de teclas extra (Ctrl adhesivo y, con Linux, los controles de pestaña) aparece solo encima del teclado.

**Órdenes más útiles**

`help <orden>` muestra el uso y `man <orden>` el manual. Con Linux instalado, las órdenes que también existen en Debian se ejecutan allí; el equivalente de la app queda como `<orden>-android` (por ejemplo, `fastfetch-android`).

| Orden | Qué hace |
| --- | --- |
| `help` / `help start` / `help gestures` | Lista de órdenes, primeros pasos y gestos. |
| Nombre de una app, o `open Chrome` / `apps` | Abre o lista aplicaciones. `open` y `@app` siempre abren la app; `!cmd` siempre se ejecuta en Linux. |
| `set` / `theme` / `set theme <id>` | Ajustes y temas. `set <clave> <valor>` cambia una opción; `set <clave> default` la restaura; `theme list` muestra los temas. |
| `linux install` / `linux` | Descarga Debian y abre bash. |
| `tab new` / `tab list` / `tab <n>` / `tab close` | Terminales Debian adicionales (hasta 8; también con «+», «n/N» y «×» en la fila de teclas). |
| `palette` | Paleta de órdenes (también manteniendo dos dedos). |
| `config show` / `config export` / `config import` | Ver, guardar o cargar el fichero de configuración. La importación muestra un resumen de cambios y no se aplica hasta confirmar. |
| `exit` / `home` / `android` | Sale a otro launcher. También vale la salida de emergencia (tres dedos o la esquina superior derecha). |
| `crashlog` | Muestra el último registro local de fallo (no se envía a ningún sitio). `crashlog clear` lo borra. |

**Temas**

Se cambian con `theme`, `theme list` o `set theme <id>`. El tema por defecto es **Carbon**. Todos usan fondo negro puro (`#000000`): `carbon` (por defecto), `amber-crt`, `green-crt`, `crimson`, `electric`, `matrix`, `ice`, `blaze`, `toxic` y `silver`.

### Linux en el móvil

En esta edición puedes tener un Debian 13.8 real dentro de la app, con bash, apt y paquetes de verdad, sin root en el teléfono. Se descarga solo cuando escribes `linux install` (unos 50 MB, con comprobación SHA-256). Después, `linux` abre bash.

Puedes tener hasta 8 terminales a la vez (`tab new`). Hay una carpeta compartida con el sistema en `/mnt/shared`, sin permiso de almacenamiento. Para instalar conjuntos de paquetes: `linux setup` y, ya dentro de Debian, `tl-setup basic`, `tl-setup sysadmin` o `tl-setup dev`. Otras órdenes útiles: `linux limits`, `linux red on|off` (red del entorno), `linux passwd` (con Linux parado), y `linux reset` / `linux remove` (piden confirmación).

**Límites, en pocas palabras:** Debian corre aislado (proot), no es un Linux con control total del teléfono. No hay systemd, no se pueden abrir puertos por debajo de 1024, y `sudo` es root solo dentro de Debian, no del teléfono. `ping` y `traceroute` pueden fallar; `nmap` funciona en modo connect (`-sT`). Android puede detener la sesión si el teléfono entra en reposo profundo. `linux limits` lo explica con más detalle.

### Problemas conocidos

- En esta beta, **nano y vim pueden no mostrar el teclado** en algunos teléfonos, o resultar difíciles de usar o de cerrar. Atrás envía Ctrl+C; dos veces en 2 segundos detiene el programa; tres veces lo mata. Si algo queda bloqueado, usa la salida de emergencia. Tras un fallo, `crashlog` muestra el último registro local.
- Aplican los límites de Linux descritos arriba.
- Android puede detener la sesión en reposo profundo, aunque un servicio en primer plano intenta mantenerla mientras se usa.
- Solo se admite Debian. Si quedara una instalación antigua de Ubuntu o Fedora en el dispositivo, no se arranca; `linux legacy` informa y `linux legacy remove` la borra (Debian no se toca).

### Privacidad y permisos

No hay analítica, publicidad ni telemetría. La app solo declara estos permisos:

| Permiso | Para qué |
| --- | --- |
| `INTERNET` | Descargar Debian cuando escribes `linux install`, y la red de los programas Linux (apt, curl, etc.). |
| `FOREGROUND_SERVICE` y `FOREGROUND_SERVICE_SPECIAL_USE` | Mantener viva la sesión de Debian mientras está abierta. El servicio no está exportado. |

No se piden permisos de almacenamiento, SMS, contactos ni localización. La configuración se guarda en el almacenamiento privado de la app; exportarla o importarla es una acción tuya (`config export` / `config import`). La descarga de Debian se hace por HTTPS y se verifica la suma SHA-256.

### Compilar desde el código

Hace falta **JDK 21**, el **Android SDK** con la plataforma API 36 y el contenedor de Gradle del repositorio (Gradle 8.14.3).

El repositorio no incluye algunos archivos binarios necesarios para compilar. Hay que añadirlos o regenerarlos:

- Fuentes JetBrains Mono: `jetbrains_mono_regular.ttf` y `jetbrains_mono_bold.ttf` en `app/src/main/res/font/` (descarga oficial de JetBrains Mono). Sin estas fuentes el proyecto no compila.
- Bibliotecas nativas de proot y talloc (arm64) en `app/src/full/jniLibs/arm64-v8a/` (`libproot.so`, `libproot-loader.so`, `libtalloc.so`, `libtlpty.so`), o regenerarlas con `native/build-native.sh` (requiere el NDK 29.0.14206865).
- `gradle/wrapper/gradle-wrapper.jar`, o regenerarlo con `gradle wrapper --gradle-version 8.14.3`.

```bash
# APK de depuración de la edición Full (con Linux)
./gradlew :app:assembleFullDebug
# Salida: app/build/outputs/apk/full/debug/app-full-debug.apk

# Pruebas unitarias de la edición Full
./gradlew :app:testFullReleaseUnitTest

# Sabor Play (misma base de launcher, sin Linux ni permiso de Internet)
./gradlew :app:assemblePlayDebug
```

Una build de publicación se obtiene con `./gradlew :app:assembleFullRelease` (APK sin firmar). Hay que alinearla y firmarla con `apksigner` (v2 y v3). El script `compilar-full-release.sh` automatiza ese paso: se copia `release.env.example` a `release.env` (este archivo no se versiona) y se apunta a un almacén de claves propio. El repositorio no incluye claves ni contraseñas.

### Licencia

Copyright (C) 2026 PenguinShell contributors.

Este proyecto se distribuye bajo la **GNU General Public License v3.0 o posterior**. El texto completo está en [LICENSE](LICENSE). Las notas de terceros (proot, JetBrains Mono, ZXing y el resto) están en [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).

Autor del repositorio: [CyberDi3go](https://github.com/CyberDi3go).

---

## English

**PenguinShell** is an Android home screen with a terminal look: a black display, a prompt, and commands. It opens apps by name and, if you want, can install a real **Debian 13** environment (bash, apt, and packages) inside the app, without root. The app UI is in English. The default prompt is `user@android`. The current version is **1.0.0-beta**.

<!--
### Screenshots

<table align="center">
  <tr>
    <td align="center" valign="top">
      <img src="https://github.com/user-attachments/assets/50dc75a5-fbd3-48b8-b927-a7b2578a6d20" width="250" alt="PenguinShell home screen">
      <br>
      <sub>Home</sub>
    </td>
    <td align="center" valign="top">
      <img src="https://github.com/user-attachments/assets/9f1082b4-6e3c-4cd1-b58d-cb62299492ac" width="250" alt="Debian Linux inside PenguinShell">
      <br>
      <sub>Linux</sub>
    </td>
    <td align="center" valign="top">
      <img src="https://github.com/user-attachments/assets/dfe48020-4b5e-4141-9860-745eee3ef3bd" width="250" alt="nano editor in PenguinShell">
      <br>
      <sub>Editor</sub>
    </td>
  </tr>
</table>
-->

### Installation

You need **Android 10** or later, on a **64-bit** (arm64) phone. The app UI is in English.

1. Download the APK from this repository’s **[Releases](https://github.com/CyberDi3go/PenguinShell/releases)** page.
2. Install it. If Android asks, allow unknown sources for that install only.
3. Open it and **try the emergency exit** before using it as your home screen: type `exit`, hold three fingers, or hold the top-right corner.
4. To set it as the launcher, use system settings or type `setdefault`.
5. For Linux, type `linux install`, wait until Debian is downloaded and verified (about 50 MB), then type `linux`.

If you had an earlier test version installed, uninstall it first (the signing key has changed).

### Quick guide

**First steps**

- Type `help start` for the in-app guide, `help` to list commands, and `help gestures` for gestures (`help inicio` and `help gestos` also work).
- Type an app name to open it (for example `Chrome`). If you are not sure, `apps` lists them and `open` launches by name.
- Swipe right or press Tab to complete. On an app prediction, that fills the exact name; Enter opens it.
- `settings` opens the settings screen. `set` with no arguments lists the keys.

**Gestures**

Swipes work anywhere on the screen, with the keyboard open or closed.

| Gesture | What it does |
| --- | --- |
| Swipe → | Complete (Tab). On an app prediction, fills the name; Enter opens it. |
| Swipe ← | Clears the whole command line. |
| Swipe ↑ / ↓ | Moves through history. |
| Hold an output line | Copies it. |
| Hold the command line | Pastes (never runs the line). |
| Hold two fingers | Opens the command palette. |
| Hold one finger still for about 3 s | Clears the screen (like `clear`). Release earlier and the usual hold applies (copy or paste). |
| Double-tap the output | Jumps to the end and follows new output. |
| Pinch the output | Changes the font size (`set font`, 10 to 28). |
| Hold three fingers for 0.8 s, or the top-right corner for 1.5 s | Emergency exit to another launcher. |

In full-screen programs (nano, vim, and similar) swipes do nothing. Back sends Ctrl+C; twice within 2 seconds stops the program; three times kills it. The extra-keys row (sticky Ctrl and, with Linux, tab controls) appears only above the keyboard.

**Most useful commands**

`help <command>` shows usage, and `man <command>` opens the manual. Once Linux is installed, names that also exist in Debian run there; the built-in counterpart is `<command>-android` (for example, `fastfetch-android`).

| Command | What it does |
| --- | --- |
| `help` / `help start` / `help gestures` | Command list, first steps, and gestures. |
| An app name, or `open Chrome` / `apps` | Opens or lists apps. `open` and `@app` always open the app; `!cmd` always runs in Linux. |
| `set` / `theme` / `set theme <id>` | Settings and themes. `set <key> <value>` changes an option; `set <key> default` restores it; `theme list` shows the themes. |
| `linux install` / `linux` | Downloads Debian and opens bash. |
| `tab new` / `tab list` / `tab <n>` / `tab close` | Extra Debian terminals (up to 8; also «+», «n/N», and «×» on the extra-keys row). |
| `palette` | Command palette (also a two-finger hold). |
| `config show` / `config export` / `config import` | View, save, or load the configuration file. Import shows a summary of changes and applies only after confirmation. |
| `exit` / `home` / `android` | Leaves for another launcher. The emergency exit also works (three fingers or the top-right corner). |
| `crashlog` | Prints the last local crash record (nothing is sent anywhere). `crashlog clear` deletes it. |

**Themes**

Change them with `theme`, `theme list`, or `set theme <id>`. The default is **Carbon**. Every theme uses a pure-black background (`#000000`): `carbon` (default), `amber-crt`, `green-crt`, `crimson`, `electric`, `matrix`, `ice`, `blaze`, `toxic`, and `silver`.

### Linux on the phone

This build can run a real Debian 13.8 environment inside the app, with bash, apt, and real packages, and with no root on the phone. It is downloaded only when you type `linux install` (about 50 MB, SHA-256 verified). Then `linux` opens bash.

You can have up to 8 terminals at once (`tab new`). There is a shared folder with the system at `/mnt/shared`, and no storage permission. For package sets: `linux setup`, and inside Debian `tl-setup basic`, `tl-setup sysadmin`, or `tl-setup dev`. Other useful commands: `linux limits`, `linux red on|off` (guest networking), `linux passwd` (Linux must be stopped), and `linux reset` / `linux remove` (these require confirmation).

**Limits, in plain words:** Debian runs in isolation (proot); it is not a Linux system with full control of the phone. There is no systemd, ports below 1024 cannot be opened, and `sudo` is root only inside Debian, not of the phone. `ping` and `traceroute` may fail; `nmap` works for TCP connect scans (`-sT`). Android may stop the session if the phone goes into deep sleep. `linux limits` explains this in more detail.

### Known issues

- In this beta, **nano and vim may not show the keyboard** on some phones, or may be hard to use or leave. Back sends Ctrl+C; twice within 2 seconds stops the program; three times kills it. If something remains stuck, use the emergency exit. After a failure, `crashlog` prints the last local record.
- The Linux limits described above apply.
- Android may still stop the session in deep sleep, even though a foreground service tries to keep it running while you use it.
- Only Debian is supported. Old Ubuntu or Fedora installs left on the device are never started; `linux legacy` reports them, and `linux legacy remove` deletes them (Debian is left untouched).

### Privacy and permissions

There is no analytics, advertising, or telemetry. The app declares only these permissions:

| Permission | Purpose |
| --- | --- |
| `INTERNET` | Download Debian when you type `linux install`, and networking for Linux programs (apt, curl, and so on). |
| `FOREGROUND_SERVICE` and `FOREGROUND_SERVICE_SPECIAL_USE` | Keep the Debian session alive while it is open. The service is not exported. |

The app does not request storage, SMS, contacts, or location permissions. Settings are stored in the app’s private storage; exporting or importing them is something you do on purpose (`config export` / `config import`). The Debian download uses HTTPS and the SHA-256 checksum is verified.

### Build from source

You need **JDK 21**, the **Android SDK** with API 36, and the Gradle wrapper in this repository (Gradle 8.14.3).

The repository does not include some binary files needed to compile. Add or regenerate them:

- JetBrains Mono fonts: `jetbrains_mono_regular.ttf` and `jetbrains_mono_bold.ttf` in `app/src/main/res/font/` (official JetBrains Mono download). Without these fonts the project will not compile.
- proot and talloc native libraries (arm64) in `app/src/full/jniLibs/arm64-v8a/` (`libproot.so`, `libproot-loader.so`, `libtalloc.so`, `libtlpty.so`), or regenerate them with `native/build-native.sh` (requires NDK 29.0.14206865).
- `gradle/wrapper/gradle-wrapper.jar`, or regenerate it with `gradle wrapper --gradle-version 8.14.3`.

```bash
# Full debug APK (includes Linux)
./gradlew :app:assembleFullDebug
# Output: app/build/outputs/apk/full/debug/app-full-debug.apk

# Full unit tests
./gradlew :app:testFullReleaseUnitTest

# Play flavor (same launcher core, no Linux, no INTERNET permission)
./gradlew :app:assemblePlayDebug
```

A release build is produced with `./gradlew :app:assembleFullRelease` (unsigned APK). Align it and sign it with `apksigner` (v2 and v3). `compilar-full-release.sh` automates that step: copy `release.env.example` to `release.env` (this file is not versioned) and point it at your own keystore. The repository does not include keys or passwords.

### License

Copyright (C) 2026 PenguinShell contributors.

This project is released under the **GNU General Public License v3.0 or later**. The full text is in [LICENSE](LICENSE). Third-party notices (proot, JetBrains Mono, ZXing, and others) are in [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).

Repository author: [CyberDi3go](https://github.com/CyberDi3go).
