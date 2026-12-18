# SPDX-License-Identifier: GPL-3.0-or-later
ARG BASE=debian:trixie-slim@sha256:8aa5a7bf5a1955bddbe7d74fcdd0b91ab30e74362a8b73af672b0481b35b44a0
FROM ${BASE} AS builder
RUN apt-get update && apt-get install -y --no-install-recommends gcc libc6-dev
COPY session.c accept.c /build/
RUN set -eu; for n in accept session; do \
    gcc -shared -fPIC -O2 -Wall -Werror -D_FORTIFY_SOURCE=2 -fstack-protector-strong \
    -Wl,-z,relro,-z,now,-z,noexecstack,-z,max-page-size=16384 -o "/usr/local/lib/ps-$n.so" "/build/$n.c"; done
FROM ${BASE}
RUN set -eux; test "$(dpkg --print-architecture)" = arm64; export DEBIAN_FRONTEND=noninteractive; \
    echo "path-include=/usr/share/locale/es/*" >>/etc/dpkg/dpkg.cfg.d/docker; \
    apt-get update; apt-get -y upgrade; apt-get install -y --no-install-recommends \
    bash-completion libterm-readline-gnu-perl ca-certificates sudo procps util-linux dbus-daemon dbus-x11 libglib2.0-bin libnss-wrapper \
    tigervnc-standalone-server tigervnc-tools xauth x11-utils x11-xserver-utils x11-xkb-utils xkb-data \
    xfce4-panel xfwm4 xfce4-settings xfce4-appfinder xfdesktop4 xfce4-terminal xfce4-taskmanager xfce4-notifyd \
    thunar thunar-archive-plugin tumbler mousepad ristretto zathura zathura-pdf-poppler galculator xarchiver shared-mime-info \
    librsvg2-common fonts-dejavu-core fonts-cantarell adwaita-icon-theme gnome-themes-extra locales xdg-utils xdg-user-dirs \
    nano vim-tiny curl git tar gzip zip unzip file less python3; \
    sed -i 's/^# es_ES.UTF-8 UTF-8/es_ES.UTF-8 UTF-8/' /etc/locale.gen; locale-gen; \
    mkdir -p /mnt/desk /mnt/shared /usr/share/penguinshell; \
    dpkg-query -W -f='${binary:Package}\t${Version}\t${source:Package}\t${source:Version}\n' >/usr/share/penguinshell/packages.tsv; \
    apt-get clean; rm -rf /var/lib/apt/lists/* /var/cache/debconf/*-old /var/lib/systemd/random-seed; \
    rm -f /etc/machine-id /var/lib/dbus/machine-id; find /var/log -type f -delete; \
    test -s /usr/share/penguinshell/packages.tsv
COPY --from=builder /usr/local/lib/ps-*.so /usr/local/lib/
