<p align="center"><img src="docs/readme/hero-es.webp" width="100%" alt="Penguin Shell: escritorio Debian con Xfce, terminal del launcher e iconos con gravedad"></p>

<p align="center"><code>Android 10+</code> <code>ARM64</code> <code>Sin root</code> <code>Sin anuncios</code> <code>Software libre</code> <code>Beta</code></p>

<p align="center"><b>Español</b> · <a href="README.en.md">English</a></p>

<p align="center"><b><a href="https://github.com/CyberDi3go/PenguinShell/releases">Descargar</a></b> · <a href="#instalar">Instalar</a> · <a href="docs/Guia.md">Guía completa</a> · <a href="CHANGELOG.md">Cambios</a> · <a href="SECURITY.md">Seguridad</a></p>

**Penguin Shell sustituye la pantalla de inicio de tu móvil Android por tres formas de usarlo.** Puedes tocar iconos que flotan y chocan, escribir órdenes en una terminal o abrir un escritorio de ordenador. Dentro lleva un Debian 13 completo, con `apt`, que funciona sin root y se instala sin conexión.

Está creado íntegramente con IA y es software libre.

## Tres modos

| Modo | Qué es | Cómo se entra |
| --- | --- | --- |
| **[Móvil](#móvil-iconos-con-físicas)** | Iconos y widgets redondos que flotan, ruedan y rebotan | Escribe `movil` |
| **[Terminal](#terminal-el-móvil-a-golpe-de-teclado)** | Abre apps por su nombre y maneja el teléfono con órdenes | Toca el icono **Terminal** |
| **[PC](#modo-pc-debian-13-con-xfce)** | Escritorio Xfce sobre Debian 13 | Escribe `xfce` o toca la espiral |

Eliges cuál aparece al pulsar Inicio en **Ajustes → Inicio predeterminado**. Cambiar de modo no cierra lo que tengas abierto en los otros.

## Móvil: iconos con físicas

<p align="center">
  <img src="docs/readme/gravedad.webp" width="32%" alt="Los iconos caen, ruedan y se amontonan al girar el teléfono">
  <img src="docs/readme/iman.webp" width="32%" alt="Un imán junta los iconos y al soltar salen lanzados">
  <img src="docs/readme/formas.webp" width="32%" alt="Los iconos pasan de flotar a una cuadrícula y después a un anillo">
</p>
<p align="center"><sub>Gravedad · Imán de iconos · Flotar, Orden y Órbita</sub></p>

Cada icono es una bola de goma con peso e inercia y su color original. Acorrálalo contra un borde y se aplasta con suavidad bajo el dedo. Si prefieres más espectáculo, puedes activar rebotes, ondas, luces y sonido.

Tú eliges cómo se mueven: **Flotar**, **Gravedad** para que rueden al inclinar el teléfono, **Orden** en cuadrícula u **Órbita** en anillos que giran despacio.

| Gesto en un hueco | Qué hace |
| --- | --- |
| Mantener pulsado | Un imán los junta. Al soltar, se separan |
| Deslizar arriba | Todas las aplicaciones |
| Deslizar a un lado | Búsqueda rápida |
| Deslizar abajo | Notificaciones de Android |

Puedes cambiar lo que hace cada deslizamiento, el doble toque y la pulsación larga. Por ejemplo, abrir la terminal, el escritorio de Debian o el siguiente perfil. Si mantienes pulsada una app, verás sus opciones.

Los widgets también son bolas: reloj, batería, CPU, memoria y controles de música. Siempre quedan derechos para poder leerlos. **Máxima fluidez** sube el movimiento hasta 120 FPS en pantallas compatibles. Con ahorro de batería puedes bajar los fotogramas o parar el movimiento.

<p align="center"><img src="docs/readme/movil.webp" width="100%" alt="Inicio con widgets, cajón de aplicaciones, búsqueda con los datos de una red y menú de una app"></p>
<p align="center"><sub>Inicio · Todas las aplicaciones · Respuestas en la búsqueda · Opciones de una app</sub></p>

### Una búsqueda que también responde

Encuentra apps aunque te equivoques en una letra. También resuelve dudas de trabajo al momento y sin conexión. Toca la respuesta para copiarla.

| Escribe | Obtienes |
| --- | --- |
| `192.168.10.77/26` | Red, equipos, primera y última dirección y máscaras. También IPv6 |
| `12 GiB / 100 Mbps` | Cuánto tardará la copia |
| `puerto 443` `http 502` `exit 137` | Qué significa cada número |
| `chmod 750` `0xFF` `unix 1700000000` | Permisos, bases numéricas y fechas |
| `15% de 350` | El resultado |
| `wifi` `vpn` `adb` | Esa pantalla de los ajustes de Android |

## Terminal: el móvil a golpe de teclado

De aquí viene el «Shell» del nombre. Escribe el nombre de una app y se abre. Las sugerencias aparecen mientras escribes y se aceptan deslizando a la derecha.

<p align="center"><img src="docs/readme/terminal.webp" width="92%" alt="Terminal con la lista de órdenes, calculadora, calendario, tareas, código QR y arte de texto"></p>

| Para… | Órdenes |
| --- | --- |
| Aplicaciones | `lsapps` `open` `fav` `tag` `hide` `shortcuts` |
| El teléfono | `wifi` `bluetooth` `volume` `torch` `call` `search` |
| Ver cómo va el sistema | `btop` `htop` `fastfetch` `battery` `df` `free` `doctor` |
| El día a día | `notes` `todo` `timer` `calc` `cal` `qr` `clip` |
| Servidores y red | `servidores` `ordenes` `red` |
| Debian | `linux` para Bash y `xfce` para el escritorio |

`help` muestra todas las órdenes y `man` explica cada una. Con `linux` entras en el Bash de Debian. `exit` te devuelve al launcher.

[Gestos](docs/Guia.md#gestos-de-terminal) · [Todas las órdenes](docs/Guia.md#manual-de-comandos)

### Tus servidores en el bolsillo

<p align="center"><img src="docs/readme/servidores.webp" width="92%" alt="Lista de servidores con los que contestan, órdenes favoritas y cálculo de una red"></p>
<p align="center"><sub>Servidores · Órdenes favoritas · Herramientas de red</sub></p>

Escribe `srv` y verás qué servidores contestan. Con un toque entras por SSH, abres sus registros, copias ficheros o los enciendes por red. Si el servidor se llama `web`, también puedes escribir `srv web`.

- **`srv web resumen`** enseña su memoria, disco, servicios con fallos y actualizaciones pendientes.
- **`ordenes`** guarda las que más repites. Se escriben en la línea para que las revises, o las mandas a un servidor.
- **`red ejemplo.com`** comprueba de una vez el nombre, el ping, la web y el certificado. Usa los programas de Debian y enseña la orden que ejecuta.

Penguin Shell no guarda contraseñas. Tu clave de SSH se queda en Debian.

## Modo PC: Debian 13 con Xfce

<p align="center"><img src="docs/readme/xfce.webp" width="100%" alt="Escritorio Xfce con el gestor de archivos, una terminal de Debian 13 y el menú de administración"></p>

Un escritorio con ventanas, gestor de archivos, editor y terminal. Si conectas teclado, ratón o un monitor, se usa como un ordenador.

- **Manéjalo con los dedos.** Uno mueve el puntero y dos hacen clic derecho. Con tres cambias entre los tres escritorios o ves todas las ventanas. También funciona con el S Pen.
- **Copia y pega** texto entre Android y Debian.
- **Administra servidores.** `xfce administrar` abre un menú para conectarte por SSH e instalar herramientas por grupos: redes, escritorio remoto, Ansible y más.
- **Activa el sonido** si lo necesitas, con `xfce sonido`.
- **Juega con tu mando.** Vale casi cualquiera que conectes a Android: DualSense, DualShock, Xbox y otros. `xfce juegos` instala emuladores, clásicos y juegos libres desde Debian. Fuera de un juego, el mando mueve el puntero.
- **Instala programas** con `apt` desde los repositorios de Debian.
- **Pasa archivos** entre Android y Debian en **Ajustes → Linux → Archivos**. Puedes comprobar que la copia es idéntica con SHA-256.
- **Organiza tu trabajo** con Penguin Proyectos y Penguin Archivos. Guardan versiones, comparan textos y encuentran duplicados.
- **Vuelve cuando quieras.** El escritorio sigue abierto mientras usas el móvil.

<p align="center">
  <img src="docs/readme/xfce-admin.webp" width="49%" alt="Menú para instalar herramientas de administración por grupos">
  <img src="docs/readme/xfce-proyectos.webp" width="49%" alt="Penguin Proyectos con las carpetas de trabajo">
</p>

## A tu manera

<p align="center"><img src="docs/readme/ajustes.webp" width="100%" alt="Ajustes por secciones, gestos configurables, temas de la terminal y perfiles"></p>
<p align="center"><sub>Ajustes · Gestos · Temas · Perfiles</sub></p>

- **Iconos.** Con su dibujo original, simplificados o de un solo color. También puedes usar un paquete de iconos que tengas instalado.
- **Color.** Elige una muestra, tu propio tono o, desde Android 12, el color de tu fondo de pantalla.
- **Fondos.** Niebla, Dunas, Órbita, Aurora, una foto tuya o negro.
- **Terminal.** 38 temas, un editor para crear los tuyos y un efecto de monitor antiguo.
- **Perfiles.** Guarda hasta ocho, por ejemplo Trabajo y Casa, y cambia entre ellos con un gesto.
- **Copia de tus ajustes.** Expórtalos a un archivo y recupéralos después. Antes de aplicarlos ves qué va a cambiar. El archivo no está cifrado.

Los ajustes tienen buscador y cada sección muestra lo que tienes elegido. Si un cambio de perfil no te convence, puedes deshacerlo.

## Instalar

**Necesitas** Android 10 o superior, un dispositivo ARM64 y 3 GiB libres después de instalar.

1. Descarga la APK desde [Releases](https://github.com/CyberDi3go/PenguinShell/releases) y [comprueba su firma](RELEASE.md).
2. Ábrela para instalarla. Puedes probarla sin cambiar tu launcher actual.
3. Para usarla como pantalla de inicio, escribe `setdefault` y confirma en Android.
4. Para preparar Debian, escribe `linux` o `xfce`. La primera vez tarda un poco. Deja la app abierta y crea un usuario con contraseña.

> **¿Ya tienes una versión anterior?** La 2.1.0 se instala como una app aparte, junto a las versiones 1.x y 2.0.x, con sus propios ajustes y su propio Debian. Pasa tus archivos antes de desinstalar la antigua. Las siguientes versiones se instalarán encima de la 2.1.0. [Cómo hacer el cambio](docs/Guia.md#si-ya-usas-penguin-shell).

**Para volver a tu launcher de siempre**, escribe `home` o mantén tres dedos sobre la terminal.

## Privacidad

- Sin anuncios, sin cuentas y sin rastreadores.
- No pide acceso a tus contactos, micrófono, ubicación ni archivos.
- Lo que buscas en el launcher se queda en el teléfono.
- El permiso de Internet es para Debian y para las comprobaciones de red y servidores que tú pidas. Puedes cortar las conexiones nuevas de Debian con `linux red off`.

Debian funciona dentro de la app y con sus mismos permisos. Instala solo programas de confianza. [Más sobre seguridad](SECURITY.md).

## Lo que todavía no hace

Es una beta. El escritorio no usa la tarjeta gráfica y Debian no arranca servicios con systemd. El sonido necesita una instalación aparte y no hay micrófono. Los juegos de Steam, los de Windows y el 3D moderno no funcionan dentro de Debian. Guarda tus documentos antes de cerrar una sesión.

## Para quien quiera mirar dentro

| Documento | Contenido |
| --- | --- |
| [Compilar](BUILD.md) | Preparar Debian y generar la APK |
| [Arquitectura](docs/Arquitectura.md) | Mapa del código |
| [Rendimiento](docs/Rendimiento.md) | Pruebas y mediciones |
| [Verificación](RELEASE.md) | Firma y SHA-256 de cada APK |
| [Fuentes de Debian](packaging/SOURCES.md) | Paquetes incluidos y su origen |

## Licencia

[GNU GPL 3.0 o posterior](LICENSE) · [Avisos de terceros](THIRD_PARTY_NOTICES.md)

<sub>Las imágenes salen de la interfaz real de Penguin Shell y de su Debian, con apps y datos de ejemplo. Se generan en un ordenador, no en un teléfono. Los iconos de las apps de ejemplo son [Material Icons](https://github.com/google/material-design-icons) (Apache 2.0).</sub>
