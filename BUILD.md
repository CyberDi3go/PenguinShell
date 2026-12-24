# Compilar Penguin Shell 2.1.0 Beta

[Inicio](README.md) · [Verificación de la APK](RELEASE.md) · [Cambios](CHANGELOG.md) · [Seguridad](SECURITY.md)

La beta usa la variante **Full** para ARM64. Android muestra la versión `2.1.0-beta` y el número de compilación `55`. Para compilarla en local, prepara la imagen de Debian con una de las dos opciones siguientes y continúa con [Android](#android). Ejecuta los comandos de Bash desde la raíz de una copia limpia del proyecto.

El proyecto fija R8 9.1.57 desde Google Maven en `settings.gradle.kts` para procesar los metadatos de Kotlin 2.4. Consulta la [tabla de compatibilidad de Android](https://developer.android.com/build/kotlin-support) y las [instrucciones de R8](https://r8.googlesource.com/r8/+/refs/heads/main/README.md). La dependencia se usa durante la compilación.

Consulta también la [guía del código](docs/Arquitectura.md) y las [mediciones reproducibles](docs/Rendimiento.md).

## Dependencias nativas

Las cinco bibliotecas ARM64 ya están en el árbol. Compruébalas con `sha256sum --check packaging/native.sha256`. Para reconstruirlas, [el script nativo](native/build-native.sh) obtiene PRoot 5.5.0 y talloc 2.5.0 de sus proyectos originales y verifica sus sumas SHA-256 antes de aplicar los parches. Si hay GPG, comprueba también la firma de talloc. Las pruebas de PRoot descargan el mismo archivo oficial en `native/sources/` en la primera ejecución. Esta caché se genera localmente. Consulta las [fuentes y licencias](THIRD_PARTY_NOTICES.md).

### Dibujo 3D con el chip del móvil

[build-gpu.sh](native/build-gpu.sh) construye `libpsgpu.so` a partir de [ps-gpu.c](native/gpu/ps-gpu.c), virglrenderer 1.3.0 y libepoxy 1.5.10. Descarga las fuentes originales, comprueba sus sumas SHA-256 y aplica [un parche](native/patches/virglrenderer-android.patch). Es un programa: lleva nombre de biblioteca porque Android solo permite ejecutar lo que la APK instala como tal. Con meson 1.13.1, PyYAML 6.0.3 y el NDK 29.0.14206865, el resultado es idéntico byte a byte.

```sh
python3 -m pip install meson==1.13.1 PyYAML==6.0.3
native/build-gpu.sh --install
```

## Mandos, sonido y chip gráfico en Debian

`app/src/full/assets/desk/ps-pad.so` se compila de [pad.c](packaging/pad.c), que lleva los mandos y deja que PulseAudio y sus programas se identifiquen entre sí bajo PRoot, y [gpu.c](packaging/gpu.c), que elige quién dibuja el 3D de cada programa. Durante el escritorio ocupa el lugar de `ps-accept.so`, cuyo trabajo también hace. Con GCC 13.3 para ARM64:

```sh
aarch64-linux-gnu-gcc -shared -fPIC -O2 -Wall -Wextra -Werror -D_FORTIFY_SOURCE=2 -fstack-protector-strong \
    -fvisibility=hidden -Wl,-z,relro,-z,now,-z,noexecstack,-z,max-page-size=16384 -s \
    -o app/src/full/assets/desk/ps-pad.so packaging/pad.c packaging/gpu.c
```

SHA-256: `61f777000cb2a2e661fa7c6cdc805d5d62f7ab74e7e404d268ad8c6ccf8605d7`

## Imagen de Debian

Git contiene la receta de la imagen, el [inventario de paquetes](packaging/packages.tsv) y el [índice de fuentes de Debian](packaging/SOURCES.md). La compilación Full necesita cinco recursos en `app/src/full/assets/` que se preparan localmente.

`programs.tar` y su suma contienen el sonido y Firefox para el modo PC. Son 80 paquetes de Debian sin modificar, con su [inventario](packaging/programs.tsv) y sus [fuentes](packaging/program-sources.tsv). Van aparte de la imagen para que lleguen también a quien ya tiene Debian instalado: la app los añade sin conexión la primera vez que se abre el modo PC.

Si tu copia del código ya incluye los cinco recursos, puedes comprobarlos directamente. Si coinciden con la beta, continúa con [Android](#android). En una copia de Git sin estos archivos, elige una de las opciones siguientes.

```bash
set -euo pipefail
A=app/src/full/assets
sha=9b22902b0e29ab9d6ca1d749fce38344650e53bca1693c01a6458a5f3b7ccd40
test "$(cat "$A/debian.tgz.sha256")" = "$sha"
echo "$sha  $A/debian.tgz" | sha256sum --check
echo "077dd8a80a0f59000ec3a90d626aaae92560eb6943bca5366aa4ebc7de75f4ee  $A/packages-arm64.txt" | sha256sum --check
echo "a2a8c360137ecc9b3dac6c65bb0f8706cd9fb270999c1e31a2f60311e8dcf6af  $A/programs.tar" | sha256sum --check
test "$(cat "$A/programs.tar.sha256")" = a2a8c360137ecc9b3dac6c65bb0f8706cd9fb270999c1e31a2f60311e8dcf6af
tar -xzOf "$A/debian.tgz" usr/share/penguinshell/packages.tsv | cmp - packaging/packages.tsv
```

### Opción A · Reutilizar la imagen de la beta

Si tienes la [APK de la beta](RELEASE.md), puedes recuperar los mismos recursos sin Docker. Coloca la APK en la raíz y configura `ANDROID_HOME` con el SDK indicado en [Android](#android). Comprueba que el certificado SHA-256 mostrado por `apksigner` coincide con el de la ficha antes de extraer los archivos.

```bash
set -euo pipefail
APK=Penguin-Shell-2.1.0-beta-arm64.apk
sha256sum --check "$APK.sha256"
"$ANDROID_HOME/build-tools/36.0.0/apksigner" verify --verbose --print-certs "$APK"
```

Una vez verificada, extrae el catálogo, la imagen, los programas y sus sumas. `programs.tar` está en las APK desde la compilación 55. Con una anterior, créalo como se explica en [Sonido y navegador](#sonido-y-navegador).

```bash
set -euo pipefail
APK=Penguin-Shell-2.1.0-beta-arm64.apk
A=app/src/full/assets
unzip -p "$APK" assets/packages-arm64.txt > "$A/packages-arm64.txt"
unzip -p "$APK" assets/debian.tgz > "$A/debian.tgz"
unzip -p "$APK" assets/debian.tgz.sha256 > "$A/debian.tgz.sha256"
unzip -p "$APK" assets/programs.tar > "$A/programs.tar"
unzip -p "$APK" assets/programs.tar.sha256 > "$A/programs.tar.sha256"
echo "9b22902b0e29ab9d6ca1d749fce38344650e53bca1693c01a6458a5f3b7ccd40  $A/debian.tgz" | sha256sum --check
echo "a2a8c360137ecc9b3dac6c65bb0f8706cd9fb270999c1e31a2f60311e8dcf6af  $A/programs.tar" | sha256sum --check
tar -xzOf "$A/debian.tgz" usr/share/penguinshell/packages.tsv | cmp - packaging/packages.tsv
```

Ya puedes pasar a [Android](#android).

### Opción B · Construir la imagen desde las fuentes

Para generar otra imagen con los paquetes disponibles en Debian, usa Linux ARM64 con Docker, Python 3.11 o superior y Bash. Las pruebas adicionales necesitan curl, JDK 21 con `JAVA_HOME` configurado, un compilador de C, make, patch y libtalloc-dev.

```bash
set -euo pipefail
bash packaging/image.sh
tar -xzOf app/src/full/assets/debian.tgz usr/share/penguinshell/packages.tsv | cmp - packages.tsv
cp packages.tsv packages-built.tsv
bash packaging/catalog.sh
bash packaging/programs.sh
```

`packaging/verify.py` usa `packages-built.tsv` para comprobar una imagen recién generada. Si compilas Android en otro equipo, copia allí este inventario y los cinco archivos generados en `app/src/full/assets/` manteniendo sus rutas. Para las pruebas adicionales en ARM64 ejecuta lo siguiente.

```bash
set -euo pipefail
docker import app/src/full/assets/debian.tgz penguin-xfce:local
bash packaging/apt-smoke.sh
bash packaging/office-probe.sh
bash packaging/proot-smoke.sh
```

La imagen base está fijada por SHA-256 en [Dockerfile](packaging/Dockerfile). Los paquetes se obtienen mediante APT y la cadena de confianza de Debian. El inventario creado en la raíz y el del interior de la imagen deben coincidir. Las versiones de los paquetes y las fechas de los archivos varían al reconstruir con los repositorios activos. Revisa los cambios respecto al [inventario distribuido](packaging/packages.tsv).

### Sonido y navegador

`bash packaging/programs.sh` crea `programs.tar` y su suma a partir de `debian.tgz`, también en un PC x86-64. Necesita una distribución con APT, `apt-utils` y Python 3. Calcula qué paquetes le faltan a la imagen, los descarga de Debian con el llavero de la propia imagen y vuelve a escribir los dos inventarios. Con las mismas versiones, el archivo sale idéntico byte a byte. Cuando Debian publique otras versiones, la suma cambiará: actualízala en este documento. `packaging/verify.py` comprueba que la APK lleva exactamente los paquetes del inventario.

Los nombres de los paquetes están en `app/src/full/assets/desk/programs-xfce`. Si cambias la lista, sube también el número de su marca en ese archivo y en `DesktopPrograms.kt` para que llegue a las instalaciones existentes.

## Android

En Linux x86-64 configura JDK 21, Android SDK 36 y Build Tools 36.0.0 mediante `JAVA_HOME` y `ANDROID_HOME`. También necesitas Python 3.11 o superior, GNU coreutils, tar y unzip. Gradle descarga las dependencias en la primera ejecución.

El parámetro `-PisolatedPreview=true` selecciona el identificador de la beta, `org.nivoshell.penguinshell.xfce.beta`. El comando siguiente ejecuta las pruebas unitarias, genera una APK **sin firmar**, la alinea y verifica su contenido. Para instalar una copia con tu propio certificado consulta [Firma local](#firma-local).

```bash
set -euo pipefail
sha256sum --check packaging/native.sha256
A=app/src/full/assets
echo "077dd8a80a0f59000ec3a90d626aaae92560eb6943bca5366aa4ebc7de75f4ee  $A/packages-arm64.txt" | sha256sum --check
export PENGUIN_IMAGE="$PWD/$A/debian.tgz"
echo "$(cat "$PENGUIN_IMAGE.sha256")  $PENGUIN_IMAGE" | sha256sum --check
echo "$(cat "$A/programs.tar.sha256")  $A/programs.tar" | sha256sum --check
./gradlew -PisolatedPreview=true --max-workers=2 -Pkotlin.compiler.execution.strategy=in-process :app:testFullReleaseUnitTest :app:assembleFullRelease
BT="$ANDROID_HOME/build-tools/36.0.0"
"$BT/zipalign" -f -P 16 4 app/build/outputs/apk/full/release/app-full-release-unsigned.apk unsigned.apk
python3 packaging/verify.py unsigned.apk --unsigned --isolated
```

Para compilar las bibliotecas nativas, consulta [native/build-native.sh](native/build-native.sh), [los parches](native/patches) y [los avisos](THIRD_PARTY_NOTICES.md). Las dos bibliotecas específicas de Debian se compilan en la etapa inicial del Dockerfile. Para regenerar las capturas de las pruebas de terminal usa `python3 packaging/record-pty.py app/src/test/resources` en Debian con Nano 8.4, Vim 9.1, Bash y pyte.

## Reproducir la entrada de Bash y la recuperación de Debian

Para estas pruebas complementarias usa Linux con una cuenta sin privilegios, Python 3.11 o superior, Bash 5.2 y GNU ls. El primer script graba 60 secuencias en un pseudoterminal a 40 × 20 y 97 × 31. Prueba tres formas de escribir, una línea larga, errores, historial y Tab. La sesión usa datos de ejemplo y se inicia sin cargar los perfiles del usuario.

El segundo script trabaja en un directorio temporal con datos de paquetes de la imagen de esta compilación. Simula una escritura interrumpida de la base de dpkg. Ejecuta la prueba de migración y comprueba el contenido recuperado y la configuración de debconf. Requiere exactamente la imagen indicada en [RELEASE.md](RELEASE.md).

```bash
set -euo pipefail
workdir=$(mktemp -d)
trap 'rm -rf -- "$workdir"' EXIT
export TL_PTY_CAPTURAS="$workdir/capturas"
python3 -I packaging/record-readline.py "$TL_PTY_CAPTURAS"
python3 -I packaging/check-migration.py --image app/src/full/assets/debian.tgz -- \
  ./gradlew --max-workers=2 --no-build-cache --rerun-tasks -PisolatedPreview=true \
  -Pkotlin.compiler.execution.strategy=in-process :app:testFullReleaseUnitTest \
  --tests '*R6MigrationTest.rootfsRealDeR5IgualQueElScript' \
  --tests '*R7CaptureReplayTest.everyBuildCaptureLeavesExactlyPromptCommandOutputAndNewPrompt'
```

Estas pruebas usan grabaciones nuevas y una simulación. La reproducción histórica del cambio de usuario requiere los archivos originales de aquella versión.

## Prueba prolongada del visor

Con JDK 21, desde la raíz del proyecto, este ensayo genera fotogramas de prueba en memoria. Comprueba los colores y las dimensiones, alterna el teclado y el giro, pausa el lector con el buscador y la actividad en distinto orden y comprueba la secuencia de botones del ratón. Admite dos parámetros, la duración en segundos y la espera en milisegundos entre actualizaciones. El siguiente ejemplo dura un minuto.

```bash
set -euo pipefail
out=$(mktemp -d)
trap 'rm -rf -- "$out"' EXIT
base=app/src/main/java/org/nivoshell/penguinshell/ui/desktop
javac -d "$out" "$base"/{DesktopWire,DesktopInput,DisplaySize}.java packaging/DisplayEndurance.java
java -Xmx40m -cp "$out" org.nivoshell.penguinshell.ui.desktop.DisplayEndurance 60 48
```

La memoria máxima de 40 MiB se aplica a la JVM sintética. El consumo del visor Android, la GPU y el escritorio Debian requiere mediciones en el dispositivo.

## Firma local

Para desarrollo local, usa un almacén PKCS12 y un archivo de contraseña propios, ambos fuera del repositorio. Copia `release.env.example` a `release.env` con permisos 0600 y ajusta las rutas y el alias. Conserva las credenciales y sus copias de recuperación fuera de Git y de los artefactos de CI.

- **Copia personal** · Ejecuta `bash compilar-full-release.sh`. El paquete termina en `.lab`, de modo que se instala junto a la beta. El script vuelve a generar el catálogo con `packaging/catalog.sh`, ejecuta las pruebas unitarias y R8, alinea la APK, la firma con v2 y v3 y verifica el resultado en `salida/2.1.0-beta/`. Con `--checks` también ejecuta lint.
- **Actualización de la beta** · La opción `--isolated` selecciona el paquete de la beta y exige en la verificación final el certificado indicado en [RELEASE.md](RELEASE.md). El nombre de la entrega se fija con `TL_APK_NAME=Penguin-Shell-2.1.0-beta-arm64.apk`. Las claves de publicación quedan fuera del repositorio.

## Validación física pendiente

En un teléfono ARM64 con la versión anterior crea documentos de prueba con la terminal y con Mousepad. Guarda sus sumas SHA-256, cierra las sesiones y exporta la copia completa. Si vienes de otra edición, [conserva tus documentos](docs/Guia.md#si-ya-usas-penguin-shell) antes de cambiar. Para versiones del mismo canal comprueba la actualización directa. Comprueba las sumas, el usuario, los programas instalados y los ajustes. Exporta el ZIP a una ubicación privada, ábrelo en otro equipo y comprueba las dos sumas. Repite con una carpeta vacía, nombres con acentos y cancelación del selector.

Para el sonido y el navegador, actualiza un teléfono con la compilación 54 y Debian ya creado. En modo avión, abre el modo PC y espera al aviso final. Comprueba que tus archivos siguen igual, que Firefox y el volumen aparecen en el panel, que un vídeo web se oye con los botones de volumen del móvil y que al quitar Firefox no vuelve solo.

En una instalación independiente de pruebas, comprueba el arranque en modo avión. Abre Thunar y Mousepad, guarda un archivo en tu carpeta personal y comprueba que existe desde `linux`. Con un documento abierto, alterna el teclado en vertical y horizontal, rota varias veces, cambia a la terminal y recupera las ventanas. Prueba las teclas con acentos, Ctrl, la rueda y el menú contextual con periféricos. Comprueba el cierre después de guardar y vuelve a arrancar. Para medir consumo usa el mismo brillo, red y carga de trabajo en la terminal, Xfce visible, Xfce oculto y Xfce cerrado.

## Prueba de actualización entre compilaciones del mismo canal

Con datos de prueba, crea un documento en la terminal y otro en Xfce. Guarda sus sumas SHA-256. Comprueba en una instalación de desarrollo que se ofrece la actualización y verifica el identificador de usuario de Android, la fecha de primera instalación y las sumas de los dos documentos. Verifica cada formato con el selector de documentos.

- **ZIP** debe incluir los dos documentos y excluir entradas ocultas y enlaces. Durante una exportación larga, pulsa Cancelar, descarta el destino parcial y repite. Revisa las sumas de los originales.
- **TAR.GZ** incluye la carpeta personal con sus archivos ocultos, el resto del entorno admitido, el manifiesto y los ajustes exportables. Para ensayar la restauración, utiliza otra instalación de prueba sin datos reales.
- **Buscador del móvil** debe mantener el foco al escribir. Prueba Intro con una coincidencia, nombres duplicados con flechas, Esc y el borrado del texto. Repite con el teclado virtual y con teclado físico. Comprueba encuadre y zoom al volver.

### Archivos y cuaderno

1. Crea una tarea con la versión anterior y márcala como hecha. Tras la actualización, ejecuta `todo` y comprueba el texto y la marca. Modifica el texto en el cuaderno y copia la tarea a notas. Reinicia y comprueba ambas listas.
2. Tras actualizar, usa `panel archivos` para comprobar los dos documentos del ensayo anterior. Anota sus sumas en **Intercambio**. Guarda una copia en Android, abre **Verificar** y compara el SHA-256. Prueba también una suma incorrecta y un archivo vacío.
3. Importa dos veces la misma copia en una subcarpeta y comprueba en Thunar que los dos archivos son distintos y sus sumas coinciden. En la terminal comprueba una ruta con comillas y espacios. Cancela una importación larga, revisa la carpeta y repite desde **Ajustes → Archivos**.

## Comprobaciones de la versión 2.0

En Opciones de terminal, ajusta el tamaño a 28 sp y desactiva Sugerencias al escribir. Escribe una sola `x` en la línea. Comprueba en vertical y horizontal que aparece junto al prompt y que el valor del editor es exactamente `x`. Tras volver a vertical, oculta el teclado y toca sobre el campo de texto en la mitad derecha. La letra debe seguir en el editor sin enviarse. Activa las sugerencias y comprueba que vuelven a aparecer las predicciones. Una predicción puede figurar como parte del texto del campo en la vista de accesibilidad.

- En una instalación limpia, comprueba que la terminal solo muestra el indicador. Abre Ajustes con dos dedos y con `settings`. Prueba la navegación de ida y vuelta y repite con las animaciones desactivadas.
- En Xfce, pliega y recupera la barra. Comprueba que ninguna acción rápida cambie de modo, que una pulsación larga en **Más** abra el buscador y que el menú muestre Sesión, Pantalla y Controles. Verifica Panel táctil, guarda Toque directo y vuelve a entrar. Comprueba que el modo persiste y que se puede volver al anterior.

1. En un teléfono estrecho prueba `font 28`, escribe un carácter y rota el móvil. Comprueba que el cursor se sitúa junto al indicador si hay espacio para ambos. Repite con **Prompt corto**, una ruta larga y teclado visible.
2. Con `theme amber-crt`, compara el barrido sobre el historial, el texto actual y el área vacía. Prueba los niveles de velocidad e intensidad. Activa el ahorro, desactiva las animaciones y cambia de app por separado. Mide los fotogramas en reposo con `adb shell dumpsys gfxinfo org.nivoshell.penguinshell.xfce.beta` entre dos muestras.
3. En Xfce mantén pulsado **Más** para abrir el buscador. Prueba con búsqueda parcial, aplicaciones ocultas y nombres duplicados. Abre Ajustes de Android, vuelve al visor y revisa el teclado en vertical y horizontal. Comprueba que una búsqueda cancelada no se introduce en la terminal.

Ejecuta `bash packaging/desktop-regression.sh` para comprobar los argumentos de apertura de documentos, las carpetas localizadas y la recuperación de un panel vertical con sustitutos locales. En la primera sesión de `packaging/proot-smoke.sh` se interrumpe el panel del contenedor y se verifica que vuelve con un proceso nuevo mientras permanecen el escritorio y el mismo proceso de Mousepad.

Para comprobar el inicio, abre **Ajustes → Inicio predeterminado**, elige **Xfce** y realiza una apertura en frío. Comprueba el formulario de cuenta o el escritorio según corresponda. Vuelve a la terminal, cambia a otro programa, rota y vuelve. No debería abrirse el escritorio por sí solo con estas acciones. Si aparece el asistente, cancela el alta. Cambia a Terminal y comprueba el siguiente arranque. La terminal debe abrirse sin el asistente. Toca Xfce y verifica que vuelva a pedir la cuenta pendiente.

La prueba de APT usa un contenedor desechable y una cuenta temporal. Requiere acceso a los repositorios de Debian. Verifica que ambas consolas requieren autenticación, que la sesión gráfica puede ejecutar una primera instalación con el catálogo vacío y que una segunda instalación funciona desde la consola. La prueba gráfica usa un contenedor sin red. Abre Xfce dos veces, verifica el UID en una terminal iniciada desde el panel y cambia siete veces la resolución en cada sesión.

La prueba adicional `packaging/office-probe.sh` instala Writer, Calc, Impress y Draw en un contenedor desechable ARM64. Comprueba las sugerencias de paquetes antes y después de actualizar APT, la selección de fondo y el logotipo. Usa la entrada del proceso del escritorio para abrir una ventana normal y otra de compatibilidad. Verifica visibilidad y posición con xwininfo. Crea un ODT con contenido, lo convierte a PDF y comprueba la memoria compartida privada y el acceso a la versión de Linux. En la misma prueba, GIO abre un documento con un espacio en el nombre. También se comprueba la presencia de las ventanas de FeatherPad, Galculator, Ristretto, el gestor de tareas de Xfce y Zathura. Los paquetes adicionales de estas pruebas quedan en el contenedor desechable. Nunca ejecutes la parte interna del contenedor directamente en tu sistema de trabajo.

La versión 2.0 mantiene la imagen de Debian ya instalada en el canal de pruebas. Para regenerar los paquetes desde cero usa los pasos de la sección Imagen de Debian y compara las versiones. Una actualización del launcher no debe reinstalar el sistema del usuario.

`packaging/catalog.sh` extrae nombres de Debian trixie main ARM64. Comprueba el SHA-256 fijado desde el InRelease firmado del 21 de noviembre de 2026 antes de descomprimir y filtrar. Se puede pasar una copia local de Packages.xz como primer argumento. Para renovar la lista, verifica la firma de InRelease con el llavero de Debian y actualiza también la suma de la lista en `packaging/verify.py`. La lista se usa para completar nombres, nunca como fuente de paquetes.

## Regresión de Móvil y Xfce en la compilación 50

Consulta las [pruebas de rendimiento y regresión](docs/Rendimiento.md) de los tres modos. Para la actualización, compara los datos de las compilaciones 49 y 50 en el mismo teléfono.

1. Prueba en vertical con y sin favoritas. Activa el botón del cajón en Gestos y accesos. Arrastra los nueve puntos a otra esquina antes de abrirlo. Comprueba que la transición sale de su nueva posición y que puedes lanzar cualquier icono, incluida la casa. Repite con las animaciones desactivadas y con TalkBack.
2. Desliza hacia arriba en el cajón y escribe una parte del nombre de una app. Comprueba que los resultados se amplían al reducir la lista y que borrar la búsqueda recupera el catálogo. Usa Atrás y Ctrl + F. Comprueba que una pulsación larga muestra las opciones y un arrastre nunca abre la app.
3. En Móvil cambia el tamaño de los iconos, la gravedad y la rotación. Con ahorro de batería, prueba ambas posiciones del interruptor de pausa. Alterna con Xfce y la terminal y comprueba la orientación. Prueba tanto iconos personales como de trabajo y revisa que los distintivos se mantengan.
4. Abre una ventana de Xfce sin maximizar. Sitúa el puntero sobre una esquina, mantén pulsado y arrastra. Prueba también el atajo de redimensionado. Pliega la barra a ambos lados con y sin teclado, en vertical y horizontal. Cambia de perfil durante un desplazamiento continuo y mide las actualizaciones en el mismo dispositivo.
5. Con el launcher en primer plano comprueba la barra de Android, las dos configuraciones de navegación, la vuelta de una aplicación y el fondo opcional. Con una app personal de prueba abre **Desinstalar** y cancela. Repite y acepta solo sobre la app de prueba. Verifica que desaparezca su icono tras la confirmación.
6. Comprueba los dos bordes físicos al plegar los controles de Xfce con navegación gestual y con tres botones. Repite tras abrir y cerrar el teclado en vertical y horizontal.
7. En Inicio desliza hacia la izquierda y hacia la derecha entre dos iconos. Ambos gestos deben abrir la búsqueda. Prueba las sugerencias con iniciales, nombres repetidos, tildes y una errata. Comprueba que las ocultas no aparezcan, que se pueda actuar con pulsación larga y que al reabrir el campo esté vacío. Repite con Ctrl + F, flechas, Intro y Esc.
8. En **Móvil → Pantalla** desactiva la barra de Android. Repite las pruebas de inicio y cajón. Actívala de nuevo y comprueba la hora y la posición de los iconos tras girar la pantalla.
9. Con la vibración del sistema activa, prueba **Vibración al chocar** primero apagada y después encendida. Lanza una app contra otra y contra un borde. Prueba golpes fuertes, roces y una pila en reposo. Repite en ahorro de batería y con la vibración del sistema apagada.

10. Configura Penguin Shell como pantalla de inicio en un dispositivo de prueba. Alterna los tres destinos. Pulsa Inicio desde otra superficie, desde Ajustes, desde el cajón y desde otra app. Repite con Recientes. Comprueba que se conservan las pestañas, las ventanas de Xfce y el borrador de la terminal.
11. Busca `debug` en Ajustes. Activa el monitor y cierra Ajustes. Comprueba la lectura inicial de CPU, el gráfico y la memoria. Pliega el panel, arrástralo, gira la pantalla y abre el teclado. Comprueba que los controles fuera del panel siguen recibiendo los gestos. Sal de la aplicación y regresa. La primera muestra de CPU debe esperar al nuevo intervalo.
12. En Móvil, prueba la vista previa y la opción **Luz en movimiento**. Haz un lanzamiento descentrado, otro rápido que roce un icono y otro que cambie de dirección. Toca una aplicación justo cuando termine de abrirse el cajón. Prueba los gestos en ahorro de batería.

13. Oculta la barra de estado. Lanza un icono hacia el borde superior en Inicio y en el cajón. En un teléfono con cámara perforada, repite el gesto a la izquierda, en el centro y a la derecha del recorte. Gira el móvil, invierte la gravedad y vuelve a mostrar la barra. Comprueba que la cámara es un obstáculo local y que los iconos dejan libre la barra visible.
14. En **Fondo de Móvil** elige una foto desde el selector y después cancela un cambio. Prueba los extremos de desenfoque y oscuridad. Comprueba el recorte en dos orientaciones, cambia a negro y vuelve a la copia. Reinicia la aplicación y elimina la copia. Comprueba que el original y el fondo de la terminal sigan intactos. Repite en Android 10 u 11 y en Android 12 o superior.
15. En **Archivos → Intercambio** guarda un archivo de Debian en Android. Cancela la primera elección y vuelve a intentarlo con un nombre distinto. Compara los SHA-256, comprueba los casos de destino lleno e interrupción y repite en el sentido contrario.

16. Con Terminal como destino de Inicio, escribe `movil` con un teclado predictivo. Mientras la palabra siga subrayada, toca la mitad derecha de la salida. Espera al inicio táctil y pulsa Inicio. Comprueba que la orden enviada no reaparezca en el campo. Repite con un borrador real sin enviar, abriendo Móvil desde Ajustes. Ese texto sí debe conservarse. Prueba Tab y el teclado físico.

17. Con los accesos ocultos, desliza hacia abajo sobre el fondo de Inicio para desplegar las notificaciones. Repite con la barra de estado oculta. Si Android impide abrir el panel, prueba desde el borde superior. Comprueba que deslizar hacia arriba abre el cajón y que un gesto diagonal a 45°, un segundo dedo o arrastrar un icono no abre ningún panel. Comprueba también un cajón muy denso, el toque corto, el arrastre y Ctrl + D. En Flotar, inclina lentamente el móvil, prueba una sacudida corta y deja que las favoritas recuperen la deriva. En Gravedad, prueba una inclinación estable y el reposo. Compara 60, 90 y 120 Hz, con y sin reducción de FPS y pausa en ahorro.
18. Añade reloj, batería, recursos y música. Lanza cada esfera, cambia de orientación y vuelve desde una aplicación. Cancela el permiso de un widget externo, añade uno de tiempo, cambia su configuración y quítalo. Confirma la ausencia de muestreo en segundo plano.
19. Con Aurora, comprueba el movimiento solo en Inicio, la pausa al abrir Ajustes y el ahorro de Android. Prueba los temas opcionales y vuelve a tu foto. Mide consumo en el mismo teléfono, brillo y duración con el monitor cerrado y sin cambios de red.
20. Actualiza la 47 con una nota de prueba y un archivo en Debian. Comprueba sus contenidos y el tamaño guardado de las favoritas sin borrar los datos.
21. En Inicio, el cajón y la búsqueda, compara un icono adaptativo, otro de fondo redondeado con margen, una silueta y una aplicación de trabajo. Alterna **Simplificar iconos** y los tamaños de 28 y 80 dp. Arrastra y mantén pulsado cada uno. El aro debe seguir el borde de la imagen y la insignia del perfil debe seguir visible.
22. En **Móvil → Pantalla** prueba cada combinación de las dos barras con navegación gestual y con tres botones. Entra y sal de Ajustes, del cajón, de la búsqueda con teclado y del menú de una aplicación. Pulsa Atrás con y sin teclado. Comprueba que se recupera lo elegido, que el teclado sigue siendo utilizable y que al revelar las barras desde el borde los iconos en reposo permanecen en su sitio.
23. Con texto grande y pantalla estrecha, toca y arrastra todas las lecturas y los dos proveedores. Verifica que mantienen su diámetro y que no se abre una vista grande. Usa los controles de un proveedor desde el botón **Usar** en Ajustes. Vuelve y comprueba la vista previa.
24. En **Movimiento** prueba la sensibilidad al 0, 70, 100 y 150 %. Repite en Flotar y Gravedad con y sin ahorro. Camina, cambia de mano, gira despacio, aplica un toque seco y agita el móvil en ambos sentidos. Comprueba que bajar la sensibilidad mantiene la deriva y los lanzamientos con el dedo, que se guarda tras reiniciar y que la inclinación funciona al 0 %. En Flotar al 0 % comprueba que el launcher libera el acelerómetro.
25. Abre el cajón inmediatamente después de arrancar y tras unos segundos en Inicio. Compara los tiempos en el mismo móvil. En la primera apertura las apps pendientes pueden tener una inicial. Las demás deben conservar su imagen al reabrir el cajón, al buscar y al volver desde una app. Prueba cambios de favoritas, actualización y desinstalación de una app, perfiles de trabajo y cambio de estilo.
26. Prueba iconos claros, oscuros y con degradados en los dos estilos de Móvil. Comprueba el borde y la luz en los tamaños mínimo y máximo. Repite con las apps de trabajo y sus insignias.
27. Activa los diez controles y lecturas junto a dos widgets de otras apps. Arrastra la RAM mientras se actualiza y comprueba que sigue el dedo. Verifica los lanzamientos en ambos modos, el cambio de hora con la pila en reposo, el giro de pantalla, el lector de pantalla y la recuperación del inicio al volver del cajón. Las lecturas deben mantenerse derechas. Toca los tres botones musicales y comprueba que arrastrarlos no envía órdenes.
28. Activa por separado ambos grupos de rendimiento y luego juntos. Comprueba la RAM del móvil y el RSS del launcher en pantalla compacta y detallada. Si Android restringe los contadores de CPU, solo la CPU global debe indicar N/D. Alterna entre el cajón e Inicio, vuelve desde otra aplicación y prueba el ahorro de batería.
29. Compara una caída con la misma intensidad y orientación en la 46 y la 47. Comprueba el reposo contra una esquina, la reanudación al invertir el móvil y los gestos de agitar y lanzar en ambos modos.
30. Lanza una app sujetándola por encima y por debajo del centro. Comprueba el sentido de giro y la conservación del ángulo al asentarse. Verifica que los widgets siguen derechos.
31. Con el cajón lleno y gravedad, deja el dispositivo inclinado en reposo durante diez segundos. Comprueba la estabilidad. Inclínalo muy despacio y después inviértelo para comprobar que vuelve a moverse.

## Intro por toque en la terminal

1. Con la ventana en vertical, escribe `help` y toca la zona de salida a la derecha, lejos del campo de edición. Prueba con teclado visible, oculto y durante el ajuste del visor al teclado. La orden debe aparecer una sola vez.
2. Repite con una línea corta, mucha salida, la esquina superior derecha y una pulsación breve junto al borde lateral. Comprueba que el gesto Atrás del sistema y un arrastre vertical no envíen la línea.
3. Toca el campo de texto para colocar el cursor. Selecciona texto y toca fuera para quitar la selección. Prueba una línea vacía, una confirmación, una contraseña, un enlace, una pulsación larga y una cancelación. Ninguna debe enviar la orden por accidente.
4. Comprueba el lado izquierdo y el modo horizontal. Deben conservar sus controles de teclado. Repite en una ventana redimensionable.

La prueba de Móvil reproduce las cuatro direcciones, una diagonal, cancelaciones y el arrastre de un icono. Comprueba también el filtro y la vuelta desde el cajón. La prueba de Terminal reproduce eventos táctiles sobre la vista de la terminal. Simula el cambio de altura de la ventana que provoca el teclado, incluido un cambio entre el inicio y el final del toque. Comprueba que la orden se envíe una sola vez. El manejador descarta los fotogramas y registra las acciones sin ejecutar comandos. Con `-Pdesign`, Gradle inicia la JVM de las pruebas con el agente Byte Buddy 1.18.7 de Paparazzi. Así funciona también en equipos donde la JVM de pruebas no permite conectar un agente una vez iniciada. El agente queda fuera de la APK.

```bash
./gradlew -PisolatedPreview=true -Pdesign :app:testFullReleaseUnitTest \
  --tests 'org.nivoshell.penguinshell.ui.snap.MobileTouchReplay' \
  --tests 'org.nivoshell.penguinshell.ui.snap.TerminalTouchReplay'
```

## Prueba continua del movimiento

El ensayo JVM combina acelerómetro simulado, cuatro rotaciones de pantalla, cambios de tamaño, lanzamientos, choques y catálogos de 4 a 500 iconos. Comprueba los límites de cada icono y sigue un icono de referencia para detectar desvíos de la gravedad. También valida los intervalos entre las señales hápticas normales y en ahorro de batería. Con `--realtime` utiliza la cadencia del reloj local. Sin el parámetro recorre la misma duración simulada tan rápido como puede. Este ensayo comprueba la lógica y no mide la autonomía ni el rendimiento de la GPU.

Si el equipo se suspende y pierde el intervalo de una medida, el ensayo avisa e indica cuánto tiempo estuvo detenido. Repite la prueba sin suspender el equipo. El modo `--resume` reproduce pausas de unos 11, 24 y 60 segundos con y sin giro físico durante la pausa. Comprueba el borde de reposo y que al volver no se produzca un impulso falso.

```bash
D=$(mktemp -d)
P=app/src/main/java/org/nivoshell/penguinshell/ui/mobile
javac -d "$D" "$P"/{Flow,Squash,TiltInput,CollisionFeedback}.java packaging/MobileEndurance.java
java -Xmx96m -cp "$D" org.nivoshell.penguinshell.ui.mobile.MobileEndurance --resume
java -Xmx96m -cp "$D" org.nivoshell.penguinshell.ui.mobile.MobileEndurance 600 --realtime
```

### Contactos oblicuos

Compara la posición del icono alcanzado a los 200 ms en 2.800 pruebas a 15, 30, 60, 90 y 120 Hz con una referencia a 240 Hz. La velocidad inicial es de 1.600 dp/s. Falla si hay un contacto perdido o la diferencia máxima supera 1 dp. El ensayo mide la consistencia del cálculo y se puede ejecutar sin un teléfono.

```bash
D=$(mktemp -d)
P=app/src/main/java/org/nivoshell/penguinshell/ui/mobile
javac -d "$D" "$P/Flow.java" "$P/Squash.java" packaging/MobileContacts.java
java -Xmx96m -cp "$D" org.nivoshell.penguinshell.ui.mobile.MobileContacts
```

## Pruebas visuales

Las capturas de Paparazzi son opcionales. En una copia de pruebas, genera los estados de Inicio, cajón, lupa, menú de pulsación larga, monitor de rendimiento y controles de Xfce. Los ejemplos usan un catálogo ficticio.

```bash
./gradlew -PisolatedPreview=true -Pdesign :app:recordPaparazziFullRelease \
  --tests 'org.nivoshell.penguinshell.ui.snap.IconFinishSnapshots' \
  --tests 'org.nivoshell.penguinshell.ui.snap.WidgetBubbleSnapshots' \
  --tests 'org.nivoshell.penguinshell.ui.snap.Mobile*' \
  --tests 'org.nivoshell.penguinshell.ui.snap.PerformanceSnapshots' \
  --tests 'org.nivoshell.penguinshell.ui.snap.PocketSnapshots'
java packaging/PocketEdges.java app/src/test/snapshots/images/*PocketSnapshots*png
```

La última comprobación lee ocho franjas del PNG con la resolución original. Mide los dos lados de la pantalla en cada situación. Tanto para la pestaña plegada como para los controles abiertos espera cero píxeles de margen sin obstáculos y 56 con el recorte simulado de la cámara. Los 90 píxeles reservados al gesto de volver se tienen en cuenta al colocar los botones dentro del panel.
