# Third-party notices — PenguinShell

PenguinShell is free software under the GNU General Public License
version 3 or later (see `LICENSE`, which is the official unmodified
GPLv3 from https://www.gnu.org/licenses/gpl-3.0.txt). Official license
texts shipped with this release are in `licenses/` and, in the APK,
`assets/licenses/`. Run `licenses` or `help licenses` in the app.

The third-party components retain their own licenses. Paths shown as
`licenses/` refer to [the packaged license texts](app/src/main/assets/licenses/).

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

## virglrenderer 1.3.0 and libepoxy 1.5.10 (MIT)

Both are linked into `libpsgpu.so`, the program that lets Debian draw 3D with the
graphics driver of the phone. No driver is included. Built by `native/build-gpu.sh`.

- virglrenderer. Copyright Red Hat Inc., Collabora Ltd. and contributors. Derived from Mesa in many parts.
  - Source: https://gitlab.freedesktop.org/virgl/virglrenderer
  - Tarball: https://deb.debian.org/debian/pool/main/v/virglrenderer/virglrenderer_1.3.0.orig.tar.bz2
  - SHA-256 of that tarball: `088040d130eaa0458a978fe7867fbfb1fcf1fdff52bf3b27a00658828bc4189f`
  - License: MIT (`licenses/MIT-virglrenderer.txt`)
  - First-party patch, under the same license: `native/patches/virglrenderer-android.patch`
- libepoxy. Copyright Intel Corporation. Generated code derived from files of The Khronos Group Inc.
  - Source: https://github.com/anholt/libepoxy
  - Tarball: https://deb.debian.org/debian/pool/main/libe/libepoxy/libepoxy_1.5.10.orig.tar.gz
  - SHA-256 of that tarball: `a7ced37f4102b745ac86d6a70a9da399cc139ff168ba6b8002b4d8d43c900c15`
  - License: MIT (`licenses/MIT-libepoxy.txt`)
- `native/gpu/ps-gpu.c` and `packaging/gpu.c` are first-party code, GNU GPLv3 or later (`LICENSE`).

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

## Steam Controller protocol (SDL, zlib)

`SteamReport.kt` is original code. The report numbers, field offsets and settings of the
two Steam Controllers were learned from the drivers that Valve Corporation contributes to
SDL under the zlib license (<https://github.com/libsdl-org/SDL>). No SDL code is included.

## Debian 13 ARM64, Xfce and TigerVNC

Debian main is distributed as a separate user space alongside the Android app.
Package versions and source package names are listed in packaging/packages.tsv
and in /usr/share/penguinshell/packages.tsv. Individual copyright and licence
files are under /usr/share/doc/*/copyright. See [the Debian source index](packaging/SOURCES.md) and its [file hashes](packaging/source-files.tsv). Sound and Firefox add the unmodified packages in
[programs.tsv](packaging/programs.tsv), with [their source files](packaging/program-sources.tsv). Source is available via
https://sources.debian.org/ and https://snapshot.debian.org/package/ by source
package name and exact source version. The unmodified packages are assembled
by packaging/Dockerfile. The two compatibility libraries are built from
packaging/session.c and packaging/accept.c in this repository.
