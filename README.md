<h1 align="center">🐧 Penguin Shell</h1>
<p align="center"><b>Un launcher para Android con tres modos</b><br>Terminal · Móvil con iconos flotantes · Modo PC con Debian 13 y Xfce</p>
<p align="center"><code>2.0.2 Beta · compilación 50</code>　 <code>Android 10+</code>　 <code>ARM64</code>　 <code>Sin root</code>　 <code>Creado íntegramente con IA</code></p>
<p align="center"><b>Español</b>　·　<a href="README.en.md">English</a>　·　<a href="docs/Guia.md">Guía de uso</a>　·　<a href="https://github.com/CyberDi3go/PenguinShell/releases">Releases</a>　·　<a href="RELEASE.md">Verificar la APK</a></p>

<p align="center">
  <a href="docs/guide/terminal.png"><img src="docs/guide/terminal.png" width="16%" alt="Terminal de Penguin Shell con el resumen del sistema que muestra fastfetch"></a>
  <a href="docs/guide/home.png"><img src="docs/guide/home.png" width="16%" alt="Modo Móvil con los iconos flotantes de Terminal, Debian y Ajustes junto a los widgets"></a>
  <a href="docs/guide/xfce.png"><img src="docs/guide/xfce.png" width="62%" alt="Modo PC con el escritorio Xfce, el menú de Debian y accesos a Thunar y Mousepad"></a>
</p>
<p align="center"><sub><b>Terminal</b> y <b>Móvil</b> con datos de ejemplo · <b>Modo PC</b> con una sesión local de Xfce. Pulsa una captura para ampliarla.</sub></p>

Penguin Shell nació como un **launcher por terminal**. Para abrir una app de Android bastaba con escribir su nombre. De ahí viene «Shell». Terminal sigue siendo el modo inicial en una instalación nueva. Desde ahí puedes cambiar a Móvil o al modo PC cuando quieras.

## Cómo cambiar de modo

| Estás en | Para cambiar de modo |
| --- | --- |
| **Terminal** | Escribe `movil` para ver los iconos flotantes o `xfce` para abrir el modo PC. Pulsa Intro para ejecutar la orden. |
| **Móvil** · Iconos flotantes | Toca el icono **Terminal** para escribir órdenes o la **espiral de Debian** para abrir el modo PC. |
| **Modo PC** · Xfce | Pulsa **Más → Volver al inicio** para regresar a Terminal o Móvil sin cerrar el escritorio. Si la sesión sigue activa, vuelve con `xfce` o con la espiral. |

**Elige tu inicio.** Escribe `settings` en Terminal o toca la llave inglesa en Móvil. En **Ajustes → Inicio predeterminado**, elige **Terminal**, **Móvil** o **Xfce**. La elección se aplica al volver a iniciar la app. Si Penguin Shell es tu launcher predeterminado en Android, el botón **Inicio** también te lleva al modo elegido.

En ese mismo menú, pulsa **Abrir Móvil ahora** o **Ir a la terminal** para cambiar de pantalla sin modificar tu preferencia.

## Instalar la beta

