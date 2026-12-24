# Cómo comprobar el rendimiento

[Arquitectura](Arquitectura.md) · [Preparar Android](../BUILD.md#android) · [Validación en el teléfono](../BUILD.md#validación-física-pendiente)

## Comparar el mismo trabajo

La referencia de estos cambios es la compilación 49, revisión `27ad860`. El script [benchmarks.sh](../packaging/benchmarks.sh) usa los mismos programas de medición para las dos revisiones. Extrae los archivos antiguos a una carpeta temporal sin cambiar de rama ni tocar los archivos de trabajo. Requiere Bash, Git, tar, grep, diff, JDK 21 y `kotlinc` 2.4.21. Esta orden mide ambas revisiones y falla si las firmas de los resultados difieren.

```bash
./packaging/benchmarks.sh --compare 27ad860
```

En una copia sin historial Git puedes medir el árbol actual con `./packaging/benchmarks.sh`. Para medir únicamente la referencia en un repositorio con historial, usa `./packaging/benchmarks.sh 27ad860`.

Cada prueba calienta la JVM y calcula la mediana de varios lotes. Cierra otros procesos intensivos y repite en orden inverso para controlar cambios de carga o temperatura. Compara primero `resultados`, `checksum` y `pose` entre revisiones en el mismo equipo. Estas firmas detectan desviaciones en las muestras y se complementan con las pruebas funcionales de Gradle.

| Prueba | Carga | Medida |
| --- | --- | --- |
| [SearchBenchmark](../packaging/SearchBenchmark.kt) | 300 apps ficticias, 16 consultas y catálogo ya preparado | CPU del hilo y bytes asignados por consulta |
| [TerminalBenchmark](../packaging/TerminalBenchmark.kt) | Color ANSI, línea larga, rejilla VT e historial | CPU del hilo y bytes asignados por operación |
| [DesktopWireBenchmark](../packaging/DesktopWireBenchmark.java) | Rectángulos RFB de 1280 × 720, 320 × 180 y 32 × 32 | CPU al leer y copiar una respuesta en memoria |
| [FlowBenchmark](../packaging/FlowBenchmark.java) | 12, 72 y 300 iconos en deriva, sacudida y gravedad con arrastre | Microsegundos de CPU por paso de 1/60 s |

## Qué cambió

La tabla recoge asignaciones temporales de OpenJDK 21 en Linux x86-64. Los contadores miden los bytes que el hilo reserva al ejecutar cada operación. La RAM retenida, la memoria gráfica y la autonomía se miden por separado en Android. El índice de nombres conserva claves de búsqueda mientras vive el catálogo y desplaza ese trabajo fuera de las pulsaciones sucesivas.

| Operación | Antes, bytes | Después, bytes |
| --- | ---: | ---: |
| Completar el prefijo de una app entre 300 | 176.277 | 310 |
| Procesar un bloque de 256 líneas con color | 989.584 | 21.904 |
| Capturar 120 × 42 celdas del terminal | 64.112 | 32.464 |
| Actualizar el progreso tras 5.000 líneas | 40.080 | 24 |

En la simulación de 12 iconos a la deriva se contaron 549.978 comprobaciones de distancia en la referencia y 25.258 en la revisión optimizada durante 8.333 pasos. Para obtener este recuento se instrumentaron ambos recorridos del motor, incluido el de máscaras. El script de tiempos se ejecuta sin esos contadores. Con 300 iconos y sacudidas hubo demasiada dispersión para concluir que el tiempo de CPU hubiera mejorado.

En el visor, la tabla de conversión de color pasa de 256 KiB a 2 KiB. La ruta de bloques añade un bitmap reutilizable de 64 KiB cuando aparece la primera región compatible. La prueba JVM excluye la transferencia por socket, la copia final a Android y el compositor. Para comprobar los 65.536 colores, los rectángulos superpuestos y el cambio de resolución se usa `DesktopPixelsReplay`.

## Comprobaciones frente a la compilación 49

Además de las pruebas que conserva el proyecto, se compararon ambas revisiones con las mismas entradas sintéticas en Linux.

- **Búsqueda**. Se compararon 2.640 consultas en catálogos con nombres repetidos, tildes, espacios, signos, emoji y varios alfabetos. Coincidieron 126.720 puntuaciones, las listas ordenadas y la selección al pulsar Intro.
- **Terminal**. Se repartieron las secuencias de control en 118.304 fragmentos. En 35.000 pasos se compararon texto, atributos, cursor e historial, también al cambiar el tamaño de la rejilla.
- **Móvil**. En 15.200 fotogramas simulados con entre 1 y 500 cuerpos se compararon las posiciones y el estado del movimiento. Los valores comparados coincidieron bit a bit.
- **Modo PC**. La prueba de dibujo usa el motor de software de Paparazzi. Compara los 65.536 colores RGB565 con la conversión de referencia, mezcla bloques normales y compactos y cambia el tamaño de la pantalla.

Estas comprobaciones cubren entradas concretas. Al medir en el teléfono conviene prestar especial atención a la primera orden tras caducar la caché de aplicaciones. Si el enrutador necesita identificar una app en ese momento, aún puede tener que esperar a Android.

## Detectar regresiones

Después de preparar los recursos indicados en [BUILD.md](../BUILD.md), ejecuta las pruebas de las dos variantes y la compilación optimizada. Las reproducciones de interfaz se ejecutan por separado porque necesitan el motor de dibujo de Paparazzi.

```bash
./gradlew -PisolatedPreview=true :app:testFullReleaseUnitTest :app:testPlayDebugUnitTest :app:assembleFullRelease
./gradlew -PisolatedPreview=true -Pdesign :app:testPlayDebugUnitTest \
  --tests 'org.nivoshell.penguinshell.ui.snap.*Replay'
```

| Riesgo | Prueba que lo ejercita |
| --- | --- |
| Dos consultas simultáneas o instalación durante la lectura | `InstalledAppsTest` |
| Tildes, empate, perfiles y errores de escritura | `AppSearchRegressionTest`, `MobileSuggestionsTest`, `VisibleAppIndexTest` |
| Una tanda de iconos termina después de cambiar de filtro | `MobileArtworkTest`, `MobileArtworkReplay` |
| Un gesto se confunde con un arrastre o se repite al abrir el teclado | `MobileTouchReplay`, `TerminalTouchReplay` |
| Se omiten contactos, rebotes o cambios de orientación | `FlowSeparationTest`, `FlowTest`, `TiltInputTest` y [ensayo prolongado](../BUILD.md#prueba-continua-del-movimiento) |
| Secuencias ANSI partidas, cursor, scroll o redimensionado | `TerminalOutputTest` y las capturas del pseudoterminal |
| El visor pierde color o presenta un bloque incompleto | `DesktopWirePixelsTest`, `DesktopWireTest`, `DesktopPixelsReplay` |

## Medir en un teléfono ARM64

Usa el mismo dispositivo, brillo, frecuencia de pantalla, temperatura inicial, fondo, número de iconos y perfil de energía. Compara compilaciones de tipo Release. Registra por separado el primer arranque y el regreso al inicio. Repite cada escenario al menos tres veces.

1. Deja las favoritas flotando durante un minuto, abre el cajón y alterna filtro, búsqueda y vuelta al inicio. Repite con gravedad hasta que los iconos queden quietos. Comprueba los gestos en las cuatro direcciones y las etiquetas de TalkBack. Deja la app en segundo plano y verifica que el acelerómetro vuelva a responder al reanudar.
2. En la terminal, genera varias páginas de texto con color, abre una aplicación de pantalla completa y vuelve al historial. Desplázate hacia arriba mientras sigue llegando texto. Comprueba que se mantienen el cursor, los enlaces y la fila seleccionada.
3. En Xfce, desplaza la misma ventana con los tres perfiles de velocidad, muestra y oculta el teclado y gira la pantalla. Deja el escritorio abierto en segundo plano y vuelve a él.
4. Captura los tiempos de fotograma con una traza de sistema de Android. Compara la mediana, el percentil 95 y el porcentaje de fotogramas tardíos. Anota CPU y PSS por proceso. Separa el launcher de los procesos de Debian y compara el consumo en reposo con la pantalla visible y cubierta.

Mantén iguales los límites de FPS, la resolución, la sensibilidad y las opciones de animación. Una reducción del trabajo de un algoritmo por sí sola no determina la fluidez de toda la aplicación.
