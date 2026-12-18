# Penguin Shell 2.0.0 Beta

[Español](README.md) · [English guide](README.en.md)

**Android 10+ · ARM64 · Full · Debian 13 + Xfce**

[Notas de la beta / Release notes](docs/Release-2.0.0-beta.md) · [SHA-256](Penguin-Shell-2.0.0-beta-arm64.apk.sha256)

**Primera beta pública de la serie 2.0.0** · First public beta of the 2.0.0 series · `v2.0.0-beta`

| Verificación / Verification | Valor / Value |
|---|---|
| APK | `Penguin-Shell-2.0.0-beta-arm64.apk` |
| Bytes | 231448412 |
| SHA-256 | `5575e2631ae447782fdfcb1888806296cedcdbb95f14be8fc8b85a1790cd0688` |
| Certificado / Certificate SHA-256 | `42cbcc8fa5743781b1b4bbbc9b3810c288cda258a328211705879dc7c3d4f3a7` |
| Debian SHA-256 | `9b22902b0e29ab9d6ca1d749fce38344650e53bca1693c01a6458a5f3b7ccd40` |
| Identificador del paquete / Application ID | `org.nivoshell.penguinshell.xfce.experimental` |
| Versión en Android / Android versionName | `2.0` |

```sh
sha256sum --check Penguin-Shell-2.0.0-beta-arm64.apk.sha256
apksigner verify --verbose --print-certs Penguin-Shell-2.0.0-beta-arm64.apk
```

## Español

Los lanzamientos descentrados y los roces hacen girar los iconos. Al frenar conservan el ángulo final. Los widgets se mantienen derechos. El cajón lleno con gravedad filtra el ruido del acelerómetro y amortigua los pequeños deslizamientos entre iconos apoyados. Sigue respondiendo a una inclinación gradual y a los lanzamientos.

La edición pública 1.x y esta beta se instalan por separado. Conserva la app anterior mientras [trasladas tus documentos](docs/Guia.md#si-ya-usas-penguin-shell).

Compilación local con R8. Se verificaron la alineación de 16 KiB, los permisos, las firmas v2 y v3, el certificado y la imagen de Debian. Pasaron 1.520 pruebas locales y 20 pruebas visuales y de dibujo por separado. Se omitieron 27 pruebas de la primera ejecución.

En 120 simulaciones con 80 a 500 iconos y ruido de sensor, 117 montones reposaban antes de los 7 s y los 120 antes de los 9 s. Ninguno se reactivó por ruido durante la observación de 11 s. Quedan por validar la actualización, los sensores y el consumo en un móvil físico.

## English

Off-center throws and glancing collisions spin icons. Each icon keeps its final angle while widgets stay upright. Dense drawers damp small contact slips and ignore sensor noise while still responding to gradual tilts and throws.

This beta installs separately from the public 1.x release. Keep your old installation while [moving your documents](docs/Guide.md#backups-and-updates).

Local R8 build. Checks covered 16 KiB alignment, permissions, v2 and v3 signatures, the certificate and the Debian image. 1,520 tests passed, 27 were skipped and 20 separate visual and rendering tests passed. In 120 simulated piles of 80–500 icons with sensor noise, 117 settled within seven seconds and all within nine. None woke again during the eleven-second observation. Upgrades, sensors and power consumption still need a physical device test.
