# Fuentes de Debian en Penguin Shell 2.0

Este índice agrupa los 394 paquetes ARM64 del [inventario](packages.tsv) según el paquete fuente y su versión. La imagen incluye los avisos de cada paquete en `/usr/share/doc/<paquete>/copyright`.

El 16 de diciembre de 2026 se contrastaron las 394 versiones binarias y las 260 versiones fuente con los índices de Debian 13 para ARM64, actualizaciones y seguridad, autenticados por APT. El [manifiesto de fuentes](source-files.tsv) identifica los 844 archivos originales, parches, descriptores y firmas disponibles en dichos índices. Cada fila contiene paquete fuente, versión, SHA-256, tamaño en bytes y URL. El día de la comprobación se descargaron los 844 archivos de Debian y se verificaron sus tamaños y sumas SHA-256. La tabla inferior enlaza a Debian Snapshot como referencia histórica. Los repositorios activos pueden cambiar.

Para obtener el código de un paquete concreto desde la raíz de este repositorio, elige el nombre de la primera columna. El siguiente ejemplo usa Bash, curl, sha256sum y dpkg-source. Comprueba los archivos en una carpeta nueva antes de extraerlos.

```bash
set -euo pipefail
paquete=mousepad
lista="$PWD/packaging/source-files.tsv"
echo "b152f87c53f0268cb4102bb60c1bff817402dadb155b4057ad74eba7931bf76c  $lista" | sha256sum --check
destino=$(mktemp -d)
cd "$destino"
while IFS=$'\t' read -r nombre version sha bytes url; do
    [[ "$nombre" == "$paquete" ]] || continue
    archivo=${url##*/}
    curl --fail --proto '=https' --retry 2 -o "$archivo" "$url"
    echo "$sha  $archivo" | sha256sum --check
done < "$lista"
dpkg-source -x ./*.dsc
```

El [Dockerfile](Dockerfile) prepara el entorno. Las bibliotecas específicas de integración se compilan desde [session.c](session.c) y [accept.c](accept.c). Las fuentes, parches y scripts de los componentes nativos de Android están en [native](../native/). Consulta los [avisos de terceros](../THIRD_PARTY_NOTICES.md) para el resto de dependencias.

## Sonido y navegador

Desde la compilación 55, la app lleva además los 80 paquetes de [programs.tsv](programs.tsv), que se añaden a Debian al abrir el modo PC. Cada fila contiene paquete, versión, paquete fuente, versión de la fuente y SHA-256. Sus fuentes están en [program-sources.tsv](program-sources.tsv), con el mismo formato que el manifiesto anterior. Para obtener una, usa el mismo ejemplo con `lista="$PWD/packaging/program-sources.tsv"` y la suma `76dee2ad3528bb9ac770894f9b32443232ad25fb9423d8fa2076641ac89e6df0`.

## Paquetes de la imagen

