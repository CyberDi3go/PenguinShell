#!/bin/bash
# Arnés de libtlpty.so (x86_64 del host, compilada desde native/tlpty/tlpty.c SIN modificar y fuera de native/: en <tmpdir>/lib).
# Llama a las MISMAS funciones JNI que usa la app (spawn con tamaño inicial, resize, write/read por el maestro, waitFor, echoOn) desde una JVM:
# clase gemela native/tests/jni/.../TlPty.java (solo declara los `native`). Casos: stty size / tput cols|lines tras spawn y tras resize, SIGWINCH a un programa
# en primer plano, ECHO apagado/encendido (echoOn) y waitFor. No hay driver en C puro porque spawn/resize necesitan un JNIEnv; la JVM lo da sin tocar fuentes.
# No prueba el .so de Android (arm64) ni ART. Uso: pty-harness.sh <proot> <loader> <rootfs> [tmpdir]
set -euo pipefail
HERE="$(cd "$(dirname "$0")" && pwd)"; T=${4:-/tmp/tlpty-winsize}; mkdir -p "$T/cls" "$T/lib"
JH=$(dirname "$(dirname "$(readlink -f "$(which javac)")")")
gcc -O2 -Wall -shared -fPIC -I"$JH/include" -I"$JH/include/linux" -o "$T/lib/libtlpty.so" "$HERE/../tlpty/tlpty.c"
( cd "$HERE/jni" && javac -d "$T/cls" io/github/cyberdi3go/penguinshell/full/pty/TlPty.java TlPtyWinsizeTest.java )
java --add-opens java.base/java.io=ALL-UNNAMED -Djava.library.path="$T/lib" -cp "$T/cls" TlPtyWinsizeTest "$(readlink -f "$1")" "$(readlink -f "$2")" "$(readlink -f "$3")" "$T/tmp"
