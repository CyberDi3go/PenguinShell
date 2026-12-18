# Penguin Archivos · Penguin Shell 2.0 · Compilación 36

Herramientas locales para los documentos de la carpeta personal de Debian. Se distribuyen bajo GPL v3 o posterior.

## Primer uso

En el launcher abre `xfce buscar` y busca **Penguin Archivos**. También puedes abrir una terminal dentro de Xfce y ejecutar `ps-archivos`. Si acabas de actualizar, inicia una sesión de escritorio nueva después de guardar tu trabajo. No hace falta reinstalar Debian.

- **Recientes** y **Grandes** muestran los archivos visibles ordenados por fecha o por tamaño. Busca varias palabras de la ruta en cualquier orden, incluso sin tildes.
- **Texto** busca frases en textos UTF-8. Pulsa **Buscar**, abre una línea y usa las flechas de la vista, **F3** o **Mayús + F3** para pasar de una coincidencia a otra. La vista muestra el contexto aunque la línea esté al final de un registro largo.
- **Duplicados** calcula SHA-256 cuando coinciden los tamaños. Cada grupo reúne copias con la misma huella. Los originales se conservan.
- **Proyecto** abre la carpeta del documento en Thunar y una terminal de Xfce en ese mismo directorio. **Carpeta** abre solo Thunar. El contenido del archivo no se ejecuta.
- **SHA-256** permite pegar una suma de referencia de 64 dígitos hexadecimales con **Ctrl + V** desde el portapapeles de Xfce. Se vuelve a leer el archivo antes de comparar. Confía en el resultado solo si conoces el origen de la referencia.
- Marca dos textos con las casillas, el botón derecho o **Espacio**. Pulsa **Comparar** para ver lo que quita o añade el segundo respecto al primero. La selección se mantiene entre vistas.
- Para compartir una selección, pulsa **Crear ZIP**, revisa las rutas y confirma. El paquete se crea en `~/` y se comprueba leyendo cada entrada y contrastando sus bytes con la huella calculada al copiar. El ZIP se guarda **sin cifrar**. Para sacarlo a Android, abre `panel archivos` en el launcher, elige **Intercambio**, vuelve a la carpeta personal y pulsa **Actualizar**. Toca el ZIP y elige **Guardar en Android**.

**Ctrl + 1 a 4** cambia de sección, **Ctrl + F** activa el filtro, **F5** actualiza, **Ctrl + D** compara y **Ctrl + B** prepara un ZIP. **Esc** vuelve atrás o solicita la cancelación. Arrastra para desplazarte y mueve el texto de lado para revisar líneas largas.

## Proyectos y versiones

En **Penguin Archivos**, pulsa **Proyectos** o **Ctrl + P**. En Xfce también tienes **Penguin Proyectos** y los accesos `ps-archivos --proyectos` y `ps-archivos --versiones`.

1. Elige **+ Proyecto** para crear una carpeta con un README, Documentos, Recursos y Entregas. El nombre tiene que estar libre. La estrella fija hasta 24 carpetas. Pulsa **Espacio** para alternar la estrella de la fila seleccionada.
2. Pulsa el nombre para limitar la búsqueda a esa carpeta. La cruz del filtro vuelve a la carpeta personal. **Abrir** o **Ctrl + T** abre Thunar y la terminal en la ubicación elegida.
3. **+ Nota** o **Ctrl + N** crea un archivo en la carpeta elegida. Puedes cambiar de plantilla con **Tab** antes de crearlo. En Proyectos, **Ctrl + Mayús + N** crea otro proyecto.
4. Abre el archivo en la lista. **Ctrl + S** propone guardar una versión de los bytes que ya están en disco. **Ctrl + E** ofrece guardar una versión y después abrir el original en Mousepad para editarlo. Admite texto UTF-8 de hasta 2 MiB. Cuando termines de escribir guarda en Mousepad y vuelve a Archivos con **F5** para actualizar la lista.
5. Con **Ctrl + H** abre el historial de ese documento o, desde la lista, todas las versiones. Puedes revisar la huella, comparar textos con **Cambios** y recuperar un archivo nuevo en `~/`. También funciona si falta el original. Comprueba el contenido recuperado antes de utilizarlo.

Las versiones se crean a petición y permanecen **sin cifrar** dentro de tu cuenta. El límite es de 256 MiB por archivo, 512 versiones y 1 GiB de espacio total, con una reserva de 64 MiB libres. Al alcanzar un límite se conservan las versiones existentes. No hay limpieza automática. Para el almacenamiento y las limitaciones consulta [Seguridad](../../SECURITY.md).

Pulsa **F8** para cubrir esta ventana o volver a verla. En la lista de Archivos también puedes tocar el icono de carpeta de la esquina superior. Esta función no bloquea la sesión.

## Terminal de Debian

En Xfce, `ps-archivos ayuda` muestra las órdenes. Para usarlas sin el escritorio, pulsa **Guía → Guardar comando para Debian** una vez. Se crea una copia independiente en `~/.local/bin/ps-archivos`, sin editar la configuración del shell ni sobrescribir una copia anterior. Esa copia no se actualiza al cambiar de APK. Si la anterior coincide exactamente con la 35, vuelve a pulsar el botón y utiliza la nueva ruta `~/.local/bin/ps-archivos-36`. Desde una terminal Debian puedes ejecutar lo siguiente.

