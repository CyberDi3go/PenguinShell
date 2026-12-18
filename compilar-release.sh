#!/usr/bin/env bash
# Compila y firma la APK release de Terminal Launcher.
#
# La firma no está en Gradle: se hace después con zipalign + apksigner (v2+v3).
# Configuración por variables de entorno o por un archivo "release.env" local
# (ignorado por git; ver release.env.example):
#   JAVA_HOME, ANDROID_HOME, GRADLE_USER_HOME (opcional)
#   TL_KEYSTORE       ruta al keystore PKCS12 de release
#   TL_KEY_ALIAS      alias de la clave (por defecto: terminallauncher)
#   TL_KEYSTORE_PASS_FILE  archivo con la contraseña del keystore
#   TL_OUT_DIR        carpeta de salida (por defecto: salida/<versión>-release)
#   TL_APK_NAME       nombre del APK final (por defecto: terminal-launcher-<versión>-release.apk)
#
# Uso: ./compilar-release.sh [--aab] [argumentos extra de Gradle]
#   --checks  ejecuta antes lintRelease y testReleaseUnitTest y guarda los
#             informes (y mapping.txt) en <salida>/informes/
#   --aab  genera también el Android App Bundle (bundleRelease) y lo firma
#          con jarsigner usando la misma clave (válida como clave de subida).
set -euo pipefail
ROOT="$(cd "$(dirname "$0")" && pwd)"
cd "$ROOT"

BUILD_AAB=0
RUN_CHECKS=0
GRADLE_ARGS=()
for a in "$@"; do
  case "$a" in
    --aab) BUILD_AAB=1 ;;
    --checks) RUN_CHECKS=1 ;;
    *) GRADLE_ARGS+=("$a") ;;
  esac
done

ENV_FILE="${TL_ENV_FILE:-$ROOT/release.env}"
if [ -f "$ENV_FILE" ]; then
  # shellcheck disable=SC1090
  set -a; . "$ENV_FILE"; set +a
fi

: "${JAVA_HOME:?Define JAVA_HOME}"
: "${ANDROID_HOME:?Define ANDROID_HOME}"
: "${TL_KEYSTORE:?Define TL_KEYSTORE}"
: "${TL_KEYSTORE_PASS_FILE:?Define TL_KEYSTORE_PASS_FILE}"
TL_KEY_ALIAS="${TL_KEY_ALIAS:-terminallauncher}"
BUILD_TOOLS_VERSION="${BUILD_TOOLS_VERSION:-35.0.0}"
export JAVA_HOME ANDROID_HOME ANDROID_SDK_ROOT="$ANDROID_HOME"
[ -n "${GRADLE_USER_HOME:-}" ] && export GRADLE_USER_HOME
export PATH="$JAVA_HOME/bin:$PATH"
BT="$ANDROID_HOME/build-tools/$BUILD_TOOLS_VERSION"

[ -r "$TL_KEYSTORE" ] || { echo "No se puede leer el keystore" >&2; exit 1; }
[ -r "$TL_KEYSTORE_PASS_FILE" ] || { echo "No se puede leer el archivo de contraseña" >&2; exit 1; }

# Bloqueo estricto de permisos/servicios prohibidos en el manifiesto fuente.
FORBIDDEN_MANIFEST_RE='NotificationListenerService|BIND_NOTIFICATION_LISTENER_SERVICE|TerminalNotificationListener|AccessibilityService|BIND_ACCESSIBILITY_SERVICE|android\.permission\.INTERNET|android\.permission\.(SEND|READ|RECEIVE)_SMS'
if grep -En "$FORBIDDEN_MANIFEST_RE" "$ROOT/app/src/main/AndroidManifest.xml"; then
  echo "ERROR: permiso o servicio prohibido detectado en app/src/main/AndroidManifest.xml" >&2
  exit 1
fi

TASKS=(clean)
[ "$RUN_CHECKS" = 1 ] && TASKS+=(lintRelease testReleaseUnitTest)
TASKS+=(assembleRelease)
[ "$BUILD_AAB" = 1 ] && TASKS+=(bundleRelease)
./gradlew --no-daemon "${TASKS[@]}" "${GRADLE_ARGS[@]}"

