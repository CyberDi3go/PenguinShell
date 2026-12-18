set -e
R=/tmp/b28p/rootfs
mkdir -p $R/etc/apt/apt.conf.d $R/etc/ssl/certs $R/usr/sbin $R/tmp $R/root
chmod 1777 $R/tmp 2>/dev/null || true
cp /etc/ssl/certs/ca-certificates.crt $R/etc/ssl/certs/ca-certificates.crt
printf 'nameserver 9.9.9.9\nnameserver 1.1.1.1\n' > $R/etc/resolv.conf
printf 'APT::Sandbox::User "root";\nAcquire::https::CaInfo "/etc/ssl/certs/ca-certificates.crt";\n' > $R/etc/apt/apt.conf.d/99terminal-launcher
sed -i 's#http://deb.debian.org#https://deb.debian.org#; s#http://security.debian.org#https://deb.debian.org#' $R/etc/apt/sources.list.d/debian.sources
printf '#!/bin/sh\nexit 101\n' > $R/usr/sbin/policy-rc.d; chmod 700 $R/usr/sbin/policy-rc.d
