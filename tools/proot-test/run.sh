#!/bin/bash
# uso: run.sh [root|user] <script>
export LD_LIBRARY_PATH=/tmp/b28p/px/usr/lib/x86_64-linux-gnu
R=/tmp/b28p/rootfs
mode=$1; shift
if [ "$mode" = root ]; then ID="-0"; H=/root; else ID="-i 1000:1000"; H=/root; fi
mkdir -p /tmp/b28p/ptmp
PROOT_TMP_DIR=/tmp/b28p/ptmp exec /tmp/b28p/px/usr/bin/proot $ID -r $R -b /dev -b /dev/null -b /dev/zero -b /dev/random -b /dev/urandom -b /dev/tty -b /dev/pts -b /proc -b /sys -w $H /usr/bin/env -i HOME=$H TERM=xterm-256color LANG=C.UTF-8 PATH=/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin GLIBC_TUNABLES=glibc.pthread.rseq=0 /bin/sh -c "$1"
