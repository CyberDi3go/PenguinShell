# Penguin Shell · User guide

[Overview](../README.en.md) · [Guía en español](Guia.md) · [Verify the beta](../RELEASE.md)

The app interface is in Spanish. This guide keeps button names as shown on screen. Android screenshots use sample data. The Xfce screenshot shows a local session with a customized panel.

[Setup](#first-launch)　·　[Home](#mobile-home)　·　[Widgets](#widgets-and-performance)　·　[Terminal](#terminal-gestures)　·　[Commands](#command-directory)　·　[Xfce](#desktop-controls)　·　[Files](#move-a-file-between-android-and-debian)　·　[Backups](#backups-and-updates)

## First launch

1. Check the full APK against the [file size, SHA-256 and signing certificate](../RELEASE.md). Install it on an ARM64 Android 10 or later device. Open it like any app before choosing a default home. Existing users should [check their build first](#backups-and-updates).
2. At the Penguin Shell prompt type a command from the table and press Enter. Leave **3 GiB free** after installation for Debian. Keep the app open during its first offline extraction. Choose a local username and a new password.
3. Type `settings`. In **Inicio predeterminado**, choose **Terminal**, **Móvil** or **Xfce**. Use `setdefault` to open Android's home app selection. Once you choose Penguin Shell, Home returns to the selected mode. Recents returns to the last screen. Save documents before closing a session.

| What you want | Type at the launcher prompt | How to return |
|---|---|---|
| Floating icons | `movil` (also `móvil`, `oled` or `interfaz movil`) | Tap Terminal |
| Debian shell | `linux` | Type `exit` in Bash |
| Xfce desktop | `xfce` or `debian-ui` | Más → Volver al inicio |
| Settings | `settings` | Listo |
| Notes, calculations or files | `panel` | Back |

> **Switch launchers** by typing `home` at the launcher prompt or holding three fingers on the terminal for 0.8 seconds. Keep your previous home app installed while testing.

## Mobile home

Type `movil` or choose **Ajustes → Inicio predeterminado → Abrir Móvil**. Ctrl + Shift + M switches between Home and Terminal when the prompt is available. The spiral opens Debian with Xfce. The wrench opens settings.

| Goal | Touch | Keyboard or mouse |
|---|---|---|
| See all apps | Swipe up from empty space | Ctrl + D |
| Open Android notifications | Swipe down from empty space on Home | — |
| Quick app search | Swipe left or right from empty space on Home | Ctrl + F |
| Bring the icons to your thumb | Double-tap empty space on Home | — |
| Move through the drawer | Swipe up or down, also on the icons | Wheel, Page Up and Page Down |
| Filter inside the drawer | Tap the bar at the bottom or swipe sideways from a gap | Ctrl + F |
| Open an app | Tap its icon | Arrows or Tab, then Enter |
| Manage an app | Hold until the ring closes | Shift + Enter, Menu or secondary click |
| Close the filter or the drawer | Pull down from the start of the drawer or use Back | Esc |

With a screen reader, the **Abrir notificaciones de Android** action on the home screen also opens the notification panel.

These are the default gestures. Holding an empty spot gathers the icons. In **Móvil → Gestos** you can give each swipe, a double tap and the long press another action: drawer, search, notifications, terminal, Debian desktop, settings, performance monitor, next profile, flashlight, bringing the icons to your thumb or nothing. The double tap brings them down by default, and another one sends them back. The long press also offers the icon magnet. From the terminal, try `set swipe-right terminal` or `set double-tap profile`.

Starting on an icon or widget drags it. In the drawer, drag it sideways. To search, start between icons and away from the screen edges to avoid triggering Android’s Back gesture. If your device blocks Penguin Shell from opening the notification shade, swipe down from the top edge of the screen.

Inside the drawer, swipe up or down to move through it. Pulling down from its start closes the filter first. Pull down again to return to favorites. The drawer follows your finger. Go back before letting go and it stays closed, or catch it halfway.

Menus, groups, search, panels and settings follow your finger too. Pull down from the top to close them. If you let go early, they spring back. After you remove a favorite, hide an app or delete a group, **Deshacer** (undo) stays on screen for a few seconds.

<p align="center">
  <a href="guide/search.png"><img src="guide/search.png" width="29%" alt="Quick search"></a>
  <a href="guide/actions.png"><img src="guide/actions.png" width="29%" alt="Sample app actions"></a>
  <a href="guide/monitor.png"><img src="guide/monitor.png" width="29%" alt="Monitor with example readings"></a>
</p>

Search suggests up to five local matches. Try initials, omit accents or use the arrow keys to select a result. In **Móvil → Gestos**, turn on the magnifier and nine-dot drawer buttons separately. The first launch loads favorites first. Temporary initials become icons as Android supplies artwork.

**Pin, hide or remove.** Hold an app to add it to up to 50 favorites, hide it, inspect its details or visit a supported store. **Desinstalar** opens Android's confirmation for removable apps. Cancel to keep the app. In **Ajustes → Aplicaciones**, sort by name, recency or frequency, use **Ordenar favoritas** to reorder pins and **Ocultas** to restore hidden apps.

**App shortcuts.** The same menu lists up to four shortcuts of the app, such as "Compose" for mail. Android only gives them to the default home app.

**Groups.** Choose **Poner en un grupo** in the menu of an app and type a name. Home gets one ball with its apps inside. Tap it to open them. Hold it or press **Editar** to change the name or the apps. These are the same groups as the `tag` command, with room for 12 on Home.

**Drawer.** All your apps float in one continuous space, in alphabetical order. Move it with a finger and it glides when you let go. The balls make way, bump into each other and return to their place. Drag one sideways to throw it, or hold an empty spot to gather the ones nearby. Slide along the **letters** at the right edge to reach an app. The search bar stays in view at the bottom, rises with the keyboard, which never covers an icon, and lists names that start with your text first. Above it you have up to five apps that you open often and are not on Home. The count stays on the phone (`set drawer-frequent off`). In **Ajustes → Móvil → Cajón** you can switch to a grid with app names and your groups on top. From the terminal, use `set drawer-style names` and `set letter-rail off`.

**Flashlight.** Pick **Linterna** as a gesture or search for it. It needs no permission and never opens the camera.

### Rubber icons

Corner an icon against an edge and it flattens under your finger. A whole row shares the squeeze until one icon slips out. It springs back softly when you let go. Taps and impacts can be felt when the short vibration in **General** is on. Hold an empty spot to gather the icons under your finger, where a soft light follows it, then let go and they drift apart.

In **Ajustes → Móvil → Movimiento**, choose **Flotar** (float), **Gravedad** (gravity), **Orden** (a grid, drop an icon on another to change the order) or **Órbita** (slowly turning rings). The same screen has the elasticity slider and **Máxima fluidez** for up to 120 FPS. **Efectos** holds the livelier style, with longer bounces and spin, the background tap, the light and the shadow. The shadow and the background tap, which pushes nearby icons away and lights up softly, are on by default.

**Físicas** (physics) turns all of it on or off at once. When off, the icons of Home and the drawer stay still and in order even if you shake or tilt the phone, and you can drag one on Home to a new place. Turning it back on brings everything back as you had it. It is on by default (`set icon-physics off`).

**Conexiones** links nearby icons, and links them to your finger while you use the magnet. Choose **Línea** (line), **Energía** (energy), **Goma** (rubber), **Puntos** (dots), **Constelación** (constellation) or **Ninguna** (none). Each one moves in its own preview. From the terminal, use `set link-style line|elastic|energy|dots|stars` and `set icon-links off`.

### Answers in quick search

Quick search works things out offline as you type. Tap an answer to copy it. Try `192.168.10.77/26`, `12 GiB / 100 Mbps`, `15% of 350`, `port 443`, `http 502`, `exit 137`, `chmod 750`, `0xFF` or `unix 1700000000`. Words such as `wifi`, `vpn` or `adb` also offer that Android settings screen.

### Try the new spin

Enable **Ajustes → Móvil → Movimiento → Gravedad**. Grab just above the center of an icon and flick it sideways. Repeat from below the center to reverse the spin. A glancing impact can spin other icons. As motion slows each icon keeps its last angle. Widgets stay upright. A second finger cancels the gesture.

Hold the phone still at an angle and let the pile settle. Small sensor fluctuations are filtered. Tilt the other way to start it moving again. Gravity follows the physical slope even with screen rotation locked. On a flat phone the sideways pull disappears. In **Flotar**, icons drift gently and a shake sends them flying. You can still throw icons without a sensor.

| Setting | What to try |
|---|---|
| Tamaño · Intensidad | Choose 28–80 dp and 60–140%. Drag the preview to test for four seconds without sensor input. |
| Estilo de los iconos | **Original** keeps the artwork and colors of each app, **Simple** isolates the symbol and **Un color** draws icons in your accent. Compatible icon packs that you have installed appear here too. Apps missing from a pack keep their own icon. |
| Luz en movimiento | A soft trail when you throw an icon, off by default. `set icon-light on` enables them. |
| Sensibilidad al agitar | Start at 100%. Try `set shake-sensitivity 70` when walking. Zero disables shakes while keeping throws and gravity. The maximum is 150%. Use `set shake-sensitivity default` to reset. |
| Vibración al chocar | Haptics on impact, stronger for harder hits and while you shake the phone. |
| **General** | Toggle status and navigation bars independently. Edge gestures can reveal them temporarily. The navigation setting covers Terminal too. |
| **General → Rotación automática** | Follow Android orientation where allowed. This setting controls the screen itself. |
| **Apariencia → Fondos** | **Android** is the default and shows the wallpaper of your phone. Change it from the gallery and it changes here too. The launcher never reads that image and needs no permission. You can also choose Foto, Terminal, Negro, Niebla, Dunas, Órbita or Aurora. To change background, accent, glass and terminal theme together, use **Apariencia → Estilos**. Aurora pauses in the drawer, when unfocused and in battery saver. |

**Foto** accepts a selected image up to 16 MiB. Adjust blur from 0 to 32 and darkness from 0 to 90%. The launcher keeps an optimized private copy without original metadata. **Eliminar copia** removes that copy. The gallery original stays in place.

## Widgets and performance

Open **Ajustes → Móvil → Widgets**. Enable the clock and date, battery and temperature, music transport, **CPU y RAM del móvil** or **CPU y RAM del launcher**. You can show both. Tapping keeps the size fixed. Drag or throw a widget like an icon. The music buttons control the active player. For up to two external widgets tap **Añadir widget de Android**, choose the provider and follow the system prompt. Home shows previews. Tap **Usar** in widget settings to interact with them.

Search settings for `cpu`, `ram` or `debug` to enable **Monitor de rendimiento**. Drag the overlay to a side and tap it to switch between compact and detailed views. It works across Penguin Shell screens.

| Label | Reading |
|---|---|
| Móvil | Used RAM equals total minus available RAM. Detailed view includes capacity. CPU covers all cores. **N/D** means Android restricts the counters. |
| Launcher | Process CPU uses 100% per busy core, so it can exceed 100%. RSS includes shared pages and overlaps with the Java heap. Debian processes are separate. |
| — | A reading is pending. CPU needs two samples. The graph holds 24 launcher CPU readings. |

The expanded and collapsed panel sample every 1.5 and 3 seconds, or 4 and 6 seconds in battery saver. Widgets share these readings. With the panel off, visible meters refresh every 4 seconds or 12 in battery saver after the first sample. Sampling pauses outside the app.

**Battery life.** In **Movimiento**, reduce active and drifting targets from 60/30 to 30/15 FPS under battery saver or pause movement entirely. Touch exploration and disabled animations keep icons still. Disable lighting, CRT and menu blur for less work. Close Xfce after saving if Linux programs are still busy.

## Terminal gestures

| On the launcher terminal | Effect |
|---|---|
| Tap the input line | Position the cursor |
| Tap the left background in portrait | Toggle keyboard |
| Tap the right background with text ready | Submit the command. A link opens its target and an active selection is dismissed first. |
| Swipe right / left | Complete as with Tab / erase the entire input line |
| Swipe up / down on input | Previous / next history entry |
| Hold input / hold output | Paste for review / copy the selected output line |
| Double-tap output | Jump to the end and follow new output |
| Pinch output | Resize type. Reset with `set font default` |
| Hold two fingers | Open settings and palette |
| Hold three fingers for 0.8 s or top right for 1.5 s | Open the home app chooser |

Select text with a mouse and press Ctrl + C to copy. Pasting several lines at the launcher prompt flattens line breaks. Review before pressing Enter. Interactive Debian programs handle input and pastes themselves.

### Find and customize settings

In `settings` press Ctrl + F and search for `letra tamaño`, `zip exportar` or `color prompt`. Order and accents are optional. Press Enter for a unique result or choose one. Tab moves focus. Back or Esc clears a query first. **Listo** closes settings.

- **Apariencia** holds the looks of every mode. **Estilos** has eight ready looks that apply with one tap and can be undone. **Fondos** has the backgrounds of the touch home and the terminal. **Colores** sets the accent (a swatch, your own hue or the Android 12+ system color), blur and panel transparency. **Iconos** sets size, style and icon pack. **Terminal** has the themes, prompt color and CRT monitor.
- **General** has animations, vibration, the Android bars, rotation and the performance monitor.
- **Terminal** has one tab each for text, typing and prompt. In **Prompt**, **Prompt corto** leaves room for text. Under **Escritura**, turning off **Sugerencias al escribir** leaves Tab available.
- **Apariencia → Terminal** has 38 presets and three personal slots. Pin a theme or use **Mis temas → Personalizar colores**, name the slot and tap **Guardar y aplicar**. The editor displays your actual colors. The `theme` command previews the stock samples for `studio-1` through `studio-3`.
- **Apariencia → Fondos** controls the terminal's darkness, photos and movement after a command. Try `theme amber-crt` and **Apariencia → Terminal → Monitor CRT → Líneas CRT**. Set intensity and speed independently. The scan pauses in battery saver and in the background. Visual settings and photos are separate from `config export`.
- **Perfiles y copia** saves up to eight named profiles with favorites, theme, icons, gestures and other options. **Usar** switches, **Deshacer** goes back, and the **Siguiente perfil** gesture cycles through them. The wallpaper photo and widgets are shared by all profiles. **Horario** assigns profiles to days and hours. The change happens on the hour or when you return to the launcher, never while the profile in use has unsaved changes.
- **Exportar** writes settings, look, aliases, hidden apps and profiles to one text file. **Importar** lists what will change, aliases included, before you tap **Aplicar**. A damaged file is rejected as a whole, and importing never reveals an app you had hidden. The file is unencrypted and includes your terminal user name. Photos, widgets, history and Debian documents are left out.
- **Restablecer** resets only the touch home or the whole launcher. Favorites, personal themes, profiles, aliases and hidden apps stay.

## Command directory

Start with `help`, `help gestos`, `help linux` or `man fav`. Try `lsapps cam` to filter, `fav add Maps` to pin an installed app or `shortcuts maps` to list shortcuts. In the Full edition the terminal is Debian: `ls`, `top`, `htop`, `date`, `fastfetch` and the rest are the real programs. The launcher only keeps the commands in the table below. If a program is missing, the terminal names its package and offers to install it. A name is looked up in the launcher commands, then in Linux and finally among Android apps. Force Android with `open name` or `@name` and Linux with `!pwd`.

| Area | Commands |
|---|---|
| Apps | `lsapps` `open` `fav` `tag` `hide` `unhide` `shortcuts` `uninstall` |
| Phone | `wifi` `bluetooth` `nfc` `volume` `brightness` `torch` `settings` `setdefault` `home` `call` `search` `browse` `share` `notif` `screenshot` |
| Device | `battery` `device` `doctor` |
| Productivity | `notes` `todo` `timer` `stopwatch` `calc` `clip` `qr` |
| Output and chance | `buscar` `copiar` `rand` `coin` `dice` |
| Shell | `set` `config` `theme` `font` `username` `hostname` `alias` `unalias` `history` `palette` `clear` `linux` `tab` |
| Servers | `servidores` `ordenes` `red` |
| Debian programs | `top` `htop` `btop` `fastfetch` `df` `free` `cal` `cmatrix` `cowsay` and any other |
| Help | `help` `man` `licenses` `crashlog` |

`lsapps`, `open`, `battery`, `device`, `torch`, `volume`, `brightness`, `wifi`, `bluetooth`, `search`, `browse` and `share` also work in Debian tabs and in your scripts, for example `sleep 5 && open maps`.

Android hides other apps' processes and the total processor use. `htop`, `btop` and `top` show your Debian programs, real memory figures and processor use, measured by how long each core rests. If your phone hides that too, it only counts what Penguin Shell and Debian use. The Play edition has no Linux and keeps the launcher's own versions of these commands.

**Search and copy.** `buscar error` or Ctrl + Shift + F searches the output. `copiar` copies everything the last command printed. When you scroll up, a button shows how many lines are below and takes you back. Commands that run for more than ten seconds show how long they took (`set duration off` hides it). `set cursor bar`, `underline` or `block` changes the cursor.

**Context matters.** At the launcher, `home`, `exit` and `android` open the home chooser. In Debian, `exit` leaves the current shell. Use `sudo -i` for administrator tasks inside PRoot. This grants no Android privileges. Tab completes commands and files in Bash. Press twice to list options. `set linux idle 10` sets the Linux terminal timeout in minutes, from 1 to 30.

### Servers and network

Type `srv` to open the panel (Full edition). Save a server with a name and an address such as `admin@192.168.1.10`. The panel shows which servers answer. Every action opens in its own tab.

| Command | Result |
|---|---|
| `srv web` | Open SSH to the server saved as `web` |
| `srv web resumen` | System, memory, disk, failed services and pending updates |
| `srv web registros` | Follow the logs |
| `srv web archivos` | Copy files with `sftp` |
| `srv web clave` | Create your key if needed and install it on the server |
| `srv web ejecutar df -h` | Run one command and show its output |
| `ordenes` | Open your favorite commands, for the phone or for a saved server |
| `red example.com` | Check name, ping, web and certificate at once |
| `red dns`, `red puertos`, `red cert`, `red web`, `red subred` | DNS, ports, certificates, HTTP and subnets, using the Debian programs. The exact command is shown in grey |

Saved names also work inside Debian with `ssh web`, `scp` or `git`. The app never stores passwords, and private keys stay in `~/.ssh` in Debian. Only check ports on machines you own or have permission to test. The terminal messages are in Spanish.

### Tools in one panel

Use `panel` or Ctrl + Shift + P. Ctrl + 1 through 5 choose a tab. When using Xfce, holding **Más** opens the app finder.

| Tab | What to do |
|---|---|
| Apps | Search Android apps and desktop destinations. Scroll the shortcut row horizontally. |
| Notas | Write a note or task, edit with the pencil and mark tasks done. Ctrl + F finds text and Ctrl + N returns to input. |
| Cálculo | Edit an example such as `12 GiB / 100 Mbps` to estimate transfer time. |
| Salida | Search recent output, select lines and copy. Ctrl + R refreshes. Review sensitive content first. The view looks back up to 500 lines. |
| Archivos | Browse, import, export and verify checksums. |

Open a specific tab with `panel notas`, `panel calculo`, `panel salida`, `panel archivos` or `panel verificar`.

## Desktop controls

<p align="center">
  <a href="guide/xfce.png"><img src="guide/xfce.png" width="92%" alt="Xfce panel with the Debian swirl on the menu in the top left corner"></a>
</p>

Type `xfce` at the launcher or select **Ajustes → Linux → Abrir Xfce**. Open programs from the **Debian** menu. The following commands run at the **Penguin Shell prompt**. The terminal inside Xfce runs Bash.

| After `xfce` | Destination |
|---|---|
| `archivos` · `documentos` · `descargas` · `escritorio` | Home, Documents, Downloads or Desktop in Thunar |
| `terminal` · `editor` · `fotos` · `pdf` | Terminal, Mousepad, image viewer or PDF options |
| `writer` · `calc` · `impress` · `draw` | Installed LibreOffice module |
| `buscar` · `ajustes` · `procesos` · `calculadora` | Finder, settings, task manager or calculator |
| `mosaico` · `terminales` | Tile the open windows, or open four terminals in a grid |
| `ssh` · `administrar` · `sonido` | Connect to a server, administration tools or volume |
| `status` · `stop` · `help` | Session status, confirmed shutdown or help |

**Panel táctil** starts in trackpad mode. Slide one finger to move the pointer, tap to click and tap with two fingers for a secondary click. To resize, park the pointer on a corner, hold still, drag and release. Alternatively double-tap and drag on the second tap. **Más → Ventanas → Cambiar tamaño** or Alt + F8 helps with thin borders. For direct taps choose **Más → Control → Toque directo**.

Scroll vertically or horizontally with two fingers. Pinch to zoom. Two fingers pan the magnified image. Use **Más → Pantalla → Ver todo** to reset.

Swipe three fingers left or right to change workspace, up for the window list and down to show the desktop. In trackpad mode a three-finger tap is a middle click. The S Pen points at the exact spot in both modes and its side button is a secondary click.

- **Teclado** toggles the Android keyboard. A window that would end up behind it moves up or shrinks, and returns afterwards. Swipe the key strip to see additional keys. Combine Ctrl, Alt and Shift. Tap a modifier again to release it. **Copiar** and **Pegar** move text between Debian and Android. **Fn** shows F1 to F12. Hold an arrow to repeat it.
- **Más** opens the sliders menu. Hold for mobile app search. Type a package or name, choose with arrows and Enter, or use Esc. Return through Recents to resume the desktop.
- **Sesión** opens app search, the Xfce menu, files, a terminal or **4 terminales** in a grid, along with the administration tools, copy and paste, **Mis textos** and confirmed shutdown. **Captura** saves a picture of the desktop in Pictures/Xfce. The house icon returns home.
- **Ventanas** places the active window in a half, a corner or full screen. **En mosaico** tiles every open window. It can also pin a window on top, minimize it or move it to another of the three workspaces.
- **Pantalla** sets size, orientation for PC mode only, style (Penguin, Oscuro, Claro), wallpaper and refresh caps of 12, 30 or 60 FPS for Ahorro, Equilibrio and Fluido. While you touch or type, the first two rise to 24 and 60. **Máximo** follows the refresh rate of your screen, such as 120 Hz. Debian draws without the GPU, so the rate you reach depends on the phone and on how much of the screen changes. The best recent rate is shown below the option. **Lupa** magnifies around the pointer. **Más espacio** can reach 1920 × 1080 on an external display.
- **Control** sets pointer mode, speed and size, scroll direction, file opening taps, toolbar side, clipboard, links and sound. Choose Flotante, Oculta or Fija. Fold the bar with its arrow and tap the bottom tab to restore it. External keyboards and mice work through Android.

The viewer stops requesting frames in the background. Linux programs can continue until Android stops them. Use `xfce status` then `xfce` to reconnect. If first setup was interrupted, check free space, reopen the app and retry `xfce`.

**Clipboard.** By default text crosses only when you press **Copiar** or **Pegar**. **Más → Control → Portapapeles automático** shares it both ways while the desktop is visible, except for text that its source app marks as sensitive. Any Debian program can then read what you copy in Android.

**Saved texts and links.** **Mis textos** keeps up to 30 one-line commands. Tap one to type it at the cursor. It never presses Enter, and it is not meant for passwords. Web links open in Debian's Firefox. If you remove it and there is no other browser, Penguin Shell shows the address and asks before opening it in Android.

**Servers.** **Más → Sesión → Servidores SSH** lists the hosts in `~/.ssh/config` or accepts `user@server:port`. The same menu copies your key to a server and installs optional tool sets such as Remmina, nmap, FileZilla and Ansible. APT shows the size and asks first. Android does not grant raw network access, so some nmap and mtr modes can fail.

**Controller, keyboard and mouse.** Connect a controller to Android by Bluetooth or cable, before or after opening a program. DualSense, DualShock 4, Xbox 360 (cable), Xbox One, Xbox Series and almost any other that Android recognizes work, up to four at once, with nothing to install or set up in Debian. Programs see an Xbox 360 controller, so they show its buttons. When no program uses it, the left stick moves the pointer, the right one scrolls, A clicks, B right-clicks, X opens the keyboard and Y the Xfce menu. Change this in **Más → Control → Mando**. **Probar el mando** on that page shows separately whether Android recognizes it, whether its buttons arrive, whether Debian receives them and which program is using it. Each program decides what every button does. SuperTuxKart, for example, accelerates with Y (triangle) and brakes with X (square). Keyboards and mice work as soon as they are connected. When a program hides the pointer to turn the view, only the distance of each movement counts, so the view never stops at an edge. Touch the screen or open **Más** to get the Android arrow back. 3D uses the graphics chip of the phone through the driver of Android, whether it is Adreno, Xclipse or Mali. The choice is made when each program starts. If the phone does not allow it, or the chip fails twice in a row, the processor draws, which always works but is much slower. **Más → Pantalla → Fluidez → 3D con el chip del móvil** shows who draws and turns it off for what you open next. It is experimental. Browsers, LibreOffice and Xfce applications do not use it. Steam, Windows programs and modern 3D are not viable inside Debian. Steam Controllers work over a cable or their USB receiver after Android asks for permission. That part is experimental and has not been tested with a real one. Over Bluetooth they act as a mouse and keyboard.

**Sound.** It starts with the desktop and plays wherever your phone plays. Use the phone's volume keys or the control on the Xfce panel. **Más → Control → Volumen y sonido** opens the volume of each program. There is no microphone access.

**Browser.** Firefox is included with the uBlock Origin blocker and a button on the panel. It is Debian's own version, so `sudo apt update` and `sudo apt upgrade` keep it current. It uses fewer processes and draws without the GPU, so 480p or 720p video works best. Firefox warns that its inner sandbox is off, because it cannot work inside Debian on Android. Android still isolates the app from the rest of the phone, but a malicious site that exploited a Firefox bug could read what you keep in Debian. Keep it updated and use your phone's browser for banking and other sensitive accounts.

**First time.** Sound and Firefox travel inside the app. The first time you open PC mode they are added to your Debian without a connection, whether it is new or you already had it. It takes a few minutes, leaves your files alone and needs about 800 MB free. You can use the desktop meanwhile. If it is interrupted it resumes the next time you open PC mode. If you remove Firefox later, it stays removed.

### Install Debian applications

From the Xfce terminal or `linux`, review available space and run the commands you need. The password stays hidden while typing. The first interactive install can populate an empty package index. If downloads fail check `linux red` at the launcher. `linux red on` and `linux red off` control new connections. Existing connections may survive until sessions close.

```sh
sudo apt update
sudo apt install tree
tree --version
```

LibreOffice is optional. For all four modules use the following command and reopen Xfce after installation.

```sh
sudo apt install libreoffice-writer libreoffice-calc libreoffice-impress libreoffice-draw libreoffice-gtk3 fonts-liberation
```

Try `xfce writer` at the launcher or `lowriter`, `localc`, `loimpress` and `lodraw` in Xfce. Open an existing document with `ps-open "Documentos/Report.pdf"` or try `ps-open --help`. Close an office document before using `ps-open --basic "Report.odt"`. The helper accepts local destinations inside your home directory. Thunar, Mousepad, Ristretto and Zathura handle folders, text, images and PDFs.

## Move a file between Android and Debian

1. Open **Ajustes → Linux → Archivos** or `panel archivos`. In **Intercambio**, `~/` is your Debian home. Complete `linux` setup first if needed.
2. Enter **Documentos**, tap **Importar desde Android** and select a file. Duplicate names receive a number. F5 or **Actualizar** picks up external edits. **Copiar ruta** prepares a quoted Bash argument.
3. Save your changes. Select **Guardar en Android**, pick the Debian file and choose an Android destination. Wait for **Copia guardada en Android**. The original remains.
4. Choose **SHA-256 → Comparar con Android o una huella** to compare against a file, pasted digest or single-checksum file up to 4 KiB. `panel verificar` can compare two Android files without Debian.

The picker grants access to chosen documents. The browser skips hidden entries, symbolic links and unsupported names. It lists up to 2,000 entries per directory and 32 levels. Export the home ZIP for larger transfers.

### Projects and versions

Open **Penguin Archivos** or **Penguin Proyectos** from `xfce buscar`. Inside Xfce use `ps-archivos` or `ps-archivos --proyectos`. Choose **+ Proyecto** for a README and Documentos, Recursos and Entregas folders. Star a project to pin it. **Abrir** starts a file manager and terminal in the folder.

Choose **Editar** to confirm a verified local copy before editing the original in Mousepad. Save and press F5. Ctrl + H shows manual versions for comparison or recovery. **Duplicados** checks size and SHA-256. Mark files with Space, compare two texts with Ctrl + D or make a verified ZIP with Ctrl + B. Use Ctrl + 1–4 for sections, Ctrl + F for filters, F3 and Shift + F3 for matches, Esc to return. F8 covers only this tool. For console use choose **Guía → Guardar comando para Debian** then run `~/.local/bin/ps-archivos ayuda`.

## Backups and updates

**Save work and close Linux sessions first.** Under **Ajustes → Linux**, use **Archivos → Exportar carpeta ZIP** for visible personal documents or **Copia completa → Exportar** for the full Debian TAR.GZ. Keep archives and manual versions private. They are unencrypted. Save launcher notes and tasks separately. Check the export before removing any installation.

**Coming from 1.x or 2.0.x?** Version 2.1.0 installs as a separate app with a new signing key. It starts with its own settings and its own Debian. Keep your previous installation and export your documents first. Android keeps both apps' data separate. Start `linux` in the beta, set up Debian, then use `panel archivos` and **Importar desde Android** to bring your files across. Check the copies before removing anything.

**Already on 2.1.0 or later?** Back up your work, open the new APK and choose **Update**. If Android asks you to uninstall or reports a signature conflict, cancel and [check the package and certificate](../RELEASE.md).

Debian uses Android's kernel through PRoot. It composes the desktop with software rendering, without a separate systemd boot. Only OpenGL programs reach the GPU, through the Android driver. The app includes Bash, APT, Python 3, Git, curl, Nano, Vim and Xfce tools. Android can reclaim background processes. Save open documents regularly.

[Verification and test limits](../RELEASE.md) · [Guía en español](Guia.md)
