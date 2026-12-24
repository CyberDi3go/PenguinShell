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
  <img src="docs/readme/cajon.webp" width="32%" alt="The app drawer scrolls under the finger and the balls move out of the way">
  <img src="docs/readme/formas.webp" width="32%" alt="Icons go from floating to a grid and then to a ring">
</p>
<p align="center"><sub>Gravity · App drawer · Float, Grid and Orbit</sub></p>

Every icon is a rubber ball with weight and inertia, in its original colors. Corner it against an edge and it softly flattens under your finger. Your Android wallpaper shows behind them.

You choose how they move: **Flotar** (float), **Gravedad** (gravity) to make them roll as you tilt the phone, **Orden** (a grid) or **Órbita** (slowly turning rings). Icons have depth, bounce softly and are joined by connections you can change. If you prefer more of a show, you can turn on spin and lights. If you want them to stay still, turn physics off in the settings.

- **All your apps** float in a single space, in alphabetical order. Scroll it with your finger or jump with the letters on the edge. If you prefer, switch to a grid with names.
- **Up to 50 favorites** on the home screen. You can also gather several apps in a group.
- **Round widgets** with battery, memory, processor, clock and music controls. They always stay upright so you can read them.

| Gesture on an empty spot | What it does |
| --- | --- |
| Double tap | The icons come down to your thumb. Again, and they go back |
| Hold | A magnet gathers the icons. Let go and they drift apart |
| Swipe up | All apps. The drawer follows your finger |
| Swipe sideways | Quick search |
| Swipe down | Android notifications |

You can change what each swipe, the double tap and the long press do. For example, turn on the flashlight, open the terminal or move to the next profile. Hold an app to see its options and shortcuts.

**Máxima fluidez** (maximum smoothness) raises motion to 120 FPS on compatible screens. In battery saver, you can slow it down or stop it.

<p align="center"><img src="docs/readme/movil.webp" width="100%" alt="Home with favorites, groups and widgets, app drawer, an app menu and search showing the details of a network"></p>
<p align="center"><sub>Home · All apps · App options · Answers in search</sub></p>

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

This is where the “Shell” in the name comes from. Type an app's name and it opens. Type a Linux command and Debian runs it. Suggestions appear as you type, and a swipe to the right accepts them.

<p align="center"><img src="docs/readme/terminal.webp" width="92%" alt="Linux commands in Debian 13, calculator, tasks, a QR code and the list of launcher commands"></p>
<p align="center"><sub>Real Linux · Everyday tools · Built-in help</sub></p>

**Linux programs are Debian's own**, not imitations. `git`, `python3`, `nano` and `top` are already inside. If one is missing, such as `htop`, `btop` or `fastfetch`, the terminal tells you which package has it and offers to install it.

For what Linux cannot do, there are the launcher commands:

| For… | Commands |
| --- | --- |
| Apps | `lsapps` `open` `fav` `tag` `hide` `shortcuts` |
| The phone | `wifi` `bluetooth` `volume` `torch` `battery` `call` |
| Everyday tasks | `notes` `todo` `timer` `calc` `qr` `clip` |
| The screen | `buscar` finds text in the output and `copiar` copies the last result |
| Servers and network | `servidores` `ordenes` `red` |
| Debian | `linux` for Bash and `xfce` for the desktop |

`help` lists them all and `man` explains each one. Several, such as `lsapps`, `open` and `battery`, also work inside Debian and in your scripts.

