# Seguridad y privacidad

**Penguin Shell 2.1.0 Beta · 24 de diciembre de 2026**

## Móvil

El movimiento usa el acelerómetro, si está disponible, mientras la pantalla flotante tiene el foco y admite movimiento. Las muestras solo se usan en memoria. El modo Móvil usa el catálogo de aplicaciones lanzables que ya utiliza la terminal. La barra de estado es la del sistema. El launcher no lee las notificaciones. Las pulsaciones abren destinos por su identificador de Android. No se evalúan nombres de apps como órdenes.

Al deslizar hacia abajo en un hueco de Inicio, la edición Full usa `android.permission.EXPAND_STATUS_BAR` para pedir a Android que muestre el panel. El gesto no requiere un servicio de accesibilidad ni da acceso al contenido de los avisos. La llamada a `expandNotificationsPanel` depende de una interfaz no pública que algunos dispositivos restringen. En ese caso puedes deslizar desde el borde superior.

Los widgets se activan individualmente. Los controles de música envían teclas multimedia al sistema. La edición Full declara `android.permission.BIND_APPWIDGET` y consulta proveedores de widgets, incluidos los que no tienen icono. La vinculación normal pasa por el diálogo de Android cuando se requiere autorización. La actividad auxiliar es privada. Al cancelar se libera el identificador reservado. El tiempo y otros contenidos externos los gestiona la aplicación elegida. Penguin Shell no solicita ubicación ni acceso a notificaciones para mostrarlos.

El monitor y los widgets de rendimiento comparten lecturas en memoria mientras se usan. El launcher mide su propio proceso. Para la RAM global consulta a Android. Para la CPU global solo usa los contadores agregados de `/proc/stat` o la API `HardwarePropertiesManager` cuando el sistema lo permite. Si ambas fuentes están restringidas, muestra N/D y deja de consultarlas durante esa sesión. No necesita permisos adicionales.

La búsqueda de Inicio ordena las aplicaciones visibles en el dispositivo y descarta la consulta al cerrar el panel. Penguin Shell no la envía a ningún servidor ni la guarda en el historial de la terminal. El teclado que uses aplica su propia política de tratamiento de texto.

La vibración opcional de los choques usa el permiso normal `android.permission.VIBRATE`, que solo permite hacer vibrar el móvil. Android lo concede al instalar, sin preguntar. Se apaga en **Ajustes → Móvil → Movimiento** y respeta los ajustes de vibración del sistema.

La edición completa declara `android.permission.REQUEST_DELETE_PACKAGES` para abrir la confirmación del desinstalador del sistema. La pulsación larga muestra las opciones. Solo al tocar **Desinstalar** se vuelve a comprobar el identificador de la app, el perfil y las políticas de Android. No se ofrece para el launcher, aplicaciones del sistema ni perfiles de trabajo. Se añade una consulta limitada a los controladores de `ACTION_DELETE` para el esquema `package`.

Los estilos de icono **Simple** y **Un color** procesan localmente los iconos de Android. Para ver una ficha en la tienda se envía el identificador de la app al instalador indicado por Android, solo al solicitarlo y en el perfil personal. Si la tienda no puede atender la petición, aparece un aviso.

Las favoritas y ocultas se guardan en la configuración local. Las copias de seguridad pueden incluir estos identificadores. Ocultar una app solo afecta a la lista de Penguin Shell. La app sigue instalada y puede aparecer en Android, en notificaciones y en otros launchers. Para desinstalar hay que confirmar en Android. En un perfil de trabajo pueden aplicarse restricciones del administrador.

## Servidores y herramientas de red

Estas funciones solo están en la edición completa. La lista de servidores (nombre, dirección, usuario, puerto y grupo) y las órdenes favoritas se guardan **sin cifrar** en el almacenamiento privado de la aplicación. Penguin Shell nunca pide ni guarda contraseñas de servidores ni claves privadas.

