<h1 align="center">🐧 Penguin Shell</h1>
<p align="center"><b>An Android launcher built entirely with AI. Floating icons and a Debian 13 desktop with Xfce.</b></p>
<p align="center"><code>2.0.0 Beta</code>　 <code>Android 10+</code>　 <code>ARM64</code>　 <code>No root required</code></p>
<p align="center"><a href="README.md">Español</a>　·　<b>English</b>　·　<a href="docs/Guide.md">User guide</a>　·　<a href="https://github.com/CyberDi3go/PenguinShell/releases">Releases</a>　·　<a href="RELEASE.md">Verify the APK</a></p>

<p align="center">
  <a href="docs/guide/home.png"><img src="docs/guide/home.png" width="20%" alt="Floating Android icons with battery, music and performance widgets"></a>
  <a href="docs/guide/xfce.png"><img src="docs/guide/xfce.png" width="77%" alt="Xfce desktop with the Debian swirl on the menu and shortcuts to Thunar and Mousepad"></a>
</p>
<p align="center"><sub>Home uses sample data. The local Xfce session shows a customized panel. Select a screenshot to enlarge it.</sub></p>

With gravity enabled, tilt your phone to move the icons. Tap the **Debian swirl** to switch from your Android home screen to a windowed desktop. The APK includes **Debian 13** and supports offline setup.

## From your home screen to Xfce

| Screen | How to open it | Try this |
| --- | --- | --- |
| **Mobile** | Go to **Ajustes → Inicio predeterminado** and tap **Abrir Móvil ahora**. | Swipe up on an empty area to see all apps or down to search. |
| **Desktop** | Tap the swirl on the home screen or choose **Ajustes → Linux → Abrir Xfce**. | Slide one finger to move the pointer and tap with two fingers to right-click. You can also connect a keyboard and mouse. |

<p align="center">
  <a href="docs/guide/drawer.png"><img src="docs/guide/drawer.png" width="30%" alt="App drawer with 98 sample entries"></a>
  <a href="docs/guide/search.png"><img src="docs/guide/search.png" width="30%" alt="Quick search with favorites"></a>
</p>
<p align="center"><sub>App drawer　 ·　 Quick search</sub></p>

## Install the beta

1. You need **Android 10 or later**, **ARM64** and **3 GiB free** after installation to unpack Debian. If you have an earlier build, [read the upgrade guide](docs/Guide.md#backups-and-updates) first.
2. Look for **2.0.0 Beta** under [Releases](https://github.com/CyberDi3go/PenguinShell/releases). The installer is `Penguin-Shell-2.0.0-beta-arm64.apk`. If only source archives are available, [build the app locally](BUILD.md). [Check the signature and SHA-256](RELEASE.md).
3. Open Penguin Shell and hold two fingers on the first screen to open **Ajustes**. Tap **Linux → Abrir Xfce**. Keep the app open while Debian is set up and create a local account with a password.
4. Choose **Móvil** or **Xfce** under **Ajustes → Inicio predeterminado**. To launch Penguin Shell when you press Home, select it as the default home app in Android settings.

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

- **Open an Android document in Debian.** In **Ajustes → Archivos**, tap **Importar desde Android**. Open the document in Thunar. When you’re done, return to **Archivos** and choose **Guardar en Android**. [Move files](docs/Guide.md#move-a-file-between-android-and-debian).
- **Work with windows.** Tap the pencil icon on the panel to write in Mousepad. Hold **Más** to search for Android apps, then use Recents to return to the desktop. [Desktop controls](docs/Guide.md#desktop-controls).
- **Keep projects together.** Open Penguin Proyectos in Xfce to organize documents, resources and deliverables. Penguin Archivos can compare text, save versions and find duplicate files by SHA-256. [Projects and versions](docs/Guide.md#projects-and-versions).

Debian runs through PRoot and shares the Android kernel. Xfce uses software rendering. This beta has no direct GPU acceleration, audio bridge or separate systemd boot. Save your documents before closing a session. Sensor behavior and power consumption still need tests on physical devices.

## User guide

[Full manual](docs/Guide.md) · [Mobile home](docs/Guide.md#mobile-home) · [Desktop](docs/Guide.md#desktop-controls) · [Install programs](docs/Guide.md#install-debian-applications) · [Backups](docs/Guide.md#backups-and-updates) · [Tests and verification](RELEASE.md)

## Build from source

The **Full** variant includes Debian 13. To build it, prepare the Debian image and package list, then compile the Android app locally with JDK 21 and Android SDK 36. The [build guide](BUILD.md) covers both extracting the assets from a verified APK and creating them from scratch.

[Release notes](docs/Release-2.0.0-beta.md) · [Changelog](CHANGELOG.md) · [Security and privacy](SECURITY.md) · [Debian sources](packaging/SOURCES.md)

## License

Copyright (C) 2026 PenguinShell contributors.

[GNU GPL v3.0 or later](LICENSE) · [Third-party notices](THIRD_PARTY_NOTICES.md)
