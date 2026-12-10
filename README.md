# PenguinShell

![Android](https://img.shields.io/badge/Android-10%2B-3DDC84?logo=android&logoColor=white)
![minSdk](https://img.shields.io/badge/minSdk-29-555555)
![status](https://img.shields.io/badge/status-beta-yellow)
![license](https://img.shields.io/badge/license-GPLv3-blue)

Lanzador de apps para Android con interfaz de terminal. En vez de una cuadrícula de iconos, escribes el nombre de una app o un comando y se abre. Opcionalmente incluye un Linux (Debian) que corre dentro de la propia app, sin root, gracias a [proot](https://proot-me.github.io/).

> Estado: **1.0.0-beta**, primera versión pública. Puede tener fallos; la primera estable será la 1.0.0.

## Qué hace

- **Abre apps por nombre.** Escribe el nombre (o parte de él) y pulsa Enter. Hay sugerencias mientras escribes.
- **Comandos propios del lanzador:** estado de batería, uso de RAM y almacenamiento, linterna, volumen, temporizadores, notas, tareas, calculadora, códigos QR, portapapeles, `fastfetch`, `doctor` y más. `help` los lista todos y `man <comando>` explica cada uno.
- **Linux integrado (opcional).** Una línea con argumentos que no sea exactamente el nombre de una app se envía al Linux. Se descarga una sola vez, bajo demanda, y su suma SHA-256 se comprueba antes de instalarlo.
- **Temas, pestañas, historial y alias** configurables con el comando `set` y el archivo de configuración.

Limitaciones conocidas: al no haber root, Android bloquea los sockets netlink, así que `ip addr` o `ss` no funcionan dentro del Linux; la app avisa una vez por sesión.

## Requisitos

- Android **10 (API 29)** o superior.
- Procesador **arm64-v8a** (prácticamente cualquier móvil actual). El Linux integrado solo existe para arm64.
- Espacio libre para el Linux integrado (la descarga es de unos 50 MB; instalado ocupa bastante más).

## Instalar desde Releases

1. Descarga `penguinshell-1.0.0-beta.apk` desde la sección [Releases](https://github.com/CyberDi3go/PenguinShell/releases) de este repositorio.
2. Comprueba su integridad. Compara el resultado con la suma SHA-256 publicada en las notas de la release:

   ```sh
   sha256sum penguinshell-1.0.0-beta.apk
   ```

   En Windows (PowerShell): `Get-FileHash penguinshell-1.0.0-beta.apk -Algorithm SHA256`.
3. Abre el APK en el móvil y permite instalar desde ese origen si Android te lo pide.
4. Para usarlo como pantalla de inicio, ejecuta `setdefault` o elígelo en Ajustes → Apps → Apps predeterminadas → App de inicio.

Si tenías instalada una versión de prueba anterior, desinstálala antes.

Las siguientes versiones se instalarán encima de esta sin perder datos, porque irán firmadas con la misma clave y el `versionCode` solo crece. Para verificar la firma también puedes usar `apksigner verify --print-certs penguinshell-1.0.0-beta.apk`.

## Uso básico

```text
help                 lista de comandos
man calc             ayuda de un comando
calculator           abre la app «Calculator» (si está instalada)
battery              nivel y estado de la batería
calc (3+4)*2         14
timer 25m focus      temporizador de 25 minutos
notes add comprar pan
todo add hacer copia de seguridad
notify -t 10m té     recordatorio dentro de 10 minutos
torch                enciende o apaga la linterna
fastfetch            resumen del sistema
browse https://example.com
uname -a             (se envía al Linux integrado)
```

## Compilar

Requisitos: JDK 21, Android SDK (compileSdk 36) y NDK r29 para la parte nativa.

Este repositorio contiene solo código y texto. **No incluye binarios**: `gradle-wrapper.jar`, las librerías nativas de proot (`jniLibs`), las fuentes JetBrains Mono ni las capturas de las pruebas. Para obtenerlos:

- Wrapper de Gradle: `gradle wrapper` (Gradle 8.14).
- Librerías nativas de proot y talloc: `native/build-native.sh` (ver `native/`).
- Fuentes: [JetBrains Mono](https://www.jetbrains.com/lp/mono/) (licencia OFL), en `app/src/main/res/font/`.

Después:

```sh
./compilar-debug.sh                 # APK de depuración
./compilar-full-release.sh --checks # APK de release firmado con tu keystore
```

La firma se hace fuera de Gradle: copia `release.env.example` a `release.env` y rellena las rutas de **tu propio** keystore. Nunca subas ese archivo ni tu keystore. Un APK compilado por ti llevará tu firma, así que no se instalará encima del de Releases (hay que desinstalar antes).

## Privacidad y permisos

- Sin anuncios, sin rastreadores, sin analítica y sin enviar datos a terceros.
- Permisos que declara el APK:
  - `INTERNET`: solo para descargar, una vez, la imagen base del Linux integrado desde `raw.githubusercontent.com` (lista de hosts permitidos fija y comprobación de SHA-256).
  - `FOREGROUND_SERVICE` y `FOREGROUND_SERVICE_SPECIAL_USE`: mantener viva la sesión de Linux mientras la usas.
- Todo lo demás (notas, tareas, historial, configuración) se queda en el almacenamiento privado de la app. No pide acceso a SMS, contactos, ubicación, almacenamiento compartido ni al listado completo de apps.
- Los paquetes que instales dentro del Linux se descargan de los repositorios oficiales de la distribución.

## Licencia

GNU GPL v3. Consulta el archivo [`LICENSE`](LICENSE). Los componentes de terceros y sus licencias están en [`THIRD_PARTY_NOTICES.md`](THIRD_PARTY_NOTICES.md).

---

Hecho por [CyberDi3go](https://github.com/CyberDi3go).
