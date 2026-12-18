#!/usr/bin/env bash
# Receta reproducible de las .so nativas de la FULL (PLAN-2.0.md §1 y §7), solo arm64-v8a.
# libtalloc.so talloc 2.5.0 (samba.org, LGPLv3+), con cross-answers propias
# libproot.so proot-me/proot v5.5.0 (GPLv2+) + patches/proot-android-sigsys.patch
# + patches/proot-quiet-child-signal.patch
# + patches/proot-net-guard.patch
# + patches/proot-link2symlink-names.patch
# + patches/proot-fake-setuid.patch
# + patches/proot-hostname-audit.patch
# + patches/proot-link2symlink-relocatable.patch
# + patches/proot-link2symlink-symlinkat.patch
# + patches/proot-link2symlink-at-calls.patch
# + patches/proot-link2symlink-errno.patch (en ese orden), renombrado
# libproot-loader.so el loader de proot, aparte (se pasa en PROOT_LOADER)
# libtlpty.so pty propio (native/tlpty/tlpty.c, GPLv3+)
# Nada de Termux ni de fase3/. Fuentes verificadas por SHA-256 (y GPG en talloc si hay gpg).
#
# Uso: native/build-native.sh [--install]
# --install copia las 4 .so a app/src/full/jniLibs/arm64-v8a/
# Variables: ANDROID_HOME (obligatoria; SDK de Android),
# NDK_VERSION (29.0.14206865), SRC_CACHE (/tmp/full20-src), WORK (/tmp/full20-build)
set -euo pipefail
HERE="$(cd "$(dirname "$0")" && pwd)"
ROOT="$(cd "$HERE/.." && pwd)"
ANDROID_HOME="${ANDROID_HOME:?ANDROID_HOME must point to the Android SDK}"
NDK_VERSION="${NDK_VERSION:-29.0.14206865}"
NDK="$ANDROID_HOME/ndk/$NDK_VERSION"
TC="$NDK/toolchains/llvm/prebuilt/linux-x86_64/bin"
API=29
CC="$TC/aarch64-linux-android$API-clang"
SRC_CACHE="${SRC_CACHE:-/tmp/full20-src}"
WORK="${WORK:-/tmp/full20-build}"
OUT="$WORK/out"
INSTALL=0; [ "${1:-}" = "--install" ] && INSTALL=1
export PATH="$NDK/prebuilt/linux-x86_64/bin:$PATH"   # GNU make del NDK
export SOURCE_DATE_EPOCH=1764000000 LC_ALL=C TZ=UTC

PROOT_TAG=v5.5.0
PROOT_COMMIT=25dc6a3134891f98a79f57ce1c2c1b23ff15cad1
PROOT_URL="https://github.com/proot-me/proot/archive/refs/tags/$PROOT_TAG.tar.gz"
PROOT_SHA256=287cfb27f58e100b0153006cb352268225bb9ad9d41d9b52ed56d01a22c13e6f
TALLOC_VER=2.5.0
TALLOC_URL="https://www.samba.org/ftp/talloc/talloc-$TALLOC_VER.tar.gz"
TALLOC_SHA256=912afa237510ae542a7733998eb18a12bcda35ab6729c8e2ddb43e8d0ebab007
TALLOC_ASC_URL="https://www.samba.org/ftp/talloc/talloc-$TALLOC_VER.tar.asc"
SAMBA_KEY_FPR=9147A339719518EE9011BCB54793916113084025
# Parche propio sobre proot (GPLv2 §2a; ver la cabecera del parche): SIGSYS del seccomp de Android.
PROOT_PATCH="$HERE/patches/proot-android-sigsys.patch"
PROOT_PATCH_SHA256=07672ad720eaa4887f8003e985d8eb5b7b07976caa9eecf9e195b1fa1bc3f660
# Segundo parche propio (se aplica después): el aviso de señal solo para el proceso principal.
PROOT_PATCH2="$HERE/patches/proot-quiet-child-signal.patch"
PROOT_PATCH2_SHA256=7396ac1d774b4acb23169bfdb18fcaf997b644cea21dd06c82407ffe1fc23d77
# Tercer parche propio (después del 2): interruptor de red, bind solo a loopback, io_uring ENOSYS.
PROOT_PATCH3="$HERE/patches/proot-net-guard.patch"
PROOT_PATCH3_SHA256=5cb9492c1475235dbf33e639a8e204fc55f5f626e44fbc9edc15aeb45cf234ce
# enlaces duros de --link2symlink, setuid falso bajo SIGSYS (sudo -i), hostname.
PROOT_PATCH4="$HERE/patches/proot-link2symlink-names.patch"
PROOT_PATCH4_SHA256=d3ce0a5bae4dbb9991328ff065cb30354ee35ce3f450c5b9522a885fe357334e
PROOT_PATCH5="$HERE/patches/proot-fake-setuid.patch"
PROOT_PATCH5_SHA256=fd1b3175ed118ed8d8940a36d1a2e47cd4c77c1b11fe1126b99c65d17e931218
PROOT_PATCH6="$HERE/patches/proot-hostname-audit.patch"
PROOT_PATCH6_SHA256=027d7e4c1a33e90acc71ef81dd4382a722ce0620c2e1a285fa772293c1852e4f
PROOT_PATCH7="$HERE/patches/proot-link2symlink-relocatable.patch"
PROOT_PATCH7_SHA256=ba001d89eaa4f6086bf5c68ac53fa027db392d0bc501811d5a5fb3ac34856319
PROOT_PATCH8="$HERE/patches/proot-link2symlink-symlinkat.patch"
PROOT_PATCH8_SHA256=c27b11870aa0680259f2b7d64e1910463cb45fe7f759ceb70f6e464024c78bcd
PROOT_PATCH9="$HERE/patches/proot-link2symlink-at-calls.patch"
PROOT_PATCH9_SHA256=94ed5a258c3a40b88e532265378c03cbe37717e889feee2717f701e58abfc45a
PROOT_PATCH10="$HERE/patches/proot-link2symlink-errno.patch"
PROOT_PATCH10_SHA256=e4823c1d8e0010c5eaba01d16bfb381663d37649b7fb9827a8496ffbc16d1763

