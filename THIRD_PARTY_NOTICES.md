# Third-party notices — PenguinShell

PenguinShell is free software under the GNU General Public License
version 3 or later (see `LICENSE`, which is the official unmodified
GPLv3 from https://www.gnu.org/licenses/gpl-3.0.txt). Official license
texts shipped with this release are in `licenses/` and, in the APK,
`assets/licenses/`. Run `licenses` or `help licenses` in the app.

The third-party components below keep their own licenses, all compatible
with GPLv3.

## proot 5.5.0 (GPLv2+)

- Author / copyright: Cédric Vincent and proot-me contributors
- Source: https://github.com/proot-me/proot
- Tag: `v5.5.0`
- Commit: `25dc6a3134891f98a79f57ce1c2c1b23ff15cad1`
- Tarball: https://github.com/proot-me/proot/archive/refs/tags/v5.5.0.tar.gz
- SHA-256 of that tarball: `287cfb27f58e100b0153006cb352268225bb9ad9d41d9b52ed56d01a22c13e6f`
- License: GNU General Public License version 2 or later (`licenses/GPLv2.txt`)
- Built by `native/build-native.sh` into `libproot.so` and `libproot-loader.so`.
- First-party patches (GPLv2 §2a; text in `native/patches/`, SHA-256 verified by the same script), applied in this order:
  - `proot-android-sigsys.patch`
  - `proot-quiet-child-signal.patch`
  - `proot-net-guard.patch`
  - `proot-link2symlink-names.patch`
  - `proot-fake-setuid.patch`
  - `proot-hostname-audit.patch`
  - `proot-link2symlink-relocatable.patch`
  - `proot-link2symlink-symlinkat.patch`
  - `proot-link2symlink-at-calls.patch`
  - `proot-link2symlink-errno.patch`

## talloc 2.5.0 (LGPLv3+)

- Author / copyright: Andrew Tridgell and the Samba team
- Source / tarball: https://www.samba.org/ftp/talloc/talloc-2.5.0.tar.gz
- Signature: https://www.samba.org/ftp/talloc/talloc-2.5.0.tar.asc
- SHA-256 of that tarball: `912afa237510ae542a7733998eb18a12bcda35ab6729c8e2ddb43e8d0ebab007`
- License: GNU Lesser General Public License version 3 or later
  (`licenses/LGPLv3.txt`; LGPLv3 refers to GPLv3 in `licenses/GPLv3.txt`)
- Built by `native/build-native.sh` into `libtalloc.so`.

## libtlpty (pty helper)

- First-party code: `native/tlpty/tlpty.c`, GNU GPLv3 or later (`LICENSE`).

## ZXing core 3.5.3 (Apache-2.0)

- Artifact: `com.google.zxing:core:3.5.3` (Maven Central)
- Copyright: ZXing authors
- Source: https://github.com/zxing/zxing
- License: Apache License 2.0 (`licenses/Apache-2.0.txt`)
- Use: local QR code generation (`qr`). No extra network permission.

## AndroidX, Jetpack Compose, Kotlin and kotlinx.coroutines (Apache-2.0)

Versions are pinned in `gradle/libs.versions.toml` and resolved on
`fullReleaseRuntimeClasspath`:

- AndroidX Jetpack Compose BOM 2026.06.01 (`ui`, `foundation`,
  `ui-tooling-preview` and their AndroidX transitive dependencies).
  Copyright The Android Open Source Project.
  https://developer.android.com/jetpack/androidx
- AndroidX `activity-compose` 1.13.0. Copyright The Android Open Source Project.
- Kotlin standard library 2.4.21. Copyright JetBrains s.r.o. and Kotlin contributors.
  https://github.com/JetBrains/kotlin
- kotlinx.coroutines 1.10.2. Copyright JetBrains s.r.o. and contributors.
  https://github.com/Kotlin/kotlinx.coroutines
- kotlinx.serialization-core (transitive). Copyright JetBrains s.r.o.
  https://github.com/Kotlin/kotlinx.serialization
- JetBrains Java Annotations (`org.jetbrains:annotations`, transitive).
  Copyright JetBrains s.r.o. https://github.com/JetBrains/java-annotations
- Guava `listenablefuture` (transitive of AndroidX). Copyright The Guava Authors.
  https://github.com/google/guava
- JSpecify (`org.jspecify:jspecify`, transitive of AndroidX). Copyright
  the JSpecify Authors. https://jspecify.dev/ — Apache License 2.0.

All of the above use the Apache License 2.0 (`licenses/Apache-2.0.txt`).

JUnit and Paparazzi are test-only and are not packaged in the APK.

## JetBrains Mono 2.304 (SIL OFL 1.1)

- Files: `app/src/main/res/font/jetbrains_mono_regular.ttf` and
  `jetbrains_mono_bold.ttf` (NL variants without ligatures, unmodified
  from `JetBrainsMono-2.304.zip`).
- Origin: https://github.com/JetBrains/JetBrainsMono/releases/tag/v2.304
- License: SIL Open Font License 1.1 (`licenses/OFL.txt`)
- Copyright 2020 The JetBrains Mono Project Authors
  (https://github.com/JetBrains/JetBrainsMono)
- SHA-256: regular `fb3b2575d7b0657359707993288f12a7360344d39387bb26050e276d61f6bd2a`,
  bold `0198e841824025f8876e5c297f0b9b497ee8d6eb9969710a3328e1303f996ec3`.

## Android robot (ASCII art in `fastfetch`)

- The ASCII robot shown by `fastfetch` comes from **neofetch** by Dylan Araps,
  reproduced as-is without color codes, from
  https://github.com/dylanaraps/neofetch (file `neofetch`, `"Android"*)`
  block, commit `ccd5d9f52609bbdcd5d8fa78c4fdb0f12954125f`).
  Copy in this repo: `recursos/ascii/android-neofetch.txt` (small variant:
  `recursos/ascii/android_small-neofetch.txt`).
- License of that file: MIT, Copyright (c) 2015-2021 Dylan Araps
  (`licenses/MIT-neofetch.txt`; also `assets/licenses/MIT-neofetch.txt` in the APK).
- Character attribution (required): “The Android robot is reproduced or
  modified from work created and shared by Google and used according to
  terms described in the Creative Commons 3.0 Attribution License.”
- License of the character: Creative Commons Attribution 3.0 (CC BY 3.0),
  https://creativecommons.org/licenses/by/3.0/ — text in `licenses/CC-BY-3.0.txt`
- Reference: https://developer.android.com/distribute/marketing-tools/brand-guidelines

## Debian rootfs (not in the APK)

The Debian root filesystem is **not** bundled in the APK. It is downloaded
only when you run `linux install`, over HTTPS, and checked against a
pinned SHA-256 before extraction.

- Source URL (exact):
  https://raw.githubusercontent.com/debuerreotype/docker-debian-artifacts/657d5664bd8e7d6833fa48225b8110774cc17666/stable/oci/blobs/rootfs.tar.gz
- Debian 13.8 (trixie / stable), debuerreotype commit
  `657d5664bd8e7d6833fa48225b8110774cc17666`
- SHA-256: `63ba5aa70d470a096482f66a07910982a200272b2853a56198a0d1df543c7be2`
- Packages inside that image keep their own licenses (typically under
  `/usr/share/doc/*/copyright` once installed). They are not
  redistributed by this APK.