- SSH funciona dentro de Debian, con su propio cliente. La clave se crea con `ssh-keygen` en `~/.ssh` y se protege con la contraseña que elijas. OpenSSH comprueba la identidad de cada servidor y pide confirmación la primera vez.
- Los servidores guardados se escriben en un fichero propio de `~/.ssh`, para que funcionen también `ssh`, `scp` y `git`. Las claves y ese fichero forman parte de las copias completas de Debian. Guárdalas en un lugar de confianza.
- El launcher solo se conecta cuando ejecutas una orden o mientras el panel de servidores está abierto, para comprobar cuáles contestan. Cada consulta va directa al equipo indicado, y las de `red` salen de los programas de Debian (`ping`, `dig`, `nc`, `curl`, `openssl`), que usan el DNS configurado allí.
- Las consultas de `red web` y `red cert` no envían datos tuyos ni guardan nada. `red cert` también enseña certificados que no son válidos, para poder revisarlos.
- Mira puertos solo en equipos tuyos o para los que tengas permiso.

## Órdenes de Android dentro de Debian

`open`, `lsapps`, `battery`, `torch` y otras órdenes del móvil también funcionan en las pestañas de Debian. El programa deja su petición en una carpeta privada del propio Debian y la app contesta ahí. No abre puertos ni conexiones que otra app pueda usar.

- La lista de órdenes admitidas es cerrada: `open`, `lsapps`, `browse`, `search`, `share`, `battery`, `device`, `torch`, `volume`, `brightness`, `wifi` y `bluetooth`. El portapapeles, las notas, las notificaciones, las llamadas y los ajustes de Penguin Shell quedan fuera.
- Un programa de Debian puede abrir una app o una página web con estas órdenes, y ver la lista de apps instaladas. Ejecuta solo guiones en los que confíes.
- Cuando falta un programa, la terminal pregunta antes de instalarlo. Se descarga con `apt`, que comprueba la firma de Debian.

## Penguin Archivos

Los resultados y selecciones permanecen en la memoria del programa. La búsqueda se limita a registros visibles de la carpeta personal, con límites de lectura y sin seguir enlaces simbólicos. Los ZIP incluyen los nombres relativos y el contenido seleccionado **sin cifrar**. Revisa las rutas antes de confirmar. Las búsquedas pueden mostrar información privada en pantalla. El shell puede guardar las órdenes en su historial.

Solo se consulta el portapapeles de Xfce al pedir un pegado. Usa huellas obtenidas de una fuente de confianza. Una coincidencia de SHA-256 permite contrastar los bytes con la referencia, sin acreditar la autoría del documento. El comando independiente es opcional, se guarda en la cuenta de Debian y se conserva si ya existe.

## Proyectos y versiones

Al fijar una carpeta se guarda su ruta relativa en `~/.local/share/penguin-archivos/pines.json`. Las versiones solicitadas se guardan en `~/.local/share/penguin-archivos/historial-v1/`. Incluyen ruta, hora, huella y contenido **sin cifrar**. Pueden permanecer aunque se borre o cambie el original. Una copia completa de Debian puede contenerlas. El catálogo de Archivos excluye esos directorios ocultos.

El proceso valida los componentes de la ruta sin seguir enlaces simbólicos, limita las lecturas y vuelve a comprobar el archivo durante las operaciones. Verifica los datos al escribir y al restaurar. Si una versión no coincide con los detalles abiertos, actualiza el listado antes de volver a intentarlo. SHA-256 ayuda a detectar daños. Otro proceso con el mismo acceso a la cuenta podría modificar tanto datos como huellas. PRoot no aísla entre sí los programas de esa cuenta.

**F8** es una ayuda visual limitada a Penguin Archivos y Proyectos. No bloquea el dispositivo, impide capturas ni cubre otras ventanas. Mousepad y Thunar tienen su propia configuración de historial. Al abrirlos, esas aplicaciones pasan a gestionar las rutas.

## Alcance