# Banderas comunes: páginas de 16 KB, sin pila ejecutable, sin rutas del host en el binario.
CFLAGS_COMMON="-O2 -fPIC -fstack-protector-strong -D_FORTIFY_SOURCE=2 -ffile-prefix-map=$WORK=. -ffile-prefix-map=$HERE=."
LDFLAGS_COMMON="-Wl,-z,max-page-size=16384 -Wl,-z,noexecstack -Wl,-z,relro -Wl,-z,now -Wl,--build-id=sha1"

[ -x "$CC" ] || { echo "Falta el NDK $NDK_VERSION en $NDK (sdkmanager \"ndk;$NDK_VERSION\")" >&2; exit 1; }

fetch() { # url fichero sha256
  local f="$SRC_CACHE/$2"; mkdir -p "$SRC_CACHE"
  [ -f "$f" ] || curl -fsSL --proto '=https' --tlsv1.2 -o "$f" "$1"
  echo "$3  $f" | sha256sum -c --quiet - || { echo "SHA-256 incorrecta: $f" >&2; exit 1; }
}
fetch "$PROOT_URL" "proot-${PROOT_TAG#v}.tar.gz" "$PROOT_SHA256"
fetch "$TALLOC_URL" "talloc-$TALLOC_VER.tar.gz" "$TALLOC_SHA256"
if command -v gpg >/dev/null; then
  [ -f "$SRC_CACHE/talloc-$TALLOC_VER.tar.asc" ] || curl -fsSL --proto '=https' -o "$SRC_CACHE/talloc-$TALLOC_VER.tar.asc" "$TALLOC_ASC_URL"
  [ -f "$SRC_CACHE/samba-pubkey.asc" ] || curl -fsSL --proto '=https' -o "$SRC_CACHE/samba-pubkey.asc" https://download.samba.org/pub/samba/samba-pubkey.asc
  GNUPGHOME="$(mktemp -d)"; export GNUPGHOME
  gpg -q --import "$SRC_CACHE/samba-pubkey.asc" 2>/dev/null
  gzip -dc "$SRC_CACHE/talloc-$TALLOC_VER.tar.gz" > "$GNUPGHOME/talloc.tar"
  gpg --status-fd 1 --verify "$SRC_CACHE/talloc-$TALLOC_VER.tar.asc" "$GNUPGHOME/talloc.tar" 2>/dev/null \
    | grep -q "VALIDSIG $SAMBA_KEY_FPR" || { echo "Firma GPG de talloc incorrecta" >&2; exit 1; }
  rm -rf "$GNUPGHOME"; unset GNUPGHOME
  echo "talloc: firma GPG correcta ($SAMBA_KEY_FPR)"
fi

rm -rf "$WORK/talloc" "$WORK/proot" "$WORK/tlpty" "$OUT"; mkdir -p "$WORK" "$OUT"

