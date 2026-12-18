<h1 align="center">🐧 Penguin Shell</h1>
<p align="center"><b>Tu pantalla de inicio, una terminal y un escritorio Linux en Android.</b></p>
<p align="center"><code>2.0.0 Beta</code>　 <code>Android 10+</code>　 <code>ARM64</code>　 <code>Sin root</code></p>
<p align="center"><b>Español</b>　·　<a href="README.en.md">English</a>　·　<a href="docs/Guia.md">Guía de uso</a>　·　<a href="https://github.com/CyberDi3go/PenguinShell/releases">Releases</a>　·　<a href="RELEASE.md">Verificar la APK</a></p>

> **Antes de compilar** · Esta guía describe la primera beta pública de Penguin Shell 2.0.0. El código de la app en esta rama corresponde a la edición 1.x. Para probar la beta, usa la APK indicada en [Verificación](RELEASE.md).

<p align="center">
  <a href="docs/guide/home.png"><img src="docs/guide/home.png" width="20%" alt="Inicio de Android con iconos flotantes y widgets de batería, música y rendimiento"></a>
  <a href="docs/guide/xfce.png"><img src="docs/guide/xfce.png" width="77%" alt="Escritorio Debian con Xfce y accesos al terminal, archivos y editor"></a>
</p>
<p align="center"><sub>Inicio táctil con datos de ejemplo y escritorio Xfce en una sesión anterior del emulador. Pulsa cualquier captura para ampliarla.</sub></p>

Abre una app con un toque, escribe `linux` para entrar en Bash o ejecuta `xfce` para trabajar con ventanas. **Debian 13 viene dentro de la APK** y se prepara sin conexión. La consola y el escritorio comparten tu carpeta personal. Puedes empezar un archivo en Nano, abrirlo en Mousepad y exportarlo a Android.

## Entra por donde quieras

| Modo | Cómo abrirlo | Prueba esto |
| --- | --- | --- |
| **Móvil** | `movil` | Lanza un icono desde un lado para hacerlo girar. Desliza hacia arriba para ver el cajón y hacia abajo para buscar. |
| **Terminal** | Abre Penguin Shell o toca el icono de terminal | Escribe `fastfetch` para ver el sistema. Con `linux` entras en Debian y con `exit` vuelves al launcher. |
| **Escritorio** | `xfce` | Desliza un dedo para mover el puntero. Toca con dos para abrir el menú contextual. También puedes conectar teclado y ratón. |

<p align="center">
  <a href="docs/guide/drawer.png"><img src="docs/guide/drawer.png" width="25%" alt="Cajón con buscador y 98 aplicaciones de prueba"></a>　
  <a href="docs/guide/terminal.png"><img src="docs/guide/terminal.png" width="25%" alt="Terminal con fastfetch y datos de ejemplo"></a>　
  <a href="docs/guide/search.png"><img src="docs/guide/search.png" width="25%" alt="Buscador de aplicaciones con favoritos"></a>
</p>
<p align="center"><sub>Cajón de aplicaciones　 ·　 Terminal　 ·　 Búsqueda rápida</sub></p>

## Instalar la beta

1. Necesitas **Android 10 o superior**, un dispositivo **ARM64** y **3 GiB libres** después de instalar para extraer Debian. Si vienes de Penguin Shell 1.x, [conserva tus archivos antes de cambiar](docs/Guia.md#si-ya-usas-penguin-shell).
2. En [Releases](https://github.com/CyberDi3go/PenguinShell/releases) busca **2.0.0 Beta**. El instalador se llama `Penguin-Shell-2.0.0-beta-arm64.apk`. Si solo ves archivos de código fuente, espera a que aparezca la APK de la beta. [Comprueba la firma y el SHA-256](RELEASE.md).
3. Abre la app sin cambiar tu launcher habitual. Escribe `xfce` y deja la app abierta mientras se prepara Debian. Crea tu usuario local y elige una contraseña.
4. Si quieres usarla como inicio, escribe `settings`, selecciona **Inicio predeterminado** y elige el modo. Con `setdefault` abres el selector de Android. Para volver a elegir launcher escribe `home`.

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

- **Abre un documento de Android en Debian.** Escribe `panel archivos`, importa el archivo con el selector de Android y ábrelo desde `xfce archivos`. Para devolverlo al móvil, expórtalo desde el panel. [Transferir archivos](docs/Guia.md#pasar-un-archivo-entre-android-y-linux).
- **Trabaja con ventanas.** Abre `xfce editor` para escribir. Mantén pulsado **Más** para buscar una app de Android y usa Recientes para retomar el escritorio. [Controles y gestos](docs/Guia.md#control-del-escritorio).
- **Organiza proyectos.** En Xfce abre Penguin Proyectos para reunir documentos, recursos y entregas. En Penguin Archivos puedes comparar textos, guardar versiones y detectar duplicados por SHA-256. [Ver ejemplos](docs/Guia.md#penguin-proyectos).

Debian se ejecuta mediante PRoot y comparte el kernel de Android. Xfce usa renderizado por software. Esta beta carece de aceleración gráfica directa, puente de audio y arranque propio de systemd. Guarda tus documentos antes de cerrar una sesión. El consumo y los sensores siguen pendientes de validación en dispositivos físicos.

## Guía de uso

[Manual completo](docs/Guia.md) · [Gestos](docs/Guia.md#gestos-de-terminal) · [Comandos](docs/Guia.md#manual-de-comandos) · [Instalar programas](docs/Guia.md#instalar-aplicaciones-de-debian) · [Copias de seguridad](docs/Guia.md#guardar-tus-archivos-fuera-del-móvil) · [Pruebas y verificación](RELEASE.md)
