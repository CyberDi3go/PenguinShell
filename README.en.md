<h1 align="center">🐧 Penguin Shell</h1>
<p align="center"><b>An Android home screen, a terminal and a Linux desktop in one app.</b></p>
<p align="center"><code>2.0.0 Beta</code>　 <code>Android 10+</code>　 <code>ARM64</code>　 <code>No root required</code></p>
<p align="center"><a href="README.md">Español</a>　·　<b>English</b>　·　<a href="docs/Guide.md">User guide</a>　·　<a href="https://github.com/CyberDi3go/PenguinShell/releases">Releases</a>　·　<a href="RELEASE.md">Verify the APK</a></p>

> **Before building** · This guide covers the first public beta of Penguin Shell 2.0.0. The app source on this branch is still version 1.x. To try the beta, use the APK listed under [Verification](RELEASE.md).

<p align="center">
  <a href="docs/guide/home.png"><img src="docs/guide/home.png" width="20%" alt="Floating Android icons with battery, music and performance widgets"></a>
  <a href="docs/guide/xfce.png"><img src="docs/guide/xfce.png" width="77%" alt="Debian desktop with the Xfce panel and shortcuts to the terminal, file manager and editor"></a>
</p>
<p align="center"><sub>Home uses sample data. Xfce is shown in an earlier emulator session. Select any screenshot to open it at full size.</sub></p>

Tap an app, type `linux` to open Bash or run `xfce` for a windowed desktop. **The APK includes Debian 13**, so you can set it up offline. The console and the desktop share a home directory. Start a file in Nano, open it in Mousepad and export it to Android.

## Choose a starting point

| Mode | How to open it | Try this |
| --- | --- | --- |
| **Mobile** | `movil` | Flick an icon off-center to spin it. Swipe up from empty space for the drawer or down to search. |
| **Terminal** | Open Penguin Shell or tap the terminal icon | Run `fastfetch` for a system overview. Enter Debian with `linux` and return to the launcher with `exit`. |
| **Desktop** | `xfce` | Slide one finger to move the pointer. Tap with two fingers to right-click. A keyboard and mouse work too. |

<p align="center">
  <a href="docs/guide/drawer.png"><img src="docs/guide/drawer.png" width="25%" alt="App drawer with 98 sample entries"></a>　
  <a href="docs/guide/terminal.png"><img src="docs/guide/terminal.png" width="25%" alt="Terminal showing fastfetch with sample device data"></a>　
  <a href="docs/guide/search.png"><img src="docs/guide/search.png" width="25%" alt="Quick search with favorites"></a>
</p>
<p align="center"><sub>App drawer　 ·　 Terminal　 ·　 Quick search</sub></p>

## Install the beta

1. You need **Android 10 or later**, **ARM64** and **3 GiB free** after installation to unpack Debian. If you have an earlier build, [read the upgrade guide](docs/Guide.md#backups-and-updates) first.
2. Look for **2.0.0 Beta** under [Releases](https://github.com/CyberDi3go/PenguinShell/releases). The installer is `Penguin-Shell-2.0.0-beta-arm64.apk`. If only source archives appear, wait for the beta APK. [Check the signature and SHA-256](RELEASE.md).
3. Open the app while keeping your current launcher. Run `xfce`, leave the app open during extraction and create a local account with a new password.
4. Type `settings` and choose a mode under **Inicio predeterminado**. Run `setdefault` to open Android's home app picker. Type `home` to choose another launcher later.

> The app interface is in Spanish. The [English guide](docs/Guide.md) keeps the button labels as they appear on screen.

## Try gravity and icon spin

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

## From phone to desktop

- **Open an Android document in Debian.** Run `panel archivos`, import the file through the Android picker and open it with `xfce archivos`. Export it from the panel to send it back. [Move files](docs/Guide.md#move-a-file-between-android-and-debian).
- **Work with windows.** Start writing with `xfce editor`. Hold **Más** to search for Android apps, then use Recents to return to the desktop. [Desktop controls](docs/Guide.md#desktop-controls).
- **Keep projects together.** Open Penguin Proyectos in Xfce to organize documents, resources and deliverables. Penguin Archivos can compare text, save versions and find duplicate files by SHA-256. [Projects and versions](docs/Guide.md#projects-and-versions).

Debian runs through PRoot and shares the Android kernel. Xfce uses software rendering. This beta has no direct GPU acceleration, audio bridge or separate systemd boot. Save your documents before closing a session. Sensor behavior and power consumption still need tests on physical devices.

## User guide

[Full manual](docs/Guide.md) · [Gestures](docs/Guide.md#terminal-gestures) · [Commands](docs/Guide.md#command-directory) · [Install programs](docs/Guide.md#install-debian-applications) · [Backups](docs/Guide.md#backups-and-updates) · [Tests and verification](RELEASE.md)
