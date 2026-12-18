#!/bin/sh
# Reparación mínima de un rootfs dañado por el bug de link2symlink de proot v5.5.0 (unlink/rename de un
# enlace falso borraba el fichero original).  Se corre en el HOST, sin proot y sin red, sobre la carpeta
# del rootfs: l2s-repair.sh <rootfs>.  Solo toca nombres concretos y nunca sigue enlaces simbólicos.
# Código de salida: 0 reparado o nada que reparar; 3 dpkg/status irrecuperable o ruta insegura
# (un componente no es un directorio real, o no hay copia válida; hay que reinstalar).
set -u
R=${1:?uso: l2s-repair.sh <rootfs>}
fixed=0

# Cada componente tiene que ser un directorio real, no un enlace.  Si var, var/lib o
# var/lib/dpkg fuesen un enlace a un sitio de fuera, rm/mv/cp escribirían fuera del rootfs.
# Se comprueba en este orden y antes de tocar nada: lstat del siguiente no se hace si el
# anterior ya es un enlace (el núcleo seguiría ese enlace).
realdir() { [ -d "$1" ] && [ ! -L "$1" ]; }
for p in "$R/var" "$R/var/lib" "$R/var/lib/dpkg" "$R/etc"; do
  if ! realdir "$p"; then
    echo "l2s-repair: $p no es un directorio real; reinstala el rootfs" >&2
    exit 3
  fi
done

D="$R/var/lib/dpkg"
dangling() { [ -L "$1" ] && [ ! -e "$1" ]; }
# Fichero regular, no enlace: [ -f ] sigue enlaces, por eso también [ ! -L ].
# Base de dpkg creíble: lleva dpkg y al menos 30 paquetes (un status-new truncado no vale).
good_db() { [ -f "$1" ] && [ ! -L "$1" ] && grep -q '^Package: dpkg$' "$1" && [ "$(grep -c '^Package: ' "$1")" -ge 30 ]; }
# Destino ausente (tampoco un enlace colgante, para no escribir a través de él).
absent() { [ ! -e "$1" ] && [ ! -L "$1" ]; }

# 1) dpkg: status y status-old eran enlaces falsos cuyo contenido se borró.
# rm no sigue el enlace: borra el nombre, no el destino.
for f in status status-old; do
  if dangling "$D/$f"; then rm -f -- "$D/$f"; fixed=1; fi
done
# Si status no es un fichero regular (falta o es un enlace), se intenta restaurar solo
# cuando falta del todo.  Nunca se copia ni se mueve un enlace: status-new/status-old
# como enlaces no se usan de fuente (good_db los rechaza).  mv/cp solo sobre regulares
# y hacia un nombre que no existe (cp no puede escribir a través de un enlace).
if [ ! -f "$D/status" ] || [ -L "$D/status" ]; then
  if absent "$D/status"; then
    if good_db "$D/status-new"; then
      mv -f -- "$D/status-new" "$D/status"; fixed=1
    elif good_db "$D/status-old"; then
      cp -p -- "$D/status-old" "$D/status"; fixed=1
    fi
  fi
  if [ ! -f "$D/status" ] || [ -L "$D/status" ]; then
    echo "l2s-repair: no hay copia válida de /var/lib/dpkg/status; reinstala el rootfs" >&2
    exit 3
  fi
fi
if [ -f "$D/status" ] && [ ! -L "$D/status" ] && absent "$D/status-old"; then
  cp -p -- "$D/status" "$D/status-old"; fixed=1
fi
for l in "$D"/.l2s.status*; do
  [ -L "$l" ] && dangling "$l" && rm -f -- "$l"
done

# 2) /etc: useradd, passwd... dejaban <base>.lock y <base>.<pid> como enlaces falsos huérfanos.
# Solo se borra si es un enlace (rm no sigue el destino).
for base in passwd group shadow gshadow subuid subgid; do
  for l in "$R/etc/$base.lock" "$R/etc/$base".[0-9]*; do
    if [ -L "$l" ]; then rm -f -- "$l"; fixed=1; fi
  done
done
# Restos .l2s.* de /etc que ya no apunta nadie (se repite hasta que no quede ninguno suelto).
changed=1
while [ "$changed" = 1 ]; do
  changed=0
  for l in "$R"/etc/.l2s.*; do
    [ -e "$l" ] || [ -L "$l" ] || continue
    ref=0
    for o in "$R"/etc/* "$R"/etc/.l2s.*; do
      [ -L "$o" ] && [ "$o" != "$l" ] && t=$(readlink -- "$o") && [ "${t##*/}" = "${l##*/}" ] && ref=1 && break
    done
    if [ "$ref" = 0 ]; then rm -f -- "$l"; changed=1; fixed=1; fi
  done
done
[ "$fixed" = 1 ] && echo "l2s-repair: rootfs reparado" || echo "l2s-repair: nada que reparar"
exit 0
