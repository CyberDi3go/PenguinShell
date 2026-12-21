# Penguin Shell 2.0.1 Beta

[Español](README.md) · [English guide](README.en.md) · [Notas de la versión / Release notes](docs/Release-2.0.1-beta.md) · [SHA-256](Penguin-Shell-2.0.1-beta-arm64.apk.sha256)

**Android 10+ · ARM64 · Full · Debian 13 + Xfce**

| Verificación / Verification | Valor / Value |
|---|---|
| APK | `Penguin-Shell-2.0.1-beta-arm64.apk` |
| Bytes | 231444316 |
| SHA-256 | `d508e579870bb806b21df61924f646d1082ecf365ddfbbe49816f93b126f32c2` |
| Certificado / Certificate SHA-256 | `42cbcc8fa5743781b1b4bbbc9b3810c288cda258a328211705879dc7c3d4f3a7` |
| Debian SHA-256 | `9b22902b0e29ab9d6ca1d749fce38344650e53bca1693c01a6458a5f3b7ccd40` |
| Identificador del paquete / Application ID | `org.nivoshell.penguinshell.xfce.experimental` |
| versionName | `2.0.1-beta` |
| versionCode | `49` |

```sh
sha256sum --check Penguin-Shell-2.0.1-beta-arm64.apk.sha256
apksigner verify --verbose --print-certs Penguin-Shell-2.0.1-beta-arm64.apk
```

## Español

La compilación 49 conserva el identificador de aplicación, el certificado y la imagen de Debian de la [beta 48](docs/Release-2.0.0-beta.md). Puedes instalarla sobre esa beta. Si Android rechaza la actualización, comprueba el identificador y el certificado antes de desinstalar. La edición pública 1.x se instala por separado. [Guarda primero tus documentos](docs/Guia.md#si-ya-usas-penguin-shell).

Se verificaron las firmas v2 y v3, la alineación de 16 KiB, los permisos y la imagen de Debian. Pasaron 1.524 pruebas unitarias y se omitieron 27. Otras 16 pruebas de interfaz incluyeron la reproducción de gestos sobre la vista de Móvil. La actualización y la apertura del panel de notificaciones quedan pendientes de comprobar en un móvil físico.

## English

Build 49 retains the application ID, signing certificate and Debian image from [build 48](docs/Release-2.0.0-beta.md). Install over that beta. If Android rejects the update, check the application ID and certificate before uninstalling. Public 1.x installs separately. [Back up your documents first](docs/Guide.md#backups-and-updates).

Checks covered v2 and v3 signatures, 16 KiB alignment, permissions and the Debian image. 1,524 unit tests passed and 27 were skipped. Another 16 UI tests passed, including touch event replay on the Mobile home view. The upgrade and the Android notification shade still need testing on a physical device.
