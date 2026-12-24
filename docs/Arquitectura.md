# Guía para mantener Penguin Shell

[Inicio](../README.md) · [Compilar y probar](../BUILD.md) · [Medir el rendimiento](Rendimiento.md) · [Seguridad](../SECURITY.md)

La actividad de Android aloja tres modos. Los tres comparten los ajustes y el catálogo de aplicaciones. La terminal puede seguir recibiendo datos mientras ves el escritorio. Cambiar de modo, pausar la presentación y cerrar una sesión son acciones distintas.

## Dónde empezar un cambio

Las rutas de esta tabla parten de [app/src/main/java/org/nivoshell/penguinshell](../app/src/main/java/org/nivoshell/penguinshell).

| Si vas a cambiar… | Empieza en | Comprueba también |
| --- | --- | --- |
| Arranque, botón Inicio o vuelta a primer plano | `MainActivity.kt`, `ui/TerminalApp.kt` | `ui/TerminalViewModel.kt`, `ui/settings/StartMode.kt` y `ui/desktop/LaunchPolicy.kt` |
| Una orden de terminal | `commands/`, `core/CommandsBootstrap.kt` | Reglas de `core/LineRouter.kt`, argumentos y completado en `core/CommandCompleter.kt` |
| Qué apps aparecen y en qué orden | `core/CommandEngine.kt`, `core/InstalledApps.kt` | `system/AndroidController.kt`, `core/AppKey.kt`, `core/AppPrefs.kt` y `data/LocalStore.kt` |
| Resolución de nombres al pulsar Intro | `core/AppMatcher.kt`, `core/AppGhost.kt` | `core/AcceptSuggestion.kt`, `core/EnterAppGhost.kt` y `previewInput` en el modelo de vista |
| Búsqueda móvil y favoritas | `ui/settings/VisibleAppIndex.kt`, `MobileSuggestions.kt` | `MobileQuickSearch.kt`, `MobileQuickAnswers.kt`, `SubnetMath.kt`, `MobileHome.kt` y las pruebas de nombres repetidos |
| Iconos, widgets o etiquetas para TalkBack | `ui/settings/MobileContent.kt`, `MobileArtwork.kt` | `MobileIcon.kt`, `MobileCatalog.kt`, `MobileWidgets.kt` y `ui/mobile/FloatingHome.java` |
| Colisiones, giros, formaciones o acelerómetro | `ui/mobile/Flow.java`, `TiltInput.java` | `Squash.java`, `Links.java`, `TouchLight.java`, `MobilePacing.java`, `CollisionFeedback.java`, `ImpactBuzz.java`, `DrawerReveal.java` y `BackgroundSwipe.java` |
| Texto, color e historial | `ui/linux/LinuxSessionController.kt` | `ui/linux/VtScreen.kt`, `ui/linux/SessionLineAssembler.kt` y `ui/tabs/TabScreen.kt` |
| Visor y entrada de Xfce | `ui/desktop/DesktopHost.kt`, `DesktopSurface.java` | `DesktopWire.java`, `DesktopRaster.java`, `DesktopInput.java` y `RelativePointer.java` |
| Mandos del modo PC | `ui/desktop/DesktopPads.kt`, `PadServer.kt` | `PadState.kt`, `PadPointer.kt`, `SteamReport.kt` y, en Debian, `packaging/pad.c` y `pad-test.py` |
| Sonido y Firefox del modo PC | `ui/desktop/DesktopAudio.kt` y, en Full, `DesktopPrograms.kt` | En `assets/desk`, `programs-xfce`, `sound-xfce`, `dress-xfce` y `firefox.js`. `packaging/programs.sh` prepara los paquetes |
| 3D de Debian con el chip del móvil | `ui/desktop/DesktopGpu.kt`, `native/gpu/ps-gpu.c` | `packaging/gpu.c`, `native/build-gpu.sh` y su parche |

Las interfaces compartidas están en [api](../app/src/main/java/org/nivoshell/penguinshell/api). El proveedor de Linux, la instalación de Debian y las copias de seguridad pertenecen a [Full](../app/src/full/java/org/nivoshell/penguinshell/full). Mantén las llamadas a Linux detrás del proveedor para que [Play](../app/src/play) pueda compilar sin Debian. El código nativo y la receta del sistema invitado se mantienen en [native](../native) y [packaging](../packaging).

## Ciclo de vida de una app

