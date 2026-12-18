#!/bin/bash
# Medida del arranque de Linux (PLAN §24.2.7) en x86_64: compila el proot de los parches del freeze, prepara los rootfs de prueba (Debian + sudo [+ extras]),
# y corre proot-startup-bench.py (N repeticiones, mediana) y la réplica Java de los pasos del host (BootstrapBench.java).
# Uso: proot-startup-bench.sh [-n 30] [--cold-n 15] [--out DIR] [--tar /tmp/repro/rootfs.tar.gz] [--work /tmp/tl-bench]
# Necesita red solo la primera vez (apt oficial de Debian para preparar los rootfs; descarga del tarball de proot si no está en /tmp/full20-src).
set -euo pipefail
HERE="$(cd "$(dirname "$0")" && pwd)"
N=30; COLD=15; OUT="${TL_BENCH_OUT:-$HERE/bench-out}"; TAR=/tmp/repro/rootfs.tar.gz; WORK=/tmp/tl-bench
while [ $# -gt 0 ]; do case $1 in -n) N=$2; shift 2;; --cold-n) COLD=$2; shift 2;; --out) OUT=$2; shift 2;; --tar) TAR=$2; shift 2;; --work) WORK=$2; shift 2;; *) echo "opción desconocida: $1" >&2; exit 2;; esac; done
mkdir -p "$OUT" "$WORK"
B="$WORK/proot-x86"; [ -x "$B/proot" ] || "$HERE/build-proot-x86.sh" "$B"
python3 "$HERE/proot-startup-bench.py" --proot "$B/proot" --loader "$B/loader" --work "$WORK" --out "$OUT" -n "$N" --cold-n "$COLD" --tar "$TAR" 2>&1 | tee "$OUT/startup-bench.log"
# Réplica Java de lo que el host hace antes de cada arranque (L2sRepair + Bootstrap.apply + migración); 'fast' = propuesta.
CA="$WORK/cadir"; R="$WORK/extras/rootfs"
if [ ! -d "$CA" ]; then mkdir -p "$CA"; for f in "$R"/usr/share/ca-certificates/mozilla/*.crt; do b=$(basename "$f" .crt); { openssl x509 -in "$f" -text -noout | head -c 3000; openssl x509 -in "$f"; } > "$CA/$b.0"; done; fi
rm -f "$WORK/l2s.stamp"; java "$HERE/BootstrapBench.java" "$R" "$CA" fast 1 > /dev/null   # calienta: reescribe fuentes y deja la marca
: > "$OUT/jvm-hoststeps.csv"
for mode in current fast; do for j in 1 2 3 4 5 6 7; do java -XX:+UseSerialGC "$HERE/BootstrapBench.java" "$R" "$CA" $mode 4 >> "$OUT/jvm-hoststeps.csv"; done; done
echo "resultados: $OUT/startup-bench.json  $OUT/jvm-hoststeps.csv"
