# Cambios

## Penguin Shell 2.1.0 Beta · Compilación 55

[Notas de la versión](docs/Release-2.1.0-beta.md) · [Verificación](RELEASE.md) · [Compilación](BUILD.md)

Se instala encima de las compilaciones 52, 53 y 54 y conserva los datos.

**Móvil**

- Desaparecen las chispas y los destellos al chocar, también en las conexiones. Un choque se nota en el rebote, en cómo se aplastan los iconos y en la vibración.
- Al mantener pulsado un hueco ya no salen ondas. Una luz difusa se enciende bajo el dedo, lo sigue, ilumina los iconos cercanos y se apaga poco a poco al soltar.
- Un toque en un hueco enciende la misma luz un momento en lugar de dibujar un aro. Tampoco queda el aro al abrir el cajón.
- **Luz en movimiento** es solo una estela suave al lanzar un icono.

**Mando, teclado y ratón en el Modo PC**

- Los botones del mando llegan a los programas aunque el teclado de Android esté abierto o el escritorio no tenga el foco. Antes podían perderse por el camino.
- **Probar el mando**, en **Más → Control → Mando**, enseña en qué paso falla: si Android lo reconoce, si llegan los botones, si Debian los recibe y qué programa lo está usando.
- En los programas que giran la vista con el ratón, el ratón, el panel táctil y la palanca ya no se paran al llegar al borde de la pantalla.
- Se quitan el menú de juegos y la orden `xfce juegos`. Lo que ya hubieras instalado en Debian se conserva.

**Sonido y navegador en el Modo PC**

- El sonido funciona solo. Se inicia con el escritorio, sale por el altavoz o los auriculares del móvil y tiene su control de volumen en el panel. Antes faltaba el programa de sonido en Debian y, aunque se instalara, se cerraba al arrancar. En silencio no gasta batería.
- Firefox viene incluido, en español, con el bloqueador uBlock Origin y su botón en el panel. Es la versión de Debian, porque LibreWolf no está en sus repositorios.
- El sonido y Firefox llegan también a quien ya tenía Debian. Se añaden una vez, sin conexión, la primera vez que se abre el modo PC. Se puede seguir usando el escritorio mientras tanto. Hacen falta unos 800 MB libres.
- Los programas abiertos desde una terminal de Xfce reciben el sonido y el mando igual que los del menú.

**3D en el Modo PC**

- Los juegos y programas 3D de Debian usan el chip gráfico del móvil. Antes lo dibujaba todo el procesador y SuperTuxKart no pasaba de una imagen por segundo. Es experimental: falta medirlo en un móvil real.
- Si el móvil no lo permite o el chip falla, dibuja el procesador, como hasta ahora. En **Más → Pantalla → Fluidez** ves quién dibuja y puedes apagarlo.

## Penguin Shell 2.1.0 Beta · Compilación 54

Se instala encima de las compilaciones 52 y 53 y conserva los datos.

**Móvil**

- La vibración se nota mientras agitas el móvil. Antes se callaba tras seis golpes seguidos y dependía de la respuesta táctil de Android. Ahora acompaña cada choque, con más fuerza cuanto más fuerte es, y usa el permiso normal de vibración.
- Botón **Físicas** en **Móvil → Movimiento** (`set icon-physics off`). Sin físicas, el inicio y el cajón quedan quietos y en orden, y cada icono se coloca a mano. El orden se conserva.
- Al buscar en el cajón, los iconos se recolocan por encima del teclado y vuelven a su sitio al cerrarlo. Ninguno queda debajo.
- Los iconos notan la inercia de forma continua al mover el móvil. En el cajón, al agitar chocan entre sí en lugar de moverse todos a la vez.
- En el estilo Orden, dejar un icono sobre otro cambia el orden.
- La cuadrícula con nombres también enseña las apps que más abres, y la tecla de buscar abre el primer resultado.
- Se quitan los sonidos de los iconos. Quien los tuviera activados conserva el resto de sus ajustes.

**Corregido**

- Abrir el cajón o su teclado descolocaba los iconos del inicio.
- Tras esconder el teclado con Atrás, el cajón necesitaba otro Atrás y no se cerraba tirando hacia abajo.
- El movimiento bajaba a 30 imágenes por segundo antes de que los iconos se frenasen.
- Un grupo con otro nombre conserva su sitio en el inicio.
- Algunos textos de Ajustes llevaban a una página que ya no existe.
- Un ajuste retirado o ilegible ya no hace perder los demás al actualizar. Se conserva el resto y queda una copia del archivo anterior.
- La terminal se quedaba muda cuando Debian rechazaba un `exit` porque había tareas paradas.
- btop, vim, neovim y otros programas a pantalla completa se ven con todos sus colores y sus líneas. Un fallo al dibujar una pestaña ya no cierra la app.
- `config export file`, `config import` y `screenshot` ya funcionan. Antes decían que sí y no hacían nada.
- Si Android cierra la app mientras se borra Debian, los restos ya no se toman por un Debian instalado.
- Las preguntas de `sudo apt` y `ssh`, como «¿Desea continuar? [S/n]», se contestan a la vista. Las contraseñas siguen ocultas.
- `calc` perdía ceros en los números enormes: `calc 10^20` mostraba 1e+2.
- El tamaño de Debian salía como 0 B mientras se medía.
- Dividir la pantalla o plegar el móvil ya no reinicia la app.
- Quedaban textos en inglés en `tag`, `type`, Ajustes y la batería.

