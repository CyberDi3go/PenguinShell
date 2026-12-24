# Penguin Shell · Guía de uso

[Portada](../README.md) · [English guide](Guide.md) · [Verificar la beta](../RELEASE.md)

La interfaz está en español. Las capturas de Android usan datos de prueba. La captura de Xfce muestra una sesión local con el panel personalizado.

[Instalación](#primer-inicio)　·　[Móvil](#móvil)　·　[Widgets](#widgets)　·　[Monitor](#monitor-de-rendimiento)　·　[Gestos](#gestos-de-terminal)　·　[Comandos](#manual-de-comandos)　·　[Xfce](#control-del-escritorio)　·　[Archivos](#pasar-un-archivo-entre-android-y-linux)　·　[Copias](#guardar-tus-archivos-fuera-del-móvil)

## Primer inicio

1. Comprueba el nombre, el SHA-256 y la firma de la APK con la [ficha de verificación](../RELEASE.md). Instálala y ábrela como cualquier otra app. Si ya usas Penguin Shell, [consulta cómo conservar tus archivos](#si-ya-usas-penguin-shell).
2. Escribe una orden de la tabla y pulsa Intro. Para Linux reserva **3 GiB libres** después de instalar. Espera mientras se extrae Debian y crea una cuenta local con contraseña propia.
3. En `settings` abre **Inicio predeterminado** y elige qué ver al pulsar Inicio. Para usar Penguin Shell como launcher del sistema escribe `setdefault` y confirma en Android. Puedes probarla antes de cambiar el inicio.

| Quiero… | Escribo en Penguin Shell | Para volver |
|---|---|---|
| Lanzar aplicaciones flotantes | `movil` | Icono de Terminal |
| Usar Debian en consola | `linux` | `exit` en Bash |
| Abrir el escritorio | `xfce` | Más → Volver al inicio |
| Localizar una opción | `settings` | Listo |
| Tomar notas o verificar un archivo | `panel` | Atrás |

> **Para salir a otro launcher** mantén tres dedos en la terminal durante 0,8 s o escribe `home`. Guarda el trabajo antes de cerrar las sesiones de Linux.

## Móvil

| En Inicio | Con el dedo | Con teclado |
|---|---|---|
| Ver todas las apps | Desliza ↑ desde un hueco | Ctrl + D |
| Ver las notificaciones de Android | Desliza ↓ desde un hueco en Inicio | — |
| Buscar sin abrir el cajón | Desliza ← o → desde un hueco en Inicio | Ctrl + F |
| Acercar los iconos al pulgar | Toca dos veces un hueco en Inicio | — |
| Recorrer el cajón | Desliza ↑ o ↓, también sobre los iconos | Rueda, Av Pág y Re Pág |
| Filtrar dentro del cajón | Toca la barra de abajo o desliza ← o → desde un hueco | Ctrl + F |
| Abrir una app | Toca su icono | Flechas o Tab e Intro |
| Abrir opciones | Mantén hasta completar el aro | Mayús + Intro o Menú |
| Cerrar el filtro o salir del cajón | Tira ↓ desde el principio del cajón o pulsa Atrás | Esc |

Si empiezas sobre un icono o un widget, lo arrastras. En el cajón, arrástralo hacia un lado. Para buscar, empieza entre los iconos y lejos de los bordes laterales para evitar el gesto Atrás de Android. Si el móvil impide que Penguin Shell abra el panel de notificaciones, desliza hacia abajo desde el borde superior de la pantalla.

Con un lector de pantalla, la acción **Abrir notificaciones de Android** también está disponible en Inicio.

<p align="center">
  <a href="guide/search.png"><img src="guide/search.png" width="29%" alt="Búsqueda rápida"></a>
  <a href="guide/actions.png"><img src="guide/actions.png" width="29%" alt="Acciones de una app de prueba"></a>
  <a href="guide/monitor.png"><img src="guide/monitor.png" width="29%" alt="Monitor con valores de ejemplo"></a>
</p>

### Iconos de goma

Acorrala un icono contra un borde y se aplastará bajo el dedo. Si hay varios en fila, se reparten el espacio hasta que uno se escapa. Al soltarlo recupera su forma con un rebote suave. Los toques y los golpes se notan en el dedo si tienes activada la vibración breve en **General**.

| En un hueco del inicio | Qué ocurre |
|---|---|
| Mantener pulsado | Un imán los junta bajo el dedo, con una luz difusa que lo sigue |
| Soltar | Se separan con suavidad y la luz se apaga poco a poco |

En **Ajustes → Móvil → Movimiento**, elige cómo se mueven: **Flotar**, **Gravedad**, **Orden** (cuadrícula fija) u **Órbita** (anillos que giran despacio). En Orden y Órbita puedes lanzar un icono y volverá a su sitio. En Orden, déjalo sobre otro para cambiar el orden. Desde ahí también se ajustan la **Elasticidad** y la **Máxima fluidez** de hasta 120 FPS.

**Físicas** las enciende o las apaga todas a la vez. Apagadas, los iconos del inicio y del cajón se quedan quietos y en orden aunque agites o inclines el móvil, y puedes arrastrar uno del inicio para cambiarlo de sitio. Al encenderlas vuelve todo como lo tenías. Vienen encendidas. Desde el terminal, `set icon-physics off`.

**Conexiones** une los iconos cercanos, y también los une con tu dedo cuando usas el imán. Elige entre **Línea**, **Energía**, **Goma**, **Puntos**, **Constelación** o **Ninguna**. Cada opción se ve en movimiento. Desde el terminal, `set link-style line|elastic|energy|dots|stars` y `set icon-links off`.

Si prefieres más espectáculo, **Efectos** reúne el movimiento vistoso, con rebotes más largos y giro, la respuesta al tocar el fondo, la luz y la sombra. De serie están activas la sombra y la respuesta al tocar el fondo, que aparta los iconos cercanos y enciende una luz suave. Desde el terminal, `set icon-lively on`.

### Respuestas en la búsqueda

La búsqueda rápida calcula sobre la marcha, sin conexión. Toca una respuesta para copiarla.

| Escribe | Obtienes |
|---|---|
| `192.168.10.77/26` | Red, equipos, primera y última dirección, difusión y máscaras. También IPv6 |
| `12 GiB / 100 Mbps` | Tiempo de transferencia |
| `15% de 350`, `(125 + 35) * 1,21` | El resultado |
| `puerto 443`, `puerto ssh` | El servicio o su puerto habitual |
| `http 502`, `exit 137` | Qué significa el código |
| `chmod 750`, `0xFF`, `unix 1700000000` | Permisos, bases numéricas y fecha |
| `wifi`, `vpn`, `adb`, `batería` | Acceso a esa pantalla de Ajustes de Android |

### Prueba el giro de los iconos

Activa **Ajustes → Móvil → Movimiento → Gravedad** y el estilo vistoso. Lanza un icono agarrándolo un poco por encima del centro. Repite desde abajo para invertir el sentido del giro. Los roces también lo hacen girar. Al frenarse conserva el ángulo final. Los widgets permanecen legibles. Con los dos activos, el cajón también se amontona en vez de recorrerse.

Deja el móvil quieto, ligeramente inclinado, hasta que se asiente el montón. El cajón filtra pequeñas oscilaciones del sensor y deja de recalcular los contactos una vez en reposo. Inclina el teléfono hacia el otro lado para que vuelvan a rodar. Si quieres probar solo la inclinación, baja **Sensibilidad al agitar** a cero.

### Inicio y aspecto

Escribe `movil` en la línea de Penguin Shell o pulsa **Ajustes → Inicio predeterminado → Abrir Móvil**. Para abrir siempre en esta pantalla al arrancar, elige **Móvil** en ese mismo apartado. **Ctrl + Mayús + M** alterna entre Móvil y Terminal cuando el indicador está disponible.

La hora, la batería y las notificaciones de Android se ven por defecto. Para ocultarlas en el inicio táctil y el cajón, desactiva **Ajustes → General → Barra de estado de Android**. Al ocultarlas, los iconos pueden tocar el borde superior de la pantalla. Rodean los recortes de cámara que Android comunique a la aplicación. La barra de búsqueda del cajón conserva su zona de escritura.

En la misma pantalla, **Barra de navegación de Android** controla la barra inferior. Vale para el inicio táctil y para la terminal. Las cuatro combinaciones de visibilidad son independientes. Al volver con Atrás, cerrar el teclado o regresar de un menú, el launcher recupera el estado elegido. Un [gesto del sistema desde el borde](https://developer.android.com/develop/ui/views/layout/immersive) puede mostrar brevemente las barras encima de la pantalla.

En **Original**, cada app conserva su dibujo y sus colores. Los tres estilos añaden un reflejo, sombra interior y borde fino. El efecto se calcula al preparar la imagen y se conserva en memoria. Los iconos adaptativos usan un único recorte circular en todos los estilos. Si una aplicación ya incluye un fondo cuadrado redondeado con margen transparente, el launcher ajusta ese fondo al disco cuando detecta una zona central rellena. Protege las siluetas, las letras y las insignias del perfil de trabajo. El aro al arrastrar y el progreso de pulsación larga recorren el borde del propio icono.

Al entrar en Móvil se preparan primero las favoritas y después el resto del catálogo, por lotes en segundo plano. El inicio, el cajón y la búsqueda reutilizan las mismas imágenes. Si abres el cajón inmediatamente después de arrancar, las apps pendientes se distinguen por su inicial y un color. Cada imagen ocupa su lugar cuando Android la entrega. La carga se suspende al dejar Móvil y se conservan las imágenes válidas mientras vive esa pantalla. El presupuesto de píxeles de las apps es de 12 MiB, o 5 MiB en equipos de poca memoria. Las iniciales temporales usan hasta 512 KiB.

De serie, el inicio táctil muestra el fondo de pantalla de Android. Si lo cambias desde la galería, cambia también en Penguin Shell. El launcher no lee ni guarda esa imagen, y no necesita permisos. En **Ajustes → Apariencia → Fondos** ajustas su oscuridad o eliges otro: **Foto** (una copia privada solo para Móvil), **Terminal**, **Negro**, **Niebla**, **Dunas**, **Órbita** o **Aurora**. Para cambiar a la vez el fondo, el acento, el cristal y el tema de la terminal, usa **Ajustes → Apariencia → Estilos**. Aurora mueve tres luces difuminadas en un ciclo de 84 segundos. Se detiene al abrir el cajón, al perder el foco y cuando Android activa el ahorro de batería. La opción inicial es Negro. Terminal comparte el fondo de esa interfaz. Con Foto, elige una imagen de tu galería y ajusta el desenfoque de 0 a 32 y la oscuridad de 0 a 90 %. Pon ambos a cero para ver la imagen nítida y sin atenuación, salvo la pequeña zona de contraste de la barra de estado cuando se muestra.

Android da acceso a la foto elegida. Penguin Shell guarda una copia privada optimizada, sin conservar los metadatos de la foto original. Admite imágenes de hasta 16 MiB. Puedes cambiar de fondo y recuperar la copia. **Eliminar copia** solo borra la imagen que Móvil ha guardado en la aplicación.

- Estos son los gestos de fábrica. En **Ajustes → Móvil → Gestos** puedes dar otra acción a deslizar arriba, abajo, a la izquierda o a la derecha, tocar dos veces y mantener pulsado el fondo: cajón, búsqueda, notificaciones, terminal, escritorio Debian, ajustes, monitor de rendimiento, siguiente perfil, linterna, acercar las bolitas al pulgar o nada. Tocar dos veces las acerca de serie, y otros dos toques las devuelven a su sitio. Al mantener pulsado también puedes elegir el imán de iconos, que es la opción inicial. Desde la terminal, prueba `set swipe-right terminal` o `set double-tap profile`.
- En Inicio, desliza **hacia la izquierda o la derecha** en un hueco entre los iconos o pulsa **Ctrl + F** para buscar sin abrir el cajón. Verás hasta cinco sugerencias locales a medida que escribes. Puedes usar iniciales, omitir tildes o equivocarte en una letra. Toca el resultado, o elígelo con las flechas y pulsa Intro. Una pulsación larga muestra sus opciones.
- Desliza **hacia arriba** en un hueco o pulsa **Ctrl + D** para abrir el cajón. El cajón sigue a tu dedo: si vuelves atrás antes de soltar, no se abre, y puedes cogerlo a medio camino. Para salir, tira hacia abajo desde el principio. En **Ajustes → Móvil → Gestos** puedes activar la lupa y los nueve puntos por separado. Ambos vienen ocultos.
- Dentro del cajón, desliza hacia arriba o hacia abajo para recorrerlo. La barra de búsqueda está siempre a la vista en la parte de abajo y sube con el teclado. También se abre con un gesto lateral en un hueco o con **Ctrl + F**. Al escribir aparecen antes las apps cuyo nombre empieza por ese texto. Tira hacia abajo desde el principio o pulsa Atrás para cerrar el filtro. Repite el gesto para volver a las favoritas.
- La **espiral** abre Debian con Xfce. **Terminal** vuelve al indicador de órdenes. La **llave inglesa** abre los ajustes. En el inicio pueden flotar hasta 50 favoritas junto a estos accesos. Si no caben a su tamaño, todos los iconos se reducen por igual.
- Toca una aplicación para abrirla. **Arrastra y suelta** con impulso para lanzarla. Todos los iconos pueden chocar entre sí y rebotar en los bordes. Un segundo dedo cancela el gesto. Un lanzamiento descentrado añade giro. Los roces transfieren parte del impulso a los otros iconos.
- En **Ajustes → Móvil → Movimiento**, arrastra un icono de la vista previa para probar la intensidad. La muestra se detiene a los cuatro segundos y no utiliza el acelerómetro. **Luz en movimiento** añade una estela suave de color al lanzar un icono. Viene apagada. Se activa con `set icon-light on`. El ahorro de batería prescinde de ella.
- **Mantén pulsada** una aplicación hasta completar el anillo para añadirla a favoritas, ocultarla, abrir su información o consultar la tienda de origen. Si la app es desinstalable, **Desinstalar** abre directamente la confirmación de Android. Puedes cancelar sin perder la posición en el cajón. La tienda solo se abre si Android identifica un instalador compatible del perfil personal.
- El mismo menú enseña hasta cuatro **accesos rápidos** de la app, como «Escribir» en el correo. Android solo los entrega a la pantalla de inicio predeterminada.
- **Grupos.** En el menú de una app, elige **Poner en un grupo** y escribe un nombre. En el inicio aparece una bolita con sus apps. Tócala para abrirlas y mantenla pulsada o pulsa **Editar** para cambiar el nombre o las apps. **Quitar del inicio** conserva el grupo en el cajón con nombres. Son los mismos grupos que usa la orden `tag` del terminal. Caben hasta 12 en el inicio.
- **Cajón.** Todas tus apps flotan en un único espacio, por orden alfabético. Se recorre con el dedo y sigue con inercia al soltarlo. Al buscar, se recolocan por encima del teclado y vuelven a su sitio al cerrarlo. Las bolitas se apartan a su paso, chocan entre ellas y vuelven a su sitio. Arrastra una hacia un lado para lanzarla, o mantén pulsado un hueco para atraer las que estén cerca. Desliza el dedo por las **letras** del borde derecho para llegar a una app. En **Ajustes → Móvil → Cajón** puedes cambiarlo por una cuadrícula con el nombre de cada app y tus grupos arriba. Desde el terminal, `set drawer-style names` y `set letter-rail off`.
- **Linterna.** Elígela como acción de un gesto en **Ajustes → Móvil → Gestos** o búscala por su nombre. No necesita permisos ni abre la cámara.
- En **Ajustes → Apariencia → Iconos**, prueba el tamaño entre 28 y 80 dp (80 dp de fábrica, se conserva tu elección al actualizar). En **Móvil → Movimiento** se ajusta la intensidad entre el 60 y el 140 %. Todos los iconos tienen fondo circular. En **Estilo**, **Original** conserva el dibujo de cada app, **Simple** separa el símbolo cuando es legible y elige un fondo a juego, y **Un color** dibuja los iconos con tu acento. Si tienes instalado un paquete de iconos compatible, puedes elegirlo ahí mismo. Las apps que el paquete no incluye conservan su icono. En **Aplicaciones → Ocultas** puedes volver a mostrar las aplicaciones.
- El inicio táctil se abre en vertical. Con **Rotación automática** sigue la orientación permitida por Android. En ventanas múltiples y pantallas grandes el sistema puede decidir la orientación. Al pasar al escritorio o a la terminal se restaura la orientación anterior.
- En reposo los iconos flotan despacio. Girar lentamente el teléfono deja que sigan a su ritmo. Una sacudida o un toque seco en la carcasa les da impulso y después vuelven a flotar despacio. Activa **Gravedad** para que se acumulen y rueden al inclinar el teléfono. Al girar el móvil, la gravedad sigue la inclinación física incluso con la rotación de pantalla bloqueada. En plano se detiene el empuje. Una sacudida les da impulso. Sin acelerómetro se conservan el movimiento y los lanzamientos con el dedo.
- En **Ajustes → Móvil → Movimiento → Sensibilidad al agitar**, el valor inicial es el 100 %. Si saltan al caminar, prueba el 70 %. Al 0 % se desactivan los impulsos de sacudidas y golpes. La gravedad por inclinación y los lanzamientos con el dedo se conservan. En Flotar al 0 % se desconecta el acelerómetro. El máximo es el 150 %. También puedes usar `set shake-sensitivity 70` o restablecerla con `set shake-sensitivity default`.
- **Ajustes → Móvil → Movimiento → Vibración al chocar** hace vibrar el móvil cuando un icono choca con otro o con un borde, y mientras lo agitas. Cuanto más fuerte es el golpe, más se nota. Viene activada y necesita la vibración breve de **General**. Los roces suaves no vibran. La fuerza final depende del motor de vibración del móvil.
- Los iconos apuntan a 60 FPS al moverse y 30 al flotar, según la pantalla. En **Ajustes → Móvil → Movimiento → Con ahorro de batería**, elige **Igual**, **Más lento** (30 y 15 FPS respectivamente) o **Quietos**. La exploración táctil de accesibilidad y la desactivación de animaciones mantienen los iconos quietos.
- **Las que más abres.** Encima de la barra del cajón hay hasta cinco apps que abres a menudo y no tienes en el inicio. El recuento no sale del móvil y las apps ocultas nunca aparecen. Se apaga en **Ajustes → Móvil → Cajón** o con `set drawer-frequent off`.
- **Cerrar tirando.** Los menús, los grupos, la búsqueda, los paneles y los Ajustes siguen a tu dedo. Tira hacia abajo desde el principio para cerrarlos. Si sueltas pronto, vuelven a su sitio.
- **Deshacer.** Al quitar una favorita, ocultar una app o borrar un grupo, un botón te deja recuperarlo durante unos segundos.
- Con teclado, mueve la selección con las flechas o Tab y pulsa Intro para abrir. Usa Mayús + Intro, la tecla Menú o clic secundario para ver las opciones. Esc cierra la búsqueda o el cajón.

## Terminal y escritorio

La terminal arranca con el indicador de órdenes sobre fondo negro, sin cabecera ni barra inferior. **Mantén dos dedos en la terminal o escribe `settings`** para abrir los ajustes.

- Abre el escritorio con `xfce`, `debian-ui` o **Ajustes → Linux → Abrir Xfce**.
- En **Ajustes → Inicio predeterminado**, elige **Terminal**, **Móvil** o **Xfce** para el arranque y el botón **Inicio**. Si Penguin Shell es el launcher predeterminado de Android, pulsa Inicio para regresar a ese destino. Volver desde **Recientes** conserva la pantalla en la que estabas. Inicio conserva las sesiones y el borrador de la terminal. Si ya enviaste la orden `movil`, al volver verás la línea de entrada vacía. Las solicitudes de credenciales y los avisos de consola requieren tu intervención.
- En Xfce, pulsa el [icono de deslizadores](#control-del-escritorio) para abrir **Más**. Para regresar a Móvil o Terminal, usa **Volver al inicio**. Si la sesión sigue activa, escribe `xfce` para recuperar las ventanas.

## Penguin Proyectos

Busca **Penguin Proyectos** en `xfce buscar` o escribe `ps-archivos --proyectos` en la terminal de Xfce. Tras actualizar, guarda tu trabajo y vuelve a iniciar la sesión del escritorio para cargar los menús nuevos.

- Pulsa **+ Proyecto** para crear un espacio con un README y las carpetas Documentos, Recursos y Entregas. Una estrella fija la carpeta al principio. **Abrir** inicia el gestor de archivos y una terminal en ella.
- Abre un documento desde Archivos y pulsa **Editar**. Tras confirmar, Penguin guarda y verifica una copia local antes de abrir el original con Mousepad. Actualiza la lista con **F5** después de guardar los cambios.
- Con **Ctrl + H** puedes revisar versiones, comparar textos y recuperar una copia en tu carpeta personal. Las versiones son manuales y se guardan **sin cifrar**. Conserva también una copia de seguridad independiente.

## Penguin Archivos en Xfce

En el launcher escribe `xfce buscar` y busca **Penguin Archivos**. También puedes ejecutar `ps-archivos` en la terminal de Xfce. En **Texto**, salta a una coincidencia con **F3**. Desde la vista de un archivo, **Proyecto** abre la carpeta y una terminal en ella. Marca dos textos para compararlos o crea un ZIP de una selección de documentos. El ZIP se verifica y se guarda **sin cifrar** en la carpeta personal.

Para disponer de las mismas operaciones desde Debian sin escritorio, elige **Guía → Guardar comando para Debian**. Ejecuta `~/.local/bin/ps-archivos ayuda`.

| Atajo en Penguin Archivos | Acción |
|---|---|
| Ctrl + 1 a 4 · Ctrl + F · F5 | Cambiar de sección, filtrar y actualizar |
| F3 · Mayús + F3 | Coincidencia siguiente o anterior |
| Espacio · Ctrl + D · Ctrl + B | Marcar, comparar o preparar un ZIP |
| F8 · Esc | Cubrir el contenido de esta herramienta o volver atrás |

**Duplicados** agrupa archivos por tamaño y SHA-256. Conserva los originales. F8 solo cubre la vista de Archivos y Proyectos. Las otras ventanas y las capturas del sistema siguen disponibles.

## Buscar un ajuste

Escribe `settings` en la terminal y pulsa Intro. Con un teclado físico, **Ctrl+F** activa la búsqueda en la página inicial de Ajustes. Busca `zip exportar` y pulsa **Intro** o toca **Linux** para ir a la tarjeta de exportación. Si hay varios resultados, elige uno. También puedes usar Intro del teclado numérico. Para crear el archivo debes confirmar la acción por separado. Al volver, puedes continuar desde la consulta anterior. **Tab** mueve el foco de un control al siguiente.

## Widgets

En **Ajustes → Móvil → Widgets** puedes activar el reloj y la fecha, la batería y su temperatura, la música y dos grupos independientes de rendimiento. Elige **CPU y RAM del móvil**, **CPU y RAM del launcher** o ambos. En una instalación nueva todos los widgets están apagados.

Las esferas mantienen su tamaño al tocarlas. Puedes arrastrarlas y lanzarlas. Los tres botones de música controlan el reproductor activo. Para ver el tiempo u otros datos, pulsa **Añadir widget de Android**, elige una app y acepta la autorización que muestre Android. Puedes añadir hasta dos. En Inicio verás sus vistas previas. En **Ajustes → Móvil → Widgets** pulsa **Usar** junto al nombre de la app para acceder a sus controles.

## Monitor de rendimiento

Activa **Monitor de rendimiento** en Ajustes o búscalo por `debug`, `cpu` o `ram`. El panel aparece sobre Terminal, Móvil, Xfce y los ajustes de Penguin Shell. Arrástralo hacia un lateral y tócalo para alternar entre la tabla compacta y la vista detallada. Ambas muestran las dos fuentes por separado.

- **Móvil** muestra la RAM usada y, al desplegar el panel, la capacidad que Android comunica. La usada es la diferencia entre la memoria total y la disponible. La CPU global se calcula sobre todos los núcleos. Si el sistema impide leer sus contadores, aparece **N/D**.
- **Launcher** muestra el consumo del proceso Android de Penguin Shell. Un núcleo ocupado equivale al 100 % y varios pueden superarlo. El gráfico conserva las últimas 24 lecturas de CPU del launcher. **RAM · RSS** incluye páginas compartidas. El montón **Java** se solapa con esa memoria. Los procesos de Debian quedan fuera de la lectura del launcher.
- Una raya indica que falta una lectura. La CPU necesita dos muestras. El panel toma una cada 1,5 s abierto o cada 3 s plegado. Con ahorro pasa a 4 y 6 s respectivamente. Los widgets reutilizan las muestras del monitor. Con el monitor apagado, solo leen los grupos visibles cada 4 s o cada 12 s en ahorro tras la primera medición. Al salir de la aplicación el muestreo se detiene.

## Aplicaciones, documentos y herramientas

En **Ajustes → Aplicaciones** puedes ordenar favoritas y recuperar las ocultas. **Ajustes → Linux → Archivos** abre el intercambio de documentos y el verificador de SHA-256.

Para consultar las herramientas del escritorio, mantén pulsado **Más** en la barra de Xfce. En la terminal principal del launcher escribe `panel` o pulsa **Ctrl + Mayús + P** con un teclado físico.

| Pestaña | Qué puedes hacer |
| --- | --- |
| Apps | Busca aplicaciones visibles del móvil y destinos de Xfce. Desplaza la fila horizontal o escribe `xfce` para ver la lista. Para abrir un programa de Linux, toca el resultado o elígelo con las flechas y pulsa Intro. |
| Notas | Anota una idea, crea una tarea o marca una como hecha. Pulsa el lápiz para corregir una entrada, pulsa **Ctrl + S** para guardar o usa **Copiar como tarea** si quieres conservar también la nota original. El cuaderno usa las listas de `notes` y `todo` del launcher. Cada borrador se mantiene al cambiar de pestaña. Guarda el texto antes de cerrar el panel o abandonar la aplicación. |
| Cálculo | Toca un ejemplo y edítalo. `12 GiB / 100 Mbps` estima un tiempo de transferencia ideal. Prueba también `chmod 750`, `0xff` y `unix 1700000000`. Puedes consultar otra pestaña sin perder el cálculo. La expresión se descarta al cerrar el panel. Los cálculos de permisos son informativos. |
| Salida | Busca texto literal entre las últimas 500 líneas de la terminal principal. Elige **Solo errores** para ver los que marca el launcher. **Actualizar** toma otra muestra. Puedes ampliar una coincidencia y copiar solo esa línea. |
| Archivos | Entra en una carpeta de Debian, importa o exporta un documento y comprueba su SHA-256. En **Verificar SHA-256** puedes comparar dos archivos locales de Android. |

**Ctrl + 1** a **Ctrl + 5** cambia de pestaña. También puedes abrir una directamente con `panel notas`, `panel calculo`, `panel salida` o `panel archivos`. Usa `panel verificar` para abrir directamente el verificador. En el cuaderno, **Ctrl + F** busca y **Ctrl + N** vuelve a la entrada. En Salida, **Ctrl + R** actualiza. La vista de salida excluye las líneas marcadas como órdenes y limita el texto a 128 Ki caracteres y 4096 por línea. Los programas pueden imprimir datos privados. Revisa lo que vas a copiar.

Los programas de LibreOffice necesitan [instalación previa](#libreoffice-y-tab). El primer uso de un destino de Xfce puede iniciar la preparación local de Debian.

## Pasar un archivo entre Android y Linux

Entra en **Ajustes → Linux → Archivos** y elige **Pasar archivos de un lado a otro**, o escribe `panel archivos` en la terminal principal. En **Intercambio**, `~/` es la carpeta personal del usuario de Debian. Si todavía no hay un usuario, abre `linux` y termina la configuración.

1. Abre, por ejemplo, **Documentos** y pulsa **Importar desde Android**. Elige un documento local. Si ya existe, se añade un número al nombre. Pulsa **Actualizar** o **F5** para recoger cambios de otros programas.
2. Toca el archivo. **Copiar ruta** prepara un único argumento para Bash, incluso si hay espacios o comillas. Pega la ruta tras una orden escrita por ti. El launcher nunca la ejecuta automáticamente.
3. Para sacar un archivo creado en Debian, guarda los cambios en el editor y pulsa **Guardar en Android**. Entra en la carpeta de Debian y toca el archivo. El selector de Android te permite elegir el nombre y la carpeta de destino. Espera a que aparezca **Copia guardada en Android**. El original se conserva en Debian. También puedes tocar primero el archivo y elegir esa opción en su menú.
4. Para verificar el resultado, pulsa **SHA-256** en el archivo de Debian y elige **Comparar con Android o una huella**. Selecciona la copia de Android, pega la huella o elige un fichero `.sha256` con una sola suma de hasta 4 KiB. También puedes comprobar dos archivos de Android sin abrir Debian. El selector solo da acceso a los documentos que elijas.

El listado omite entradas ocultas, enlaces simbólicos y nombres no compatibles. Muestra hasta 2000 elementos por carpeta y admite hasta 32 niveles. Para transferir muchos documentos a la vez usa **Ajustes → Linux → Archivos → Exportar carpeta ZIP**.

## Si ya usas Penguin Shell

**Si vienes de una versión 1.x o 2.0.x**, la 2.1.0 se instala como una aplicación independiente, con una firma nueva. Empieza con sus propios ajustes y su propio Debian. Puedes probarla sin cambiar tu launcher habitual. Android mantiene separados los datos de las dos instalaciones.

1. Guarda tus documentos y exporta los que quieras conservar desde la app anterior. Copia por separado las notas y tareas importantes.
2. Instala la APK de la beta. Ábrela desde el instalador para distinguirla de la versión anterior. Escribe `linux` y crea tu cuenta de Debian.
3. En la terminal de Penguin Shell escribe `panel archivos`. Elige una carpeta y pulsa **Importar desde Android**. Abre los documentos para comprobar que se han copiado bien.
4. Conserva la instalación anterior y la copia de tus archivos hasta verificar la migración. Puedes elegir qué app abre el botón Inicio con `setdefault`.

**Si ya usas la 2.1.0 o una posterior**, abre la APK nueva y elige **Actualizar**. Haz antes una copia de seguridad. Si Android pide desinstalar o muestra un conflicto de firma, cancela y revisa la [ficha de verificación](../RELEASE.md).

Para una **instalación nueva**, reserva 3 GiB libres después de instalar para el primer inicio de Debian. Puedes abrir la app sin elegirla como pantalla de inicio de Android.

Al entrar por primera vez en Xfce deja la aplicación abierta mientras verifica y extrae la imagen incluida, incluso sin red. Elige un usuario y una contraseña nueva para Debian. El visor se conecta automáticamente. Abre las aplicaciones desde el menú **Debian**.

## Gestos de terminal

| Gesto en la terminal principal | Resultado |
|---|---|
| Desliza → | Acepta la sugerencia o completa con Tab |
| Desliza ← | Borra la línea de entrada entera |
| Desliza ↑ o ↓ sobre la entrada | Recupera la orden anterior o siguiente |
| Mantén la entrada | Pega para revisar antes de pulsar Intro |
| Mantén una línea de salida | Copia esa línea |
| Toca dos veces la salida | Salta al final y sigue el texto nuevo |
| Pellizca sobre la salida | Cambia la letra. `set font default` la restablece |
| Mantén dos dedos | Abre los ajustes y la paleta |
| Mantén tres dedos 0,8 s o la esquina superior derecha 1,5 s | Abre el selector de inicio de Android |

## Editar una orden

Toca la línea de comandos para colocar el cursor. En vertical, toca el lado izquierdo del fondo para mostrar u ocultar el teclado. **Con texto escrito, toca la mitad derecha fuera del editor para enviar Intro**. Funciona con el teclado abierto o cerrado. Un toque sobre un enlace abre el enlace. Si hay una selección, el primer toque fuera la descarta. Para revisar una orden antes de enviarla, toca dentro del campo de edición.

Con un ratón puedes seleccionar texto en la línea sin activar el gesto táctil de borrado. **Ctrl+C** copia la selección del editor. Al pegar varias líneas en el indicador de Penguin Shell, los saltos se convierten en espacios. Revisa la orden completa antes de pulsar Intro. Un programa que controla directamente la terminal de Debian puede tratar el pegado de otra forma.

## Buscar y copiar en la salida

- `buscar error` abre la búsqueda sobre la salida. **Ctrl+Mayús+F** también la abre. Las flechas pasan de una coincidencia a otra y Atrás la cierra.
- `copiar` copia todo lo que ha escrito la última orden. En **Salida**, el botón **Copiar toda la salida de esa orden** hace lo mismo con cualquier línea elegida.
- Si estás leyendo hacia arriba, un botón indica cuántas líneas quedan por debajo. Tócalo para volver al final.
- Al terminar una orden de más de diez segundos se indica cuánto ha tardado. `set duration off` lo quita.

## Personalizar la terminal

`set cursor bar` cambia el cursor a una barra. También hay `underline` (subrayado) y `block` (bloque).

En **Ajustes → Apariencia → Colores** puedes cambiar el acento, el desenfoque y la transparencia de los paneles. Elige una de las muestras, un tono propio o, desde Android 12, el color que el sistema saca de tu fondo de pantalla. En **Apariencia → Fondos** eliges para la terminal un fondo liso, Aurora, un patrón de luz o una foto. **Apariencia → Terminal** cambia los colores del indicador, las órdenes y la salida.

Para abrir el selector de inicio de Android en caso de emergencia, mantén pulsada la esquina superior derecha durante 1,5 segundos o mantén tres dedos sobre la pantalla durante 0,8 segundos.

## Zoom y monitor CRT

La línea de entrada mide los caracteres con la fuente y el zoom actuales. Si hay sitio para un carácter y el cursor, puedes empezar a escribir junto al indicador. Si usas un nombre largo, activa **Ajustes → Terminal → Prompt → Prompt corto**. Verás el directorio y un signo como `~ ›`. Se mantiene el símbolo `#` para root. Las entradas anteriores conservan su formato.

Para probar el barrido, escribe `theme amber-crt`. En **Ajustes → Apariencia → Terminal → Monitor CRT**, elige **Líneas CRT** para el tema actual. La intensidad y la velocidad tienen tres niveles cada una y se comparten entre temas. La vista previa muestra una pasada.

## Reducir el consumo

El barrido CRT se limita a unos 15 fotogramas por segundo y se pausa en segundo plano, al perder el foco, con el ahorro de batería o al desactivar las animaciones. Para quitar la trama, desactiva **Líneas CRT** en el tema que estés usando.

La terminal evita animar el cursor cuando el teclado está oculto. Los fondos no tienen un bucle de movimiento permanente. Puedes quitar el desenfoque de los menús en **Apariencia → Colores** y las animaciones en **General**. En Android 10 y 11 el menú emplea materiales opacos.

En **Xfce → Más → Pantalla** elige **Ahorro** para reducir el ritmo de actualización de inmediato. El visor deja de recibir fotogramas al pasar a segundo plano. Los programas pueden seguir trabajando dentro de Debian. Para liberar más recursos, guarda los documentos y elige **Más → Sesión → Cerrar Xfce**.

## Manual de comandos

Escribe `help` para consultar las órdenes disponibles y `man fav` para ver la sintaxis de una. Prueba `lsapps cam` para filtrar por nombre, `fav` para ver favoritas o `shortcuts maps` si tienes esa app instalada. `help gestos` y `help linux` abren las ayudas específicas.

En la edición Full, la terminal es Debian: `ls`, `top`, `htop`, `date`, `fastfetch` y el resto son los programas reales. Del launcher quedan las órdenes para abrir y manejar Android, las de la tabla. Si un programa no está instalado, la terminal dice qué paquete lo trae y pregunta si quieres instalarlo. Al escribir un nombre se miran las órdenes del launcher, después los programas de Linux y por último las aplicaciones. `open nombre` y `@nombre` eligen Android. `!pwd` ejecuta `pwd` en Linux. En Bash, Tab completa y dos pulsaciones muestran las opciones. Un programa interactivo recibe sus propias teclas.

| Área | Órdenes |
|---|---|
| Aplicaciones | `lsapps` `open` `fav` `tag` `hide` `unhide` `shortcuts` `uninstall` |
| Android | `wifi` `bluetooth` `nfc` `volume` `brightness` `torch` `settings` `setdefault` `home` `call` `search` `browse` `share` `notif` `screenshot` |
| Móvil | `battery` `device` `doctor` |
| Herramientas | `notes` `todo` `timer` `stopwatch` `calc` `clip` `qr` |
| Salida y azar | `buscar` `copiar` `rand` `coin` `dice` |
| Entorno | `set` `config` `theme` `font` `username` `hostname` `alias` `unalias` `history` `palette` `clear` `linux` `tab` |
| Servidores | `servidores` `ordenes` `red` |
| Programas de Debian | `top` `htop` `btop` `fastfetch` `df` `free` `cal` `cmatrix` `cowsay` y cualquier otro |
| Ayuda | `help` `man` `licenses` `crashlog` |

`lsapps`, `open`, `battery`, `device`, `torch`, `volume`, `brightness`, `wifi`, `bluetooth`, `search`, `browse` y `share` también funcionan en las pestañas de Debian y en tus scripts. Por ejemplo, `sleep 5 && open mapas`.

Android no deja ver los procesos de otras apps ni el uso total del procesador. `htop`, `btop` y `top` enseñan tus programas de Debian, la memoria real y el uso del procesador, medido por el tiempo que descansa cada núcleo. Si tu móvil tampoco deja leer eso, el uso cuenta solo lo que gastan Penguin Shell y Debian.

La edición Play no incluye Linux y conserva las versiones propias de esas órdenes.

En Debian, `sudo -i` solicita tu contraseña y abre una sesión de administración dentro de PRoot. `exit` vuelve al usuario normal. En el indicador del **launcher**, `home`, `android` y `exit` abren el selector de inicio. `set linux idle 10` fija diez minutos de reposo de la terminal de Linux. Puedes elegir de 1 a 30 en Ajustes.

## Servidores y red

Escribe `srv` para abrir el panel. Está en la edición completa y usa el Debian incluido.

**Servidores.** Añade uno con su nombre y su dirección, por ejemplo `admin@192.168.1.10`. El panel indica cuáles contestan. Toca uno para ver sus acciones. Cada acción abre su propia pestaña.

| Orden | Resultado |
|---|---|
| `srv web` | Entra por SSH en el servidor guardado como `web` |
| `srv web resumen` | Sistema, memoria, disco, servicios con fallos y actualizaciones pendientes |
| `srv web registros` | Registros en directo |
| `srv web archivos` | Copia de ficheros con `sftp` |
| `srv web clave` | Crea tu clave si no la tienes y la instala en el servidor |
| `srv web ejecutar df -h` | Ejecuta una orden y enseña el resultado |
| `srv web encender` | Lo enciende por red si has guardado su dirección física |
| `srv estado` | Comprueba qué servidores contestan |

La primera vez, Penguin Shell ofrece instalar el cliente de SSH en Debian. Dentro de Debian también puedes usar el nombre guardado con `ssh web`, `scp` o `git`. La app no guarda contraseñas.

**Órdenes favoritas.** `ordenes` abre una lista con consultas habituales de disco, servicios, red y seguridad. Añade las tuyas. Al tocar una, se escribe en la línea para que la revises. También puedes enviarla a un servidor.

**Red.** `red` reúne `ping`, `dig`, `nc`, `curl` y `openssl` de Debian y enseña en gris la orden que ejecuta, para que puedas repetirla. Si falta un programa, propone instalarlo.

| Orden | Resultado |
|---|---|
| `red ejemplo.com` | Nombre, ping, web y certificado de una vez |
| `red ping ejemplo.com` | Si contesta y cuánto tarda |
| `red dns ejemplo.com mx` | Consulta DNS del tipo que elijas |
| `red puertos 192.168.1.10 22,80,443` | Qué puertos contestan |
| `red cert ejemplo.com` | Caducidad y emisor del certificado |
| `red web https://ejemplo.com` | Código, tiempos y cabeceras |
| `red subred 10.0.5.9/22` | Red, máscara y número de equipos |
| `red encender AA:BB:CC:DD:EE:FF` | Enciende un equipo de tu red |
| `red ip` | Direcciones del móvil |

Mira puertos solo en equipos tuyos o para los que tengas permiso.

## Órdenes rápidas

| Orden en Penguin Shell | Acción |
| --- | --- |
| `linux` | Abre la consola de Debian. |
| `movil`, `móvil`, `oled` o `interfaz movil` | Abre la pantalla táctil. |
| `xfce` o `debian-ui` | Inicia Xfce o recupera las ventanas abiertas. |
| `xfce archivos` o `xfce documentos` | Abre la carpeta personal o la de documentos en Thunar. |
| `xfce descargas` o `xfce escritorio` | Abre la carpeta de descargas o la del escritorio en Thunar. |
| `xfce terminal` o `xfce editor` | Abre una terminal gráfica o Mousepad. |
| `xfce writer`, `xfce calc`, `xfce impress`, `xfce draw` | Abre el módulo indicado de LibreOffice si está instalado. |
| `xfce fotos` o `xfce pdf` | Abre el visor de imágenes o muestra opciones para abrir un PDF. |
| `xfce buscar`, `xfce ajustes`, `xfce procesos`, `xfce calculadora` | Abre una utilidad del escritorio. |
| `xfce mosaico` o `xfce terminales` | Reparte las ventanas abiertas o abre cuatro terminales en cuadrícula. |
| `xfce ssh`, `xfce administrar`, `xfce sonido` | Conecta a un servidor, abre las herramientas de administración o abre el volumen. |
| `xfce status` | Consulta si la sesión sigue viva. |
| `xfce stop` | Pide confirmación para cerrar Xfce. Guarda primero los documentos. |
| `xfce help` | Muestra la ayuda. |
| `linux red off` y `linux red on` | Controla la creación de nuevas conexiones de Linux. Las ya abiertas pueden continuar hasta cerrar las sesiones. |

Pulsa Tab para completar una orden. Por ejemplo, `xfce wr` se completa como `xfce writer`. Los accesos de aplicaciones se ejecutan una sola vez cuando aparece la primera imagen.

Usa estas órdenes en el indicador de Penguin Shell, fuera de editores, programas interactivos o peticiones de contraseña. El emulador de terminal de Xfce ejecuta Bash directamente.

## Si el escritorio no aparece

- **La terminal pide instalar Linux.** Comprueba que has escrito `xfce` en la línea de Penguin Shell o elige **Ajustes → Linux → Abrir Xfce**.
- **La preparación de Debian se ha interrumpido.** Comprueba el espacio libre. Abre la aplicación de nuevo. Si aparece el aviso de inicio interrumpido, escribe `xfce` para volver a intentarlo y deja que termine la preparación.
- **Has vuelto a la terminal y quieres recuperar las ventanas.** Ejecuta `xfce status` y luego `xfce`. Si la sesión sigue en marcha, accederás de nuevo al mismo escritorio.
- **Falta Writer o Calc.** La instalación de LibreOffice es opcional. Consulta [cómo instalar LibreOffice](#libreoffice-y-tab).

## Temas y ajustes del launcher

Prueba a escribir `letra tamaño`, `zip exportar` o `color prompt`. El panel muestra el nombre del ajuste dentro de su sección. Puedes cambiar el orden de las palabras y omitir las tildes. En una ventana amplia, las opciones de inicio y las secciones aparecen en paralelo.

La portada muestra cada sección con un resumen de lo que tienes puesto. Dentro, las pestañas de arriba separan los temas.

Al entrar en una sección y volver, se conservan la búsqueda y la posición. **Esc** o **Atrás** limpian primero la búsqueda de la página actual, si la hay. **Listo** cierra Ajustes.

- **Aplicaciones** respeta las apps ocultas. Abre la app con un toque o pulsa la estrella para fijarla. Ordena las aplicaciones por nombre, uso reciente o frecuencia. Usa **Ordenar favoritas** para moverlas o retirarlas.
- **Apariencia** reúne el aspecto de todos los modos. **Estilos** trae ocho combinaciones listas que se aplican con un toque y se pueden deshacer. **Fondos** tiene el del inicio táctil y el de la terminal. **Colores** ajusta el acento, el desenfoque y la transparencia de los menús. **Iconos** cambia su tamaño, estilo y paquete. **Terminal** reúne los temas, el color del prompt y el monitor CRT.
- **General** tiene las animaciones, la vibración, las barras de Android, la rotación y el monitor de rendimiento.
- **Terminal** reúne el texto, la escritura y el prompt, cada uno en su pestaña.
- **Linux** muestra el estado, el espacio ocupado y el tiempo de reposo. También permite importar y exportar copias con el selector de Android. Protege esas copias como protegerías tus documentos.

En **Apariencia → Terminal** hay 38 estilos prediseñados y 3 ranuras personales. Fija los que más uses para verlos juntos. En **Mis temas → Personalizar colores** elige una de las tres ranuras, ponle nombre, selecciona los colores y pulsa **Guardar y aplicar**. Los identificadores son `studio-1`, `studio-2` y `studio-3`. El comando `theme` utiliza los colores de fábrica para las muestras de esas ranuras. El editor refleja los colores guardados.

Las fotos pueden ocupar hasta 16 MiB. El movimiento opcional se activa al enviar una orden. El efecto se detiene después de 680 ms. En Android 10 y 11 el desenfoque se aproxima reduciendo la resolución. Para leer texto sobre fotos claras, aumenta la oscuridad. El control **Desenfoque** modifica tanto el menú como la barra de Xfce. Las personalizaciones visuales y la foto se guardan aparte de `config export`.

### Perfiles y copia

En **Ajustes → Perfiles y copia** puedes guardar hasta ocho perfiles con nombre, por ejemplo Trabajo, Personal o Guardia. Cada perfil recuerda las favoritas, el tema, los iconos, los gestos y las demás opciones. **Usar** cambia de uno a otro y **Deshacer** recupera lo que tenías antes. Con la acción **Siguiente perfil** puedes alternarlos con un gesto. La foto de fondo y los widgets son los mismos en todos.

En **Horario** puedes asignar perfiles a días y horas, por ejemplo Trabajo de lunes a viernes de 8:00 a 15:00. El launcher cambia al llegar la hora o cuando vuelves a él. Si lo cambias a mano durante el turno, se respeta. No cambia mientras el perfil en uso tenga cambios sin guardar, y los turnos no se incluyen en el archivo exportado.

**Exportar** guarda los ajustes, el aspecto, los alias, las apps ocultas y los perfiles en un archivo de texto. **Importar** muestra qué va a cambiar, incluidos los alias, y espera a que pulses **Aplicar**. Un archivo dañado o con un valor desconocido se rechaza entero. Importar puede ocultar apps, pero nunca vuelve a mostrar las que tenías ocultas. El archivo no está cifrado e incluye el nombre de usuario de la terminal. Las fotos, los widgets, el historial y los documentos de Debian quedan fuera.

En **Restablecer** puedes devolver a su estado inicial solo Móvil o todo el launcher. La segunda opción vuelve a los ajustes de una instalación nueva. Conserva las favoritas, los temas personales, los perfiles, los alias y las apps ocultas.

## Guardar tus archivos fuera del móvil

La terminal de Debian y Xfce comparten la carpeta personal. Guarda y cierra los documentos que estén cambiando y abre **Ajustes → Linux**. Si estás en Xfce, pulsa **Más → Volver al inicio** y abre los ajustes desde la llave inglesa o con `settings`.

| Objetivo | Opción | Qué se guarda |
| --- | --- | --- |
| Abrir documentos en otro equipo | Archivos → Exportar carpeta ZIP | Un ZIP con los archivos y carpetas visibles de tu directorio personal. Puedes mantener Xfce abierto. |
| Restaurar Debian | Copia completa → Exportar | Un archivo tar.gz con el entorno y los ajustes incluidos en la copia. Guarda tu trabajo y cierra Xfce primero. |

Ambas opciones abren el selector de Android. Durante la exportación se muestra la cantidad de datos escritos en el destino. Al comprimir se desconoce el tamaño final. Si pulsas **Cancelar exportación**, espera a que termine el cierre y descarta el archivo incompleto. Puedes iniciar una nueva exportación en otro destino. La restauración pide confirmación y sustituye los datos de Debian.

**Los archivos se guardan sin cifrar.** Elige un destino privado y comprueba la copia antes de borrar nada. La copia completa puede contener claves, historial y datos de programas. El ZIP excluye entradas ocultas, enlaces simbólicos y archivos especiales. Puede contener información confidencial en documentos visibles. No incluye los archivos de otras cuentas, la carpeta de root ni las ubicaciones externas.

Si aparece un error, descarta el archivo incompleto. Comprueba el espacio, guarda los cambios y prueba de nuevo. La copia completa conserva los enlaces de Debian. Si Android impide leer alguno de ellos, la copia se detiene. Puedes exportar por separado los documentos visibles en formato ZIP. El exportador admite hasta 50.000 entradas, 64 niveles y 8 MiB en nombres. Por compatibilidad, evita barras invertidas, dos puntos, caracteres de control o nombres que no sean UTF-8 válido.

## Instalar aplicaciones de Debian

Abre el icono de terminal del panel de Xfce o escribe `linux` en Penguin Shell. Con conexión a Internet puedes probar lo siguiente.

```sh
sudo apt install tree
tree --version
```

Usa la contraseña de tu cuenta de Debian. Es normal que el terminal no muestre caracteres mientras la escribes. Si el catálogo está vacío, el primer `sudo apt install nombre` interactivo lo descarga desde los repositorios configurados. Revisa las dependencias y el tamaño antes de aceptar. La aplicación no instala paquetes al arrancar, ni activa la red por su cuenta.

Para actualizar el catálogo manualmente usa `sudo apt update`. Las órdenes con opciones, instalaciones de archivos locales y `apt-get` conservan el comportamiento de Debian. Si falla la descarga, comprueba la conexión y el estado de `linux red` en Penguin Shell. No desactives la verificación de firmas.

### LibreOffice y Tab

En la terminal de Xfce escribe `sudo apt install libreoffice-wri` y pulsa Tab. Bash utiliza los nombres de Debian ARM64 integrados hasta disponer de índices locales. Al actualizar APT, la primera consulta reconstruye la caché. Los nombres son sugerencias. APT decide qué paquetes se pueden instalar y valida los repositorios.

Si aún no usas LibreOffice, puedes instalar los cuatro módulos con este comando. Comprueba el espacio necesario antes de confirmar. Si ya tienes los módulos que necesitas, no hace falta volver a instalarlos.

```sh
sudo apt install libreoffice-writer libreoffice-calc libreoffice-impress libreoffice-draw libreoffice-gtk3 fonts-liberation
```

Cuando termine la instalación de los paquetes, cierra Xfce y vuelve a abrirlo para activar también los accesos `lowriter`, `localc`, `loimpress` y `lodraw`. Ejecuta `libreoffice` en la terminal de Xfce. Si hay Writer, se abrirá un documento nuevo. Para probar un documento existente, elige un ODT válido con contenido. Un archivo vacío con extensión ODT carece de la estructura de un documento de Writer.

Las aplicaciones instaladas se abren desde el menú de Xfce o desde su terminal. Para usar un perfil independiente, consulta las opciones de `ps-open`.

### Abrir archivos desde Xfce

En la terminal **de Xfce**, `ps-open` elige el programa compatible por la extensión. Las rutas pueden incluir espacios. Usa un archivo existente de tu carpeta personal. Las carpetas se abren en Thunar, los PDF en Zathura, las imágenes en Ristretto y los textos en Mousepad.

```bash
ps-open "$HOME/Documentos/Notas de clase.pdf"
ps-open "$HOME/Descargas"
ps-open --help
```

Para un documento de LibreOffice puedes usar `ps-open --basic "Informe.odt"` tras cerrarlo en el perfil habitual. La orden rechaza enlaces web, lanzadores .desktop y destinos fuera de tu carpeta personal.

## Control del escritorio

<p align="center">
  <a href="guide/xfce.png"><img src="guide/xfce.png" width="92%" alt="Menú con la espiral de Debian en la esquina superior izquierda de Xfce"></a>
</p>

Desliza dos dedos juntos para desplazarte en vertical u horizontal. Si has ampliado la imagen, desplazas el encuadre. Para recuperar la vista completa pulsa **Más → Pantalla → Ver todo**.

Xfce ocupa la pantalla hasta los cuatro bordes. Para ver las barras de Android, desliza el dedo desde un borde. La preferencia de navegación de la terminal se restablece al salir del escritorio. Con la barra flotante o plegada, solo el teclado acoplado necesita espacio propio. La barra fija reserva el espacio que ocupa.

La cámara puede ocultar parte de la imagen. Si queda cerca de un extremo del panel superior original de Xfce, Penguin Shell adapta ese panel para dejar accesibles sus botones. Al girar el móvil se vuelve a calcular la posición. Un panel personalizado conserva sus propios ajustes.

Los fondos incluidos se centran y recortan para cada orientación. En vertical se ve menos de los lados del dibujo. Para cambiar el fondo, usa **Más → Pantalla**. Si elegiste una imagen propia desde Xfce, puedes ajustar su encuadre en **Configuración del escritorio** de Xfce.

**Panel táctil** es la opción inicial. Desliza un dedo para mover el puntero y toca para hacer clic. Toca con dos dedos para el clic derecho. Para redimensionar una ventana, coloca el puntero en una esquina y mantén un dedo quieto en el panel hasta que se active el arrastre. Desliza y suelta. También puedes tocar dos veces y arrastrar en el segundo toque. Si cuesta acertar en el borde, selecciona la ventana y pulsa **Más → Ventanas → Cambiar tamaño** (Alt + F8). Si prefieres pulsar directamente sobre cada botón, elige **Más → Control → Toque directo**. Tu elección se guarda en el móvil.

El puntero se dibuja en el propio visor y sigue al dedo sin esperar a Debian. Al soltar un desplazamiento rápido con dos dedos, la página sigue rodando un momento.

| Con tres dedos | Acción |
| --- | --- |
| Hacia la izquierda o la derecha | Pasa al escritorio siguiente o al anterior. Hay tres. |
| Hacia arriba | Abre la lista de ventanas. |
| Hacia abajo | Muestra el fondo del escritorio. Repite el gesto para recuperar las ventanas. |
| Un toque, con **Panel táctil** | Clic central. |

El **S Pen** señala el punto exacto en los dos modos. Su botón lateral hace clic derecho. Con un ratón físico, Android dibuja el puntero de Debian directamente.

### Barra flotante

La barra ocupa solo lo que necesitan sus tres botones y flota junto al borde elegido. Cada botón responde también al tocar un poco por encima o por debajo.

- **Teclado** muestra u oculta el teclado de Android. Con el teclado acoplado, la barra se adapta al espacio disponible. Deslízala para ver más teclas. Puedes combinar Ctrl, Alt y Shift. Un segundo toque en el modificador lo desactiva. Si el teclado iba a tapar la ventana en la que escribes, esta sube o se encoge, y al cerrarlo vuelve a su sitio. **Copiar** y **Pegar** mueven texto entre Debian y Android, y **Fn** enseña las teclas de F1 a F12. Mantén pulsada una flecha, Supr o una tecla de página para repetirla.
- Mantén pulsado **Más** o entra en **Más → Sesión → Buscar apps** para buscar aplicaciones del móvil. Las favoritas aparecen primero. Puedes escribir parte del nombre o del paquete. Toca un resultado para abrirlo. Con el campo de búsqueda activo, **↑** y **↓** resaltan una aplicación e **Intro** la abre. Si escribes de nuevo, se borra la selección. Sin selección, Intro abre una única coincidencia inequívoca. **Esc** cierra el buscador. Regresa desde las aplicaciones recientes para retomar la sesión mientras siga activa.
- **Deslizadores** abre el menú **Más**. La flecha del extremo pliega la barra hacia la esquina inferior elegida. Toca la pestaña inferior para recuperarla. Respeta el espacio de la cámara si invade la pantalla. En **Control** puedes cambiarla de lado y elegir Flotante, Oculta o Fija.

### Menú Más

- **Sesión** abre la búsqueda de apps, el menú de Xfce, los archivos, una terminal o **4 terminales** repartidas en la pantalla. También reúne las [herramientas de administración](#administrar-servidores), copiar y pegar, [Mis textos](#mis-textos) y el cierre con confirmación. **Captura** guarda una imagen del escritorio en Imágenes, dentro de la carpeta Xfce. La casa de la esquina vuelve al inicio.
- **Ventanas** coloca la ventana activa en una mitad, en una esquina o a pantalla completa. **En mosaico** reparte todas las ventanas abiertas sin que se tapen. Además puedes fijar una ventana encima de las demás, minimizarla, moverla o llevarla a otro de los tres escritorios.
- **Pantalla** ofrece tamaño, orientación, estilo, fondo y rendimiento. **Lupa** amplía alrededor del puntero y **Ver todo** recupera el encuadre. También puedes ampliar separando dos dedos. La orientación elegida solo se aplica en el modo PC. Los estilos **Penguin**, **Oscuro** y **Claro** cambian a la vez las ventanas y los colores de la terminal, y puedes agrandar los botones de las ventanas. **Ahorro** permite hasta 12 imágenes por segundo, **Equilibrio** hasta 30, **Fluido** hasta 60 y **Máximo** hasta los hercios de tu pantalla, por ejemplo 120. Mientras tocas o escribes, **Ahorro** sube hasta 24 y **Equilibrio** hasta 60, y poco después vuelven a su límite. Debian compone el escritorio sin el chip gráfico, así que con **Máximo** lo que se alcanza depende del móvil y de cuánta pantalla cambie a la vez. Debajo de la opción verás las imágenes por segundo que ha llegado a dar. Gasta más batería. **Más espacio** puede llegar a 1920 × 1080 en un monitor externo.
- **Control** ajusta la velocidad y el tamaño del puntero, el sentido del desplazamiento, el portapapeles, los enlaces, el sonido, la barra y el número de toques para abrir archivos. Ratón y teclado externos se conectan por Android. El sistema puede reservar combinaciones.

Cuando abres otra app, el visor conserva el último fotograma y el zoom en memoria. Tras terminar la imagen en curso deja de pedir actualizaciones. Al volver, espera a que se estabilice la ventana antes de pedir otro tamaño. Si cambia la resolución, conserva la imagen anterior hasta recibir todos los píxeles de la nueva. Si Android finaliza el proceso habrá que volver a conectar. Los programas de Debian pueden continuar ejecutándose mientras Android mantenga vivo el proceso. Guarda los documentos antes de cerrar Xfce.

### Copiar y pegar con Android

Selecciona un texto en Xfce y pulsa **Copiar** para tenerlo en Android. **Pegar** escribe en Xfce el texto copiado en Android. Funciona en editores, navegadores y terminales. Una terminal recibe el texto sin que Ctrl + C interrumpa el programa abierto. Se admiten hasta 200 000 caracteres.

Con la opción inicial, el texto solo pasa de un lado a otro cuando pulsas uno de esos botones. En **Más → Control** puedes activar **Portapapeles automático**. En ese modo, cualquier programa de Debian puede leer lo que copies en Android mientras el escritorio está a la vista. Se excluyen los textos que la aplicación de origen marca como confidenciales, como suelen hacer los gestores de contraseñas.

### Mis textos

**Más → Sesión → Mis textos** guarda hasta 30 órdenes o frases de una línea. Toca una para escribirla donde esté el cursor de Debian. Nunca pulsa Intro por ti, así que puedes revisarla antes de ejecutarla. Se guardan sin cifrar en el almacenamiento privado de la app: no los uses para contraseñas.

### Enlaces web

Los enlaces de Debian se abren en su Firefox. Si lo quitas y no hay otro navegador, Penguin Shell te enseña la dirección y pregunta si quieres abrirla en Android. Nada se abre sin tu respuesta. Puedes quitar la pregunta en **Más → Control → Ofrecer enlaces**.

### Administrar servidores

Abre **Más → Sesión → Servidores SSH** o escribe `xfce ssh`. El menú **Penguin Administración** también aparece entre las aplicaciones de Debian y con `xfce administrar`.

- **Conectar** muestra los servidores de `~/.ssh/config`. También acepta `usuario@servidor:puerto` y te ofrece guardarlo con un nombre.
- **Copiar llave** crea una llave si no la tienes y la envía al servidor para entrar sin su contraseña. La llave privada se queda en Debian.
- **Instalar herramientas** agrupa programas de Debian: básicas (ssh, tmux, htop), redes (dig, mtr, nmap), escritorio remoto (Remmina con RDP y VNC), archivos remotos (FileZilla y Meld), Firefox, datos y registros, y Ansible. APT enseña el tamaño y pide confirmación antes de descargar.

Android no concede acceso de administrador a la red. Las funciones de nmap y mtr que lo exigen pueden fallar.

### Mando, teclado y ratón

Conecta el mando a Android por Bluetooth o por cable. Sirven DualSense, DualShock 4, Xbox 360 por cable, Xbox One, Xbox Series y casi cualquier otro que Android reconozca, hasta cuatro a la vez. No hay que instalar ni configurar nada en Debian, y puedes conectarlo antes o después de abrir un programa. Los programas lo ven como un mando de Xbox 360, el que mejor conocen, así que los botones de la pantalla serán los de Xbox. También pueden hacer vibrar los mandos a los que Android llega.

Con el mando en **Automático**, los botones van al programa que lo use. Si no hay ninguno, mueven el escritorio:

| Mando | En el escritorio |
| --- | --- |
| Palanca izquierda | Mueve el puntero. Con el gatillo izquierdo va más despacio. |
| Palanca derecha | Desplaza la página. |
| A, B y pulsar la palanca derecha | Clic, clic derecho y clic central. |
| X · Y | Teclado de Android · menú de Xfce. |
| Cruceta, Start, Select | Flechas, Intro y Escape. |
| LB · RB | Página anterior · siguiente. |

Cámbialo en **Más → Control → Mando**. **Solo puntero** ayuda con los programas que no usan mando.

**Si no responde**, pulsa **Probar el mando** en esa misma página. Enseña por separado si Android lo reconoce, si llegan los botones, si Debian los recibe y qué programa lo está usando, así que se ve dónde se corta. Cada programa decide qué hace cada botón y suele tenerlo en sus opciones. En SuperTuxKart, por ejemplo, se acelera con Y (el triángulo) y se frena con X (el cuadrado). Los pocos programas que solo buscan `/dev/input/js0` o preguntan a udev no lo ven.

El teclado y el ratón conectados a Android funcionan sin más, también en una pantalla externa. Cuando un programa oculta el puntero para girar la vista, el ratón, el panel táctil y la palanca mandan solo la distancia, así que la vista gira sin tope en los bordes. Para recuperar la flecha de Android, toca la pantalla o abre **Más**.

El 3D usa el chip gráfico del móvil a través del controlador de Android, sea Adreno, Xclipse o Mali. Se elige al abrir cada programa. Si el móvil no lo permite o el chip falla dos veces seguidas, dibuja el procesador, que siempre funciona pero va mucho más despacio. En **Más → Pantalla → Fluidez → 3D con el chip del móvil** ves quién dibuja y puedes apagarlo si un programa se ve mal. El cambio vale para lo que abras después. Si algo sigue yendo justo, baja su resolución y sus efectos. Es una función experimental. Los navegadores, LibreOffice y las aplicaciones de Xfce no la usan. Steam, los programas de Windows y el 3D moderno no son viables dentro de Debian.

**Steam Controller.** El de 2015 y el de 2026 funcionan por cable o con su receptor USB. Si tu Android no los reconoce por sí solo, Penguin Shell pide permiso para usar ese aparato. Por Bluetooth se comportan como un ratón y un teclado. Esta parte está sin probar con un mando real y es experimental.

### Sonido

El sonido se inicia con el escritorio y sale por donde suene tu móvil. Usa los botones de volumen del teléfono o el control del panel de Xfce. **Más → Control → Volumen y sonido** o `xfce sonido` abren el volumen de cada programa. Puedes silenciarlo todo en **Más → Control**. No hay acceso al micrófono.

### Navegador

Firefox viene en español, con el bloqueador uBlock Origin y un botón en el panel. Es la versión que mantiene Debian, así que se actualiza con `sudo apt update` y `sudo apt upgrade`. Está ajustado para el móvil: usa menos procesos y dibuja sin tarjeta gráfica. Los vídeos a 480p o 720p van mejor que a más resolución.

Firefox avisa de que su aislamiento interno está desactivado. Esa protección no puede funcionar dentro de Debian en Android. Sigue protegiéndote el aislamiento de Android, que separa la app del resto del teléfono, pero una web maliciosa que aprovechase un fallo de Firefox podría leer lo que tengas en Debian. Mantenlo al día y, para el banco o cuentas delicadas, usa el navegador del móvil.

### La primera vez

El sonido y Firefox vienen dentro de la app. La primera vez que abres el modo PC se añaden a tu Debian sin conexión, tanto si es nuevo como si ya lo tenías. Tarda unos minutos, no cambia tus archivos y puedes usar el escritorio mientras tanto. Un aviso te dice cuándo está listo. Hacen falta unos 800 MB libres. Si se interrumpe, continúa la próxima vez que abras el modo PC. Si después quitas Firefox, no se vuelve a instalar.

## Qué incluye

Xfce con Xfwm, panel, escritorio, ajustes, Thunar, Mousepad, Xfce Terminal, Ristretto, Zathura para PDF, Firefox, Xarchiver, calculadora y gestor de tareas. Bash, APT, Python 3, Git, curl, Nano y Vim básico. Aplicaciones y componentes de Debian `main`. El escritorio se inicia en español. Parte de la terminal original conserva sus textos en inglés.

El escritorio usa renderizado por software, sin compositor, dos hilos de renderizado para Mesa, actualizaciones incrementales con un límite inicial de 30 imágenes por segundo y un tamaño de imagen adaptado al área visible. El diseño prioriza el consumo en reposo. Las cifras de autonomía dependen del teléfono y de las aplicaciones abiertas.

Debian comparte el kernel de Android mediante PRoot. No hay arranque propio de systemd ni acceso directo a la GPU, solo a través de OpenGL. El atajo genérico de correo de Xfce necesita que instales una aplicación compatible. Evita programas que exijan desactivar medidas de aislamiento. El gestor de energía de Android puede cerrar procesos en segundo plano.
