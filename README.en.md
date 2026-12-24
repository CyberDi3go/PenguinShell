<p align="center"><img src="docs/readme/hero-en.webp" width="100%" alt="Penguin Shell: Debian desktop with Xfce, launcher terminal and icons with gravity"></p>

<p align="center"><code>Android 10+</code> <code>ARM64</code> <code>No root</code> <code>No ads</code> <code>Free software</code> <code>Beta</code></p>

<p align="center"><a href="README.md">Español</a> · <b>English</b></p>

<p align="center"><b><a href="https://github.com/CyberDi3go/PenguinShell/releases">Download</a></b> · <a href="#install">Install</a> · <a href="docs/Guide.md">Full guide</a> · <a href="CHANGELOG.md">Changelog</a> · <a href="SECURITY.md">Security</a></p>

**Penguin Shell replaces your Android home screen with three ways to use your phone.** Touch icons that float and collide, type commands in a terminal, or open a computer desktop. It carries a complete Debian 13, with `apt`, that runs without root and installs offline.

It is built entirely with AI and it is free software.

## Three modes

| Mode | What it is | How to open it |
| --- | --- | --- |
| **[Mobile](#mobile-icons-with-physics)** | Round icons and widgets that float, roll and bounce | Type `movil` |
| **[Terminal](#terminal-your-phone-from-the-keyboard)** | Open apps by name and control the phone with commands | Tap the **Terminal** icon |
| **[PC](#pc-mode-debian-13-with-xfce)** | Xfce desktop on Debian 13 | Type `xfce` or tap the swirl |

Choose which one the Home button opens in **Ajustes → Inicio predeterminado** (Settings → Default home). Switching modes leaves everything open in the others.

## Mobile: icons with physics

<p align="center">
  <img src="docs/readme/gravedad.webp" width="32%" alt="Icons fall, roll and pile up as the phone turns">
  <img src="docs/readme/iman.webp" width="32%" alt="A magnet gathers the icons and letting go scatters them">
  <img src="docs/readme/formas.webp" width="32%" alt="Icons go from floating to a grid and then to a ring">
</p>
<p align="center"><sub>Gravity · Icon magnet · Float, Grid and Orbit</sub></p>

Every icon is a rubber ball with weight and inertia, in its original colors. Corner it against an edge and it softly flattens under your finger. If you prefer more of a show, you can turn on bounces, ripples, lights and sound.

You choose how they move: **Flotar** (float), **Gravedad** (gravity) to make them roll as you tilt the phone, **Orden** (a grid) or **Órbita** (slowly turning rings).

| Gesture on an empty spot | What it does |
| --- | --- |
| Hold | A magnet gathers them. Let go and they drift apart |
| Swipe up | All apps |
| Swipe sideways | Quick search |
| Swipe down | Android notifications |

You can change what each swipe, the double tap and the long press do. For example, open the terminal, the Debian desktop or the next profile. Hold an app to see its options.

Widgets are balls too: clock, battery, CPU, memory and music controls. They always stay upright so you can read them. **Máxima fluidez** (maximum smoothness) raises motion to 120 FPS on compatible screens. In battery saver, you can lower the frame rate or stop the motion.

<p align="center"><img src="docs/readme/movil.webp" width="100%" alt="Home with widgets, app drawer, search showing the details of a network, and an app menu"></p>
<p align="center"><sub>Home · All apps · Answers in search · App options</sub></p>

### A search that also answers

It finds apps even if you get a letter wrong. It also settles work questions on the spot, offline. Tap an answer to copy it.

| Type | You get |
| --- | --- |
| `192.168.10.77/26` | Network, hosts, first and last address, and masks. IPv6 too |
| `12 GiB / 100 Mbps` | How long the copy will take |
| `port 443` `http 502` `exit 137` | What each number means |
| `chmod 750` `0xFF` `unix 1700000000` | Permissions, number bases and dates |
| `15% of 350` | The result |
| `wifi` `vpn` `adb` | That Android settings screen |

## Terminal: your phone from the keyboard

This is where the “Shell” in the name comes from. Type an app's name and it opens. Suggestions appear as you type, and a swipe to the right accepts them.

<p align="center"><img src="docs/readme/terminal.webp" width="92%" alt="Terminal with the command list, calculator, calendar, tasks, a QR code and text art"></p>

| For… | Commands |
| --- | --- |
| Apps | `lsapps` `open` `fav` `tag` `hide` `shortcuts` |
| The phone | `wifi` `bluetooth` `volume` `torch` `call` `search` |
| Checking the system | `btop` `htop` `fastfetch` `battery` `df` `free` `doctor` |
| Everyday tasks | `notes` `todo` `timer` `calc` `cal` `qr` `clip` |
| Servers and network | `servidores` `ordenes` `red` |
| Debian | `linux` for Bash and `xfce` for the desktop |

`help` lists every command and `man` explains each one. `linux` takes you into Debian's Bash. `exit` brings you back to the launcher.

[Gestures](docs/Guide.md#terminal-gestures) · [All commands](docs/Guide.md#command-directory)

### Your servers in your pocket

<p align="center"><img src="docs/readme/servidores.webp" width="92%" alt="Server list showing which ones answer, favorite commands and a network calculation"></p>
<p align="center"><sub>Servers · Favorite commands · Network tools</sub></p>

Type `srv` to see which servers answer. One tap connects over SSH, opens their logs, copies files or wakes them over the network. If a server is called `web`, you can also type `srv web`.

- **`srv web resumen`** shows its memory, disk, failed services and pending updates.
- **`ordenes`** keeps the commands you repeat most. They are typed on the line for you to check, or sent to a server.
- **`red example.com`** checks the name, ping, website and certificate in one go. It uses the Debian programs and shows the command it runs.

Penguin Shell does not store passwords. Your SSH key stays in Debian.

## PC mode: Debian 13 with Xfce

<p align="center"><img src="docs/readme/xfce.webp" width="100%" alt="Xfce desktop with the file manager, a Debian 13 terminal and the administration menu"></p>

A desktop with windows, a file manager, an editor and a terminal. Connect a keyboard, a mouse or a monitor to use it like a computer.

- **Control it with your fingers.** One moves the pointer and two right-click. Three switch between the three workspaces or show every window. The S Pen works too.
- **Copy and paste** text between Android and Debian.
- **Manage servers.** `xfce administrar` opens a menu to connect over SSH and install tools in groups: networking, remote desktop, Ansible and more.
- **Turn on sound** if you need it, with `xfce sonido`.
- **Play with your controller.** Almost any model that connects to Android works: DualSense, DualShock, Xbox and others. `xfce juegos` installs emulators, classics and free games from Debian. Outside a game, the controller moves the pointer.
- **Install programs** with `apt` from the Debian repositories.
- **Move files** between Android and Debian in **Ajustes → Linux → Archivos** (Settings → Linux → Files). SHA-256 lets you check that the copy is identical.
- **Organize your work** with Penguin Proyectos and Penguin Archivos. They save versions, compare text and find duplicates.
- **Come back any time.** The desktop stays open while you use the phone.

<p align="center">
  <img src="docs/readme/xfce-admin.webp" width="49%" alt="Menu to install administration tools in groups">
  <img src="docs/readme/xfce-proyectos.webp" width="49%" alt="Penguin Proyectos with work folders">
</p>

## Make it yours

<p align="center"><img src="docs/readme/ajustes.webp" width="100%" alt="Settings by section, configurable gestures, terminal themes and profiles"></p>
<p align="center"><sub>Settings · Gestures · Themes · Profiles</sub></p>

- **Icons.** With their original artwork, simplified or in a single color. You can also use an icon pack you have installed.
- **Color.** Pick a swatch, your own hue or, from Android 12, the color of your wallpaper.
- **Backgrounds.** Mist, Dunes, Orbit, Aurora, your own photo or black.
- **Terminal.** 38 themes, an editor to make your own and an old monitor effect.
- **Profiles.** Save up to eight, such as Work and Home, and switch between them with a gesture.
- **A copy of your settings.** Export them to a file and bring them back later. You see what will change before applying it. The file is not encrypted.

Settings are searchable and each section shows what you have chosen. If you don't like a profile change, you can undo it.

## Install

**You need** Android 10 or later, an ARM64 device and 3 GiB free after installing.

1. Download the APK from [Releases](https://github.com/CyberDi3go/PenguinShell/releases) and [check its signature](RELEASE.md).
2. Open it to install. You can try it without changing your current launcher.
3. To make it your home screen, type `setdefault` and confirm in Android.
4. To set up Debian, type `linux` or `xfce`. The first time takes a while. Keep the app open and create a user with a password.

> **Already have an earlier version?** 2.1.0 installs as a separate app, next to versions 1.x and 2.0.x, with its own settings and its own Debian. Move your files before uninstalling the old one. Later versions will install on top of 2.1.0. [How to switch](docs/Guide.md#backups-and-updates).

**To go back to your usual launcher**, type `home` or hold three fingers on the terminal.

## Privacy

- No ads, no accounts and no trackers.
- It does not ask for your contacts, microphone, location or files.
- What you search for in the launcher stays on the phone.
- The Internet permission is for Debian and for the network and server checks you ask for. You can block new Debian connections with `linux red off`.

Debian runs inside the app with the same permissions. Install only programs you trust. [More on security](SECURITY.md) (in Spanish).

## What it does not do yet

This is a beta. The desktop has no graphics acceleration and Debian does not start services with systemd. Sound needs a separate install and there is no microphone. The app is in Spanish. Save your documents before closing a session.

## Look inside

| Document | Contents |
| --- | --- |
| [Build](BUILD.md) | Prepare Debian and build the APK |
| [Architecture](docs/Arquitectura.md) | Code map |
| [Performance](docs/Rendimiento.md) | Tests and measurements |
| [Verification](RELEASE.md) | Signature and SHA-256 of each APK |
| [Debian sources](packaging/SOURCES.md) | Included packages and where they come from |

Most of these documents are in Spanish.

## License

[GNU GPL 3.0 or later](LICENSE) · [Third-party notices](THIRD_PARTY_NOTICES.md)

<sub>The images come from the real Penguin Shell interface and its Debian, with sample apps and data. They are generated on a computer, not on a phone. The sample app icons are [Material Icons](https://github.com/google/material-design-icons) (Apache 2.0).</sub>
