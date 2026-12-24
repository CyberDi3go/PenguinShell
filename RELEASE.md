# Penguin Shell 2.1.0 Beta

[Español](README.md) · [English guide](README.en.md) · [Notas de la versión / Release notes](docs/Release-2.1.0-beta.md) · [SHA-256](Penguin-Shell-2.1.0-beta-arm64.apk.sha256)

**Android 10+ · ARM64 · Full · Debian 13 + Xfce**

[Código de la compilación 55 / Build 55 source](https://github.com/CyberDi3go/PenguinShell/tree/7472db739ea6cdd4739c9ef46201850a8375b3f9)

| Verificación / Verification | Valor / Value |
|---|---|
| APK | `Penguin-Shell-2.1.0-beta-arm64.apk` |
| Bytes | 350610492 |
| SHA-256 | `20468ec8ef7d66020b9257ae3c68eb2e001e9ab016b0dff9b1ec1e8de4f79728` |
| Certificado / Certificate SHA-256 | `47c89dee632b95cedcfbdd7e4a6322b6edbba106b9800968da1ef730547d8f88` |
| Debian SHA-256 | `9b22902b0e29ab9d6ca1d749fce38344650e53bca1693c01a6458a5f3b7ccd40` |
| Sonido y Firefox / Sound and Firefox SHA-256 | `a2a8c360137ecc9b3dac6c65bb0f8706cd9fb270999c1e31a2f60311e8dcf6af` |
| Identificador del paquete / Application ID | `org.nivoshell.penguinshell.xfce.beta` |
| versionName | `2.1.0-beta` |
| versionCode | `55` |

```sh
sha256sum --check Penguin-Shell-2.1.0-beta-arm64.apk.sha256
apksigner verify --verbose --print-certs Penguin-Shell-2.1.0-beta-arm64.apk
```

## Español

La compilación 55 estrena certificado e identificador de aplicación. Las versiones 2.0.x usan el certificado `42cbcc8fa5743781b1b4bbbc9b3810c288cda258a328211705879dc7c3d4f3a7`, cuya clave ya no está disponible. Por eso la 2.1.0 se instala como una app aparte, con sus propios ajustes y su propio Debian. [Consulta cómo pasar tus documentos](docs/Guia.md#si-ya-usas-penguin-shell). La imagen de Debian es la misma que en la [2.0.2 Beta](docs/Release-2.0.2-beta.md). El sonido y Firefox van aparte, como paquetes de Debian sin modificar. El único permiso nuevo es el de vibración, que Android concede sin preguntar.

Se verificaron las firmas v2 y v3 y la alineación de 16 KiB. Pasaron 1.721 pruebas de Full y 1.400 de Play. Se omitieron 27 de Full que necesitan un entorno o capturas que no están en Git. El funcionamiento en un teléfono físico queda pendiente de comprobar.

## English

Build 55 has a new signing certificate and application ID. Versions 2.0.x use certificate `42cbcc8fa5743781b1b4bbbc9b3810c288cda258a328211705879dc7c3d4f3a7`, whose key is no longer available. That is why 2.1.0 installs as a separate app with its own settings and its own Debian. [Read how to move your documents](docs/Guide.md#backups-and-updates). The Debian image is the same as in [2.0.2 Beta](docs/Release-2.0.2-beta.md). Sound and Firefox travel separately as unmodified Debian packages. The only new permission is vibration, which Android grants without asking.

Checks covered v2 and v3 signatures and 16 KiB alignment. Full passed 1,721 tests and Play passed 1,400. The runner skipped 27 Full tests that need an environment or recordings not stored in Git. It still needs testing on a physical phone.