El paquete `org.nivoshell.penguinshell.xfce.beta` identifica la beta pública desde la 2.1.0. Las versiones 1.x y 2.0.x usan otros identificadores y se instalan por separado. Consérvalas hasta completar la [migración de documentos](docs/Guia.md#si-ya-usas-penguin-shell) y comprobar las copias.

Las herramientas del buscador de Xfce usan datos locales. El buscador de Xfce solo puede enviar destinos predefinidos al escritorio. El cuaderno comparte el almacenamiento privado de notas y tareas del launcher. Se solicita protección de pantalla en las pestañas Notas y Salida. El visor de salida omite las líneas de orden y queda bloqueado durante la entrada de contraseñas y las sesiones a pantalla completa. Un programa que imprima información sensible todavía puede exponerla. Usa un teclado de confianza y trata cualquier dato que copies al portapapeles como compartido con Android.

La instalación se hace con una APK de PenguinShell firmada fuera de GitHub Actions. Debian distribuye los paquetes que componen la imagen. Debian, Xfce y Google no firman ni certifican esta aplicación. Comprueba el [certificado y las sumas](RELEASE.md) antes de instalar. Mantén activas las protecciones de Android. Si la descarga está incompleta o falla la verificación, descártala.

La terminal de Debian y el escritorio se ejecutan como procesos de la misma aplicación. PRoot traduce rutas y simula usuarios sobre el kernel del teléfono. **Trata los programas de Debian como código con acceso a los datos y permisos de PenguinShell**. Un usuario Linux o un contenedor PRoot no constituye una frontera de seguridad frente a código hostil. No instales paquetes de procedencia dudosa.

## Controles de la aplicación

- La preferencia de inicio es local. Solo el valor exacto `xfce` de la edición completa activa el inicio automático. La selección de un destino no permite introducir comandos. El inicio de sesión no guarda ni rellena la contraseña del usuario.
- `ps-open` utiliza la ruta resuelta dentro de la carpeta personal, comprueba el tipo de archivo y elige un programa conocido. La extensión no garantiza que el contenido sea de confianza.
- Copia de seguridad automática deshabilitada. Solo la actividad principal se exporta. Sin permisos generales de almacenamiento, accesibilidad, contactos, micrófono o instalación de paquetes. El launcher consulta las aplicaciones que se pueden abrir.
- Los paquetes de iconos son aplicaciones instaladas por ti. PenguinShell lee sus imágenes y su lista de equivalencias, limitada a 60.000 entradas, y no ejecuta su código.
- El archivo de **Perfiles y copia** es texto sin cifrar. Incluye el nombre de usuario de la terminal, los alias y los identificadores de las apps ocultas. Al importar se valida completo y se muestran los alias antes de aplicarlos.
- La primera instalación verifica el SHA-256 de la imagen incluida antes de extraerla. El extractor limita número y tamaño de archivos, comprueba rutas y enlaces, y prepara el sistema en un directorio temporal. La identidad de la máquina y el usuario se crean en el dispositivo.
- La sesión gráfica utiliza TigerVNC en un socket de archivo privado en modo 0600. Se comprueba el UID del otro extremo desde Android. La autenticación VNC emplea un secreto temporal de ocho caracteres y el mecanismo clásico DES del protocolo. La protección depende del aislamiento local del sistema. Evita exponer o reenviar este socket. X11 usa una cookie aleatoria. Tanto X11 como el visor gráfico tienen TCP deshabilitado.
- En Android 13 y posteriores, se solicita al sistema ocultar el contenido en Recientes. La terminal y Xfce permiten capturas y grabación a través de Android. Comprueba qué información aparece antes de compartir pantalla. El instalador conserva el enmascaramiento de contraseñas. El visor solo mueve texto entre Android y Xfce cuando pulsas Copiar o Pegar. El modo Automático es opcional: mientras el escritorio está a la vista, los programas de Debian pueden leer lo que copies en Android, salvo los textos marcados como confidenciales. El sonido de Debian sale por un canal privado de la aplicación, sin red ni micrófono. El teclado que selecciones en Android puede procesar lo que escribas. La aplicación solicita desactivar el aprendizaje personalizado en el escritorio.
- La terminal conserva ajustes e historial locales. El invitado dispone de su directorio personal y, cuando existe, de la carpeta de la propia aplicación en `/mnt/shared`. Usa un nombre de usuario genérico y una contraseña exclusiva. Elimina las credenciales de los registros que decidas compartir.
- La red de Linux viene activada. La configuración de DNS heredada usa Quad9 y Cloudflare. Las consultas y las descargas pueden ser visibles para los servicios que utilices. La política de red de Android no controla por sí sola el tráfico de los programas nativos de Linux. `linux red off` limita sockets nuevos con el parche de PRoot, sin sustituir un cortafuegos.
- El selector del sistema concede acceso a una imagen. Se limita la lectura a 16 MiB y 64 megapíxeles, se reduce a un máximo de 1920 píxeles por lado y se guarda un JPEG nuevo en el directorio privado sin copias automáticas. Cambiar a fondo liso conserva la copia hasta pulsar **Eliminar foto guardada**. Las fotos y los temas personales no se incorporan al APK.
- Las órdenes del visor se aceptan por una lista cerrada de acciones sobre la terminal privada. El código de la barra no interpreta órdenes arbitrarias, ni instala LibreOffice por su cuenta. Las macros y documentos externos requieren las mismas precauciones que en un PC.
- Los enlaces web de Debian llegan por un canal privado de la app y se tratan como datos no fiables. Solo se admiten direcciones `http` y `https` sin usuario ni contraseña incluidos, se muestra el nombre real del sitio y Android no abre nada hasta que lo confirmas. Mientras el escritorio no está a la vista no se atiende ninguno.
- Firefox funciona con su aislamiento interno desactivado, porque sus filtros del sistema no son compatibles con PRoot y cerrarían las pestañas. Android sigue separando la app del resto del teléfono, pero una web que aprovechase un fallo de Firefox tendría el mismo alcance que cualquier programa de Debian: tu carpeta personal, la red y los permisos de PenguinShell. Firefox lo avisa con una barra que no se oculta. Mantenlo actualizado con APT y usa el navegador de Android para cuentas delicadas. Viene con uBlock Origin y sin telemetría ni estudios.
- El sonido y Firefox son paquetes de Debian sin modificar. Al crear la APK, APT comprueba la firma de Debian. En el teléfono se instalan sin red desde la propia app, protegidos por la firma de la APK. Esa instalación solo puede añadir paquetes, nunca quitarlos.
- **Mis textos** se guarda sin cifrar en el almacenamiento privado de la app, fuera del archivo de **Perfiles y copia**. Su ventana solicita protección de pantalla. No está pensado para contraseñas.
- **Captura** solo guarda la imagen de Xfce cuando la pides. No incluye avisos de Android, ubicación ni modelo del móvil. Desde ese momento otras apps con acceso a tus imágenes pueden verla.
- El visor utiliza el fotograma que ya tiene en memoria para desenfocar el área de los botones en Android 12 o superior. La aplicación no guarda capturas para aplicar el efecto.
- Los mandos llegan a Debian por un canal privado de la app, solo mientras el escritorio está abierto y a la vista. Debian no recibe acceso a los dispositivos de entrada de Android ni al USB, y un programa solo puede leer los botones y pedir vibración. Un Steam Controller que Android no reconozca se usa por USB después de aceptar la pregunta del sistema. La app no abre ningún otro aparato USB y no pide permiso de Bluetooth.
- Los programas 3D de Debian envían sus órdenes de dibujo a un proceso de la app por un socket privado en modo 0600, y ese proceso usa el controlador gráfico de Android con los mismos permisos que la app. No abre conexiones de red ni necesita permisos nuevos. Un programa hostil podría intentar aprovechar un fallo del controlador, igual que cualquier app que dibuje en 3D. Se apaga en **Más → Pantalla → Fluidez**.
- La app se conecta a la pantalla de Xfce por dos canales privados de su propio almacenamiento, los dos protegidos con una clave que cambia en cada sesión. El segundo solo envía movimientos y botones del ratón mientras un programa oculta el puntero. En ese momento la app también pide a Android el control directo del ratón conectado, y lo devuelve al salir del escritorio, abrir un menú, tocar la pantalla o reaparecer el puntero.
- El escritorio usa un directorio privado como `/dev/shm`. Consume espacio local, se renueva en cada sesión y queda fuera de las copias de Debian. Cuando Android impide leer `/proc/version`, se suministra una línea de compatibilidad con la versión numérica del kernel. El resto de `/proc` mantiene las restricciones del sistema. La aplicación no solicita root ni cambia la política de Android.
- El buscador que se abre al mantener pulsado **Más** en Xfce usa el catálogo local de apps visibles y abre cada aplicación mediante su identificador de paquete. La consulta se descarta al cerrar el panel y queda fuera del historial de la terminal. El campo solicita al teclado desactivar el aprendizaje personalizado y excluye su contenido del autocompletado. Desde Android 11 también solicita excluirlo de la captura de contenido. El comportamiento final depende del teclado que utilices. La aplicación que abras puede aparecer en los elementos recientes de Android.
- **Prompt corto** oculta el usuario y el equipo en las nuevas líneas. Una ruta, el historial y la salida de los comandos todavía pueden revelar información personal.

## Intercambio de archivos con Android

El panel solicita protección de pantalla a Android mientras muestra el cuaderno, la salida o los archivos. Pide documentos mediante el selector del sistema sin conservar autorizaciones persistentes. Para la lectura de Android solicita archivos locales. El destino de una exportación puede sincronizarlo con otro equipo o servicio. Las rutas y sumas solo se copian al tocar el botón correspondiente. Se marcan como contenido sensible en el portapapeles de Android. Los campos del cuaderno siguen usando el almacenamiento local del launcher.

El listado recorre la carpeta personal mediante descriptores de directorio y excluye entradas ocultas y enlaces simbólicos. La importación crea archivos nuevos con permisos 0600. Antes de exportar, guarda y cierra los documentos que otros programas puedan modificar. Las comprobaciones de identidad, tamaño y fecha ayudan a detectar cambios durante la lectura, pero las aplicaciones del entorno comparten usuario y pueden modificar los archivos. Si se interrumpe el proceso, revisa el destino y comprueba las sumas antes de confiar en la copia.

**Verificar SHA-256** calcula SHA-256 en el dispositivo y compara el contenido leído. Usa una referencia obtenida de una fuente de confianza. Dos archivos iguales pueden contener el mismo programa dañino. Para verificar una APK comprueba también el certificado de firma.

## Copias y exportaciones

El ZIP de documentos incluye contenido visible de la carpeta personal. Se recorre desde un directorio abierto, sin seguir enlaces simbólicos y con límites de profundidad y metadatos. Los datos se escriben directamente en el destino elegido. La copia de Debian permite restaurar el entorno y puede incluir información sensible oculta. Ninguno de los dos formatos se cifra automáticamente. El proveedor de almacenamiento elegido puede sincronizarlo con la nube. Si se cancela una escritura, puede quedar una copia incompleta en el destino. Comprueba que el resultado se puede abrir antes de utilizarlo como copia de seguridad.

## Mantenimiento y revisión

La APK conserva el Debian instalado. Revisa las actualizaciones de los paquetes desde la terminal del invitado.

APT se configura con HTTPS y las claves de archivo de Debian. El usuario `root` de Debian es simulado. En PRoot, APT realiza sus descargas sin separar privilegios con el usuario `_apt`. Conserva las comprobaciones de firmas. Para actualizar desde una terminal de Debian, revisa los cambios que proponga APT antes de confirmarlos.

```sh
sudo apt update && sudo apt upgrade
```

[El inventario](packaging/packages.tsv) identifica los 394 paquetes binarios y sus 260 combinaciones de fuente y versión. Antes de publicar, revisa las actualizaciones disponibles y comprueba que los destinatarios pueden obtener las fuentes correspondientes a los binarios distribuidos. Las pruebas funcionales y de integridad no certifican la ausencia de fallos.

Si observas un problema, guarda solo la versión de Android, el modelo, la versión de PenguinShell y los pasos mínimos para reproducirlo. Evita adjuntar tu directorio personal, contraseñas, claves, historial o copias completas de Debian.