1. Android enumera los destinos del launcher. Una clave puede incluir paquete, actividad y número de serie del perfil. Dos iconos con el mismo nombre pueden abrir destinos distintos.
2. `InstalledApps` comparte una lectura entre los trabajadores que la piden a la vez. Un evento de paquetes cambia la generación sin esperar al sistema. La siguiente lectura rechaza los datos de la generación anterior.
3. `CommandEngine` vuelve a aplicar apps ocultas y orden de uso. La caché de instalación conserva solo datos que proceden de Android.
4. `VisibleAppIndex` asocia favoritas y etiquetas a destinos visibles. En Móvil, el índice nuevo se prepara en segundo plano. Si se oculta una app mientras se guarda el cambio, se resuelven sus favoritas con el índice original y se retira la clave del catálogo más reciente.
5. Cada gesto comprueba el destino visible. La búsqueda rápida permite una selección explícita. El motor de la terminal distingue entre predecir, completar y ejecutar. Los nombres de Android se abren mediante su clave y nunca se convierten en texto para Bash.

## Móvil y fluidez

`MobileIconPlan` reparte un presupuesto de texturas de 5 MiB en dispositivos de poca memoria y 12 MiB en los demás. Las favoritas se procesan primero. El cargador resuelve perfiles, aplica máscaras y prepara bitmaps en un trabajador. Antes de publicar un lote, el hilo principal comprueba la generación. Un cambio de estilo o tamaño invalida las imágenes incompatibles.

`MobileArtwork` crea una inicial temporal cuando una fila visible necesita una imagen que aún no ha llegado. La lupa lee como máximo sus cinco resultados. `MobileContent` instala posiciones y etiquetas una vez por página y conserva los índices pendientes en la vista. Al completar una carga, `FloatingHome.updateImage` contrasta posición e identificador. Así, al filtrar un cajón mientras carga, una app no puede heredar la imagen de otra.

`FloatingHome` trabaja en píxeles para dibujar y recibir eventos. `Flow` usa dp para posiciones y dp/s para velocidad. Inicio y cajón tienen mundos independientes. Al pausar la vista se detienen los fotogramas y el acelerómetro. Los widgets permanecen legibles mientras sus cuerpos participan en la misma simulación.

| Escena | Qué hace el motor |
| --- | --- |
| Hasta 5 cuerpos | Comprueba las parejas directamente. |
| De 6 a 16 | Durante la deriva lenta, guarda los vecinos cercanos de cada cuerpo en una máscara. Si una pareja se solapa, repite el cálculo completo en el orden original para incluir choques en cadena. |
| Desde 17 | Una cuadrícula espacial selecciona parejas próximas. Si se llena, el motor recorre todas las parejas. |