**Por dentro**

- Se quita código que nadie usaba: pantallas, copias de seguridad antiguas y funciones repetidas.

## Penguin Shell 2.1.0 Beta · Compilación 53

Se instala encima de la compilación 52 y conserva los datos.

**Móvil**

- Vuelven el relieve, el brillo y la sombra de los iconos. Las apps conservan de serie su color original. Los estilos Simple y Un color siguen en Ajustes.
- Los iconos rebotan al tocarlos, al soltarlos y al chocar, y se aplastan más contra los bordes. Los botones y las listas también ceden al pulsarlos.
- La vibración acompaña a los toques y a los golpes si está activada la vibración breve de **General**.
- Sonidos opcionales al tocar, coger, soltar y chocar, y al abrir y cerrar el cajón. Vienen apagados, en **Móvil → Movimiento → Sonido y vibración**.
- Cinco tipos de conexión entre iconos: Línea, Energía, Goma, Puntos y Constelación. Cada uno se ve en movimiento en Ajustes y también une los iconos con el dedo al usar el imán.
- El cajón tiene una barra de búsqueda siempre visible en la parte de abajo. Filtra mientras escribes, sube con el teclado y enseña antes las apps que empiezan por lo que has escrito.
- Los menús, los grupos y la búsqueda nacen del punto que tocas, y lo que queda detrás retrocede y se desenfoca.
- El cajón se abre y se cierra siguiendo el dedo. Si te arrepientes, vuelve atrás, y se puede coger a medio camino. Al soltarlo conserva la velocidad.
- Los menús, los grupos, la búsqueda, los paneles y los Ajustes se mueven con el dedo. Un tirón hacia abajo los cierra. Si es corto, vuelven a su sitio con un rebote suave. El final de las listas también cede.
- Deslizar el fondo arrastra un poco los iconos, que se quedan con parte del impulso.
- Tocar dos veces un hueco baja todos los iconos a la mitad inferior para alcanzarlos con el pulgar. Otros dos toques los devuelven a su sitio. Se cambia en **Móvil → Gestos** (`set double-tap reach`).
- Sobre la barra del cajón aparecen las apps que más abres y no tienes en el inicio. El recuento se queda en el móvil. Se apaga en **Móvil → Cajón** (`set drawer-frequent off`).
- Botón **Deshacer** durante unos segundos al quitar una favorita, ocultar una app o borrar un grupo.

**Aspecto**

- El estilo de los Ajustes se extiende a los menús, los grupos, la búsqueda, las ventanas y los paneles de la terminal, y la barra y los menús del Modo PC.
- Con el fondo de Android, los menús se apoyan en un velo hecho con los colores principales del fondo. Funciona sin permisos y también donde el sistema no deja desenfocar lo que hay detrás de una app.
- Al actualizar desde la compilación 52 se activan una sola vez la sombra, las conexiones, la vibración al chocar y la onda al tocar el fondo. La elasticidad solo cambia si tenía el valor de fábrica, y tocar dos veces el fondo solo acerca los iconos si no hacía nada.

**Modo PC**

- Compatibilidad con mandos (DualSense, DualShock, Xbox y otros) en los programas de Debian, con vibración. Cuando ninguno lo usa, mueven el puntero. Los Steam Controller por USB son experimentales.

## Penguin Shell 2.1.0 Beta · Compilación 52

**Instalación**