1. Necesitas **Android 10 o superior**, un dispositivo **ARM64** y **3 GiB libres** después de instalar para extraer Debian. Si vienes de Penguin Shell 1.x, [conserva tus archivos antes de cambiar](docs/Guia.md#si-ya-usas-penguin-shell).
2. El instalador de **2.0.2 Beta** es `Penguin-Shell-2.0.2-beta-arm64.apk`. [Comprueba la firma y el SHA-256](RELEASE.md). Si tienes la beta 2.0.1, abre la APK y elige **Actualizar**. Si Android rechaza la actualización, conserva la instalación y comprueba el certificado. También puedes [compilar el código en local](BUILD.md).
3. Abre Penguin Shell para probarlo sin cambiar el launcher de Android. Para usarlo como pantalla de inicio, escribe `setdefault` en Terminal y confirma la selección en Android.
4. Si quieres usar Debian, escribe `linux` para abrir Bash o `xfce` para entrar en modo PC. La APK incluye **Debian 13**. La primera vez, deja la app abierta mientras se prepara sin conexión y crea tu cuenta local con contraseña.

> La interfaz de la app está en español. La [guía en inglés](docs/Guide.md) conserva los nombres de los botones que aparecen en pantalla.

## Terminal · Abre apps por su nombre

Escribe `apps` para ver las aplicaciones instaladas y `open Calculadora` para abrir la calculadora si aparece con ese nombre. Desliza hacia la derecha para aceptar una sugerencia o hacia arriba sobre la línea de entrada para recuperar la orden anterior. Con `fastfetch` verás el resumen del sistema de la primera captura.

La terminal del launcher tiene sus propias órdenes. Si entras en Bash con `linux`, escribe `exit` para volver a Penguin Shell antes de usar `movil` o `xfce`. Bash y el escritorio comparten tu carpeta personal de Debian.

[Gestos de terminal](docs/Guia.md#gestos-de-terminal) · [Manual de comandos](docs/Guia.md#manual-de-comandos)

## Móvil · Iconos flotantes

Empieza el gesto en un hueco entre los iconos de Inicio.

| Desliza | Se abre |
| --- | --- |
| ↓ Hacia abajo | Panel de notificaciones de Android |
| ← Hacia la izquierda o → hacia la derecha | Búsqueda rápida de apps |
| ↑ Hacia arriba | Cajón de aplicaciones |

Si el móvil bloquea la apertura del panel, desliza hacia abajo desde el borde superior de la pantalla.

Toca un icono para abrir la app o arrástralo para moverlo. Con un teclado físico, **Ctrl + Mayús + M** alterna entre Móvil y Terminal cuando la línea de órdenes está disponible.

<p align="center">
  <a href="docs/guide/drawer.png"><img src="docs/guide/drawer.png" width="30%" alt="Cajón con buscador y 98 aplicaciones de prueba"></a>
  <a href="docs/guide/search.png"><img src="docs/guide/search.png" width="30%" alt="Buscador de aplicaciones con favoritos"></a>
</p>
<p align="center"><sub>Cajón de aplicaciones　 ·　 Búsqueda rápida</sub></p>

Activa **Ajustes → Móvil → Movimiento → Gravedad**. Lanza un icono sujetándolo por encima del centro y repite desde abajo. El giro cambia de sentido y el icono conserva su ángulo al parar. Los widgets permanecen derechos. Cuando apoyas el móvil, el cajón filtra las pequeñas oscilaciones del sensor. Inclínalo despacio para que los iconos vuelvan a rodar.

<table>
<tr>
<td width="24%" align="center"><a href="docs/guide/actions.png"><img src="docs/guide/actions.png" alt="Menú al mantener pulsada una aplicación" width="100%"></a></td>
<td width="52%" valign="middle">
<b>Tu inicio, a tu manera</b><br><br>
Mantén pulsada una app para añadirla a favoritas, ocultarla o abrir su ficha. Ajusta la gravedad, la vibración, la sensibilidad al agitar y el desenfoque del fondo.<br><br>
<b>¿Qué está consumiendo recursos?</b><br><br>
El monitor separa la CPU y la memoria del launcher de las del móvil. Elige qué lecturas quieres como widgets y cómo se comportan las animaciones con el ahorro de batería.<br><br>
<a href="docs/Guia.md#widgets">Configurar widgets</a> · <a href="docs/Guia.md#monitor-de-rendimiento">Leer el monitor</a>
</td>
<td width="24%" align="center"><a href="docs/guide/monitor.png"><img src="docs/guide/monitor.png" alt="Comparativa del consumo del móvil y el launcher con valores de ejemplo" width="100%"></a></td>
</tr>
</table>

## Modo PC · Debian 13 con Xfce

Desliza un dedo para mover el puntero y toca con dos para abrir el menú contextual. También puedes conectar un teclado y un ratón.

- **Abre un documento de Android en Debian.** En **Ajustes → Archivos**, pulsa **Importar desde Android**. Abre el documento en Thunar y, cuando termines, vuelve a **Archivos** y elige **Guardar en Android**. [Transferir archivos](docs/Guia.md#pasar-un-archivo-entre-android-y-linux).
- **Trabaja con ventanas.** Pulsa el icono del lápiz en el panel para escribir en Mousepad. Mantén pulsado **Más** para buscar una app de Android y usa Recientes para retomar el escritorio. [Controles y gestos](docs/Guia.md#control-del-escritorio).
- **Organiza proyectos.** En Xfce abre Penguin Proyectos para reunir documentos, recursos y entregas. En Penguin Archivos puedes comparar textos, guardar versiones y detectar duplicados por SHA-256. [Ver ejemplos](docs/Guia.md#penguin-proyectos).

Debian se ejecuta mediante PRoot y comparte el kernel de Android. Xfce usa renderizado por software. Esta beta carece de aceleración gráfica directa, puente de audio y arranque propio de systemd. Guarda tus documentos antes de cerrar una sesión. El consumo y los sensores siguen pendientes de validación en dispositivos físicos.

## Guía de uso

[Manual completo](docs/Guia.md) · [Terminal](docs/Guia.md#gestos-de-terminal) · [Móvil](docs/Guia.md#móvil) · [Modo PC](docs/Guia.md#control-del-escritorio) · [Instalar programas](docs/Guia.md#instalar-aplicaciones-de-debian) · [Copias de seguridad](docs/Guia.md#guardar-tus-archivos-fuera-del-móvil) · [Pruebas y verificación](RELEASE.md)

## Compilar desde el código fuente

La variante **Full** incluye Debian 13. Necesitas JDK 21, Android SDK 36, la imagen de Debian y el catálogo de paquetes. La [guía de compilación](BUILD.md) explica cómo extraer los recursos de una APK verificada o generarlos desde cero.

[Notas de la beta](docs/Release-2.0.2-beta.md) · [Historial de cambios](CHANGELOG.md) · [Seguridad y privacidad](SECURITY.md) · [Fuentes de Debian](packaging/SOURCES.md)

Para modificar el proyecto, consulta el [mapa del código](docs/Arquitectura.md) y las [pruebas de rendimiento](docs/Rendimiento.md).

## Licencia

Copyright (C) 2026 PenguinShell contributors.

[GNU GPL v3.0 o posterior](LICENSE) · [Avisos de terceros](THIRD_PARTY_NOTICES.md)