| Paquete fuente | Versión en Debian Snapshot | Paquetes binarios |
| --- | --- | --- |
| acl | [2.3.2-2](https://snapshot.debian.org/package/acl/2.3.2-2/) | libacl1:arm64 |
| adduser | [3.152](https://snapshot.debian.org/package/adduser/3.152/) | adduser |
| adwaita-icon-theme | [48.1-1](https://snapshot.debian.org/package/adwaita-icon-theme/48.1-1/) | adwaita-icon-theme |
| apparmor | [4.1.0-1](https://snapshot.debian.org/package/apparmor/4.1.0-1/) | libapparmor1:arm64 |
| apt | [3.0.4](https://snapshot.debian.org/package/apt/3.0.4/) | apt, libapt-pkg7.0:arm64 |
| aspell | [0.60.8.1-4](https://snapshot.debian.org/package/aspell/0.60.8.1-4/) | libaspell15:arm64 |
| at-spi2-core | [2.56.2-1+deb13u2](https://snapshot.debian.org/package/at-spi2-core/2.56.2-1%2Bdeb13u2/) | at-spi2-common, libatk-bridge2.0-0t64:arm64, libatk1.0-0t64:arm64, libatspi2.0-0t64:arm64 |
| attr | [1:2.5.2-3](https://snapshot.debian.org/package/attr/1%3A2.5.2-3/) | libattr1:arm64 |
| audit | [1:4.0.2-2+deb13u1](https://snapshot.debian.org/package/audit/1%3A4.0.2-2%2Bdeb13u1/) | libaudit-common, libaudit1:arm64 |
| avahi | [0.8-16](https://snapshot.debian.org/package/avahi/0.8-16/) | libavahi-client3:arm64, libavahi-common-data:arm64, libavahi-common3:arm64 |
| base-files | [13.8+deb13u8](https://snapshot.debian.org/package/base-files/13.8%2Bdeb13u8/) | base-files |
| base-passwd | [3.6.7](https://snapshot.debian.org/package/base-passwd/3.6.7/) | base-passwd |
| bash | [5.2.37-2](https://snapshot.debian.org/package/bash/5.2.37-2/) | bash |
| bash-completion | [1:2.16.0-7](https://snapshot.debian.org/package/bash-completion/1%3A2.16.0-7/) | bash-completion |
| brotli | [1.1.0-2+deb13u1](https://snapshot.debian.org/package/brotli/1.1.0-2%2Bdeb13u1/) | libbrotli1:arm64 |
| bzip2 | [1.0.8-6](https://snapshot.debian.org/package/bzip2/1.0.8-6/) | libbz2-1.0:arm64 |
| ca-certificates | [20250419+deb13u1](https://snapshot.debian.org/package/ca-certificates/20250419%2Bdeb13u1/) | ca-certificates |
| cairo | [1.18.4-1](https://snapshot.debian.org/package/cairo/1.18.4-1/) | libcairo-gobject2:arm64, libcairo2:arm64 |
| cdebconf | [0.280](https://snapshot.debian.org/package/cdebconf/0.280/) | libdebconfclient0:arm64 |
| colord | [1.4.7-3](https://snapshot.debian.org/package/colord/1.4.7-3/) | libcolord2:arm64 |
| coreutils | [9.7-3](https://snapshot.debian.org/package/coreutils/9.7-3/) | coreutils |
| cups | [2.4.10-3+deb13u2](https://snapshot.debian.org/package/cups/2.4.10-3%2Bdeb13u2/) | libcups2t64:arm64 |
| curl | [8.14.1-2+deb13u7](https://snapshot.debian.org/package/curl/8.14.1-2%2Bdeb13u7/) | curl, libcurl3t64-gnutls:arm64, libcurl4t64:arm64 |
| cyrus-sasl2 | [2.1.28+dfsg1-9](https://snapshot.debian.org/package/cyrus-sasl2/2.1.28%2Bdfsg1-9/) | libsasl2-2:arm64, libsasl2-modules-db:arm64 |
| dash | [0.5.12-12](https://snapshot.debian.org/package/dash/0.5.12-12/) | dash |
| dav1d | [1.5.1-1](https://snapshot.debian.org/package/dav1d/1.5.1-1/) | libdav1d7:arm64 |
| db5.3 | [5.3.28+dfsg2-9](https://snapshot.debian.org/package/db5.3/5.3.28%2Bdfsg2-9/) | libdb5.3t64:arm64 |
| dbus | [1.16.6-0+deb13u1](https://snapshot.debian.org/package/dbus/1.16.6-0%2Bdeb13u1/) | dbus-bin, dbus-daemon, dbus-session-bus-common, dbus-x11, libdbus-1-3:arm64 |
| dconf | [0.40.0-5](https://snapshot.debian.org/package/dconf/0.40.0-5/) | dconf-gsettings-backend:arm64, dconf-service, libdconf1:arm64 |
| debconf | [1.5.91](https://snapshot.debian.org/package/debconf/1.5.91/) | debconf |
| debian-archive-keyring | [2025.1](https://snapshot.debian.org/package/debian-archive-keyring/2025.1/) | debian-archive-keyring |
| debianutils | [5.23.2](https://snapshot.debian.org/package/debianutils/5.23.2/) | debianutils |
| desktop-file-utils | [0.28-1](https://snapshot.debian.org/package/desktop-file-utils/0.28-1/) | desktop-file-utils |
| dictionaries-common | [1.30.10](https://snapshot.debian.org/package/dictionaries-common/1.30.10/) | dictionaries-common |
| diffutils | [1:3.10-4](https://snapshot.debian.org/package/diffutils/1%3A3.10-4/) | diffutils |
| dpkg | [1.22.22](https://snapshot.debian.org/package/dpkg/1.22.22/) | dpkg |
| e2fsprogs | [1.47.2-3](https://snapshot.debian.org/package/e2fsprogs/1.47.2-3/) | libcom-err2:arm64 |
| elfutils | [0.192-4](https://snapshot.debian.org/package/elfutils/0.192-4/) | libelf1t64:arm64 |
| emacsen-common | [3.0.8](https://snapshot.debian.org/package/emacsen-common/3.0.8/) | emacsen-common |
| enchant-2 | [2.8.2+dfsg1-3](https://snapshot.debian.org/package/enchant-2/2.8.2%2Bdfsg1-3/) | libenchant-2-2:arm64 |
| exo | [4.20.0-1](https://snapshot.debian.org/package/exo/4.20.0-1/) | exo-utils, libexo-2-0:arm64, libexo-common |
| expat | [2.9.0-1~deb13u1](https://snapshot.debian.org/package/expat/2.9.0-1~deb13u1/) | libexpat1:arm64 |
| file | [1:5.46-5](https://snapshot.debian.org/package/file/1%3A5.46-5/) | file, libmagic-mgc, libmagic1t64:arm64 |
| findutils | [4.10.0-3](https://snapshot.debian.org/package/findutils/4.10.0-3/) | findutils |
| fontconfig | [2.15.0-2.3](https://snapshot.debian.org/package/fontconfig/2.15.0-2.3/) | fontconfig, fontconfig-config, libfontconfig1:arm64 |
| fonts-cantarell | [0.303.1-4](https://snapshot.debian.org/package/fonts-cantarell/0.303.1-4/) | fonts-cantarell |
| fonts-dejavu | [2.37-8](https://snapshot.debian.org/package/fonts-dejavu/2.37-8/) | fonts-dejavu-core, fonts-dejavu-mono |
| freetype | [2.13.3+dfsg-1+deb13u2](https://snapshot.debian.org/package/freetype/2.13.3%2Bdfsg-1%2Bdeb13u2/) | libfreetype6:arm64 |
| fribidi | [1.0.16-1](https://snapshot.debian.org/package/fribidi/1.0.16-1/) | libfribidi0:arm64 |
| galculator | [2.1.4-2](https://snapshot.debian.org/package/galculator/2.1.4-2/) | galculator |
| garcon | [4.20.0-1](https://snapshot.debian.org/package/garcon/4.20.0-1/) | libgarcon-1-0:arm64, libgarcon-common, libgarcon-gtk3-1-0:arm64 |
| gcc-14 | [14.2.0-19](https://snapshot.debian.org/package/gcc-14/14.2.0-19/) | cpp-14, cpp-14-aarch64-linux-gnu, gcc-14-base:arm64, libatomic1:arm64, libgcc-s1:arm64, libstdc++6:arm64 |
| gcc-defaults | [1.220](https://snapshot.debian.org/package/gcc-defaults/1.220/) | cpp, cpp-aarch64-linux-gnu |
| gdbm | [1.24-2](https://snapshot.debian.org/package/gdbm/1.24-2/) | libgdbm-compat4t64:arm64, libgdbm6t64:arm64 |
| gdk-pixbuf | [2.42.12+dfsg-4+deb13u1](https://snapshot.debian.org/package/gdk-pixbuf/2.42.12%2Bdfsg-4%2Bdeb13u1/) | libgdk-pixbuf-2.0-0:arm64, libgdk-pixbuf2.0-common |
| girara | [0.4.5-1](https://snapshot.debian.org/package/girara/0.4.5-1/) | libgirara-gtk3-4:arm64 |
| git | [1:2.47.3-0+deb13u1](https://snapshot.debian.org/package/git/1%3A2.47.3-0%2Bdeb13u1/) | git, git-man |
| glib2.0 | [2.84.4-3~deb13u5](https://snapshot.debian.org/package/glib2.0/2.84.4-3~deb13u5/) | libglib2.0-0t64:arm64, libglib2.0-bin, libglib2.0-data |
| glibc | [2.41-12+deb13u6](https://snapshot.debian.org/package/glibc/2.41-12%2Bdeb13u6/) | libc-bin, libc-l10n, libc6:arm64, locales |
| gmp | [2:6.3.0+dfsg-3](https://snapshot.debian.org/package/gmp/2%3A6.3.0%2Bdfsg-3/) | libgmp10:arm64 |
| gnome-themes-extra | [3.28-4](https://snapshot.debian.org/package/gnome-themes-extra/3.28-4/) | gnome-themes-extra:arm64, gnome-themes-extra-data |
| gnupg2 | [2.4.7-21+deb13u1](https://snapshot.debian.org/package/gnupg2/2.4.7-21%2Bdeb13u1/) | dirmngr, gnupg, gnupg-l10n, gpg, gpg-agent, gpgconf, gpgsm |
| gnutls28 | [3.8.9-3+deb13u4](https://snapshot.debian.org/package/gnutls28/3.8.9-3%2Bdeb13u4/) | libgnutls30t64:arm64 |
| gpgme1.0 | [1.24.2-3+deb13u1](https://snapshot.debian.org/package/gpgme1.0/1.24.2-3%2Bdeb13u1/) | libgpgme11t64:arm64, libgpgmepp6t64:arm64 |
| graphite2 | [1.3.14-2+deb13u1](https://snapshot.debian.org/package/graphite2/1.3.14-2%2Bdeb13u1/) | libgraphite2-3:arm64 |
| grep | [3.11-4](https://snapshot.debian.org/package/grep/3.11-4/) | grep |
| gspell | [1.14.0-2](https://snapshot.debian.org/package/gspell/1.14.0-2/) | libgspell-1-3:arm64, libgspell-1-common |
| gst-plugins-base1.0 | [1.26.2-1+deb13u3](https://snapshot.debian.org/package/gst-plugins-base1.0/1.26.2-1%2Bdeb13u3/) | libgstreamer-plugins-base1.0-0:arm64 |
| gstreamer1.0 | [1.26.2-2](https://snapshot.debian.org/package/gstreamer1.0/1.26.2-2/) | libgstreamer1.0-0:arm64 |
| gtk+2.0 | [2.24.33-7](https://snapshot.debian.org/package/gtk+2.0/2.24.33-7/) | gtk2-engines-pixbuf:arm64 |
| gtk+3.0 | [3.24.49-3](https://snapshot.debian.org/package/gtk+3.0/3.24.49-3/) | libgtk-3-0t64:arm64, libgtk-3-common |
| gtk-layer-shell | [0.9.0-2](https://snapshot.debian.org/package/gtk-layer-shell/0.9.0-2/) | libgtk-layer-shell0 |
| gtk4 | [4.18.6+ds-2](https://snapshot.debian.org/package/gtk4/4.18.6%2Bds-2/) | gtk-update-icon-cache |
| gtksourceview4 | [4.8.4-6](https://snapshot.debian.org/package/gtksourceview4/4.8.4-6/) | libgtksourceview-4-0:arm64, libgtksourceview-4-common |
| gzip | [1.13-1+deb13u1](https://snapshot.debian.org/package/gzip/1.13-1%2Bdeb13u1/) | gzip |
| harfbuzz | [10.2.0-1+deb13u1](https://snapshot.debian.org/package/harfbuzz/10.2.0-1%2Bdeb13u1/) | libharfbuzz0b:arm64 |
| hicolor-icon-theme | [0.18-2](https://snapshot.debian.org/package/hicolor-icon-theme/0.18-2/) | hicolor-icon-theme |
| hostname | [3.25](https://snapshot.debian.org/package/hostname/3.25/) | hostname |
| hunspell | [1.7.2+really1.7.2-10](https://snapshot.debian.org/package/hunspell/1.7.2%2Breally1.7.2-10/) | libhunspell-1.7-0:arm64 |
| icu | [76.1-4](https://snapshot.debian.org/package/icu/76.1-4/) | libicu76:arm64 |
| init-system-helpers | [1.69~deb13u1](https://snapshot.debian.org/package/init-system-helpers/1.69~deb13u1/) | init-system-helpers |
| isl | [0.27-1](https://snapshot.debian.org/package/isl/0.27-1/) | libisl23:arm64 |
| iso-codes | [4.18.0-1](https://snapshot.debian.org/package/iso-codes/4.18.0-1/) | iso-codes |
| jbigkit | [2.1-6.1](https://snapshot.debian.org/package/jbigkit/2.1-6.1/) | libjbig0:arm64 |
| json-glib | [1.10.6+ds-2](https://snapshot.debian.org/package/json-glib/1.10.6%2Bds-2/) | libjson-glib-1.0-0:arm64, libjson-glib-1.0-common |
| keyutils | [1.6.3-6](https://snapshot.debian.org/package/keyutils/1.6.3-6/) | libkeyutils1:arm64 |
| krb5 | [1.21.3-5+deb13u2](https://snapshot.debian.org/package/krb5/1.21.3-5%2Bdeb13u2/) | libgssapi-krb5-2:arm64, libk5crypto3:arm64, libkrb5-3:arm64, libkrb5support0:arm64 |
| lcms2 | [2.16-2+deb13u2](https://snapshot.debian.org/package/lcms2/2.16-2%2Bdeb13u2/) | liblcms2-2:arm64 |
| lerc | [4.0.0+ds-5](https://snapshot.debian.org/package/lerc/4.0.0%2Bds-5/) | liblerc4:arm64 |
| less | [668-1](https://snapshot.debian.org/package/less/668-1/) | less |
| libassuan | [3.0.2-2](https://snapshot.debian.org/package/libassuan/3.0.2-2/) | libassuan9:arm64 |
| libbsd | [0.12.2-2](https://snapshot.debian.org/package/libbsd/0.12.2-2/) | libbsd0:arm64 |
| libcap-ng | [0.8.5-4](https://snapshot.debian.org/package/libcap-ng/0.8.5-4/) | libcap-ng0:arm64 |
| libcap2 | [1:2.75-10+deb13u1](https://snapshot.debian.org/package/libcap2/1%3A2.75-10%2Bdeb13u1/) | libcap2:arm64, libcap2-bin |
| libcloudproviders | [0.3.6-2](https://snapshot.debian.org/package/libcloudproviders/0.3.6-2/) | libcloudproviders0:arm64 |
| libdatrie | [0.2.13-3](https://snapshot.debian.org/package/libdatrie/0.2.13-3/) | libdatrie1:arm64 |
| libdbusmenu | [18.10.20180917~bzr492+repack1-4](https://snapshot.debian.org/package/libdbusmenu/18.10.20180917~bzr492%2Brepack1-4/) | libdbusmenu-glib4:arm64, libdbusmenu-gtk3-4:arm64 |
| libdeflate | [1.23-2](https://snapshot.debian.org/package/libdeflate/1.23-2/) | libdeflate0:arm64 |
| libdisplay-info | [0.2.0-2](https://snapshot.debian.org/package/libdisplay-info/0.2.0-2/) | libdisplay-info2:arm64 |
| libdrm | [2.4.124-2](https://snapshot.debian.org/package/libdrm/2.4.124-2/) | libdrm-amdgpu1:arm64, libdrm-common, libdrm2:arm64 |
| libedit | [3.1-20250104-1](https://snapshot.debian.org/package/libedit/3.1-20250104-1/) | libedit2:arm64 |
| libepoxy | [1.5.10-2](https://snapshot.debian.org/package/libepoxy/1.5.10-2/) | libepoxy0:arm64 |
| liberror-perl | [0.17030-1](https://snapshot.debian.org/package/liberror-perl/0.17030-1/) | liberror-perl |
| libexif | [0.6.25-1+deb13u1](https://snapshot.debian.org/package/libexif/0.6.25-1%2Bdeb13u1/) | libexif12:arm64 |
| libffi | [3.4.8-2](https://snapshot.debian.org/package/libffi/3.4.8-2/) | libffi8:arm64 |
| libfile-readbackwards-perl | [1.06-2](https://snapshot.debian.org/package/libfile-readbackwards-perl/1.06-2/) | libfile-readbackwards-perl |
| libfontenc | [1:1.1.8-1](https://snapshot.debian.org/package/libfontenc/1%3A1.1.8-1/) | libfontenc1:arm64 |
| libgcrypt20 | [1.11.0-7+deb13u1](https://snapshot.debian.org/package/libgcrypt20/1.11.0-7%2Bdeb13u1/) | libgcrypt20:arm64 |
| libglvnd | [1.7.0-1](https://snapshot.debian.org/package/libglvnd/1.7.0-1/) | libgl1:arm64, libglvnd0:arm64, libglx0:arm64 |
| libgpg-error | [1.51-4](https://snapshot.debian.org/package/libgpg-error/1.51-4/) | libgpg-error0:arm64 |
| libgudev | [238-6](https://snapshot.debian.org/package/libgudev/238-6/) | libgudev-1.0-0:arm64 |
| libice | [2:1.1.1-1](https://snapshot.debian.org/package/libice/2%3A1.1.1-1/) | libice6:arm64 |
| libidn2 | [2.3.8-2](https://snapshot.debian.org/package/libidn2/2.3.8-2/) | libidn2-0:arm64 |
| libjpeg-turbo | [1:2.1.5-4](https://snapshot.debian.org/package/libjpeg-turbo/1%3A2.1.5-4/) | libjpeg62-turbo:arm64 |
| libksba | [1.6.7-2](https://snapshot.debian.org/package/libksba/1.6.7-2/) | libksba8:arm64 |
| libmd | [1.1.0-2](https://snapshot.debian.org/package/libmd/1.1.0-2/) | libmd0:arm64 |
| libnotify | [0.8.6-1](https://snapshot.debian.org/package/libnotify/0.8.6-1/) | libnotify4:arm64 |
| libpng1.6 | [1.6.48-1+deb13u6](https://snapshot.debian.org/package/libpng1.6/1.6.48-1%2Bdeb13u6/) | libpng16-16t64:arm64 |
| libpsl | [0.21.2-1.1](https://snapshot.debian.org/package/libpsl/0.21.2-1.1/) | libpsl5t64:arm64 |
| librsvg | [2.60.0+dfsg-1+deb13u1](https://snapshot.debian.org/package/librsvg/2.60.0%2Bdfsg-1%2Bdeb13u1/) | librsvg2-2:arm64, librsvg2-common:arm64 |
| libseccomp | [2.6.0-2](https://snapshot.debian.org/package/libseccomp/2.6.0-2/) | libseccomp2:arm64 |
| libselinux | [3.8.1-1](https://snapshot.debian.org/package/libselinux/3.8.1-1/) | libselinux1:arm64 |
| libsemanage | [3.8.1-1](https://snapshot.debian.org/package/libsemanage/3.8.1-1/) | libsemanage-common, libsemanage2:arm64 |
| libsepol | [3.8.1-1](https://snapshot.debian.org/package/libsepol/3.8.1-1/) | libsepol2:arm64 |
| libsm | [2:1.2.6-1](https://snapshot.debian.org/package/libsm/2%3A1.2.6-1/) | libsm6:arm64 |
| libssh2 | [1.11.1-1+deb13u2](https://snapshot.debian.org/package/libssh2/1.11.1-1%2Bdeb13u2/) | libssh2-1t64:arm64 |
| libtasn1-6 | [4.20.0-2+deb13u1](https://snapshot.debian.org/package/libtasn1-6/4.20.0-2%2Bdeb13u1/) | libtasn1-6:arm64 |
| libterm-readline-gnu-perl | [1.46-1](https://snapshot.debian.org/package/libterm-readline-gnu-perl/1.46-1/) | libterm-readline-gnu-perl |
| libtext-iconv-perl | [1.7-8](https://snapshot.debian.org/package/libtext-iconv-perl/1.7-8/) | libtext-iconv-perl:arm64 |
| libthai | [0.1.29-2](https://snapshot.debian.org/package/libthai/0.1.29-2/) | libthai-data, libthai0:arm64 |
| libunistring | [1.3-2](https://snapshot.debian.org/package/libunistring/1.3-2/) | libunistring5:arm64 |
| libutempter | [1.2.1-4](https://snapshot.debian.org/package/libutempter/1.2.1-4/) | libutempter0:arm64 |
| libwebp | [1.5.0-0.1](https://snapshot.debian.org/package/libwebp/1.5.0-0.1/) | libsharpyuv0:arm64, libwebp7:arm64 |
| libwnck3 | [43.2-1](https://snapshot.debian.org/package/libwnck3/43.2-1/) | libwnck-3-0:arm64, libwnck-3-common |
| libx11 | [2:1.8.12-1](https://snapshot.debian.org/package/libx11/2%3A1.8.12-1/) | libx11-6:arm64, libx11-data, libx11-xcb1:arm64 |
| libxau | [1:1.0.11-1](https://snapshot.debian.org/package/libxau/1%3A1.0.11-1/) | libxau6:arm64 |
| libxaw | [2:1.0.16-1](https://snapshot.debian.org/package/libxaw/2%3A1.0.16-1/) | libxaw7:arm64 |
| libxcb | [1.17.0-2](https://snapshot.debian.org/package/libxcb/1.17.0-2/) | libxcb-dri3-0:arm64, libxcb-glx0:arm64, libxcb-present0:arm64, libxcb-randr0:arm64, libxcb-render0:arm64, libxcb-shape0:arm64, libxcb-shm0:arm64, libxcb-sync1:arm64, libxcb-xfixes0:arm64, libxcb1:arm64 |
| libxcomposite | [1:0.4.6-1](https://snapshot.debian.org/package/libxcomposite/1%3A0.4.6-1/) | libxcomposite1:arm64 |
| libxcrypt | [1:4.4.38-1](https://snapshot.debian.org/package/libxcrypt/1%3A4.4.38-1/) | libcrypt1:arm64 |
| libxcursor | [1:1.2.3-1](https://snapshot.debian.org/package/libxcursor/1%3A1.2.3-1/) | libxcursor1:arm64 |
| libxcvt | [0.1.3-1](https://snapshot.debian.org/package/libxcvt/0.1.3-1/) | libxcvt0:arm64 |
| libxdamage | [1:1.1.6-1](https://snapshot.debian.org/package/libxdamage/1%3A1.1.6-1/) | libxdamage1:arm64 |
| libxdmcp | [1:1.1.5-1](https://snapshot.debian.org/package/libxdmcp/1%3A1.1.5-1/) | libxdmcp6:arm64 |
| libxext | [2:1.3.4-1](https://snapshot.debian.org/package/libxext/2%3A1.3.4-1/) | libxext6:arm64 |
| libxfce4ui | [4.20.1-1](https://snapshot.debian.org/package/libxfce4ui/4.20.1-1/) | libxfce4ui-2-0:arm64, libxfce4ui-common |
| libxfce4util | [4.20.1-1](https://snapshot.debian.org/package/libxfce4util/4.20.1-1/) | libxfce4util-common, libxfce4util7:arm64 |
| libxfce4windowing | [4.20.2-1](https://snapshot.debian.org/package/libxfce4windowing/4.20.2-1/) | libxfce4windowing-0-0:arm64, libxfce4windowing-common |
| libxfixes | [1:6.0.0-2](https://snapshot.debian.org/package/libxfixes/1%3A6.0.0-2/) | libxfixes3:arm64 |
| libxfont | [1:2.0.6-1+deb13u1](https://snapshot.debian.org/package/libxfont/1%3A2.0.6-1%2Bdeb13u1/) | libxfont2:arm64 |
| libxi | [2:1.8.2-1](https://snapshot.debian.org/package/libxi/2%3A1.8.2-1/) | libxi6:arm64 |
| libxinerama | [2:1.1.4-3](https://snapshot.debian.org/package/libxinerama/2%3A1.1.4-3/) | libxinerama1:arm64 |
| libxkbcommon | [1.7.0-2](https://snapshot.debian.org/package/libxkbcommon/1.7.0-2/) | libxkbcommon0:arm64 |
| libxkbfile | [1:1.1.0-1](https://snapshot.debian.org/package/libxkbfile/1%3A1.1.0-1/) | libxkbfile1:arm64 |
| libxklavier | [5.4-5](https://snapshot.debian.org/package/libxklavier/5.4-5/) | libxklavier16:arm64 |
| libxml2 | [2.12.7+dfsg+really2.9.14-2.1+deb13u3](https://snapshot.debian.org/package/libxml2/2.12.7%2Bdfsg%2Breally2.9.14-2.1%2Bdeb13u3/) | libxml2:arm64 |
| libxmu | [2:1.1.3-3](https://snapshot.debian.org/package/libxmu/2%3A1.1.3-3/) | libxmu6:arm64, libxmuu1:arm64 |
| libxpm | [1:3.5.17-1+deb13u1](https://snapshot.debian.org/package/libxpm/1%3A3.5.17-1%2Bdeb13u1/) | libxpm4:arm64 |
| libxpresent | [1.0.1-1](https://snapshot.debian.org/package/libxpresent/1.0.1-1/) | libxpresent1:arm64 |
| libxrandr | [2:1.5.4-1](https://snapshot.debian.org/package/libxrandr/2%3A1.5.4-1/) | libxrandr2:arm64 |
| libxrender | [1:0.9.12-1](https://snapshot.debian.org/package/libxrender/1%3A0.9.12-1/) | libxrender1:arm64 |
| libxres | [2:1.2.1-1](https://snapshot.debian.org/package/libxres/2%3A1.2.1-1/) | libxres1:arm64 |
| libxshmfence | [1.3.3-1](https://snapshot.debian.org/package/libxshmfence/1.3.3-1/) | libxshmfence1:arm64 |
| libxt | [1:1.2.1-1.2](https://snapshot.debian.org/package/libxt/1%3A1.2.1-1.2/) | libxt6t64:arm64 |
| libxtst | [2:1.2.5-1](https://snapshot.debian.org/package/libxtst/2%3A1.2.5-1/) | libxtst6:arm64 |
| libxv | [2:1.0.11-1.1](https://snapshot.debian.org/package/libxv/2%3A1.0.11-1.1/) | libxv1:arm64 |
| libxxf86dga | [2:1.1.5-1](https://snapshot.debian.org/package/libxxf86dga/2%3A1.1.5-1/) | libxxf86dga1:arm64 |
| libxxf86vm | [1:1.1.4-1](https://snapshot.debian.org/package/libxxf86vm/1%3A1.1.4-1/) | libxxf86vm1:arm64 |
| libyaml | [0.2.5-2](https://snapshot.debian.org/package/libyaml/0.2.5-2/) | libyaml-0-2:arm64 |
| libzstd | [1.5.7+dfsg-1+deb13u1](https://snapshot.debian.org/package/libzstd/1.5.7%2Bdfsg-1%2Bdeb13u1/) | libzstd1:arm64 |
| llvm-toolchain-19 | [1:19.1.7-3](https://snapshot.debian.org/package/llvm-toolchain-19/1%3A19.1.7-3/) | libllvm19:arm64 |
| lm-sensors | [1:3.6.2-2](https://snapshot.debian.org/package/lm-sensors/1%3A3.6.2-2/) | libsensors-config, libsensors5:arm64 |
| lz4 | [1.10.0-4](https://snapshot.debian.org/package/lz4/1.10.0-4/) | liblz4-1:arm64 |
| mawk | [1.3.4.20250131-1](https://snapshot.debian.org/package/mawk/1.3.4.20250131-1/) | mawk |
| media-types | [13.0.0](https://snapshot.debian.org/package/media-types/13.0.0/) | media-types |
| mesa | [25.0.7-2+deb13u1](https://snapshot.debian.org/package/mesa/25.0.7-2%2Bdeb13u1/) | libgbm1:arm64, libgl1-mesa-dri:arm64, libglx-mesa0:arm64, mesa-libgallium:arm64 |
| mousepad | [0.6.3-1](https://snapshot.debian.org/package/mousepad/0.6.3-1/) | libmousepad0:arm64, mousepad |
| mpclib3 | [1.3.1-1](https://snapshot.debian.org/package/mpclib3/1.3.1-1/) | libmpc3:arm64 |
| mpfr4 | [4.2.2-1](https://snapshot.debian.org/package/mpfr4/4.2.2-1/) | libmpfr6:arm64 |
| nano | [8.4-1+deb13u1](https://snapshot.debian.org/package/nano/8.4-1%2Bdeb13u1/) | nano |
| ncurses | [6.5+20250216-2](https://snapshot.debian.org/package/ncurses/6.5%2B20250216-2/) | libncursesw6:arm64, libtinfo6:arm64, ncurses-base, ncurses-bin |
| netbase | [6.5](https://snapshot.debian.org/package/netbase/6.5/) | netbase |
| nettle | [3.10.1-1](https://snapshot.debian.org/package/nettle/3.10.1-1/) | libhogweed6t64:arm64, libnettle8t64:arm64 |
| nghttp2 | [1.64.0-1.1+deb13u2](https://snapshot.debian.org/package/nghttp2/1.64.0-1.1%2Bdeb13u2/) | libnghttp2-14:arm64 |
| nghttp3 | [1.8.0-1](https://snapshot.debian.org/package/nghttp3/1.8.0-1/) | libnghttp3-9:arm64 |
| ngtcp2 | [1.11.0-1+deb13u1](https://snapshot.debian.org/package/ngtcp2/1.11.0-1%2Bdeb13u1/) | libngtcp2-16:arm64, libngtcp2-crypto-gnutls8:arm64 |
| npth | [1.8-3](https://snapshot.debian.org/package/npth/1.8-3/) | libnpth0t64:arm64 |
| nspr | [2:4.36-1](https://snapshot.debian.org/package/nspr/2%3A4.36-1/) | libnspr4:arm64 |
| nss | [2:3.110-1+deb13u5](https://snapshot.debian.org/package/nss/2%3A3.110-1%2Bdeb13u5/) | libnss3:arm64 |
| nss-wrapper | [1.1.16-1](https://snapshot.debian.org/package/nss-wrapper/1.1.16-1/) | libnss-wrapper:arm64 |
| openjpeg2 | [2.5.3-2.1~deb13u2](https://snapshot.debian.org/package/openjpeg2/2.5.3-2.1~deb13u2/) | libopenjp2-7:arm64 |
| openldap | [2.6.10+dfsg-1](https://snapshot.debian.org/package/openldap/2.6.10%2Bdfsg-1/) | libldap2:arm64 |
| openssl | [3.5.10-1~deb13u1](https://snapshot.debian.org/package/openssl/3.5.10-1~deb13u1/) | libssl3t64:arm64, openssl, openssl-provider-legacy |
| orc | [1:0.4.41-1](https://snapshot.debian.org/package/orc/1%3A0.4.41-1/) | liborc-0.4-0t64:arm64 |
| p11-kit | [0.25.5-3](https://snapshot.debian.org/package/p11-kit/0.25.5-3/) | libp11-kit0:arm64 |
| pam | [1.7.0-5](https://snapshot.debian.org/package/pam/1.7.0-5/) | libpam-modules:arm64, libpam-modules-bin, libpam-runtime, libpam0g:arm64 |
| pango1.0 | [1.56.3-1](https://snapshot.debian.org/package/pango1.0/1.56.3-1/) | libpango-1.0-0:arm64, libpangocairo-1.0-0:arm64, libpangoft2-1.0-0:arm64 |
| pcre2 | [10.46-1~deb13u3](https://snapshot.debian.org/package/pcre2/10.46-1~deb13u3/) | libpcre2-8-0:arm64 |
| perl | [5.40.1-6+deb13u1](https://snapshot.debian.org/package/perl/5.40.1-6%2Bdeb13u1/) | libperl5.40:arm64, perl, perl-base, perl-modules-5.40 |
| pinentry | [1.3.1-2](https://snapshot.debian.org/package/pinentry/1.3.1-2/) | pinentry-curses |
| pixman | [0.44.0-3](https://snapshot.debian.org/package/pixman/0.44.0-3/) | libpixman-1-0:arm64 |
| poppler | [25.03.0-5+deb13u4](https://snapshot.debian.org/package/poppler/25.03.0-5%2Bdeb13u4/) | libpoppler-glib8t64:arm64, libpoppler147:arm64 |
| procps | [2:4.0.4-9](https://snapshot.debian.org/package/procps/2%3A4.0.4-9/) | libproc2-0:arm64, procps |
| python-urllib3 | [2.3.0-3+deb13u2](https://snapshot.debian.org/package/python-urllib3/2.3.0-3%2Bdeb13u2/) | python3-urllib3 |
| python3-defaults | [3.13.5-1](https://snapshot.debian.org/package/python3-defaults/3.13.5-1/) | libpython3-stdlib:arm64, python3, python3-minimal |
| python3.13 | [3.13.5-2+deb13u5](https://snapshot.debian.org/package/python3.13/3.13.5-2%2Bdeb13u5/) | libpython3.13-minimal:arm64, libpython3.13-stdlib:arm64, python3.13, python3.13-minimal |
| readline | [8.2-6](https://snapshot.debian.org/package/readline/8.2-6/) | libreadline8t64:arm64, readline-common |
| ristretto | [0.13.3-1](https://snapshot.debian.org/package/ristretto/0.13.3-1/) | ristretto |
| rtmpdump | [2.4+20151223.gitfa8646d.1-2](https://snapshot.debian.org/package/rtmpdump/2.4%2B20151223.gitfa8646d.1-2/) | librtmp1:arm64 |
| rust-sequoia-sqv | [1.3.0-3](https://snapshot.debian.org/package/rust-sequoia-sqv/1.3.0-3/) | sqv |
| scowl | [2020.12.07-4](https://snapshot.debian.org/package/scowl/2020.12.07-4/) | hunspell-en-us |
| sed | [4.9-2+deb13u1](https://snapshot.debian.org/package/sed/4.9-2%2Bdeb13u1/) | sed |
| shadow | [1:4.17.5-0+deb13u1](https://snapshot.debian.org/package/shadow/1%3A4.17.5-0%2Bdeb13u1/) | login.defs, passwd |
| shared-mime-info | [2.4-5](https://snapshot.debian.org/package/shared-mime-info/2.4-5/) | shared-mime-info |
| sqlite3 | [3.46.1-7+deb13u2](https://snapshot.debian.org/package/sqlite3/3.46.1-7%2Bdeb13u2/) | libsqlite3-0:arm64 |
| startup-notification | [0.12-8](https://snapshot.debian.org/package/startup-notification/0.12-8/) | libstartup-notification0:arm64 |
| sudo | [1.9.16p2-3+deb13u5](https://snapshot.debian.org/package/sudo/1.9.16p2-3%2Bdeb13u5/) | sudo |
| systemd | [257.13-1~deb13u1](https://snapshot.debian.org/package/systemd/257.13-1~deb13u1/) | libsystemd0:arm64, libudev1:arm64 |
| sysvinit | [3.14-4](https://snapshot.debian.org/package/sysvinit/3.14-4/) | sysvinit-utils |
| tar | [1.35+dfsg-3.1](https://snapshot.debian.org/package/tar/1.35%2Bdfsg-3.1/) | tar |
| texlive-bin | [2024.20240313.70630+ds-6](https://snapshot.debian.org/package/texlive-bin/2024.20240313.70630%2Bds-6/) | libsynctex2:arm64 |
| thunar | [4.20.2-1+deb13u1](https://snapshot.debian.org/package/thunar/4.20.2-1%2Bdeb13u1/) | libthunarx-3-0:arm64, thunar, thunar-data |
| thunar-archive-plugin | [0.5.3-1](https://snapshot.debian.org/package/thunar-archive-plugin/0.5.3-1/) | thunar-archive-plugin:arm64 |
| tiff | [4.7.0-3+deb13u3](https://snapshot.debian.org/package/tiff/4.7.0-3%2Bdeb13u3/) | libtiff6:arm64 |
| tigervnc | [1.15.0+dfsg-2.1~deb13u1](https://snapshot.debian.org/package/tigervnc/1.15.0%2Bdfsg-2.1~deb13u1/) | tigervnc-common, tigervnc-standalone-server, tigervnc-tools |
| tumbler | [4.20.0-1](https://snapshot.debian.org/package/tumbler/4.20.0-1/) | libtumbler-1-0t64:arm64, tumbler, tumbler-common |
| tzdata | [2026f-0+deb13u1](https://snapshot.debian.org/package/tzdata/2026f-0%2Bdeb13u1/) | tzdata |
| unzip | [6.0-29+deb13u1](https://snapshot.debian.org/package/unzip/6.0-29%2Bdeb13u1/) | unzip |
| util-linux | [2.41.5-0+deb13u1](https://snapshot.debian.org/package/util-linux/2.41.5-0%2Bdeb13u1/) | bsdutils, libblkid1:arm64, liblastlog2-2:arm64, libmount1:arm64, libsmartcols1:arm64, libuuid1:arm64, login, mount, util-linux |
| vim | [2:9.1.1230-2+deb13u2](https://snapshot.debian.org/package/vim/2%3A9.1.1230-2%2Bdeb13u2/) | vim-common, vim-tiny |
| vte2.91 | [0.80.1-1](https://snapshot.debian.org/package/vte2.91/0.80.1-1/) | libvte-2.91-0:arm64, libvte-2.91-common |
| vulkan-loader | [1.4.309.0-1](https://snapshot.debian.org/package/vulkan-loader/1.4.309.0-1/) | libvulkan1:arm64 |
| wayland | [1.23.1-3](https://snapshot.debian.org/package/wayland/1.23.1-3/) | libwayland-client0:arm64, libwayland-cursor0:arm64, libwayland-egl1:arm64, libwayland-server0:arm64 |
| x11-utils | [7.7+7](https://snapshot.debian.org/package/x11-utils/7.7%2B7/) | x11-utils |
| x11-xkb-utils | [7.7+9](https://snapshot.debian.org/package/x11-xkb-utils/7.7%2B9/) | x11-xkb-utils |
| x11-xserver-utils | [7.7+11](https://snapshot.debian.org/package/x11-xserver-utils/7.7%2B11/) | x11-xserver-utils |
| xarchiver | [1:0.5.4.25-2](https://snapshot.debian.org/package/xarchiver/1%3A0.5.4.25-2/) | xarchiver |
| xauth | [1:1.1.2-1.1](https://snapshot.debian.org/package/xauth/1%3A1.1.2-1.1/) | xauth |
| xcb-util | [0.4.1-1](https://snapshot.debian.org/package/xcb-util/0.4.1-1/) | libxcb-util1:arm64 |
| xdg-user-dirs | [0.18-2](https://snapshot.debian.org/package/xdg-user-dirs/0.18-2/) | xdg-user-dirs |
| xdg-utils | [1.2.1-2](https://snapshot.debian.org/package/xdg-utils/1.2.1-2/) | xdg-utils |
| xfce4-appfinder | [4.20.0-2](https://snapshot.debian.org/package/xfce4-appfinder/4.20.0-2/) | xfce4-appfinder |
| xfce4-notifyd | [0.9.7-2](https://snapshot.debian.org/package/xfce4-notifyd/0.9.7-2/) | xfce4-notifyd |
| xfce4-panel | [4.20.4-1](https://snapshot.debian.org/package/xfce4-panel/4.20.4-1/) | libxfce4panel-2.0-4, xfce4-panel |
| xfce4-settings | [4.20.1-1](https://snapshot.debian.org/package/xfce4-settings/4.20.1-1/) | xfce4-helpers, xfce4-settings |
| xfce4-taskmanager | [1.5.8-1](https://snapshot.debian.org/package/xfce4-taskmanager/1.5.8-1/) | xfce4-taskmanager |
| xfce4-terminal | [1.1.4-1](https://snapshot.debian.org/package/xfce4-terminal/1.1.4-1/) | xfce4-terminal |
| xfconf | [4.20.0-1](https://snapshot.debian.org/package/xfconf/4.20.0-1/) | libxfconf-0-3:arm64, xfconf |
| xfdesktop4 | [4.20.1-1](https://snapshot.debian.org/package/xfdesktop4/4.20.1-1/) | xfdesktop4, xfdesktop4-data |
| xft | [2.3.6-1](https://snapshot.debian.org/package/xft/2.3.6-1/) | libxft2:arm64 |
| xfwm4 | [4.20.0-1](https://snapshot.debian.org/package/xfwm4/4.20.0-1/) | xfwm4 |
| xkeyboard-config | [2.42-1](https://snapshot.debian.org/package/xkeyboard-config/2.42-1/) | xkb-data |
| xorg | [1:7.7+24+deb13u1](https://snapshot.debian.org/package/xorg/1%3A7.7%2B24%2Bdeb13u1/) | x11-common |
| xxhash | [0.8.3-2](https://snapshot.debian.org/package/xxhash/0.8.3-2/) | libxxhash0:arm64 |
| xz-utils | [5.8.1-1+deb13u2](https://snapshot.debian.org/package/xz-utils/5.8.1-1%2Bdeb13u2/) | liblzma5:arm64 |
| z3 | [4.13.3-1](https://snapshot.debian.org/package/z3/4.13.3-1/) | libz3-4:arm64 |
| zathura | [0.5.11-1](https://snapshot.debian.org/package/zathura/0.5.11-1/) | zathura |
| zathura-pdf-poppler | [0.3.3-1](https://snapshot.debian.org/package/zathura-pdf-poppler/0.3.3-1/) | zathura-pdf-poppler:arm64 |
| zip | [3.0-15+deb13u1](https://snapshot.debian.org/package/zip/3.0-15%2Bdeb13u1/) | zip |
| zlib | [1:1.3.dfsg+really1.3.1-1+deb13u1](https://snapshot.debian.org/package/zlib/1%3A1.3.dfsg%2Breally1.3.1-1%2Bdeb13u1/) | zlib1g:arm64 |
