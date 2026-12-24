#!/usr/bin/env bash
# Receta reproducible de libpsgpu.so, solo arm64-v8a: el dibujo 3D del modo PC con el chip del móvil.
# native/gpu/ps-gpu.c (GPLv3+) + virglrenderer 1.3.0 (MIT) con patches/virglrenderer-android.patch
# + libepoxy 1.5.10 (MIT). Las dos bibliotecas quedan dentro. El controlador lo pone Android.
#
# Uso: native/build-gpu.sh [--install]
# --install la copia a app/src/full/jniLibs/arm64-v8a/
# Necesita meson 1.13.1 y PyYAML 6.0.3 (pip), ninja, pkg-config, curl y patch.
# Variables: ANDROID_HOME (SDK de Android) o NDK (carpeta del NDK),
# NDK_VERSION (29.0.14206865), SRC_CACHE (/tmp/full20-src), WORK (/tmp/full20-gpu)
set -euo pipefail
HERE="$(cd "$(dirname "$0")" && pwd)"
ROOT="$(cd "$HERE/.." && pwd)"
NDK_VERSION="${NDK_VERSION:-29.0.14206865}"
NDK="${NDK:-${ANDROID_HOME:?ANDROID_HOME must point to the Android SDK}/ndk/$NDK_VERSION}"
TC="$NDK/toolchains/llvm/prebuilt/linux-x86_64/bin"
API=29
SRC_CACHE="${SRC_CACHE:-/tmp/full20-src}"
WORK="${WORK:-/tmp/full20-gpu}"
export SOURCE_DATE_EPOCH=1764000000 LC_ALL=C TZ=UTC

# Los archivos originales de los proyectos, tal como los guarda Debian.
POOL=https://deb.debian.org/debian/pool/main
VIRGL_URL="$POOL/v/virglrenderer/virglrenderer_1.3.0.orig.tar.bz2"
VIRGL_SHA256=088040d130eaa0458a978fe7867fbfb1fcf1fdff52bf3b27a00658828bc4189f
EPOXY_URL="$POOL/libe/libepoxy/libepoxy_1.5.10.orig.tar.gz"
EPOXY_SHA256=a7ced37f4102b745ac86d6a70a9da399cc139ff168ba6b8002b4d8d43c900c15
PATCH="$HERE/patches/virglrenderer-android.patch"
PATCH_SHA256=89157dcbd0e511646e672c06f19f95b2cef9aa72bfa2bbd554cc837518378e2e

[ -x "$TC/aarch64-linux-android$API-clang" ] || { echo "Falta el NDK $NDK_VERSION en $NDK" >&2; exit 1; }
[ "$(meson --version)" = 1.13.1 ] || echo "Aviso: con otra versión de meson la suma puede cambiar." >&2

fetch() { # url fichero sha256
  local f="$SRC_CACHE/$2"; mkdir -p "$SRC_CACHE"
  [ -f "$f" ] || curl -fsSL --proto '=https' --tlsv1.2 -o "$f" "$1"
  echo "$3  $f" | sha256sum -c --quiet - || { echo "SHA-256 incorrecta: $f" >&2; exit 1; }
}
fetch "$VIRGL_URL" virglrenderer-1.3.0.tar.bz2 "$VIRGL_SHA256"
fetch "$EPOXY_URL" libepoxy-1.5.10.tar.gz "$EPOXY_SHA256"
echo "$PATCH_SHA256  $PATCH" | sha256sum -c --quiet - || { echo "SHA-256 incorrecta: $PATCH" >&2; exit 1; }

rm -rf "$WORK"; mkdir -p "$WORK/virgl" "$WORK/epoxy" "$WORK/prefix"
tar xjf "$SRC_CACHE/virglrenderer-1.3.0.tar.bz2" -C "$WORK/virgl" --strip-components=1
tar xzf "$SRC_CACHE/libepoxy-1.5.10.tar.gz" -C "$WORK/epoxy" --strip-components=1
patch -d "$WORK/virgl" -p1 --no-backup-if-mismatch --forward < "$PATCH"
cp "$HERE/gpu/ps-gpu.c" "$WORK/virgl/vtest/vtest_main.c"

# memfd_create existe desde Android 11 y la app admite Android 10: se llama al núcleo directamente.
cat > "$WORK/cross.ini" <<INI
[binaries]
c = '$TC/aarch64-linux-android$API-clang'
ar = '$TC/llvm-ar'
strip = '$TC/llvm-strip'
pkg-config = 'pkg-config'
[host_machine]
system = 'android'
cpu_family = 'aarch64'
cpu = 'armv8-a'
endian = 'little'
[properties]
pkg_config_libdir = '$WORK/prefix/lib/pkgconfig'
has_function_memfd_create = false
[built-in options]
c_args = ['-fstack-protector-strong', '-D_FORTIFY_SOURCE=2', '-ffile-prefix-map=$WORK=.']
c_link_args = ['-Wl,-z,max-page-size=16384', '-Wl,-z,noexecstack', '-Wl,-z,relro', '-Wl,-z,now', '-Wl,--gc-sections', '-Wl,--build-id=sha1']
INI
( cd "$WORK/epoxy"
  meson setup b --cross-file "$WORK/cross.ini" --prefix "$WORK/prefix" --libdir lib --buildtype release \
    -Ddefault_library=static -Dglx=no -Degl=yes -Dx11=false -Dtests=false
  ninja -C b install ) > "$WORK/epoxy.log" 2>&1 || { tail -30 "$WORK/epoxy.log" >&2; exit 1; }
( cd "$WORK/virgl"
  meson setup b --cross-file "$WORK/cross.ini" --buildtype release -Ddefault_library=static -Dplatforms=egl -Db_pie=true
  ninja -C b vtest/virgl_test_server ) > "$WORK/virgl.log" 2>&1 || { tail -30 "$WORK/virgl.log" >&2; exit 1; }

# Es un programa. Android solo deja ejecutar los que la APK trae como biblioteca.
OUT="$WORK/libpsgpu.so"
cp "$WORK/virgl/b/vtest/virgl_test_server" "$OUT"
"$TC/llvm-strip" --strip-all "$OUT"
RE="$TC/llvm-readelf"
if "$RE" -lW "$OUT" | awk '$1=="LOAD" && $NF!="0x4000"' | grep -q .; then
  echo "ERROR: libpsgpu.so no está alineada a 16 KB" >&2; exit 1
fi
needed="$("$RE" -dW "$OUT" | sed -n 's/.*NEEDED.*\[\(.*\)\]/\1/p' | sort | tr '\n' ' ')"
[ "$needed" = "libc.so libdl.so libm.so " ] || { echo "ERROR: dependencias inesperadas: $needed" >&2; exit 1; }
if grep -aqE "$WORK|/home/" "$OUT"; then echo "ERROR: libpsgpu.so lleva rutas de este equipo" >&2; exit 1; fi
# Solo sockets locales: nada que busque o abra una dirección de red.
if "$RE" --dyn-syms -W "$OUT" | awk '$7=="UND"{print $8}' | sed 's/@.*//' | grep -xE 'getaddrinfo|gethostbyname|sendto|recvfrom'; then
  echo "ERROR: libpsgpu.so importa funciones de red" >&2; exit 1
fi
sha256sum "$OUT"
if [ "${1:-}" = "--install" ]; then
  D="$ROOT/app/src/full/jniLibs/arm64-v8a"; mkdir -p "$D"
  cp -f "$OUT" "$D/"; chmod 755 "$D/libpsgpu.so"
  echo "Copiada a $D"
fi
