#!/usr/bin/env bash
# Compila y firma la APK fullRelease de PenguinShell (actual: 1.0.0-beta, versionCode 4).
# Análogo a ../compilar-release.sh de la 1.x, para el flavor full de app/ (PLAN-2.0.md §7.1).
#
# La firma no está en Gradle: zipalign (16 KB) + apksigner (v1 off, v2+v3 on) con la
# MISMA clave del equipo. La configuración se lee de release.env (permisos 600):
# JAVA_HOME, ANDROID_HOME, GRADLE_USER_HOME, TL_KEYSTORE, TL_KEY_ALIAS, TL_KEYSTORE_PASS_FILE
# Las claves están en una ruta a tu keystore, fuera del repo; este script nunca las imprime ni copia.
# TL_OUT_DIR carpeta de salida (por defecto: salida/<versión>)
# TL_APK_NAME nombre del APK (por defecto: penguinshell-<versión>.apk)
# TL_EXPECT_VERSION / TL_EXPECT_VC versión esperada (por defecto 1.0.0-beta / 4)
#
# Uso: ./compilar-release.sh [--checks] [argumentos extra de Gradle, p. ej. --offline]
# --checks ejecuta antes lintFullRelease y testFullReleaseUnitTest y guarda los
# informes (y mapping.txt) en <salida>/informes/
set -euo pipefail
ROOT="$(cd "$(dirname "$0")" && pwd)"
cd "$ROOT"

RUN_CHECKS=0
GRADLE_ARGS=()
for a in "$@"; do
  case "$a" in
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

# Prohibido en la FULL (PLAN-2.0.md §7): ni en los manifiestos fuente ni en el final.
FORBIDDEN_MANIFEST_RE='NotificationListenerService|BIND_NOTIFICATION_LISTENER_SERVICE|AccessibilityService|BIND_ACCESSIBILITY_SERVICE|android\.permission\.(SEND|READ|RECEIVE)_SMS|QUERY_ALL_PACKAGES|_EXTERNAL_STORAGE|MANAGE_EXTERNAL|REQUEST_INSTALL_PACKAGES|com\.termux'
for m in app/src/main/AndroidManifest.xml app/src/full/AndroidManifest.xml; do
 # Solo valores de android:name (los comentarios pueden citar lo prohibido).
  if grep -En "android:name=\"[^\"]*($FORBIDDEN_MANIFEST_RE)" "$ROOT/$m"; then
    echo "ERROR: permiso o servicio prohibido en $m" >&2; exit 1
  fi
done

TASKS=(clean)
[ "$RUN_CHECKS" = 1 ] && TASKS+=(lintFullRelease testFullReleaseUnitTest)
TASKS+=(assembleFullRelease)
./gradlew --no-daemon "${TASKS[@]}" "${GRADLE_ARGS[@]}"

UNSIGNED="$ROOT/app/build/outputs/apk/full/release/app-full-release-unsigned.apk"
VERSION="$("$BT/aapt2" dump badging "$UNSIGNED" | sed -n "s/.*versionName='\([^']*\)'.*/\1/p" | head -1)"
[ -n "$VERSION" ] || { echo "No se pudo leer versionName" >&2; exit 1; }
VC="$("$BT/aapt2" dump badging "$UNSIGNED" | sed -n "s/.*versionCode='\([^']*\)'.*/\1/p" | head -1)"
if [ "$VERSION" != "${TL_EXPECT_VERSION:-1.0.0-beta}" ] || [ "$VC" != "${TL_EXPECT_VC:-4}" ]; then
  echo "ERROR: versión $VERSION ($VC) distinta de la esperada" >&2; exit 1
fi
OUTDIR="${TL_OUT_DIR:-$ROOT/salida/$VERSION}"
FINAL="$OUTDIR/${TL_APK_NAME:-penguinshell-$VERSION.apk}"
# Nunca se sobrescribe una entrega existente.
[ -e "$FINAL" ] && { echo "ERROR: ya existe $FINAL; no se sobrescribe" >&2; exit 1; }
mkdir -p "$OUTDIR"
ALIGNED="$OUTDIR/.aligned.apk"

