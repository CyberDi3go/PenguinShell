# Penguin Shell 2.1.0 Beta

[Español](README.md) · [English guide](README.en.md) · [Notas de la versión / Release notes](docs/Release-2.1.0-beta.md) · [SHA-256](Penguin-Shell-2.1.0-beta-arm64.apk.sha256)

**Android 10+ · ARM64 · Full · Debian 13 + Xfce**

[Código de la compilación 52 / Build 52 source](https://github.com/CyberDi3go/PenguinShell/tree/f759936209748a5a31a6211fce15a49f1bdb127d)

| Verificación / Verification | Valor / Value |
|---|---|
| APK | `Penguin-Shell-2.1.0-beta-arm64.apk` |
| Bytes | 231948660 |
| SHA-256 | `206984f6b623a18fe72501bdbf096406e3a22e66976f9ad4ddb9be0ec42ce171` |
| Certificado / Certificate SHA-256 | `47c89dee632b95cedcfbdd7e4a6322b6edbba106b9800968da1ef730547d8f88` |
| Debian SHA-256 | `9b22902b0e29ab9d6ca1d749fce38344650e53bca1693c01a6458a5f3b7ccd40` |
| Identificador del paquete / Application ID | `org.nivoshell.penguinshell.xfce.beta` |
| versionName | `2.1.0-beta` |
| versionCode | `52` |

```sh
sha256sum --check Penguin-Shell-2.1.0-beta-arm64.apk.sha256
apksigner verify --verbose --print-certs Penguin-Shell-2.1.0-beta-arm64.apk
```

## Español

La compilación 52 estrena certificado e identificador de aplicación. Las versiones 2.0.x usan el certificado `42cbcc8fa5743781b1b4bbbc9b3810c288cda258a328211705879dc7c3d4f3a7`, cuya clave ya no está disponible. Por eso la 2.1.0 se instala como una app aparte, con sus propios ajustes y su propio Debian. [Consulta cómo pasar tus documentos](docs/Guia.md#si-ya-usas-penguin-shell). La imagen de Debian y los permisos son los mismos que en la [2.0.2 Beta](docs/Release-2.0.2-beta.md).

Se verificaron las firmas v2 y v3 y la alineación de 16 KiB. Pasaron 1.656 pruebas de Full y 1.344 de Play. Se omitieron 27 de Full que necesitan un entorno o capturas que no están en Git. El funcionamiento en un teléfono físico queda pendiente de comprobar.

## English

Build 52 has a new signing certificate and application ID. Versions 2.0.x use certificate `42cbcc8fa5743781b1b4bbbc9b3810c288cda258a328211705879dc7c3d4f3a7`, whose key is no longer available. That is why 2.1.0 installs as a separate app with its own settings and its own Debian. [Read how to move your documents](docs/Guide.md#backups-and-updates). The Debian image and the permissions are the same as in [2.0.2 Beta](docs/Release-2.0.2-beta.md).

Checks covered v2 and v3 signatures and 16 KiB alignment. Full passed 1,656 tests and Play passed 1,344. The runner skipped 27 Full tests that need an environment or recordings not stored in Git. It still needs testing on a physical phone.
