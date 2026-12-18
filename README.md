<h1 align="center">🐧 Penguin Shell</h1>
<p align="center"><b>Launcher para Android creado íntegramente con IA. Iconos flotantes y un escritorio Debian 13 con Xfce.</b></p>
<p align="center"><code>2.0.0 Beta</code>　 <code>Android 10+</code>　 <code>ARM64</code>　 <code>Sin root</code></p>
<p align="center"><b>Español</b>　·　<a href="README.en.md">English</a>　·　<a href="docs/Guia.md">Guía de uso</a>　·　<a href="https://github.com/CyberDi3go/PenguinShell/releases">Releases</a>　·　<a href="RELEASE.md">Verificar la APK</a></p>

<p align="center">
  <a href="docs/guide/home.png"><img src="docs/guide/home.png" width="20%" alt="Inicio de Android con iconos flotantes y widgets de batería, música y rendimiento"></a>
  <a href="docs/guide/xfce.png"><img src="docs/guide/xfce.png" width="77%" alt="Escritorio Xfce con la espiral de Debian en el menú, Thunar y Mousepad"></a>
</p>
<p align="center"><sub>Inicio con datos de ejemplo y sesión local de Xfce con el panel personalizado. Pulsa una captura para ampliarla.</sub></p>

Con la gravedad activada, inclina el móvil para mover los iconos. Toca la **espiral de Debian** para pasar del inicio de Android a un escritorio con ventanas. La APK incluye **Debian 13** y puedes configurarlo sin conexión.

## Del inicio a Xfce

| Pantalla | Cómo abrirla | Prueba esto |
| --- | --- | --- |
| **Móvil** | En **Ajustes → Inicio predeterminado**, pulsa **Abrir Móvil ahora**. | Desliza hacia arriba en un hueco para ver todas las apps o hacia abajo para buscar. |
| **Escritorio** | Toca la espiral en Móvil o pulsa **Ajustes → Linux → Abrir Xfce**. | Mueve el puntero con un dedo y toca con dos para abrir el menú contextual. También puedes conectar un teclado y un ratón. |

<p align="center">
  <a href="docs/guide/drawer.png"><img src="docs/guide/drawer.png" width="30%" alt="Cajón con buscador y 98 aplicaciones de prueba"></a>
  <a href="docs/guide/search.png"><img src="docs/guide/search.png" width="30%" alt="Buscador de aplicaciones con favoritos"></a>
</p>
<p align="center"><sub>Cajón de aplicaciones　 ·　 Búsqueda rápida</sub></p>

## Instalar la beta

1. Necesitas **Android 10 o superior**, un dispositivo **ARM64** y **3 GiB libres** después de instalar para extraer Debian. Si vienes de Penguin Shell 1.x, [conserva tus archivos antes de cambiar](docs/Guia.md#si-ya-usas-penguin-shell).
2. En [Releases](https://github.com/CyberDi3go/PenguinShell/releases) busca **2.0.0 Beta**. El instalador se llama `Penguin-Shell-2.0.0-beta-arm64.apk`. Si solo ves el código fuente, puedes [compilar la app en local](BUILD.md). [Comprueba la firma y el SHA-256](RELEASE.md).
3. Abre Penguin Shell y mantén dos dedos sobre la pantalla inicial para abrir **Ajustes**. Pulsa **Linux → Abrir Xfce**. Deja la app abierta mientras se prepara Debian y crea tu cuenta local con contraseña.
4. En **Ajustes → Inicio predeterminado**, elige **Móvil** o **Xfce**. Si quieres que Penguin Shell se abra al pulsar Inicio, selecciónalo como aplicación de inicio predeterminada en los ajustes de Android.

> La interfaz de la app está en español. La [guía en inglés](docs/Guide.md) conserva los nombres de los botones que aparecen en pantalla.

## Prueba la gravedad y el giro de los iconos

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

## Del móvil al escritorio

- **Abre un documento de Android en Debian.** En **Ajustes → Archivos**, pulsa **Importar desde Android**. Abre el documento en Thunar y, cuando termines, vuelve a **Archivos** y elige **Guardar en Android**. [Transferir archivos](docs/Guia.md#pasar-un-archivo-entre-android-y-linux).
- **Trabaja con ventanas.** Pulsa el icono del lápiz en el panel para escribir en Mousepad. Mantén pulsado **Más** para buscar una app de Android y usa Recientes para retomar el escritorio. [Controles y gestos](docs/Guia.md#control-del-escritorio).
- **Organiza proyectos.** En Xfce abre Penguin Proyectos para reunir documentos, recursos y entregas. En Penguin Archivos puedes comparar textos, guardar versiones y detectar duplicados por SHA-256. [Ver ejemplos](docs/Guia.md#penguin-proyectos).

Debian se ejecuta mediante PRoot y comparte el kernel de Android. Xfce usa renderizado por software. Esta beta carece de aceleración gráfica directa, puente de audio y arranque propio de systemd. Guarda tus documentos antes de cerrar una sesión. El consumo y los sensores siguen pendientes de validación en dispositivos físicos.

## Guía de uso

[Manual completo](docs/Guia.md) · [Móvil](docs/Guia.md#móvil) · [Escritorio](docs/Guia.md#control-del-escritorio) · [Instalar programas](docs/Guia.md#instalar-aplicaciones-de-debian) · [Copias de seguridad](docs/Guia.md#guardar-tus-archivos-fuera-del-móvil) · [Pruebas y verificación](RELEASE.md)

## Compilar desde el código fuente

La variante **Full** incluye Debian 13. Necesitas JDK 21, Android SDK 36, la imagen de Debian y el catálogo de paquetes. La [guía de compilación](BUILD.md) explica cómo extraer los recursos de una APK verificada o generarlos desde cero.

[Notas de la beta](docs/Release-2.0.0-beta.md) · [Historial de cambios](CHANGELOG.md) · [Seguridad y privacidad](SECURITY.md) · [Fuentes de Debian](packaging/SOURCES.md)

## Licencia

Copyright (C) 2026 PenguinShell contributors.

[GNU GPL v3.0 o posterior](LICENSE) · [Avisos de terceros](THIRD_PARTY_NOTICES.md)
