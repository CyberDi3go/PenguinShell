<h1 align="center">🐧 Penguin Shell</h1>
<p align="center"><b>One Android launcher, three ways to use it</b><br>Terminal · Mobile with floating icons · PC mode with Debian 13 and Xfce</p>
<p align="center"><code>2.0.2 Beta · build 50</code>　 <code>Android 10+</code>　 <code>ARM64</code>　 <code>No root required</code>　 <code>Built entirely with AI</code></p>
<p align="center"><a href="README.md">Español</a>　·　<b>English</b>　·　<a href="docs/Guide.md">User guide</a>　·　<a href="https://github.com/CyberDi3go/PenguinShell/releases">Releases</a>　·　<a href="RELEASE.md">Verify the APK</a></p>

<p align="center">
  <a href="docs/guide/terminal.png"><img src="docs/guide/terminal.png" width="16%" alt="Penguin Shell terminal showing system information from fastfetch"></a>
  <a href="docs/guide/home.png"><img src="docs/guide/home.png" width="16%" alt="Mobile mode with floating Terminal, Debian and Settings icons alongside widgets"></a>
  <a href="docs/guide/xfce.png"><img src="docs/guide/xfce.png" width="62%" alt="PC mode showing the Xfce desktop, Debian menu and shortcuts to Thunar and Mousepad"></a>
</p>
<p align="center"><sub><b>Terminal</b> and <b>Mobile</b> with sample data · <b>PC mode</b> with a local Xfce session. Select any screenshot to enlarge it.</sub></p>

The “Shell” in Penguin Shell comes from its origins as a **terminal launcher** for Android. You could open an app just by typing its name. A fresh install still opens in Terminal, and you can switch to floating icons or a Linux desktop at any time.

## Switch between modes

| Current mode | How to switch |
| --- | --- |
| **Terminal** | Type `movil` for floating icons or `xfce` for PC mode, then press Enter. |
| **Mobile** · Floating icons | Tap the **Terminal** icon to enter commands or the **Debian swirl** to open PC mode. |
| **PC mode** · Xfce | Choose **Más → Volver al inicio** to return to Terminal or Mobile without closing the desktop. If the session is still running, use `xfce` or the swirl to resume it. |

**Choose your start screen.** Type `settings` in Terminal or tap the wrench in Mobile. Under **Ajustes → Inicio predeterminado**, select **Terminal**, **Móvil** or **Xfce**. The choice takes effect on the next launch. If Penguin Shell is your default Android launcher, pressing **Home** also opens the selected mode.

To switch between Terminal and Mobile without changing your preference, use **Abrir Móvil ahora** or **Ir a la terminal** in the same menu, depending on your current mode.

## Install the beta

