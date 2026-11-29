# KillaMusic third-party notices

The Android app is version 1.1.0 and the Windows/Linux desktop app is version
1.2.0. KillaMusic is distributed under GPL-3.0-only; see `LICENSE`. Existing
authors retain their copyrights.

## Reference projects

[ArchiveTune](https://github.com/rukamori/ArchiveTune),
[Vivi Music](https://github.com/vivizzz007/vivi-music), and
[Metrolist](https://github.com/metrolistgroup/metrolist) identify their code as
GPL-3.0. Their local playback, adaptive layout, library, queue and platform
integration patterns were reviewed. No code or assets were copied. KillaMusic
is independent and is not endorsed by those projects. Feature mapping is
documented in `docs/REFERENCE_REVIEW.md`.

## Runtime dependencies

- [InnerTubeX v0.13.1](https://github.com/MetrolistGroup/innertubex/tree/v0.13.1),
  copyright Metrolist contributors, GPL-3.0. The Android app retains its
  existing adapter; desktop reuses the adapter in a small Kotlin/JVM process.
- [QuackJS 0.1.4](https://github.com/MetrolistGroup/quackjs/tree/0.1.4),
  transitive dependency of InnerTubeX, GPL-3.0.
- Matching InnerTubeX and QuackJS source archives are included in
  `licenses/corresponding-source/`. Keep those archives, this file, the GPL
  license, and the build instructions with redistributed binaries.
- AndroidX Compose, Activity, Lifecycle, Navigation, Core and Media3; Kotlin,
  kotlinx.coroutines, kotlinx.serialization, Ktor, OkHttp and Guava are
  Apache-2.0 dependencies as declared in the Gradle build files.
- Electron 45.5.0 is MIT-licensed. Its `LICENSE` and Chromium third-party
  notices are included by electron-builder in the packaged app. electron-builder
  is a build-time MIT dependency; Playwright is used for development checks.
- Desktop packages include a trimmed OpenJDK 21 runtime made with `jlink`.
  Its module license files are packaged under `resources/music-runtime/legal`;
  the JDK distribution license applies.
- Open Sans files were present in the supplied Android project and are used by
  desktop for shared typography. Their Apache-2.0 license and embedded notice
  are in `licenses/OpenSans-LICENSE.txt`.

Radio Browser and LRCLIB are external online services. Radio stations are
provided by their respective broadcasters. No third-party music recordings are
bundled.

## Design attribution

Desktop visual polish used the design review workflow from
[Unslop by Damir Sokolovsky](https://github.com/heydamir/unslop), licensed
CC BY 4.0. Only the workflow guidance was applied; KillaMusic's stylesheet is
original and no template code or assets were copied. Attribution is also in
`desktop/src/unslop.css`.

## Supplied bird mark

`assets/source/bird-original.jpeg` was supplied by the project owner. The blue
and white PNGs use deterministic background removal and recoloring to preserve
the same recognizable mark; the image was not redrawn. The transformation is
recorded in `scripts/prepare-branding.py`.
