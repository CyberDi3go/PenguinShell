# Penguin Shell 2.1.0 Beta

**Android 10+ · ARM64 · Full · 55**

[Verificación de la APK / Verify the APK](../RELEASE.md) · [SHA-256](../Penguin-Shell-2.1.0-beta-arm64.apk.sha256)

## Español

Esta versión renueva Penguin Shell de arriba abajo: iconos con físicas elásticas, herramientas para administrar servidores, un Modo PC mejorado y muchas más opciones para dejarlo a tu gusto.

### Cambios

- Iconos con relieve y su color original que rebotan, chocan y se aplastan contra los bordes. Vibran al tocarlos, al chocar y al agitar el móvil. Las físicas se pueden apagar en Ajustes.
- Cuatro formas de moverse: Flotar, Gravedad, Orden y Órbita, con un imán al mantener pulsado el fondo y cinco tipos de conexión entre iconos.
- Cajón continuo de bolitas con físicas e inercia, barra de búsqueda siempre a mano, letras para saltar y las apps que más usas. Hay una cuadrícula con nombres opcional, grupos de apps en una bolita, accesos rápidos y linterna sin permisos.
- Menús, paneles y ventanas que siguen el dedo, con desenfoque e inercia. Tocar dos veces el fondo acerca los iconos al pulgar, y puedes deshacer si quitas algo sin querer.
- Hasta 50 favoritas en el inicio, en vez de 12. Si no caben, los iconos se reducen por igual.
- Movimiento de hasta 120 FPS en pantallas compatibles.
- Búsqueda rápida con cálculos, subredes, puertos, códigos y accesos a los ajustes de Android.
- Nuevo panel de servidores en la terminal, con conexión SSH, estado, registros y copia de ficheros.
- Linux de verdad en toda la terminal: los programas son los de Debian, sin imitaciones, y si falta uno te propone instalarlo. Las apps del móvil se ven con `lsapps`.
- Búsqueda en la salida, copia de la salida entera, tiempo de las órdenes largas y tres formas de cursor.
- Herramientas de red (ping, DNS, puertos, certificados y encendido por red) y lista de órdenes favoritas.
- Modo PC con copiar y pegar entre Android y Debian, gestos de tres dedos, S Pen, menú de servidores SSH, tres escritorios, sonido y Firefox.
- Modo PC más sencillo: ventanas en mosaico, estilos para Xfce, textos rápidos, capturas y hasta los hercios de tu pantalla. El teclado ya no tapa lo que escribes.
- Mandos en el modo PC: DualSense, DualShock, Xbox y otros, junto con teclado, ratón y pantalla táctil. Los Steam Controller por USB son experimentales.
- Los programas 3D de Debian pueden dibujar con el chip gráfico del móvil. Es experimental y se puede apagar.
- Ajustes rediseñados, con todo el aspecto en un solo sitio, y el fondo de pantalla de Android detrás de los iconos.
- Gestos configurables, estilos y paquetes de iconos, más colores y hasta ocho perfiles con copia de los ajustes.
- Mensajes, ayuda y manuales de la terminal en español.
- Corrección del texto suelto que podía aparecer al arrancar Debian.
- Se retira la orden `notify`. `timer` funciona sin permiso de notificaciones.

**Si ya usas una versión anterior:** la 2.1.0 lleva una firma nueva y se instala como una aplicación aparte. La anterior no se borra. La nueva empieza con sus propios ajustes y su propio Debian. [Pasa tus archivos](Guia.md#si-ya-usas-penguin-shell) antes de desinstalar la anterior. Las próximas versiones se instalarán encima de esta.

---

## English

This release overhauls Penguin Shell: elastic icon physics, server administration tools, an improved PC mode and many more ways to make it yours.

### Changes

- Icons with depth and their original colors that bounce, collide and squash against the edges. They vibrate when touched, when they collide and when you shake the phone. Physics can be turned off in the settings.
- Four ways to move: Float, Gravity, Grid and Orbit, with a magnet when you hold the background and five kinds of links between icons.
- Continuous app drawer with live physics and inertia, a search bar always at hand, a letter rail and your most used apps. There is an optional grid with names, app groups in a single ball, app shortcuts and a flashlight that needs no permission.
- Menus, panels and windows that follow your finger, with blur and inertia. Double-tap the background to bring icons within thumb reach, and undo if you remove something by mistake.
- Up to 50 favorites on the home screen instead of 12. If they do not fit, all icons shrink equally.
- Motion at up to 120 FPS on compatible screens.
- Quick search with calculations, subnets, ports, status codes and shortcuts to Android settings.
- New server panel in the terminal, with SSH access, status, logs and file copy.
- Real Linux across the whole terminal: programs come from Debian, with no imitations, and a missing one offers to install itself. List your phone apps with `lsapps`.
- Search in the output, copy the whole output of a command, timing for long commands and three cursor shapes.
- Network tools (ping, DNS, ports, certificates and Wake-on-LAN) and a list of favorite commands.
- PC mode with copy and paste between Android and Debian, three-finger gestures, S Pen support, an SSH server menu, three workspaces, sound and Firefox.
- Simpler PC mode: tiled windows, Xfce styles, saved texts, screenshots and up to your screen's refresh rate. The keyboard no longer covers what you type.
- Controllers in PC mode: DualSense, DualShock, Xbox and others, alongside keyboard, mouse and touch. Steam Controllers over USB are experimental.
- 3D programs in Debian can draw with the graphics chip of your phone. This is experimental and can be turned off.
- Redesigned settings, with every appearance option in one place, and your Android wallpaper behind the icons.
- Configurable gestures, icon styles and icon packs, more colors and up to eight profiles with settings backup.
- Terminal messages, help and manuals are now in Spanish.
- Fixed stray text that could appear while Debian was starting.
- Removed the `notify` command. `timer` works without the notification permission.

**If you use an earlier version:** 2.1.0 has a new signing key and installs as a separate app. Your current one is not removed. The new app starts with its own settings and its own Debian. [Move your files](Guide.md#backups-and-updates) before uninstalling the old one. Future versions will install over this one.