# ---------- talloc ----------
mkdir -p "$WORK/talloc" && tar xzf "$SRC_CACHE/talloc-$TALLOC_VER.tar.gz" -C "$WORK/talloc" --strip-components=1
cp "$HERE/talloc/cross-answers-arm64-android.txt" "$WORK/talloc-answers.txt"   # waf escribe en él
( cd "$WORK/talloc"
  CC="$CC" AR="$TC/llvm-ar" CFLAGS="$CFLAGS_COMMON" \
  LDFLAGS="$LDFLAGS_COMMON -Wl,--undefined-version" \
  ./configure --prefix=/usr --disable-python --without-gettext --disable-rpath --disable-rpath-install \
    --cross-compile --cross-answers="$WORK/talloc-answers.txt" > "$WORK/talloc-configure.log" 2>&1
  make -j"$(nproc)" > "$WORK/talloc-make.log" 2>&1 )
if grep -q UNKNOWN "$WORK/talloc-answers.txt"; then
  echo "talloc: faltan cross-answers:" >&2; grep UNKNOWN "$WORK/talloc-answers.txt" >&2; exit 1
fi
# waf pone SONAME libtalloc.so.2; en un APK solo valen nombres lib*.so, así que se reenlaza
# con los mismos objetos y el mismo script de versiones, y SONAME libtalloc.so.
TB="$WORK/talloc/bin/default"
# Se toma la orden de enlace exacta de waf (-v) y solo se cambian el SONAME, la salida y las
# rutas del host (-L/usr/local/lib); los objetos y el script de versiones son los de waf.
rm -f "$TB/libtalloc.so"
( cd "$WORK/talloc" && PYTHONHASHSEED=1 python3 buildtools/bin/waf build -v ) > "$WORK/talloc-link.log" 2>&1
python3 - "$WORK/talloc-link.log" "$OUT/libtalloc.so" "$WORK/talloc/bin/default" <<'PY'
import ast, subprocess, sys
log, out, cwd = sys.argv[1:4]
cmd = None
for line in open(log):
    if " runner [" in line and "libtalloc.so'" in line and "-shared" in line:
        cmd = ast.literal_eval(line[line.index("["):].strip())
if cmd is None:
    sys.exit("no se encontró la orden de enlace de libtalloc.so en " + log)
new = []
for a in cmd:
    if a.startswith("-Wl,-h,"): a = "-Wl,-soname,libtalloc.so"
    elif a.startswith("-o"): a = "-o" + out
    elif a.startswith("-L/usr") or a.startswith("-Wl,-rpath,"): continue
    new.append(a)
subprocess.run(new, cwd=cwd, check=True)
PY
TP="$WORK/talloc-prefix"; mkdir -p "$TP/include" "$TP/lib"
cp "$WORK/talloc/talloc.h" "$TP/include/"; cp "$OUT/libtalloc.so" "$TP/lib/"

# pkg-config mínimo (solo talloc) para el GNUmakefile de proot.
cat > "$WORK/pkg-config-talloc" <<PKG
#!/bin/sh
case "\$*" in
 *--exists*talloc*) exit 0 ;;
 *--cflags*talloc*) echo "-I$TP/include" ;;
 *--libs*talloc*) echo "-L$TP/lib -ltalloc" ;;
 *) exit 1 ;;
esac
PKG
chmod +x "$WORK/pkg-config-talloc"

# ---------- proot ----------
mkdir -p "$WORK/proot" && tar xzf "$SRC_CACHE/proot-${PROOT_TAG#v}.tar.gz" -C "$WORK/proot" --strip-components=1
echo "$PROOT_PATCH_SHA256  $PROOT_PATCH" | sha256sum -c --quiet - || { echo "SHA-256 incorrecta: $PROOT_PATCH" >&2; exit 1; }
patch -d "$WORK/proot" -p1 --no-backup-if-mismatch --forward < "$PROOT_PATCH" > "$WORK/proot-patch.log" \
  || { echo "No se pudo aplicar $PROOT_PATCH" >&2; cat "$WORK/proot-patch.log" >&2; exit 1; }
echo "$PROOT_PATCH2_SHA256  $PROOT_PATCH2" | sha256sum -c --quiet - || { echo "SHA-256 incorrecta: $PROOT_PATCH2" >&2; exit 1; }
patch -d "$WORK/proot" -p1 --no-backup-if-mismatch --forward < "$PROOT_PATCH2" > "$WORK/proot-patch2.log" \
  || { echo "No se pudo aplicar $PROOT_PATCH2" >&2; cat "$WORK/proot-patch2.log" >&2; exit 1; }