VERSION="$(sed -n 's/.*versionName = "\(.*\)".*/\1/p' app/build.gradle.kts | head -1)"
OUTDIR="${TL_OUT_DIR:-$ROOT/salida/$VERSION-release}"
mkdir -p "$OUTDIR"
UNSIGNED="$ROOT/app/build/outputs/apk/release/app-release-unsigned.apk"
ALIGNED="$OUTDIR/.aligned.apk"
FINAL="$OUTDIR/${TL_APK_NAME:-terminal-launcher-$VERSION-release.apk}"

"$BT/zipalign" -f -P 16 4 "$UNSIGNED" "$ALIGNED"
# PKCS12: la contraseña de la clave es la del almacén, así que basta --ks-pass.
"$BT/apksigner" sign \
  --ks "$TL_KEYSTORE" --ks-type PKCS12 --ks-key-alias "$TL_KEY_ALIAS" \
  --ks-pass "file:$TL_KEYSTORE_PASS_FILE" \
  --v1-signing-enabled false --v2-signing-enabled true --v3-signing-enabled true \
  --out "$FINAL" "$ALIGNED"
rm -f "$ALIGNED" "$FINAL.idsig"

"$BT/zipalign" -c -P 16 4 "$FINAL"
# --min-sdk-version 24 obliga a comprobar también el bloque v2 (con minSdk>=28
# apksigner solo informa de v3 por defecto).
"$BT/apksigner" verify --verbose --min-sdk-version 24 "$FINAL" | grep -E "Verified using v[123] "
# Bloqueo estricto también sobre el manifiesto final fusionado dentro del APK.
if "$BT/aapt2" dump xmltree "$FINAL" --file AndroidManifest.xml | grep -En "$FORBIDDEN_MANIFEST_RE"; then
  echo "ERROR: permiso o servicio prohibido detectado en el manifiesto final del APK" >&2
  rm -f "$FINAL"
  exit 1
fi
if [ "$RUN_CHECKS" = 1 ]; then
  INF="$OUTDIR/informes"; mkdir -p "$INF"
  cp -f "$ROOT/app/build/reports/lint-results-release.html" "$INF/" 2>/dev/null || true
  cp -f "$ROOT/app/build/intermediates/lint_intermediate_text_report/release/lintReportRelease/lint-results-release.txt" "$INF/" 2>/dev/null || true
  if [ -d "$ROOT/app/build/reports/tests/testReleaseUnitTest" ]; then
    rm -rf "$INF/tests-release"; cp -r "$ROOT/app/build/reports/tests/testReleaseUnitTest" "$INF/tests-release"
  else
    echo "Sin tests unitarios (testReleaseUnitTest NO-SOURCE)" > "$INF/tests-release.txt"
  fi
  cp -f "$ROOT/app/build/outputs/mapping/release/mapping.txt" "$INF/mapping.txt"
else
  cp -f "$ROOT/app/build/outputs/mapping/release/mapping.txt" "$OUTDIR/mapping.txt" 2>/dev/null || true
fi
( cd "$OUTDIR" && sha256sum "$(basename "$FINAL")" > "$(basename "$FINAL").sha256" )
ls -lh "$FINAL"; cat "$FINAL.sha256"

if [ "$BUILD_AAB" = 1 ]; then
  AAB_SRC="$ROOT/app/build/outputs/bundle/release/app-release.aab"
  AAB="$OUTDIR/terminal-launcher-$VERSION-release.aab"
  # La contraseña se pasa por variable de entorno, no por la línea de órdenes.
  TL_STOREPASS="$(cat "$TL_KEYSTORE_PASS_FILE")"; export TL_STOREPASS
  "$JAVA_HOME/bin/jarsigner" -storetype PKCS12 -keystore "$TL_KEYSTORE" \
    -storepass:env TL_STOREPASS -sigalg SHA256withRSA -digestalg SHA-256 \
    -signedjar "$AAB" "$AAB_SRC" "$TL_KEY_ALIAS" >/dev/null
  unset TL_STOREPASS
  # Sin -strict: con una clave autofirmada (lo normal en Android) -strict sale con
  # código 4 por "certificate chain invalid", aunque la firma sea correcta.
  "$JAVA_HOME/bin/jarsigner" -verify "$AAB" | grep -q "^jar verified" \
    && echo "AAB: jar verified" || { echo "AAB: la verificación de jarsigner ha fallado" >&2; exit 1; }
  ( cd "$OUTDIR" && sha256sum "$(basename "$AAB")" > "$(basename "$AAB").sha256" )
  ls -lh "$AAB"; cat "$AAB.sha256"
fi