# -P 16: las .so sin comprimir (useLegacyPackaging) quedan alineadas a 16 KB.
"$BT/zipalign" -f -P 16 4 "$UNSIGNED" "$ALIGNED"
"$BT/apksigner" sign \
  --ks "$TL_KEYSTORE" --ks-type PKCS12 --ks-key-alias "$TL_KEY_ALIAS" \
  --ks-pass "file:$TL_KEYSTORE_PASS_FILE" \
  --v1-signing-enabled false --v2-signing-enabled true --v3-signing-enabled true \
  --out "$FINAL" "$ALIGNED"
rm -f "$ALIGNED" "$FINAL.idsig"

"$BT/zipalign" -c -P 16 4 "$FINAL"
"$BT/apksigner" verify --verbose --min-sdk-version 24 "$FINAL" | grep -E "Verified using v[123] "

# Manifiesto final: nada prohibido y SOLO los permisos permitidos.
if "$BT/aapt2" dump xmltree "$FINAL" --file AndroidManifest.xml | grep -En "$FORBIDDEN_MANIFEST_RE"; then
  echo "ERROR: permiso o servicio prohibido en el manifiesto final del APK" >&2; rm -f "$FINAL"; exit 1
fi
PKG="$("$BT/aapt2" dump packagename "$FINAL")"
ALLOWED_RE="^uses-permission: name='(android\.permission\.(INTERNET|FOREGROUND_SERVICE|FOREGROUND_SERVICE_SPECIAL_USE)|${PKG//./\\.}\.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION)'$"
if "$BT/aapt2" dump permissions "$FINAL" | grep '^uses-permission' | grep -Ev "$ALLOWED_RE"; then
  echo "ERROR: permiso no permitido en la FULL (ver arriba)" >&2; rm -f "$FINAL"; exit 1
fi

# Las .so nativas: segmentos LOAD alineados a 16 KB (si hay readelf disponible).
READELF="$(ls "$ANDROID_HOME"/ndk/*/toolchains/llvm/prebuilt/linux-x86_64/bin/llvm-readelf 2>/dev/null | tail -1 || true)"
[ -z "$READELF" ] && READELF="$(command -v readelf || true)"
if [ -n "$READELF" ]; then
  TMPX="$(mktemp -d)"; unzip -q -o "$FINAL" 'lib/*' -d "$TMPX" 2>/dev/null || true
  for so in "$TMPX"/lib/*/*.so; do
    [ -e "$so" ] || continue
    if "$READELF" -lW "$so" | awk '$1=="LOAD"{print $NF}' | grep -qvE '^0x(4000|8000|10000)$'; then
      echo "ERROR: $(basename "$so") no está alineada a 16 KB" >&2; rm -rf "$TMPX"; rm -f "$FINAL"; exit 1
    fi
  done
  rm -rf "$TMPX"
fi

if [ "$RUN_CHECKS" = 1 ]; then
  INF="$OUTDIR/informes"; mkdir -p "$INF"
  cp -f "$ROOT/app/build/reports/lint-results-fullRelease.html" "$INF/" 2>/dev/null || true
  cp -f "$ROOT/app/build/reports/lint-results-fullRelease.xml" "$INF/" 2>/dev/null || true
  cp -f "$ROOT/app/build/intermediates/lint_intermediate_text_report/fullRelease/lintReportFullRelease/lint-results-fullRelease.txt" "$INF/" 2>/dev/null || true
  if [ -d "$ROOT/app/build/reports/tests/testFullReleaseUnitTest" ]; then
    rm -rf "$INF/tests-fullRelease"; cp -r "$ROOT/app/build/reports/tests/testFullReleaseUnitTest" "$INF/tests-fullRelease"
  fi
  cp -f "$ROOT/app/build/outputs/mapping/fullRelease/mapping.txt" "$INF/mapping.txt"
else
  cp -f "$ROOT/app/build/outputs/mapping/fullRelease/mapping.txt" "$OUTDIR/mapping.txt" 2>/dev/null || true
fi
( cd "$OUTDIR" && sha256sum "$(basename "$FINAL")" > "$(basename "$FINAL").sha256" )
ls -lh "$FINAL"; cat "$FINAL.sha256"