echo "$PROOT_PATCH3_SHA256  $PROOT_PATCH3" | sha256sum -c --quiet - || { echo "SHA-256 incorrecta: $PROOT_PATCH3" >&2; exit 1; }
patch -d "$WORK/proot" -p1 --no-backup-if-mismatch --forward < "$PROOT_PATCH3" > "$WORK/proot-patch3.log" \
  || { echo "No se pudo aplicar $PROOT_PATCH3" >&2; cat "$WORK/proot-patch3.log" >&2; exit 1; }
for n in 4 5 6 7 8 9 10; do
  pv="PROOT_PATCH$n"; sv="PROOT_PATCH${n}_SHA256"
  echo "${!sv}  ${!pv}" | sha256sum -c --quiet - || { echo "SHA-256 incorrecta: ${!pv}" >&2; exit 1; }
  patch -d "$WORK/proot" -p1 --no-backup-if-mismatch --forward < "${!pv}" > "$WORK/proot-patch$n.log" \
    || { echo "No se pudo aplicar ${!pv}" >&2; cat "$WORK/proot-patch$n.log" >&2; exit 1; }
done
# El tarball de GitHub no trae .git: la versión se pasa con VERSION= (va a build.h).
( cd "$WORK/proot/src"
 # LDFLAGS por entorno: el GNUmakefile le añade las de talloc con +=.
 # RUNPATH $ORIGIN: libproot.so encuentra libtalloc.so en nativeLibraryDir sin LD_LIBRARY_PATH.
  CFLAGS="$CFLAGS_COMMON" LDFLAGS="$LDFLAGS_COMMON -Wl,-rpath,\\\$\$ORIGIN" \
  make proot WITHOUT_PYTHON=1 VERSION="${PROOT_TAG#v}" CC="$CC" LD_CMD="$TC/ld.lld" STRIP="$TC/llvm-strip" OBJCOPY="$TC/llvm-objcopy" \
    OBJDUMP="$TC/llvm-objdump" PKG_CONFIG="$WORK/pkg-config-talloc" -j"$(nproc)" \
    > "$WORK/proot-make.log" 2>&1 )
cp "$WORK/proot/src/proot" "$OUT/libproot.so"
# El loader es un ELF estático (-nostdlib, -Ttext fijo); proot lo usa desde PROOT_LOADER.
cp "$WORK/proot/src/loader/loader" "$OUT/libproot-loader.so"

# ---------- tlpty ----------
mkdir -p "$WORK/tlpty"
"$CC" $CFLAGS_COMMON -std=c11 -Wall -Wextra -Werror -fvisibility=hidden \
  -shared -Wl,-soname,libtlpty.so -Wl,--no-undefined $LDFLAGS_COMMON \
  "$HERE/tlpty/tlpty.c" -o "$OUT/libtlpty.so"

# ---------- strip y comprobaciones ----------
for so in "$OUT"/*.so; do "$TC/llvm-strip" --strip-unneeded "$so"; done
RE="$TC/llvm-readelf"
for so in "$OUT"/*.so; do
  bad="$("$RE" -lW "$so" | awk '$1=="LOAD" && $NF!="0x4000" && $NF!="0x10000"')"
  [ -z "$bad" ] || { echo "ERROR: $(basename "$so") no está alineada a 16 KB" >&2; exit 1; }
  if "$RE" -d "$so" | grep -qE 'R(UN)?PATH.*(/tmp|/workspace|/home)'; then
    echo "ERROR: $(basename "$so") lleva una ruta del host en RPATH/RUNPATH" >&2; exit 1
  fi
done
# libtlpty.so: ninguna función de red importada.
if "$RE" --dyn-syms -W "$OUT/libtlpty.so" | awk '$7=="UND"{print $8}' | sed 's/@.*//' \
   | grep -xE 'socket|bind|listen|accept|accept4|connect|getaddrinfo|sendto|recvfrom'; then
  echo "ERROR: libtlpty.so importa funciones de red" >&2; exit 1
fi
( cd "$OUT" && sha256sum *.so | tee SHA256SUMS )

if [ "$INSTALL" = 1 ]; then
  D="$ROOT/app/src/full/jniLibs/arm64-v8a"; mkdir -p "$D"
  cp -f "$OUT"/libtalloc.so "$OUT"/libproot.so "$OUT"/libproot-loader.so "$OUT"/libtlpty.so "$D/"
  echo "Copiadas a $D"
fi