[Gestures](docs/Guide.md#terminal-gestures) · [All commands](docs/Guide.md#command-directory)

### Your servers in your pocket

<p align="center"><img src="docs/readme/servidores.webp" width="92%" alt="Server list showing which ones answer, favorite commands and network tools"></p>
<p align="center"><sub>Servers · Favorite commands · Network tools</sub></p>

Type `srv` to see which servers answer. One tap connects over SSH, opens their logs, copies files or wakes them over the network. If a server is called `web`, you can also type `srv web`.

- **`srv web resumen`** shows its memory, disk, failed services and pending updates.
- **`ordenes`** keeps the commands you repeat most. They are typed on the line for you to check, or sent to a server.
- **`red example.com`** checks the name, ping, website and certificate in one go. It uses the Debian programs and shows the command it runs.

Penguin Shell does not store passwords. Your SSH key stays in Debian.

## PC mode: Debian 13 with Xfce

<p align="center"><img src="docs/readme/xfce.webp" width="100%" alt="Xfce desktop with the file manager and a Debian 13 terminal"></p>

A desktop with windows, a file manager, an editor and a terminal. Connect a keyboard, a mouse or a monitor to use it like a computer.

- **Control it with your fingers.** One moves the pointer and two right-click. Three switch between the three workspaces or show every window. The S Pen works too.
- **Arrange windows in one tap.** Place one in half the screen or in a corner, tile them all or open four terminals at once.
- **See what you type.** When the Android keyboard appears, the window moves up or shrinks so it stays visible.
- **Copy and paste** between Android and Debian. **Mis textos** (My texts) keeps the commands you repeat most, and they never run on their own.
- **Manage servers.** `xfce administrar` opens a menu to connect over SSH and install tools in groups: networking, remote desktop, Ansible and more.
- **Plug in what you have.** A keyboard, mouse, screen or controller works as soon as it is connected to Android. Almost any controller will do: DualSense, DualShock, Xbox and others. It reaches the programs that use it and, when there are none, it moves the pointer.
- **Install programs** with `apt` from the Debian repositories. Firefox is already installed and sound just works.
- **Move files** between Android and Debian in **Ajustes → Linux → Archivos** (Settings → Linux → Files). SHA-256 lets you check that the copy is identical.
- **Organize your work** with Penguin Proyectos and Penguin Archivos. They save versions, compare text and find duplicates.
- **Come back any time.** The desktop stays open while you use the phone.

### Everything within reach on the phone

<p align="center"><img src="docs/readme/pc.webp" width="100%" alt="The desktop in portrait with its floating bar and three pages of the More menu: Session, Windows and Screen"></p>
<p align="center"><sub>Portrait desktop · Más (More) → Session · Windows · Screen</sub></p>

A small floating bar opens the keyboard and the **Más** (More) menu. From there you take screenshots, zoom in with the magnifier and adjust the pointer. You also choose between saving battery and asking for up to your screen's refresh rate. How smooth it gets depends on the phone and the program.

<p align="center">
  <img src="docs/readme/xfce-mosaico.webp" width="49%" alt="Four tiled terminals with Git, Nano, Python and a file listing">
  <img src="docs/readme/xfce-claro.webp" width="49%" alt="The light style with the Dunes wallpaper, the file manager, the editor and the terminal">
</p>
<p align="center">
  <img src="docs/readme/xfce-admin.webp" width="49%" alt="Menu to install administration tools in groups">
  <img src="docs/readme/xfce-proyectos.webp" width="49%" alt="Penguin Proyectos with work folders">
</p>
<p align="center"><sub>Four terminals · Light style · Administration tools · Penguin Proyectos</sub></p>

[More about PC mode](docs/Guide.md#desktop-controls)

## Make it yours

<p align="center"><img src="docs/readme/ajustes.webp" width="100%" alt="Settings by section, ready-made styles, configurable gestures and scheduled profiles"></p>
<p align="center"><sub>Settings · Ready-made styles · Gestures · Scheduled profiles</sub></p>

- **Ready-made styles.** Eight combinations that change the theme, color, transparency and background in one tap. You can undo them.
- **Backgrounds.** Your Android wallpaper, your own photo, black or one of the included landscapes: Mist, Dunes, Orbit and Aurora.
- **Color.** Pick a swatch, your own hue or, from Android 12, the color of your wallpaper.
- **Icons.** With their original artwork, simplified or in a single color. You can also use an icon pack you have installed.
- **Terminal.** 38 themes, an editor to make your own and an old monitor effect.
- **Profiles.** Save up to eight, such as Work and Home. Switch with a gesture or let them change on their own by day and time.
- **A copy of your settings.** Export them to a file and bring them back later. You see what will change before applying it. The file is not encrypted.

Settings are searchable and each section sums up what you have chosen.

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

This is a beta. 3D on the desktop uses the graphics chip of the phone experimentally, and Debian does not start services with systemd. There is no microphone, and Firefox runs without its inner sandbox. The app is in Spanish. Save your documents before closing a session.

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
