# Carga de salida que llega al render (, §24.2.8) — medida por BUILD

Fuente: `proot-output-stress.py` (logs y JSON en `$TL_BENCH_OUT/output-stress-rate*.{log,json}` o el directorio `--out` del banco), x86_64 con el proot de los parches del freeze,
`bash -l` bajo proot por una PTY 80x24 como la de `libtlpty.so`, lectura de 16 KiB como `LinuxSession`, 5 ejecuciones por caso (medianas).
**Todos los casos PASS: 0 bytes perdidos, 0 líneas perdidas, sin cuelgues**, con consumidor sin límite y con consumidor limitado a 2 MB/s y a 0,5 MB/s
(la contrapresión funciona: el productor se bloquea en la PTY y no se pierde nada).

## Lo que sale de la PTY (consumidor sin límite)
| caso | bytes | líneas | tiempo | MB/s | líneas/s | bytes por ventana de 16 ms (p50 / p95 / máx) |
|---|---|---|---|---|---|---|
| `yes \| head -100000` | 300 000 | 100 000 | 0,078 s | 3,9 | 1,29 M | 65 K / 72 K / 72 K |
| `seq 1 200000` | 1 488 895 | 200 000 | 0,144 s | 10,4 | 1,39 M | 165 K / 195 K / 195 K |
| 1 MiB en una línea, sin `\n` | 1 048 578 | 1 | 0,086 s | 12,2 | — | 172 K / 372 K / 372 K |
| `yes` con ANSI (21 B por línea) | 2 100 000 | 100 000 | 0,38 s | 5,5 | 0,26 M | 61 K / 298 K / 402 K |

- Cada `\n` llega como `\r\n` (ONLCR de la PTY): 3 bytes por línea de `yes`.
- **Cada `read()` devuelve como mucho ~4 KiB** (límite de la PTY de Linux, mediana 134 B–4095 B); el búfer de 16 KiB casi nunca se llena. Hay 250–1500 lecturas por caso.
- **Ritmo sostenido que llega al render: 4–12 MB/s; picos de 70–400 KB en 16 ms (≈4–25 MB/s)** y hasta 1,4 millones de líneas por segundo (`seq`).
  En el móvil será más lento (proot sobre ptrace, CPU más lenta): cuenta con la mitad o menos, pero el diseño debe aguantar este tope.
- Con un consumidor lento el ritmo baja a lo que lee (1,4–1,8 MB/s con 2 MB/s; ~0,46 MB/s con 0,5 MB/s) y `yes | head -100000` + `seq 1 200000` + ANSI acaban en 0,2–1,5 s / 0,6–4,7 s respectivamente.

## Ctrl+C a mitad de un `yes` sin fin
- Del `0x03` a la siguiente marca de prompt: **12 ms** (máx 13 ms) sin límite, 6 ms con 2 MB/s, 9 ms (máx 15) con 0,5 MB/s. Muy por debajo de 1 s.
- Llegan 0,03–0,05 MB más después del `0x03` (lo que ya estaba en la PTY).
- La shell sigue usable (`echo USABLE-$((6*7))` → 42) en todas las ejecuciones.

## Qué significa para UI (propuestas)
1. **Agrupar por tiempo, no por lectura**: en 16 ms llegan hasta ~400 KB (≈25 lecturas de 4 KB). Acumular en un búfer y pintar una vez por frame; nunca un `emit`/recomposición por `read()`.
2. **Límite de trabajo por frame**: aunque el producto llegue a 400 KB/16 ms, solo las últimas ~5000 líneas (scrollback por defecto) pueden verse. Si un lote supera el límite, parsear/pintar solo la cola
   (las líneas anteriores se descartan sin parsear ANSI) y poner una sola línea «… N lines skipped» si hace falta. Con `seq 1 200000` (200 000 líneas en 0,14 s) conservar solo las últimas 5000 mantiene la memoria acotada.
3. **ANSI fuera del hilo principal**, y el `StringBuilder`/lista de líneas con tope por líneas **y por bytes**: la línea de 1 MiB sin salto debe partirse o recortarse (p. ej. a 64 KiB por línea lógica) o la clave estable/`Text` de Compose
   con un solo texto de 1 MiB bloquea el hilo (no se midió en el móvil).
4. **Contrapresión**: si el render va lento, dejar de leer la PTY es seguro (el kernel bloquea al productor, no pierde datos) y Ctrl+C sigue respondiendo en ms. No hace falta una cola ilimitada entre el hilo de lectura y la UI:
   un canal con tope (p. ej. 1–4 MiB) que bloquee al lector es suficiente.
5. Lo que **no** se ha medido aquí: el coste real de pintar en el móvil y la memoria de la app; esto es solo la carga de entrada. La prueba final del §24.2.8 (`yes | head -100000` sin bloqueos y sin crecer la memoria) hay que hacerla en el móvil.
