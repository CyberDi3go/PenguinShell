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
  <img src="docs/readme/cajon.webp" width="32%" alt="El cajón de aplicaciones se recorre con el dedo y las bolitas se apartan a su paso">
  <img src="docs/readme/formas.webp" width="32%" alt="Los iconos pasan de flotar a una cuadrícula y después a un anillo">
</p>
<p align="center"><sub>Gravedad · Cajón de aplicaciones · Flotar, Orden y Órbita</sub></p>

Cada icono es una bola de goma con peso e inercia y su color original. Acorrálalo contra un borde y se aplasta con suavidad bajo el dedo. Detrás se ve tu fondo de pantalla de Android.

Tú eliges cómo se mueven: **Flotar**, **Gravedad** para que rueden al inclinar el teléfono, **Orden** en cuadrícula u **Órbita** en anillos que giran despacio. Los iconos tienen relieve, rebotan con suavidad y se unen con conexiones que puedes cambiar. Si prefieres más espectáculo, puedes activar giros y luces. Si prefieres que se estén quietos, apaga las físicas en Ajustes.

- **Todas tus apps** flotan en un solo espacio, por orden alfabético. Recórrelo con el dedo o salta con las letras del borde. Si lo prefieres, cámbialo por una cuadrícula con nombres.
- **Hasta 50 favoritas** en el inicio. También puedes juntar varias apps en un grupo.
- **Widgets redondos** con batería, memoria, procesador, reloj y controles de música. Siempre quedan derechos para poder leerlos.

| Gesto en un hueco | Qué hace |
| --- | --- |
| Tocar dos veces | Los iconos bajan hasta tu pulgar. Otra vez y vuelven a su sitio |
| Mantener pulsado | Un imán junta los iconos. Al soltar, se separan |
| Deslizar arriba | Todas las aplicaciones. El cajón sigue a tu dedo |
| Deslizar a un lado | Búsqueda rápida |
| Deslizar abajo | Notificaciones de Android |

Puedes cambiar lo que hace cada deslizamiento, el doble toque y la pulsación larga. Por ejemplo, encender la linterna, abrir la terminal o pasar al siguiente perfil. Si mantienes pulsada una app, verás sus opciones y accesos rápidos.

**Máxima fluidez** sube el movimiento hasta 120 FPS en pantallas compatibles. Con ahorro de batería puedes hacerlo más lento o pararlo.

<p align="center"><img src="docs/readme/movil.webp" width="100%" alt="Inicio con favoritas, grupos y widgets, cajón de aplicaciones, menú de una app y búsqueda con los datos de una red"></p>
<p align="center"><sub>Inicio · Todas las aplicaciones · Opciones de una app · Respuestas en la búsqueda</sub></p>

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

De aquí viene el «Shell» del nombre. Escribe el nombre de una app y se abre. Escribe una orden de Linux y la ejecuta Debian. Las sugerencias aparecen mientras escribes y se aceptan deslizando a la derecha.

<p align="center"><img src="docs/readme/terminal.webp" width="92%" alt="Órdenes de Linux en Debian 13, calculadora, tareas, código QR y la lista de órdenes del launcher"></p>
<p align="center"><sub>Linux de verdad · Herramientas del día a día · Ayuda en español</sub></p>

**Los programas de Linux son los de Debian**, no imitaciones. `git`, `python3`, `nano` o `top` ya vienen dentro. Si falta alguno, como `htop`, `btop` o `fastfetch`, la terminal te dice qué paquete lo trae y te ofrece instalarlo.

Para lo que Linux no puede hacer, están las órdenes del launcher:

| Para… | Órdenes |
| --- | --- |
| Aplicaciones | `lsapps` `open` `fav` `tag` `hide` `shortcuts` |
| El teléfono | `wifi` `bluetooth` `volume` `torch` `battery` `call` |
| El día a día | `notes` `todo` `timer` `calc` `qr` `clip` |
| La pantalla | `buscar` un texto en la salida y `copiar` lo último que ha escrito |
| Servidores y red | `servidores` `ordenes` `red` |
| Debian | `linux` para Bash y `xfce` para el escritorio |

`help` muestra todas y `man` explica cada una. Varias, como `lsapps`, `open` o `battery`, también funcionan dentro de Debian y en tus scripts.

