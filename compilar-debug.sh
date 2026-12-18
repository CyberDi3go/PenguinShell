#!/usr/bin/env bash
# Compila la APK de depuración de PenguinShell.
# Reutiliza JDK/SDK/caché del entorno ($JAVA_HOME, $ANDROID_HOME, $GRADLE_USER_HOME).
set -euo pipefail
ROOT="$(cd "$(dirname "$0")" && pwd)"
JAVA_HOME="${JAVA_HOME:?JAVA_HOME must point to a JDK}"
ANDROID_HOME="${ANDROID_HOME:?ANDROID_HOME must point to the Android SDK}"
export JAVA_HOME ANDROID_HOME
export ANDROID_SDK_ROOT="$ANDROID_HOME"
export GRADLE_USER_HOME="${GRADLE_USER_HOME:?GRADLE_USER_HOME must be set}"
export PATH="$JAVA_HOME/bin:$PATH"

cd "$ROOT"
./gradlew --no-daemon assembleDebug "$@"

VERSION="$(sed -n 's/.*versionName = "\(.*\)".*/\1/p' app/build.gradle.kts | head -1)"
VERSION="${VERSION:-0.1.0}"
SRC="$ROOT/app/build/outputs/apk/debug/app-debug.apk"
OUTDIR="$ROOT/salida/$VERSION"
mkdir -p "$OUTDIR"
cp -f "$SRC" "$OUTDIR/terminal-launcher-$VERSION-debug.apk"
echo "APK: $OUTDIR/terminal-launcher-$VERSION-debug.apk"
ls -lh "$OUTDIR/terminal-launcher-$VERSION-debug.apk"
