# SHA-256 verificadas de los rootfs arm64 (F3)

Comprobación hecha el 25 de noviembre de 2026 en un `GNUPGHOME` temporal. Solo se han usado HTTPS y dominios oficiales. Las huellas de las claves se han contrastado con al menos dos fuentes oficiales.

**Lista final debian (por defecto), ubuntu y fedora.** Alpine queda fuera por decisión del proyecto. Arch Linux ARM queda fuera porque su tarball `latest` no tiene versión y la SHA fijada dejaría de cuadrar; se recuperará verificando la firma dentro de la app.

Las imágenes no se redistribuyen: la app las descarga bajo demanda y comprueba la SHA-256 fijada antes de extraer.

| Distro | Versión | SHA-256 | Verificada |
| --- | --- | --- | --- |
| Debian | 13.8 (trixie / stable), commit `657d5664…` | `63ba5aa70d470a096482f66a07910982a200272b2853a56198a0d1df543c7be2` (fijada en el código; no hay firma GPG) | Sin GPG; excepción heredada de la 2.0 |
| Ubuntu | 26.04.1 LTS (Resolute Raccoon) | `5a1906794ced63a71a8119c3f211ef5f0bbe0a243001b4bbd41fdf80c5b219fd` | **Sí** |
| Fedora | 45 (Container Base Generic 45-1.4) | `bc6c3b3e132e3ed5eff398112d16fcdca13dc8abd63550f8aad40e882b9617b6` | **Sí** |

---

## Debian (sin GPG; excepción heredada)

- **Nombre:** Debian GNU/Linux, imagen oficial de Docker (debuerreotype).
- **Versión:** 13.8 (suite `stable` / trixie), artefacto `docker-debian-artifacts` en el commit `657d5664bd8e7d6833fa48225b8110774cc17666`.
- **URL exacta:** https://raw.githubusercontent.com/debuerreotype/docker-debian-artifacts/657d5664bd8e7d6833fa48225b8110774cc17666/stable/oci/blobs/rootfs.tar.gz
- **Tamaño:** 49 770 087 B (coincide con `Content-Length` de esa URL y con `RootfsSpec`).
- **SHA-256:** `63ba5aa70d470a096482f66a07910982a200272b2853a56198a0d1df543c7be2` (la que ya está en `RootfsSpec`; no se ha podido autenticar con GPG).
- **Origen de la SHA:** valor fijado en el código. No existe un fichero de sumas firmado para este `rootfs.tar.gz`.
- **URL de la firma:** no hay. Ni el repositorio `docker-debian-artifacts` ni https://docker.debian.net/ publican `SHA256SUMS` ni una firma GPG del rootfs.
- **Huella de la clave:** no aplica.
- **Resultado:** sin firma GPG. Se mantiene como distro por defecto por decisión del proyecto (25-nov-2026): es la excepción heredada de la 2.0, con el commit y la SHA fijados y descarga por HTTPS. La firma GPG se exige solo a las distros nuevas.

Notas:

- El commit `657d5664bd8e7d6833fa48225b8110774cc17666` aparece en https://docker.debian.net/ como el de los artefactos oficiales `arm64` / `arm64v8`. Esa página publica SHA-256 de `rootfs.tar.xz` (otro fichero, sin firma): `debian:stable` arm64 `728f0555883cd9f6d5cfc5e5269f1547904506294b400b2fa563ae8356519c97` y `debian:trixie` / 13.8 arm64 `532e86f57e1946ab652293047f239345f802dc5eafb371cfc6bc9d61fddc1fe8`.
- El proyecto indica que no hay firmas criptográficas del publicador sobre estas imágenes (incidencia 261 de `docker-debian-artifacts`).
- No se ha sustituido por otra imagen (por ejemplo las de `cloud.debian.org`, que sí llevan `SHA512SUMS` firmado) porque el plan y el código fijan debuerreotype.

---

## Ubuntu (verificada)