- La clave de firma y el identificador de Android son nuevos. La 2.1.0 se instala como una app aparte, sin tocar los datos de las versiones 1.x y 2.0.x. [Cómo pasar tus archivos](docs/Guia.md#si-ya-usas-penguin-shell).

**Móvil**

- Los iconos son elásticos. Se aplastan con suavidad contra los bordes y entre ellos, sin rebotes ni temblores. Quien quiera más movimiento puede activar el estilo vistoso, con ondas, líneas y luz.
- Cuatro formas de moverse: Flotar, Gravedad, Orden y Órbita. Mantener pulsado el fondo junta los iconos.
- Los iconos conservan de serie su color original, y las acciones del launcher tienen colores planos. Se puede activar un sonido suave al chocar.
- Hasta 50 favoritas en el inicio, en vez de 12. Si no caben a su tamaño, los iconos se reducen por igual.
- El cajón es un único espacio con todas las apps flotando por orden alfabético. Se recorre con el dedo y tiene inercia, y las bolitas se apartan y chocan sin amontonarse. También puede ser una cuadrícula con el nombre de cada app. En los dos se salta a una app con las letras del borde.
- Grupos: una bolita con varias apps dentro. Se crean desde el menú de una app y son los mismos que los de la orden `tag`.
- El menú de cada app enseña sus accesos rápidos si Penguin Shell es la pantalla de inicio.
- Linterna como gesto o desde el buscador, sin pedir permisos.
- Menús lisos, con fundidos cortos y siempre por encima del teclado. La búsqueda marca las letras que coinciden.
- Hasta 120 FPS si la pantalla lo permite. Baja a 60 cuando el móvil no llega.
- La búsqueda rápida responde sin conexión a cálculos, subredes, puertos, códigos y permisos. También abre pantallas de Ajustes de Android.

**Ajustes y personalización**

- Pantalla de Ajustes rediseñada, con un estilo minimalista: superficies lisas sobre el fondo desenfocado, color solo donde se actúa y fundidos cortos. Una lista con el resumen de cada sección y pestañas dentro de cada una sustituyen a las páginas largas.
- El inicio táctil muestra de serie el fondo de pantalla de Android, sin permisos y sin leer la imagen.
- Todo el aspecto está en un solo sitio, **Apariencia**: estilos, fondos, colores, iconos y temas de la terminal. Las opciones comunes pasan a **General** y Archivos entra en **Linux**. Desaparecen los apartados repetidos y se conserva lo que ya tenías elegido.
- Ocho estilos listos que cambian con un toque el tema, el acento, el cristal y los fondos. Se pueden deshacer.
- Transparencia de los paneles en tres niveles y perfiles con horario por días y horas.
- Seis gestos configurables, estilos de icono Original, Simple y Un color, y paquetes de iconos instalados.
- Más colores de acento, tono propio y, desde Android 12, el color del sistema.
- Hasta ocho perfiles. Los ajustes se pueden exportar, importar, deshacer y restablecer.

**Terminal**

- Nuevo panel **Servidores** (`servidores` o `srv`). Guarda tus servidores y entra por SSH con un toque, enseña cuáles contestan y abre un resumen de cada uno, sus registros o la copia de ficheros. También instala tu clave y puede encender un equipo por red.
- Nueva lista de **órdenes favoritas** (`ordenes`) para usar en el móvil o en un servidor guardado.
- **Linux de verdad en toda la terminal.** `ls`, `top`, `htop`, `btop`, `fastfetch`, `date`, `df` y las demás son los programas de Debian. Se retiran las versiones propias que los imitaban. Del launcher quedan las órdenes para abrir y manejar Android.
- Si un programa no está instalado, la terminal dice qué paquete lo trae y propone instalarlo y abrirlo.
- `htop`, `btop`, `top` y `uptime` funcionan dentro de Android. Ven tus programas de Debian y reciben la memoria y el tiempo reales. El uso del procesador es una estimación, porque Android no deja leer el total.
- Nueva orden `lsapps` para ver las apps del móvil. `lsapps`, `open`, `battery`, `torch`, `browse` y otras también funcionan en las pestañas de Debian y en tus scripts.
- Nuevas herramientas de red (`red`): ping, DNS, puertos, certificados, web, subredes y encendido por red. Usan los programas de Debian y enseñan la orden exacta que ejecutan.
- `buscar` encuentra un texto en la salida (también con Ctrl+Mayús+F) y `copiar` copia todo lo que ha escrito la última orden.
- Un botón indica cuántas líneas quedan por debajo y vuelve al final.
- Al terminar una orden de más de diez segundos se ve cuánto ha tardado (`set duration off` lo quita).
- Cursor de bloque, barra o subrayado (`set cursor bar`).
- La predicción al escribir incluye los programas de Debian más usados.
- El teclado ya no tapa las ventanas. Crear la cuenta de Debian, cambiar la contraseña, guardar un servidor o una orden y editar una nota suben con él y dejan siempre a la vista el campo y el botón principal.
- La terminal no se mueve: sin fundidos al limpiar, al completar ni al cambiar de pestaña. El cursor parpadea sin degradado ni halo.
- Los mensajes, la ayuda y los manuales de la terminal están en español.
- Al arrancar Debian con órdenes en espera ya no aparece texto suelto de Bash.
- Se elimina la orden `notify` (y su alias `remind`), que en la edición Full no podía mostrar avisos con Android 13 o posterior.
- `timer` funciona sin permiso de notificaciones. Guarda la cuenta atrás, indica el tiempo restante y recuerda cuándo ha terminado. En Android 10 a 12 sigue avisando al acabar si las notificaciones están activas.

**Modo PC**

- El puntero sigue al dedo sin esperar a Debian. Hay gestos de tres dedos, clic derecho con el botón del S Pen, desplazamiento con inercia y teclas F1 a F12.
- Copiar y pegar texto entre Android y Debian. El modo automático es opcional.
- Menú de servidores SSH y herramientas de administrador que se instalan por grupos (`xfce ssh` y `xfce administrar`).
- Tres escritorios de trabajo, hasta 1920 × 1080 en monitores externos y sonido opcional.
- Menú **Más**, pantalla de apertura y barra flotante nuevos, más estrechos y sin adornos.
- El teclado de Android ya no tapa la ventana en la que escribes. Sube al abrirlo y vuelve a su sitio al cerrarlo.
- Con **Máximo**, el escritorio puede llegar a los hercios de la pantalla. Los límites para ahorrar batería se mantienen y la app muestra lo que se alcanza de verdad.
- Ventanas en mosaico, por mitades o por esquinas, cuatro terminales a la vez y ventanas que cambian de escritorio (`xfce mosaico` y `xfce terminales`).
- Estilos Penguin, Oscuro y Claro para ventanas y terminal, y botones de ventana más grandes.
- Velocidad y tamaño del puntero, sentido del desplazamiento, lupa y orientación propia del modo PC.
- **Mis textos** escribe tus órdenes habituales, **Captura** guarda una imagen del escritorio y los enlaces web de Debian se pueden abrir en Android después de confirmarlo.
- Los programas del escritorio usan menos memoria. Se corrigen un caso en el que Xfce no volvía a abrirse tras un cierre brusco y fallos en arranques lentos.

## Penguin Shell 2.0.2 Beta · Compilación 50

[Notas de la versión](docs/Release-2.0.2-beta.md) · [Verificación](RELEASE.md) · [Compilación](BUILD.md)

- Móvil actualiza cada icono pendiente sin reconstruir el cajón. Durante la flotación lenta, el motor evita repetir comprobaciones entre iconos que siguen lejos.
- Las búsquedas reutilizan los nombres preparados y comparten la lectura de apps instaladas. Se conservan las prioridades de comandos y las reglas de apertura.
- La terminal procesa el color y actualiza las líneas de progreso con menos copias de texto. Las pestañas copian solo las filas del historial que necesitan mostrar.
- En Modo PC, el visor puede copiar bloques de color RGB565 sin convertir cada píxel a 32 bits.
- Se incluyen una [guía del código](docs/Arquitectura.md), [pruebas de rendimiento](docs/Rendimiento.md) y pruebas de regresión para los tres modos.

## Penguin Shell 2.0.1 Beta · Compilación 49

[Notas de la versión](docs/Release-2.0.1-beta.md) · [SHA-256 de la compilación 49](Penguin-Shell-2.0.1-beta-arm64.apk.sha256)

- En el inicio de Móvil, desliza hacia abajo entre los iconos para abrir el panel de notificaciones de Android.
- Desliza hacia la izquierda o la derecha para buscar apps. El gesto hacia arriba mantiene el cajón de aplicaciones.
- Los deslizamientos diagonales sin una dirección clara se descartan para evitar aperturas accidentales.

## Penguin Shell 2.0.0 Beta

[Notas de la beta](docs/Release-2.0.0-beta.md) · [SHA-256 de la compilación 48](Penguin-Shell-2.0.0-beta-arm64.apk.sha256)

- Los iconos conservan su último ángulo al terminar el giro. Los widgets permanecen derechos.
- El cajón con gravedad disipa los roces mínimos entre iconos apoyados. Las pequeñas oscilaciones del sensor dejan de reactivar el montón. Un giro gradual sí puede despertarlo.
- Nuevas pruebas de giro, reposo y reanudación. Guías ilustradas en español e inglés. La interfaz mantiene su idioma actual.

## Penguin Shell 2.0 · Compilación 47

- Los widgets conservan el diámetro al tocarlos y arrastrarlos. La música responde al toque y los controles de widgets de Android están en **Ajustes → Móvil → Widgets → Usar**.
- El monitor muestra el móvil y el launcher por separado. Sus widgets se activan de forma independiente y comparten las lecturas con el monitor. Si Android restringe la CPU global, se indica N/D.
- El tamaño de las imágenes se adapta al diámetro elegido. Las actualizaciones de iconos reutilizan la lista existente y evitan redibujar el inicio cuando nada ha cambiado.
- Las esferas caen más rápido con gravedad y dejan de girar al asentarse contra un borde. Se mantienen los ajustes de sensibilidad, lanzamiento y flotación.

## Penguin Shell 2.0 · Compilación 46

- Las apps y las acciones propias comparten el relieve y el borde. El acabado se integra en la imagen durante la carga para conservar la fluidez de las animaciones.
- Los widgets se mueven y chocan con las apps. Los datos se pueden ampliar con un toque y cada control de música tiene su propia esfera. El inicio aprovecha también el espacio que antes ocupaba la fila superior.
- El inicio prepara las imágenes del cajón por adelantado. Se reutilizan las de las favoritas y las de la búsqueda. Si hay una carga en curso, las iniciales permiten distinguir las apps que aún faltan.

## Penguin Shell 2.0 · Compilación 45

- Las sacudidas requieren un movimiento más claro y producen un impulso más suave. El control de sensibilidad es independiente de la intensidad del movimiento. El valor cero mantiene la inclinación y el arrastre. En Flotar también permite apagar el acelerómetro.
- Los iconos adaptativos usan el contorno circular de Penguin Shell. Se corrigen fondos con márgenes transparentes y el aro al tocar o arrastrar una aplicación.
- Los widgets del inicio se presentan en círculos individuales. La música tiene tres botones redondos. Los widgets de otras aplicaciones se pueden ampliar para utilizar sus controles.
- **Móvil → Pantalla** reúne los dos ajustes de las barras de Android. Se refuerza su restauración al pulsar Atrás, cerrar el teclado o volver de un diálogo. Los gestos del sistema pueden mostrar las barras de forma transitoria.

## Penguin Shell 2.0 · Compilación 44

- Flote lento independiente de la inclinación, golpes laterales y frontales, inercia y reposo de la gravedad en cajones densos. Menos distancia visual en los choques.
- Gestos en el fondo para el cajón y la búsqueda, botones opcionales y un diámetro inicial de 80 dp. Vista previa corregida al redimensionar, pausar y volver a lanzar.
- Barra compacta de Xfce, buscador al mantener pulsado Más, temas a juego con los cuatro fondos nuevos y luces en movimiento opcionales.
- Widgets de recursos, hora, batería y música. Compatibilidad con dos widgets de Android instalados.
- Reducción opcional de FPS con ahorro, límites de refresco según la pantalla, monitor de CPU y RAM con menos consultas y carga de iconos del cajón bajo demanda.

## Penguin Shell 2.0 · Compilación 43

- El teclado predictivo podía volver a escribir `movil` al perder el foco después de abrir la interfaz táctil. El editor de la terminal descarta las ediciones tardías que sustituyan el texto mientras se muestra Móvil o Xfce. Un borrador sin enviar se conserva al volver con Inicio. La finalización de texto por Tab mantiene su ruta independiente.

## Penguin Shell 2.0 · Compilación 42

- Al ocultar la barra de estado en Móvil, los iconos de Inicio y del cajón rebotan en el borde superior. El recorte de cámara se trata como un obstáculo local, con rebote y giro en las esquinas.
- **Ajustes → Móvil → Fondo de Móvil** permite elegir entre negro, el fondo de la terminal y una foto propia. La vista previa muestra el desenfoque y la oscuridad por separado. Ambos admiten cero.
- **Ajustes → Archivos → Intercambio** muestra las dos direcciones de copia. Pulsa **Guardar en Android** para elegir un archivo de tu carpeta personal de Debian y guardar una copia local con el selector del sistema.

## Penguin Shell 2.0 · Compilación 41

- El botón Inicio de Android vuelve a Terminal, Móvil o Xfce según la preferencia actual. Recientes conserva la vista en uso. Al recuperar Xfce se reutiliza la sesión que siga activa.
- Ajustes incluye un monitor opcional de CPU y RAM del proceso Android. Se puede mover de un lado al otro, plegar y consultar en las tres interfaces.
- La barra de Xfce se alinea con el borde también al desplegarla. El área de gestos desplaza los botones dentro de la barra y el recorte de cámara se comprueba a la altura de los controles.
- Móvil resuelve los contactos rápidos entre fotogramas, aplica giro a los lanzamientos descentrados y conserva los cambios de dirección del dedo. Un roce breve de ida y vuelta deja de abrir una aplicación por accidente.
- La gravedad responde antes a inclinaciones pequeñas. El sensor distingue mejor un giro del teléfono de una sacudida. Se evitan reactivaciones por ruido al dejarlo invertido.
- Nueva vista previa interactiva en Ajustes, iluminación opcional al lanzar y al chocar, iconos del launcher retocados y transiciones del cajón con selección por la posición visible. Las sugerencias conservan la selección al actualizar la lista de aplicaciones.

## Penguin Shell 2.0 · Compilación 40

- En la terminal vertical el teclado puede reducir el espacio visible sin desactivar el gesto de Intro en la mitad derecha. El seguimiento automático de la salida permite tocar el fondo libre para ejecutar una orden.
- La zona reservada de la esquina superior derecha y el borde del sistema dejan pasar los toques breves. Los arrastres conservan su función. Tocar la línea sigue permitiendo editar el texto.

## Penguin Shell 2.0 · Compilación 39

- La gravedad responde al ángulo físico y deja de empujar los iconos cuando la pantalla queda horizontal. Las filas de iconos ruedan hacia el nuevo borde al girar 90°. La intensidad del movimiento es ajustable.
- El inicio, el cajón y los controles usan iconos circulares. Las favoritas se desplazan entre las dos vistas. Deslizar hacia arriba sobre un hueco abre el cajón y después el buscador.
- La lupa de Inicio abre un buscador compacto con sugerencias locales. Se puede usar con Ctrl + F, flechas e Intro.
- La vibración opcional distingue los rebotes fuertes de los suaves y limita los avisos cuando hay muchas colisiones.
- La pestaña de Xfce se pliega hasta el borde aunque esté activada la navegación por gestos.
- La barra de Android se muestra de forma predeterminada en Móvil y se puede ocultar en Pantalla. El fondo de la terminal se puede activar también en el inicio táctil.
- La pulsación larga permite solicitar la desinstalación de aplicaciones personales mediante la confirmación de Android.
- Aplicaciones y Archivos tienen acceso directo en Ajustes. Se pueden comparar archivos con una referencia SHA-256 escrita o seleccionada.

## Penguin Shell 2.0 · Compilación 38

- **Móvil** comparte un motor de física entre favoritas y cajón. Los accesos también se pueden lanzar. Hay colisiones, rebotes, movimiento suave en reposo y gravedad opcional. El acelerómetro distingue una inclinación de un impacto.
- La apertura del cajón parte del icono de nueve puntos. El tamaño se adapta al espacio. La lupa filtra los resultados sin cambiar de pantalla.
- **Ajustes → Móvil** incorpora una vista previa del tamaño, estilo minimalista, gravedad, rotación y pausa opcional con ahorro. El perfil de ahorro reduce el muestreo y los fotogramas de forma predeterminada.
- El menú de aplicación añade la tienda de origen al perfil personal. Se conservan las opciones de favoritas, ocultación, información y desinstalación mediante Android.
- **Xfce** permite mantener pulsado para arrastrar en el panel táctil y redimensionar desde el menú. La pestaña plegada se ancla a la esquina. El visor aplica los perfiles de 12, 30 y 60 actualizaciones por segundo sin reiniciar.
- Se conserva la imagen de Debian de la 37. Cambia el script de arranque del visor y se mantienen los permisos de Android.

## Penguin Shell 2.0 · Compilación 37

- **Móvil** se abre con `movil`, desde Ajustes o con **Ctrl + Mayús + M**. Puedes elegirlo como inicio junto a Xfce y Terminal.
- Favoritas con iconos de Android a tamaño uniforme sobre negro. Acelerómetro y giroscopio opcionales, inercia, colisiones y retorno progresivo. El movimiento se detiene durante la selección, en segundo plano y con ahorro de batería.
- Los cuatro accesos abren la terminal, Xfce, los ajustes y el cajón. Una pulsación de dos segundos en una app abre las opciones de favoritas, ocultación y ficha del sistema.
- Los iconos se cargan en segundo plano. Los perfiles de trabajo se distinguen del personal y los iconos del cajón se cargan al abrirlo por primera vez.
- Se conserva la imagen de Debian de la 36, junto con Penguin Archivos y Penguin Proyectos.

## Penguin Shell 2.0 · Compilación 36

- **Penguin Proyectos** permite fijar carpetas e iniciar el gestor y la terminal juntos, crear un proyecto, escribir una nota y preparar tareas o informes.
- **Versiones** guarda copias manuales, comprueba los datos con SHA-256 y permite comparar y recuperar sin sobrescribir. **Editar** guarda una versión antes de abrir el texto en Mousepad.
- Nueve órdenes de terminal nuevas con salida JSON. Los listados permiten paginación. La copia opcional del comando de la 35 se conserva.
- El filtrado de nombres reutiliza un índice en memoria. La búsqueda de texto procesa bloques y la lista descarta selecciones obsoletas aunque se restaure la fecha de modificación.
- **F8** cubre la ventana. El programa evita abrir el editor o la carpeta si se oculta la ventana mientras termina una operación.
- Se actualiza el arranque de Xfce y el código de versión. El motor de Android, la imagen de Debian y los permisos permanecen iguales.

## Penguin Shell 2.0 · Compilación 35

- Nueva aplicación de Xfce **Penguin Archivos** con filtros por ruta, tamaño y fecha. Busca texto en archivos UTF-8 y salta entre coincidencias con su contexto.
- Compara dos versiones, localiza duplicados por SHA-256, contrasta una huella de referencia o abre una carpeta de proyecto junto con su terminal.
- Crea un ZIP de varios documentos. Antes de publicarlo se vuelve a leer cada entrada y se verifica su contenido. El ZIP se guarda sin cifrar.
- Usa `ps-archivos` en la terminal de Xfce. La guía permite guardar una copia para ejecutar desde Debian sin escritorio. Hay salida JSON para scripts.
- Actualización local de la sesión Xfce. Se conserva el código Android compilado de la 34 y se incrementa el código de versión a 35.

## Penguin Shell 2.0 · Compilación 34

- La nueva pestaña **Archivos** permite copiar documentos entre Android y la carpeta personal de Debian desde la terminal o la lupa de Xfce. Entra con `panel archivos` o **Ctrl + 5**. Desde una carpeta pulsa **F5** para actualizarla.
- En **Intercambio**, elige un archivo de Debian para exportarlo, calcular su SHA-256 o copiar la ruta para Bash. Al importar un archivo repetido se añade un número para conservar ambas copias.
- **Verificar** comprueba un archivo local frente a una suma de referencia o un segundo archivo. Funciona incluso antes de configurar Debian.
- El cuaderno permite corregir una nota o una tarea y copiarla a la otra lista. Al editar se conservan el número de la entrada, el estado de la tarea, el filtro y el borrador anterior.
- La 34 conserva la identidad y firma de la 33. Se instala como actualización sobre ella.

## Penguin Shell 2.0 · Compilación 33

- Centro de trabajo desde la lupa de Xfce, Ajustes, `panel` o Ctrl + Mayús + P en la terminal del launcher. Búsqueda conjunta de aplicaciones del móvil y 16 destinos de escritorio.
- Cuaderno con notas, tareas, filtros y búsqueda sin tildes. Las ediciones comprueban los índices y el guardado antes de descartar el borrador.
- Cálculos locales, conversión de unidades, estimación de transferencias, permisos, bases y fechas UTC.
- Búsqueda y copia de líneas de salida. Se puede limitar la lista a errores marcados por el launcher.
- La 33 inicia un canal privado con paquete y firma nuevos. Conserva instalada la 32 durante la [migración](docs/Guia.md#si-ya-usas-penguin-shell).

## Penguin Shell 2.0 · Compilación 32

- Xfce aprovecha los cuatro bordes de la pantalla. Los controles flotantes se apartan de la cámara y de los gestos de Android. La barra de navegación vuelve a la terminal según la preferencia guardada.
- El visor conserva el último fotograma completo al cambiar de resolución. El teclado del buscador deja de influir en el tamaño del escritorio al regresar de una aplicación. Al desplegar el teclado en horizontal, los controles pueden pasar a un lateral sin reducir la imagen anterior. El zoom mantiene el encuadre relativo.
- Los fondos incluidos utilizan el recorte centrado en vertical y horizontal. Si Xfce no renueva el fondo después de un giro, se solicita un repintado al estabilizarse el tamaño. Se respetan los fondos personales.
- Ajustes incorpora foco visible, búsqueda con Ctrl+F y navegación hasta la tarjeta que coincide con la consulta. Intro y la tecla equivalente del teclado numérico permiten abrir una coincidencia única. Los controles se adaptan mejor a ventanas estrechas y texto grande.
- La terminal distingue un toque de un gesto cancelado, respeta la selección al pegar y descarta las respuestas tardías de Tab cuando la línea ha cambiado. Reduce el trabajo de animación durante la salida continua.
- La copia de Debian revisa cambios en las carpetas y los enlaces durante el recorrido. Usa compresión de nivel 3 para reducir el trabajo del procesador a cambio de archivos algo mayores. La restauración comprueba las entradas y conserva una instalación anterior si la recuperación sigue pendiente.
- Se mantienen el identificador de aplicación y la firma de Experimental. El código de versión pasa de 31 a 32.

## Penguin Shell 2.0 · Compilación 31

- Xfce mantiene el último fotograma mientras está abierto el buscador. Al regresar se descartan mediciones transitorias y se espera al primer rectángulo de la nueva imagen antes de mostrarla.
- La lupa usa el editor de Android. Admite flechas e Intro para elegir entre aplicaciones con nombres iguales, un botón de borrar y Esc para volver.
- Ajustes conserva la posición y la consulta al volver de una sección. Admite búsqueda por palabras, controles de mayor tamaño y dos columnas en pantallas anchas.
- El editor del launcher separa el pegado de texto del envío. Mejora la selección con ratón, la navegación con caracteres Unicode, el cursor en órdenes largas y la búsqueda en el historial.
- Las exportaciones ZIP y TAR.GZ muestran bytes escritos y admiten cancelación. Se ha reducido la asignación de memoria al extraer archivos TAR. La recuperación de una restauración interrumpida incluye las marcas de instalación y la cuenta de Debian.
- Se conserva el identificador de Android, la versión visible y el certificado del canal Experimental.

## Penguin Shell 2.0 · Compilación 30

- Actualización directa de la RC8 de Experimental con la misma identidad y el código de versión 30. Las siguientes entregas de este canal deben incrementar el código y conservar el certificado.
- Xfce mantiene el visor, el encuadre y la conexión al alternar entre apps. Se pausan las solicitudes de imagen y se descartan mediciones transitorias de la ventana.
- La barra flotante se queda con teclado, aplicaciones, menú y plegado. El selector de acceso rápido se retira de Controles.
- La lupa vuelve a consultar el catálogo activo al pulsar Intro y solo abre una coincidencia inequívoca.
- Los selectores y el tamaño de letra de Ajustes se adaptan a ventanas estrechas. Se refuerzan el foco, el manejo con ratón, la tecla Esc y las etiquetas de accesibilidad.
- El ZIP de documentos utiliza el selector de Android y separa los archivos visibles de la copia completa de Debian. La copia completa interrumpe la escritura si detecta cambios y conserva los originales cuando la recuperación es ambigua.
- En Android 13 o posterior se pide al sistema ocultar la captura de la app en Recientes.

## 2.0.0-rc8 · Terminal limpia y controles de Xfce

- La terminal recupera toda la pantalla y el fondo liso. Se eliminan la cabecera, el marco, la marca de agua, el dock y el receptor de batería de la cabecera. Dos dedos o `settings` abren Ajustes.
- Las barras de Xfce conservan el teclado y el buscador. Se quita el acceso parecido a Intro. **Volver a la terminal** queda identificado con texto dentro de **Más**.
- La barra se recoge hacia su borde. El menú y las páginas de ajustes tienen transiciones breves que respetan la preferencia de movimiento reducido.
- **Panel táctil** es el valor inicial. **Toque directo** sigue disponible y la elección se guarda.
- Ajustes se reduce a cinco secciones y el menú del visor deja de incluir controles específicos de LibreOffice. Los programas de Debian siguen disponibles dentro de Xfce.
- Al desactivar las sugerencias se ocultan las predicciones en curso y se detiene el cálculo de las nuevas. Tab sigue completando bajo demanda.
- Tocar la línea para cambiar el cursor queda separado del gesto de Intro. Se ha retirado el interruptor de apertura automática del teclado que no tenía efecto.
- Instalación independiente de la RC7.

## 2.0.0-rc7 · Terminal y aplicaciones de Android

- La barra de Xfce incorpora una lupa junto al teclado. Filtra por nombre o paquete, prioriza favoritas y permite volver al escritorio desde Android. El índice de apps visibles se prepara fuera del hilo de interfaz y se comparte la lógica de búsqueda con Ajustes.
- **Inicio predeterminado** separa la elección de Terminal o Interfaz Xfce de la acción de abrir el escritorio en el momento. Las opciones se apilan en ventanas estrechas o con texto grande. Si cancelas el alta de Debian y vuelves a elegir Terminal, el asistente espera hasta que solicites Linux.
- La entrada calcula el espacio con las medidas reales de la fuente y el zoom. **Prompt corto** se aplica también a las órdenes nuevas.
- El barrido y las líneas CRT cubren el área de terminal incluida la salida previa. Se puede ajustar la velocidad, regular la intensidad o desactivar las líneas por tema. El barrido se pausa con el ahorro de batería, al perder el foco o al desactivar las animaciones.
- Edición independiente con certificado nuevo. No sustituye a la RC6.

## 2.0.0-rc6 · Inicio y personalización

- Elige Terminal o Interfaz Xfce como destino al arrancar. Tras una apertura automática interrumpida, el siguiente intento se queda en la terminal para facilitar la recuperación.
- Launcher de cristal opcional con fondo Aurora, seis acentos, accesos a apps, historial y archivos, y controles que se adaptan al teclado. El asistente de cuenta reorganiza los campos según la pantalla y oculta las contraseñas cuando sales de la app.
- El visor se pausa en segundo plano. Se evitan redibujados del cursor en reposo y consultas innecesarias al catálogo de aplicaciones.
- La esquina de salida de emergencia acepta una pulsación larga sin bloquear los toques breves sobre Ajustes o Listo. El cursor queda junto al indicador en más tamaños de pantalla.
- El teclado conserva los modificadores con la barra oculta. Se corrigen teclas enviadas a una ventana anterior, arrastres involuntarios, cambios de resolución descartados y problemas con el puntero al ampliar.
- Hay 16 accesos de Xfce desde PenguinShell, incluidos `xfce descargas` y `xfce escritorio`. Desde la terminal gráfica se puede usar `ps-open` con un archivo local. El escritorio intenta recuperar el panel y el gestor de ventanas también al iniciar.
- Las órdenes enviadas justo cuando Bash vuelve a aceptar texto podían mostrarse dos veces. Se descarta el eco repetido de Readline y se conserva la salida de los programas.
- La APK firmada actualiza la edición aislada de la RC5. La RC4 sigue siendo independiente.

## 2.0.0-rc5 · Vista previa independiente

- Escribe `xfce` o busca el escritorio en Ajustes. Se añaden 14 accesos con autocompletado, entre ellos `xfce archivos`, `xfce terminal` y `xfce writer`. La guía inicial aparece en español.
- El botón adicional de la barra flotante permite cambiar de ventana, ir a la terminal gráfica, abrir Archivos o deshacer. Ctrl, Alt y Shift se combinan con la siguiente tecla.
- Se corrigen teclas retenidas al perder el foco, repetición de teclas con acento, saltos de línea duplicados y arrastres con la rueda. El panel táctil incorpora clic derecho con dos dedos y desplazamiento horizontal.
- Una caída del panel o del gestor de ventanas deja vivas las aplicaciones. Hay hasta dos reintentos por componente. Se respetan paneles verticales y diseños personalizados.
- Se amplían los accesos a documentos, PDF y LibreOffice. La copia de Debian indica cuándo es necesario cerrar Xfce. La barra de búsqueda deja más espacio a los resultados en horizontal.
- Esta APK de pruebas se instala junto a RC4. Usa almacenamiento y certificado independientes.

## 2.0.0-rc4 · Móvil

- Panel único para el gesto de dos dedos, `settings`, `palette` y `menu`. Incluye búsqueda por nombre, favoritos de aplicaciones, controles de terminal y gestión de Debian.
- Se suman 18 paletas de color y los diseños de fondo Prisma y Halo. Se pueden fijar los temas más usados y ajustar el cristal del menú y de la barra flotante.
- Barra de teclado a izquierda o derecha, más combinaciones de edición y accesos a la calculadora, las imágenes, los PDF y los procesos.
- Xfce utiliza memoria compartida privada y una versión de Linux de compatibilidad si Android restringe su lectura. Se unifica el arranque de LibreOffice desde la terminal, el menú y los documentos. Writer, Calc, Impress y Draw disponen de modo básico.

## 2.0.0-rc3 · Móvil

- El launcher sugiere `debian-ui` desde `deb` y acepta `debian xfce`. La terminal de Xfce completa paquetes incluso antes de la primera descarga del catálogo de APT.
- Ajustes con vista previa, 10 temas nuevos, 3 diseños personales, selector del sistema para la foto, oscuridad, desenfoque y efectos opcionales.
- Controles flotantes, ocultos o fijos. Accesos a aplicaciones, ventanas y atajos. Modo de un toque para archivos, cuatro fondos adicionales y el logotipo de Debian en el menú.
- Inicio directo de Writer y Calc si están instalados, con perfil independiente opcional para recuperar una ventana.
- Conversión RGB565 por tabla y límites de 12, 20 o 30 fps. Actualización de seguridad de Debian para la imagen de nuevas instalaciones.

## 2.0.0-rc2 · Móvil

- El teclado y el escritorio comparten la misma ventana. El visor aprovecha el espacio que queda y mueve la barra al lateral si queda poca altura.
- En **Más** se elige entre toque directo y panel táctil, con tres tamaños de interfaz y atajos de edición y ventanas. Se recuerdan los ajustes.
- Android permite capturar tanto el escritorio como la terminal.
- La terminal gráfica vuelve a usar la identidad de Debian para poder ejecutar sudo. La primera instalación interactiva con APT prepara los índices cuando falten.
- Se agrupan movimientos consecutivos del puntero sin mezclar pulsaciones ni soltar botones antes de tiempo. El visor espera 100 ms tras el último cambio de tamaño para pedir una nueva resolución.

## 2.0.0-rc1 · Experimental

- Debian 13.8 y Xfce se instalan localmente desde la imagen integrada y verificada.
- Nueva orden `debian-ui` para abrir, recuperar, consultar y cerrar el escritorio.
- Visor local con soporte táctil, teclado virtual, teclado físico y ratón.
- La edición experimental usa su propio paquete Android y almacenamiento independiente.
- Pruebas sobre la imagen Debian ARM64, inventario de paquetes y validación del APK.

## 1.0.0-beta

Primera versión pública.

- Terminal-lanzador: abre apps por nombre y ejecuta comandos.
- Una línea con argumentos solo abre una app si coincide exactamente con su nombre; si no, se envía a Linux (p. ej. `ip a`).
- Aviso breve, una sola vez por sesión, cuando Android bloquea netlink (`ip addr`, `ss`).
- Sin rastreadores ni anuncios; permisos mínimos.
