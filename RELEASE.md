# Penguin Shell 2.0.2 Beta

[Español](README.md) · [English guide](README.en.md) · [Notas de la versión / Release notes](docs/Release-2.0.2-beta.md) · [SHA-256](Penguin-Shell-2.0.2-beta-arm64.apk.sha256)

**Android 10+ · ARM64 · Full · Debian 13 + Xfce**

[Código de la compilación 50 / Build 50 source](https://github.com/CyberDi3go/PenguinShell/tree/c28f0be48f09b0de8566fa12abdde64491efabb1)

| Verificación / Verification | Valor / Value |
|---|---|
| APK | `Penguin-Shell-2.0.2-beta-arm64.apk` |
| Bytes | 231452508 |
| SHA-256 | `aa226ef2578351738a7ce33de14b51396f609d8538697361adad7485c54c0014` |
| Certificado / Certificate SHA-256 | `42cbcc8fa5743781b1b4bbbc9b3810c288cda258a328211705879dc7c3d4f3a7` |
| Debian SHA-256 | `9b22902b0e29ab9d6ca1d749fce38344650e53bca1693c01a6458a5f3b7ccd40` |
| Identificador del paquete / Application ID | `org.nivoshell.penguinshell.xfce.experimental` |
| versionName | `2.0.2-beta` |
| versionCode | `50` |

```sh
sha256sum --check Penguin-Shell-2.0.2-beta-arm64.apk.sha256
apksigner verify --verbose --print-certs Penguin-Shell-2.0.2-beta-arm64.apk
```

## Español

La compilación 50 conserva la firma, el identificador de aplicación, los permisos y la imagen de Debian de la [2.0.1 Beta](docs/Release-2.0.1-beta.md). Si usas esa beta, abre la APK y elige **Actualizar**. Si Android rechaza la actualización, conserva la instalación y compara el identificador y el certificado con los de esta ficha. [Consulta cómo guardar tus documentos](docs/Guia.md#si-ya-usas-penguin-shell).

Se verificaron las firmas v2 y v3 y la alineación de 16 KiB. Pasaron 1.545 pruebas de Full y cuatro reproducciones de interfaz en Play. Se omitieron 25 pruebas que requieren el entorno de PRoot de prueba o capturas de sesiones de administrador. Se comprobó la restauración de una copia de Debian con datos sintéticos. La actualización y el rendimiento en un teléfono físico quedan pendientes de comprobar. [Método de medición y límites](docs/Rendimiento.md).

## English

Build 50 retains the signing certificate, application ID, permissions and Debian image from [2.0.1 Beta](docs/Release-2.0.1-beta.md). If you run that beta, open the APK and choose **Update**. If Android rejects the update, keep your current installation and compare the application ID and certificate with the values above. [Read the backup guide](docs/Guide.md#backups-and-updates).

Checks covered v2 and v3 signatures and 16 KiB alignment. Full passed 1,545 tests and Play passed four UI replays. The test runner skipped 25 tests that require the PRoot test environment or root session recordings. A Debian backup was restored with synthetic data. The upgrade and performance still need testing on a physical phone.