1. You need **Android 10 or later**, **ARM64** and **3 GiB free** after installation to unpack Debian. If you have an earlier build, [read the upgrade guide](docs/Guide.md#backups-and-updates) first.
2. The **2.0.2 Beta** installer is `Penguin-Shell-2.0.2-beta-arm64.apk`. [Check the signature and SHA-256](RELEASE.md). If you have 2.0.1 Beta installed, open the APK and choose **Update**. If Android rejects the update, keep your current installation and check the certificate. You can also [build the app locally](BUILD.md).
3. Open Penguin Shell to try it with your current Android launcher still in place. To make Penguin Shell your home app, type `setdefault` in Terminal and confirm in Android.
4. To use Debian, type `linux` for Bash or `xfce` for PC mode. The APK includes **Debian 13**. On first use, keep the app open during offline setup and create a local account with a password.

> The app interface is in Spanish. The [English guide](docs/Guide.md) keeps the button labels as they appear on screen.

## Terminal · Launch apps by name

Type `apps` to list installed apps, then try `open Calculator` if your calculator is listed under that name. Swipe right to accept a suggestion or swipe up on the input line to recall the previous command. Run `fastfetch` to see the system summary shown in the first screenshot.

The launcher has its own commands. If you enter Bash with `linux`, type `exit` to return to Penguin Shell before using `movil` or `xfce`. Bash and the desktop share your Debian home directory.

[Terminal gestures](docs/Guide.md#terminal-gestures) · [Command directory](docs/Guide.md#command-directory)

## Mobile · Floating icons

Start your swipe in an empty space between icons on the home screen.

| Swipe | Opens |
| --- | --- |
| ↓ Down | Android notification shade |
| ← Left or → right | Quick app search |
| ↑ Up | App drawer |

If your device blocks the launcher from opening the notification shade, swipe down from the top edge of the screen.

Tap an icon to open the app or drag it to move it. With a physical keyboard, **Ctrl + Shift + M** switches between Mobile and Terminal when the launcher prompt is available.

<p align="center">
  <a href="docs/guide/drawer.png"><img src="docs/guide/drawer.png" width="30%" alt="App drawer with 98 sample entries"></a>
  <a href="docs/guide/search.png"><img src="docs/guide/search.png" width="30%" alt="Quick search with favorites"></a>
</p>
<p align="center"><sub>App drawer　 ·　 Quick search</sub></p>

Turn on **Ajustes → Móvil → Movimiento → Gravedad**. Grab an icon just above its center and flick it sideways. Try again from below to reverse the spin. Icons keep their angle when they stop, while widgets stay upright. Set the phone down to let the pile settle. The drawer filters small sensor fluctuations but responds when you slowly tilt the phone.

<table>
<tr>
<td width="24%" align="center"><a href="docs/guide/actions.png"><img src="docs/guide/actions.png" alt="Long-press menu for a sample app" width="100%"></a></td>
<td width="52%" valign="middle">
<b>Make it yours</b><br><br>
Hold an app to add it to favorites, hide it or open its details. Adjust gravity, haptics, shake sensitivity and wallpaper blur.<br><br>
<b>Where is the memory going?</b><br><br>
View launcher CPU and memory figures separately from system totals. Pick readings to display as widgets and adjust movement when battery saver is on.<br><br>
<a href="docs/Guide.md#widgets-and-performance">Set up widgets and read the monitor</a>
</td>
<td width="24%" align="center"><a href="docs/guide/monitor.png"><img src="docs/guide/monitor.png" alt="Sample CPU and memory readings for the phone and launcher" width="100%"></a></td>
</tr>
</table>

## PC mode · Debian 13 with Xfce

Slide one finger to move the pointer and tap with two fingers to right-click. You can also connect a keyboard and mouse.

- **Open an Android document in Debian.** In **Ajustes → Archivos**, tap **Importar desde Android**. Open the document in Thunar. When you’re done, return to **Archivos** and choose **Guardar en Android**. [Move files](docs/Guide.md#move-a-file-between-android-and-debian).
- **Work with windows.** Tap the pencil icon on the panel to write in Mousepad. Hold **Más** to search for Android apps, then use Recents to return to the desktop. [Desktop controls](docs/Guide.md#desktop-controls).
- **Keep projects together.** Open Penguin Proyectos in Xfce to organize documents, resources and deliverables. Penguin Archivos can compare text, save versions and find duplicate files by SHA-256. [Projects and versions](docs/Guide.md#projects-and-versions).

Debian runs through PRoot and shares the Android kernel. Xfce uses software rendering. This beta has no direct GPU acceleration, audio bridge or separate systemd boot. Save your documents before closing a session. Sensor behavior and power consumption still need tests on physical devices.

## User guide

[Full manual](docs/Guide.md) · [Terminal](docs/Guide.md#terminal-gestures) · [Mobile](docs/Guide.md#mobile-home) · [PC mode](docs/Guide.md#desktop-controls) · [Install programs](docs/Guide.md#install-debian-applications) · [Backups](docs/Guide.md#backups-and-updates) · [Tests and verification](RELEASE.md)

## Build from source

The **Full** variant includes Debian 13. To build it, prepare the Debian image and package list, then compile the Android app locally with JDK 21 and Android SDK 36. The [build guide](BUILD.md) covers both extracting the assets from a verified APK and creating them from scratch.

[Release notes](docs/Release-2.0.2-beta.md) · [Changelog](CHANGELOG.md) · [Security and privacy](SECURITY.md) · [Debian sources](packaging/SOURCES.md)

For development, see the [code map](docs/Arquitectura.md) and [performance tests](docs/Rendimiento.md), both in Spanish.

## License

Copyright (C) 2026 PenguinShell contributors.

[GNU GPL v3.0 or later](LICENSE) · [Third-party notices](THIRD_PARTY_NOTICES.md)