[Gestos](docs/Guia.md#gestos-de-terminal) · [Todas las órdenes](docs/Guia.md#manual-de-comandos)

### Tus servidores en el bolsillo

<p align="center"><img src="docs/readme/servidores.webp" width="92%" alt="Lista de servidores con los que contestan, órdenes favoritas y herramientas de red"></p>
<p align="center"><sub>Servidores · Órdenes favoritas · Herramientas de red</sub></p>

Escribe `srv` y verás qué servidores contestan. Con un toque entras por SSH, abres sus registros, copias ficheros o los enciendes por red. Si el servidor se llama `web`, también puedes escribir `srv web`.

- **`srv web resumen`** enseña su memoria, disco, servicios con fallos y actualizaciones pendientes.
- **`ordenes`** guarda las que más repites. Se escriben en la línea para que las revises, o las mandas a un servidor.
- **`red ejemplo.com`** comprueba de una vez el nombre, el ping, la web y el certificado. Usa los programas de Debian y enseña la orden que ejecuta.

Penguin Shell no guarda contraseñas. Tu clave de SSH se queda en Debian.

## Modo PC: Debian 13 con Xfce

<p align="center"><img src="docs/readme/xfce.webp" width="100%" alt="Escritorio Xfce con el gestor de archivos y una terminal de Debian 13"></p>

Un escritorio con ventanas, gestor de archivos, editor y terminal. Si conectas teclado, ratón o un monitor, se usa como un ordenador.

- **Manéjalo con los dedos.** Uno mueve el puntero y dos hacen clic derecho. Con tres cambias entre los tres escritorios o ves todas las ventanas. También funciona con el S Pen.
- **Ordena las ventanas de un toque.** Coloca una en media pantalla o en una esquina, reparte todas en mosaico o abre cuatro terminales a la vez.
- **Escribe viendo lo que escribes.** Cuando sale el teclado de Android, la ventana sube o se encoge para que no la tape.
- **Copia y pega** entre Android y Debian. En **Mis textos** guardas las órdenes que más repites, y nunca se ejecutan solas.
- **Administra servidores.** `xfce administrar` abre un menú para conectarte por SSH e instalar herramientas por grupos: redes, escritorio remoto, Ansible y más.
- **Conecta lo que tengas.** Teclado, ratón, pantalla o mando funcionan al conectarlos a Android. Vale casi cualquier mando: DualSense, DualShock, Xbox y otros. Llega solo a los programas que lo usan y, si no hay ninguno, mueve el puntero.
- **Instala programas** con `apt` desde los repositorios de Debian. Firefox ya viene instalado y el sonido funciona solo.
- **Pasa archivos** entre Android y Debian en **Ajustes → Linux → Archivos**. Puedes comprobar que la copia es idéntica con SHA-256.
- **Organiza tu trabajo** con Penguin Proyectos y Penguin Archivos. Guardan versiones, comparan textos y encuentran duplicados.
- **Vuelve cuando quieras.** El escritorio sigue abierto mientras usas el móvil.

### Todo a mano desde el móvil

<p align="center"><img src="docs/readme/pc.webp" width="100%" alt="El escritorio en vertical con su barrita flotante y tres páginas del menú Más: Sesión, Ventanas y Pantalla"></p>
<p align="center"><sub>Escritorio en vertical · Más → Sesión · Ventanas · Pantalla</sub></p>

Una barrita flotante abre el teclado y el menú **Más**. Desde ahí haces capturas, amplías con la lupa y ajustas el puntero. También eliges entre ahorrar batería o pedir hasta los hercios de tu pantalla. La fluidez que se alcanza depende del móvil y del programa.

<p align="center">
  <img src="docs/readme/xfce-mosaico.webp" width="49%" alt="Cuatro terminales en mosaico con Git, Nano, Python y una lista de archivos">
  <img src="docs/readme/xfce-claro.webp" width="49%" alt="El estilo Claro con el fondo Dunas, el gestor de archivos, el editor y la terminal">
</p>
<p align="center">
  <img src="docs/readme/xfce-admin.webp" width="49%" alt="Menú para instalar herramientas de administración por grupos">
  <img src="docs/readme/xfce-proyectos.webp" width="49%" alt="Penguin Proyectos con las carpetas de trabajo">
</p>
<p align="center"><sub>Cuatro terminales · Estilo Claro · Herramientas de administración · Penguin Proyectos</sub></p>

[Todo sobre el modo PC](docs/Guia.md#control-del-escritorio)

## A tu manera

<p align="center"><img src="docs/readme/ajustes.webp" width="100%" alt="Ajustes por secciones, estilos listos, gestos configurables y perfiles con horario"></p>
<p align="center"><sub>Ajustes · Estilos listos · Gestos · Perfiles con horario</sub></p>

- **Estilos listos.** Ocho combinaciones que cambian de un toque el tema, el color, la transparencia y el fondo. Se pueden deshacer.
- **Fondos.** El de Android, una foto tuya, negro o uno de los paisajes incluidos: Niebla, Dunas, Órbita y Aurora.
- **Color.** Elige una muestra, tu propio tono o, desde Android 12, el color de tu fondo de pantalla.
- **Iconos.** Con su dibujo original, simplificados o de un solo color. También puedes usar un paquete de iconos que tengas instalado.
- **Terminal.** 38 temas, un editor para crear los tuyos y un efecto de monitor antiguo.
- **Perfiles.** Guarda hasta ocho, por ejemplo Trabajo y Casa. Cambia con un gesto o deja que cambien solos según el día y la hora.
- **Copia de tus ajustes.** Expórtalos a un archivo y recupéralos después. Antes de aplicarlos ves qué va a cambiar. El archivo no está cifrado.

Los ajustes tienen buscador y cada sección resume lo que tienes elegido.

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

Es una beta. El 3D del escritorio usa el chip gráfico del móvil de forma experimental y Debian no arranca servicios con systemd. No hay micrófono y Firefox funciona sin su aislamiento interno. Steam, los programas de Windows y el 3D moderno no funcionan dentro de Debian. Guarda tus documentos antes de cerrar una sesión.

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
