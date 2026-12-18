# Prueba de proot en la caja (x86_64) — 

Solo para desarrollo; NO forma parte del APK. Resultado y límites en `INFORME-md` del dossier.

1. `apt-get download proot libtalloc2` (Debian 13, repos oficiales) y `dpkg -x` en `/tmp/b28p/px`.
2. rootfs oficial de Debian (debuerreotype, rama `dist-amd64`, `stable/oci/blobs/rootfs.tar.gz`) en `/tmp/b28p/rootfs`
 (`tar -xzf … --exclude='./dev/*'`).
3. `bash setup.sh` (resolv.conf, `APT::Sandbox::User root`, fuentes https, CA del host, policy-rc.d: lo mismo que `Bootstrap.apply`).
4. `./run.sh root '<script>'` (root falso `-0`) o `./run.sh user '<script>'` (uid 1000), con los binds de `ProotCommand`.
5. `python3 tools/e2e-tui.py` (pty directo) y `python3 tools/e2e-proot.py` (dentro de proot).

Diferencias con el APK: el proot de Debian 5.1.0 NO trae `--kill-on-exit` ni `--link2symlink` (los trae el parche de la app),
y es x86_64: no se prueba arm64 ni el seccomp de Android.
