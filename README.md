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

<img src="docs/readme/fisicas.webp" width="34%" align="right" alt="Los iconos caen, ruedan y se amontonan al girar el teléfono">

Cada icono es un cuerpo con peso, giro e inercia. Lánzalo y chocará con los demás. Activa la **gravedad** y se amontonarán abajo. Inclina el teléfono y rodarán hacia ese lado.

Los widgets también son esferas: reloj, batería, CPU, memoria y controles de música. Se mueven con el resto y siempre quedan derechos para poder leerlos.

| Gesto | Qué abre |
| --- | --- |
| Deslizar arriba en un hueco | Todas las aplicaciones |
| Deslizar a un lado | Búsqueda rápida |
| Deslizar abajo | Notificaciones de Android |
| Mantener una app | Sus opciones |

El tamaño, la fuerza, la vibración y la sensibilidad se ajustan. Con ahorro de batería puedes bajar los fotogramas o parar el movimiento.

<br clear="right">

<p align="center"><img src="docs/readme/movil.webp" width="100%" alt="Inicio con widgets, cajón de aplicaciones, búsqueda rápida y menú de una app"></p>
<p align="center"><sub>Inicio · Todas las aplicaciones · Búsqueda rápida · Opciones de una app</sub></p>

## Terminal: el móvil a golpe de teclado

De aquí viene el «Shell» del nombre. Escribe el nombre de una app y se abre. Las sugerencias aparecen mientras escribes y se aceptan deslizando a la derecha.

<p align="center"><img src="docs/readme/terminal.webp" width="92%" alt="Terminal con la lista de órdenes, calculadora, calendario, tareas, código QR y arte de texto"></p>

| Para… | Órdenes |
| --- | --- |
| Aplicaciones | `apps` `open` `fav` `tag` `hide` `shortcuts` |
| El teléfono | `wifi` `bluetooth` `volume` `torch` `call` `search` |
| Ver cómo va el sistema | `btop` `htop` `fastfetch` `battery` `df` `free` `doctor` |
| El día a día | `notes` `todo` `timer` `calc` `cal` `qr` `clip` |
| Debian | `linux` para Bash y `xfce` para el escritorio |

`help` muestra todas las órdenes y `man` explica cada una. Con `linux` entras en el Bash de Debian. `exit` te devuelve al launcher.

[Gestos](docs/Guia.md#gestos-de-terminal) · [Todas las órdenes](docs/Guia.md#manual-de-comandos)

## Modo PC: Debian 13 con Xfce

<p align="center"><img src="docs/readme/xfce.webp" width="100%" alt="Escritorio Xfce con el gestor de archivos y una terminal de Debian 13"></p>

Un escritorio con ventanas, gestor de archivos, editor y terminal. Un dedo mueve el puntero y dos hacen clic derecho. Si conectas teclado y ratón, se usa como un ordenador.

- **Instala programas** con `apt` desde los repositorios de Debian.
- **Pasa archivos** entre Android y Debian en **Ajustes → Archivos**. Puedes comprobar que la copia es idéntica con SHA-256.
- **Organiza tu trabajo** con Penguin Proyectos y Penguin Archivos. Guardan versiones, comparan textos y encuentran duplicados.
- **Vuelve cuando quieras.** El escritorio sigue abierto mientras usas el móvil.

<p align="center">
  <img src="docs/readme/xfce-menu.webp" width="49%" alt="Menú de aplicaciones de Debian">
  <img src="docs/readme/xfce-proyectos.webp" width="49%" alt="Penguin Proyectos con las carpetas de trabajo">
</p>

## A tu manera

<p align="center"><img src="docs/readme/ajustes.webp" width="100%" alt="Ajustes: inicio predeterminado, iconos, temas y Linux"></p>

Los ajustes tienen buscador y muestran una vista previa. Hay temas para la terminal y un editor para crear los tuyos. También puedes elegir el color de acento, el desenfoque y el fondo: Niebla, Dunas, Órbita, Aurora, una foto tuya o negro. Para nostálgicos, hay un efecto de monitor antiguo.

## Instalar

**Necesitas** Android 10 o superior, un dispositivo ARM64 y 3 GiB libres después de instalar.

1. Descarga la APK desde [Releases](https://github.com/CyberDi3go/PenguinShell/releases) y [comprueba su firma](RELEASE.md).
2. Ábrela para instalarla. Puedes probarla sin cambiar tu launcher actual.
3. Para usarla como pantalla de inicio, escribe `setdefault` y confirma en Android.
4. Para preparar Debian, escribe `linux` o `xfce`. La primera vez tarda un poco. Deja la app abierta y crea un usuario con contraseña.

> **¿Ya tienes una versión anterior?** Lee las notas de la nueva antes de instalar y [guarda tus archivos](docs/Guia.md#guardar-tus-archivos-fuera-del-móvil). No desinstales la anterior hasta comprobar que lo tienes todo.

**Para volver a tu launcher de siempre**, escribe `home` o mantén tres dedos sobre la terminal.

## Privacidad

- Sin anuncios, sin cuentas y sin rastreadores.
- No pide acceso a tus contactos, micrófono, ubicación ni archivos.
- Lo que buscas en el launcher se queda en el teléfono.
- El permiso de Internet es para Debian. Puedes cortar sus conexiones nuevas con `linux red off`.

Debian funciona dentro de la app y con sus mismos permisos. Instala solo programas de confianza. [Más sobre seguridad](SECURITY.md).

## Lo que todavía no hace

Es una beta. El escritorio no usa la tarjeta gráfica ni tiene sonido, y Debian no arranca servicios con systemd. Los menús están en español, aunque muchas respuestas de la terminal salen en inglés. Guarda tus documentos antes de cerrar una sesión.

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
