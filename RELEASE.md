# Penguin Shell 2.0.0 Beta · 48

[Español](README.md) · [English guide](README.en.md)

**Android 10+ · ARM64 · Full · Debian 13 + Xfce**

[Notas de la beta / Release notes](docs/Release-2.0.0-beta.48.md) · [SHA-256](Penguin-Shell-2.0-arm64-48.apk.sha256)

La etiqueta de publicación es `v2.0.0-beta.48`. Android muestra `2.0` y el número de compilación `48`.

The release is labeled `v2.0.0-beta.48`. Android reports version `2.0`, build `48`.

| Verificación / Verification | Valor / Value |
|---|---|
| APK | `Penguin-Shell-2.0-arm64-48.apk` |
| Bytes | 231448412 |
| SHA-256 | `5575e2631ae447782fdfcb1888806296cedcdbb95f14be8fc8b85a1790cd0688` |
| Certificado / Certificate SHA-256 | `42cbcc8fa5743781b1b4bbbc9b3810c288cda258a328211705879dc7c3d4f3a7` |
| Debian SHA-256 | `9b22902b0e29ab9d6ca1d749fce38344650e53bca1693c01a6458a5f3b7ccd40` |
| Identificador del paquete / Application ID | `org.nivoshell.penguinshell.xfce.experimental` |
| versionName · versionCode | 2.0 · 48 |

```sh
sha256sum --check Penguin-Shell-2.0-arm64-48.apk.sha256
apksigner verify --verbose --print-certs Penguin-Shell-2.0-arm64-48.apk
```

## Español

Los lanzamientos descentrados y los roces hacen girar los iconos. Al frenar conservan el ángulo final. Los widgets se mantienen derechos. El cajón lleno con gravedad filtra el ruido del acelerómetro y amortigua los pequeños deslizamientos entre iconos apoyados. Sigue respondiendo a una inclinación gradual y a los lanzamientos.

Guarda tus archivos y cierra las sesiones antes de actualizar. Instala la APK completa sobre la 47. Si Android pide desinstalar, cancela y comprueba la firma y el paquete. La versión anterior y esta tienen el mismo tamaño. Usa la suma para distinguirlas.

Compilación local con R8. Se verificaron la alineación de 16 KiB, los permisos, las firmas v2 y v3 y la coincidencia del certificado y de la imagen de Debian con la 47. Pasaron 1.520 pruebas locales y 20 pruebas visuales y de dibujo por separado. Se omitieron 27 pruebas de la primera ejecución.

En 120 simulaciones con 80 a 500 iconos y ruido de sensor, 117 montones reposaban antes de los 7 s y los 120 antes de los 9 s. Ninguno se reactivó por ruido durante la observación de 11 s. Quedan por validar la actualización, los sensores y el consumo en un móvil físico.

## English

Off-center throws and glancing collisions spin icons. Each icon keeps its final angle while widgets stay upright. Dense drawers damp small contact slips and ignore sensor noise while still responding to gradual tilts and throws.

Save work and close sessions before installing the full APK over build 47. Cancel any request to uninstall and check the package and certificate. Builds 47 and 48 have the same file size. Compare SHA-256 to tell them apart.

Local R8 build. Checks covered 16 KiB alignment, permissions, v2 and v3 signatures, and matching certificate and Debian image against build 47. 1,520 tests passed, 27 were skipped and 20 separate visual and rendering tests passed. In 120 simulated piles of 80–500 icons with sensor noise, 117 settled within seven seconds and all within nine. None woke again during the eleven-second observation. Installation over build 47, sensors and power consumption still need a physical device test.