```bash
~/.local/bin/ps-archivos -n 10 grandes
~/.local/bin/ps-archivos texto "fecha de entrega"
~/.local/bin/ps-archivos --json duplicados
~/.local/bin/ps-archivos diferencias Documentos/inicial.txt Documentos/final.txt
~/.local/bin/ps-archivos sha256 ./informe.pdf
~/.local/bin/ps-archivos zip ./informe.pdf ./notas.txt
```

Ejemplo de uso en una terminal de Xfce con un proyecto nuevo.

```bash
ps-archivos proyecto "Taller"
ps-archivos fijar "Taller"
ps-archivos proyectos
ps-archivos nuevo informe "Taller/Documentos/Entrega.md"
ps-archivos guardar "Taller/Documentos/Entrega.md"
ps-archivos --json -n 10 --pagina 1 versiones
```

Para una versión concreta sustituye `ID` por su identificador de 16 dígitos hexadecimales en `ps-archivos verificar ID`, `ps-archivos cambios ID` o `ps-archivos recuperar ID`. Repetir `fijar` quita la carpeta de favoritos.

Las rutas sin prefijo parten de la carpeta personal, como las rutas de los resultados. Usa `./` para la carpeta actual dentro de tu cuenta. También se admiten rutas absolutas dentro de la carpeta personal. Para nombres que empiezan por un guion, coloca `--` antes de las rutas. Puedes invocar la copia con `/usr/bin/python3 -I ~/.local/bin/ps-archivos ayuda`.

## Alcance y privacidad

Se excluyen rutas ocultas, enlaces simbólicos y nombres incompatibles con Intercambio. El índice reside en memoria. No hay telemetría ni servicio propio en segundo plano. Los programas de la misma sesión de Debian comparten permisos. El historial de tu terminal puede guardar órdenes y las búsquedas se ven en pantalla. El inicio de sesión crea dos lanzadores XDG temporales y un comando de sesión, sin instalar paquetes ni cambiar el panel personal.

Las búsquedas tienen límites para acotar la memoria y las lecturas. Una indicación de revisión parcial significa que los resultados pueden estar incompletos.

| Operación | Límite |
| --- | --- |
| Catálogo | 12.000 archivos, 48.000 entradas visitadas, 32 niveles y 4 MiB de rutas |
| Carpetas adicionales del escritorio | Hasta 2.048 rutas o 1 MiB durante la lectura del catálogo |
| Texto | 2 MiB por archivo, 64 MiB por búsqueda, 300 líneas coincidentes. Se omiten líneas de más de 65.536 caracteres |
| Vista previa normal | 64 KiB o 600 líneas |
| Comparación | 256 KiB y 2.000 líneas por archivo, salida acotada |
| Duplicados | 1 GiB de lecturas por análisis |
| ZIP | 4.096 archivos, 1 MiB de nombres y una reserva prevista de 64 MiB libres |

Una cancelación normal limpia la copia temporal. Un cierre forzado podría dejar un archivo oculto incompleto. La publicación del ZIP y del comando requiere que el sistema admita `renameat2` con `RENAME_NOREPLACE`. La herramienta rechaza la escritura si esa operación no está disponible. Conserva una copia independiente de tus documentos importantes.

## Ensayo local y ensamblado

Desde esta carpeta, en Linux de 64 bits con Python 3.12 o 3.13, Bash, GNU coreutils, X11, Cairo, Pango, Java y Android SDK Build Tools 36.0.0, define `ANDROID_HOME`, `PS_BASE_APK` y `PS_PREVIOUS_APK` con rutas absolutas. Usa la 34 firmada como base y la 35 firmada como referencia de comparación. No se necesitan credenciales para construir y revisar la versión sin firmar.

```bash
set -eu
export ANDROID_HOME PS_BASE_APK PS_PREVIOUS_APK
test -x "$ANDROID_HOME/build-tools/36.0.0/apksigner"
test -f "$PS_BASE_APK"
test -f "$PS_PREVIOUS_APK"
salida=$(mktemp -d)
PYTHONPATH=src:. /usr/bin/python3 -B -m unittest discover -s tests -v
PYTHONPATH=src:. /usr/bin/python3 -B demo.py
python3 -B integrate.py --out "$salida/start-xfce"
python3 -B assemble.py --base "$PS_BASE_APK" --start "$salida/start-xfce" --out "$salida/unsigned.apk"
```

`demo.py` genera vistas de la interfaz con datos sintéticos en `preview/`. No son capturas de Android. `integrate.py` empaqueta solo el código fuente del programa. La compresión puede variar según la versión de zlib. `assemble.py` exige la suma y la firma de la 34, compara las 151 entradas que deben permanecer idénticas, verifica el manifiesto con aapt2 y comprueba la alineación de 16 KiB. La salida requiere firma del canal para poder actualizar una instalación real.

En una copia del proyecto con sus insumos originales se puede ejecutar `python3 packaging/verify.py RUTA_APK --isolated` desde la raíz para comprobar la entrega firmada. Añade `--unsigned` solo para validar una salida previa a la firma. Mantén las claves y sus contraseñas fuera de los archivos del proyecto.