La distancia de seguridad incluye el desplazamiento de **ambos** cuerpos. Cambiar el tamaño, arrastrar o superar el desplazamiento permitido obliga a reconstruir la información de vecinos. Antes de tocar ese margen, ejecuta las pruebas de separación, choques oblicuos y reanudación que se describen en [BUILD.md](../BUILD.md#prueba-continua-del-movimiento).

### Iconos elásticos

Los contactos siguen siendo entre círculos. `Squash` guarda aparte la forma visible de cada icono con el ángulo duplicado: apretar por la izquierda o por la derecha produce la misma figura. Un muelle amortiguado la devuelve al círculo. Esa forma nunca empuja a otro icono ni mantiene despierto un montón.

Con el dedo sobre un icono, `Flow.cushion` reparte la presión entre los que forman una fila contra el borde. Cada uno cede una parte de su ancho antes de que la fila se rompa. Con la elasticidad a cero se usa el cálculo rígido original y `packaging/FlowBenchmark.java` debe dar las mismas posiciones.

`Elastic.kt` reúne el muelle y la resistencia de todas las superficies de Compose. `SheetMotion` mueve menús, paneles y páginas con el dedo, conserva la velocidad al soltar y avisa al fondo mediante `LocalGlassPull`. `ElasticEdges` hace lo mismo con el final de las listas. Un trazo que ya ha movido la lista no arrastra la hoja, para no cerrarla sin querer. En el inicio, `DrawerReveal` tiene su propio muelle y `FloatingHome` lo sujeta mientras dura el gesto. La vista cambia de página al empezar el trazo y pide `RETURN` si el dedo la devuelve.

`Orden` y `Órbita` asignan un lugar a cada icono y lo atraen con un muelle. Las colisiones siguen activas. Un icono atrapado durante 0,8 segundos puede pasar por encima de los demás para volver a su sitio.

Sin físicas (`Flow.setPhysics(false)`), cada icono va a su asiento con un muelle, sin choques ni acelerómetro. `HomeOrder` guarda el orden que se da a mano, también en Orden con físicas. Cambiar el alto del cajón con `Flow.resize` mueve los iconos a las filas que quedan por encima del teclado. El mundo del inicio no cambia de tamaño mientras el cajón está a la vista.

`CollisionFeedback` decide cuándo y con qué fuerza se nota un choque, y cuenta también las sacudidas. `ImpactBuzz` lo lleva al motor de vibración en un hilo propio que nunca acumula pulsos. `TiltInput` descarta el eco de esa vibración para no leerlo como un golpe.

`MobilePacing` pide hasta 120 FPS solo durante los gestos y el movimiento rápido. Si más de un tercio de los últimos 90 fotogramas llega tarde, vuelve a 60 durante 20 segundos.

## Del terminal al dibujo

`LinuxSessionController` recibe fragmentos del pseudoterminal. `AltScreenSplitter` reconoce cuándo un programa entra en pantalla completa, incluso si una orden de escape se reparte entre dos lecturas.

- En la salida normal, `AnsiStripper` filtra las secuencias de control. `SessionLineAssembler` conserva la posición del cursor y cuenta los caracteres realmente almacenados. `OutputBurst` agrupa actualizaciones y evita copiar las líneas anteriores si solo cambia el progreso.
- En la pantalla alternativa, `VtScreen` interpreta los parámetros con `CsiParameters`. El búfer pertenece a una rejilla y se usa dentro de su bloqueo. La pantalla visible se copia antes de publicarla.
- En las pestañas, las filas archivadas dejan de modificarse. Cada captura conserva una lista de referencias privadas. La interfaz copia las celdas que va a mostrar y usa el número absoluto de fila para que el desplazamiento conserve su lugar al recortar el historial.

No guardes texto de la terminal, búsquedas, rutas personales ni nombres de apps reales en datos de prueba o trazas. Usa las muestras sintéticas del repositorio.

## Del escritorio al panel de Android

`DesktopWire` valida dimensiones y lee rectángulos RFB del socket local. El lector conserva como máximo un bloque de 32.768 píxeles por operación. `DesktopRaster` prepara el bloque RGB565 fuera del bloqueo de la vista. Si el bloque tiene al menos 4.096 píxeles, ancho par, filas sin relleno y orden de bytes compatible, lo copia al bitmap de destino con un lienzo de software. Los otros bloques pasan por la expansión de color y `setPixels`.

Solo el lector reutiliza el bloque temporal. El lienzo de la vista accede a la imagen bajo el mismo bloqueo que la copia final. Tras cambiar la resolución se conserva la imagen anterior hasta poder presentar la nueva. El lector debe terminar de consumir un bloque antes de reutilizar sus bytes. `FrameGate` coordina la pausa y el modo de velocidad con una única petición en curso.

## Del 3D de Debian al chip del móvil

Debian no puede abrir el chip gráfico, y Android sí. Mesa trae en Debian el controlador `virpipe`, que envía las órdenes de OpenGL por un socket en lugar de dibujar. Al otro lado, `libpsgpu.so` las repite con virglrenderer sobre el OpenGL ES de Android y devuelve cada imagen por memoria compartida. Por eso no depende del fabricante del chip.

- `DesktopGpu` arranca `libpsgpu.so` como un proceso aparte, fuera de PRoot, y lo cierra al cerrar su entrada. El programa prueba el controlador en un proceso hijo antes de ofrecerlo y rechaza los que dibujan por software.
- Cada programa de Debian tiene su propio proceso al otro lado. Si el controlador se cierra, cae solo ese programa. Con dos fallos seguidos el servicio se retira.
- `desk/gpu/ready` está bloqueado con `flock` mientras se aceptan programas. El kernel suelta el bloqueo con el proceso, así que un archivo olvidado no engaña a nadie.
- `packaging/gpu.c` lo comprueba al empezar cada programa y pone `GALLIUM_DRIVER`. Sin servicio, y en navegadores, LibreOffice y programas GTK, Mesa dibuja con el procesador. Un valor puesto por el usuario se respeta.

## Antes de integrar

- Construye Full y Play. Revisa las pruebas que aparecen como omitidas por faltar una imagen o un entorno específico.
- Ejecuta los cuatro ensayos de [rendimiento](Rendimiento.md) con la misma máquina, JDK y fuentes de prueba. Si cambian las firmas de los resultados, explica la diferencia antes de interpretar los tiempos.
- Reproduce los gestos y la copia de píxeles con Paparazzi. Después verifica la respuesta del sensor, el teclado y el compositor en un teléfono ARM64.
- Para una publicación, sigue [el procedimiento de firma](../BUILD.md#firma-local). Una prueba de compilación puede verificar una APK sin firmar. Una actualización de la beta instalada requiere conservar el identificador de aplicación y la firma de su canal.