- **Nombre:** Ubuntu Base arm64.
- **Versión:** 26.04.1 LTS (Resolute Raccoon). Es la versión estable actual de la LTS; no se ha usado 26.10 (lanzamiento interino).
- **URL exacta:** https://cdimage.ubuntu.com/ubuntu-base/releases/26.04.1/release/ubuntu-base-26.04.1-base-arm64.tar.gz
- **Tamaño:** 35 092 106 B (`Content-Length` por HTTPS; no hace falta descargar el tarball una vez autenticado el fichero de sumas).
- **SHA-256:** `5a1906794ced63a71a8119c3f211ef5f0bbe0a243001b4bbd41fdf80c5b219fd`
- **Origen de la SHA:** `SHA256SUMS` oficial, autenticado con GPG. El mismo fichero está en `…/26.04/release/SHA256SUMS` y en `…/26.04.1/release/SHA256SUMS`.
- **URL de la firma:** https://cdimage.ubuntu.com/ubuntu-base/releases/26.04.1/release/SHA256SUMS.gpg
- **Clave:** Ubuntu CD Image Automatic Signing Key (2012) `<cdimage@ubuntu.com>`
- **Huella:** `8439 38DF 228D 22F7 B374 2BC0 D94A A3F0 EFE2 1092`
- **Fuentes de la huella:**
 1. https://ubuntu.com/tutorials/how-to-verify-ubuntu
 2. Clave obtenida de `https://keyserver.ubuntu.com/pks/lookup?op=get&search=0xD94AA3F0EFE21092` (servidor de claves oficial), con la misma huella.
- **Resultado:** firma buena el 27 de agosto de 2026 a las 20:58, clave `D94AA3F0EFE21092`. Verificado. (GPG avisa de que la clave no está en una red de confianza local; es lo esperado en un anillo temporal.)

---

## Fedora (verificada)

- **Nombre:** Fedora Container Base Generic aarch64 (imagen oficial de contenedor; archivo OCI `.oci.tar.xz`, no un rootfs `.tar` suelto).
- **Versión:** 45-1.4 (Fedora 45, estable actual).
- **URL exacta:** https://dl.fedoraproject.org/pub/fedora/linux/releases/45/Container/aarch64/images/Fedora-Container-Base-Generic-45-1.4.aarch64.oci.tar.xz
- **Tamaño:** 68 993 700 B (consta en el `CHECKSUM` firmado y coincide con el `Content-Length`).
- **SHA-256:** `bc6c3b3e132e3ed5eff398112d16fcdca13dc8abd63550f8aad40e882b9617b6`
- **Origen de la SHA:** `Fedora-Container-45-1.4-aarch64-CHECKSUM` oficial, autenticado con GPG (mensaje firmado en claro, hash SHA-256).
- **URL de la firma / sumas:** https://dl.fedoraproject.org/pub/fedora/linux/releases/45/Container/aarch64/images/Fedora-Container-45-1.4-aarch64-CHECKSUM
- **Clave:** Fedora (45) `<fedora-45-primary@fedoraproject.org>`
- **Huella:** `4F50 A611 4CD5 C697 6A7F 1179 655A 4B02 F577 861E`
- **Fuentes de la huella:**
 1. Anillo oficial https://fedoraproject.org/fedora.gpg (y https://fedoraproject.org/fedora.pgp).
 2. Huella de Fedora 45 publicada en https://fedoraproject.org/security/.
- **Resultado:** firma buena el 31 de octubre de 2026 a las 07:10, clave `4F50A6114CD5C6976A7F1179655A4B02F577861E`. Verificado.

No se ha usado la variante Minimal ni Toolbox. La app tendrá que tratar este fichero como archivo OCI, no como un `tar` de rootfs plano.

---

## Hosts HTTPS para la lista cerrada

| Distro | Host | Notas |
| --- | --- | --- |
| Debian | `raw.githubusercontent.com` | Como ahora. |
| Ubuntu | `cdimage.ubuntu.com` | |
| Fedora | `dl.fedoraproject.org` | |

Las firmas y los ficheros de sumas de esta comprobación quedan en `/tmp/f3-distros/sums/`. Los tarballs grandes se han borrado tras calcular las SHA.
