# KillaMusic notices

KillaMusic 1.1.0 is a modified version of the supplied KillaMusic Android project,
with an original desktop companion. KillaMusic source is provided under
GPL-3.0-only; see LICENSE. Existing authors retain their copyrights.

## Reviewed references (no code or assets copied)

Reviewed on 2026-11-29 using the default branches and their LICENSE/README files:

| Project | License | Ideas considered and applied |
| --- | --- | --- |
| [ArchiveTune](https://github.com/rukamori/ArchiveTune) | GPL-3.0 | Local playback, adaptive screens, useful playback settings, local backups |
| [Vivi Music](https://github.com/vivizzz007/vivi-music) | GPL-3.0 | Consistent Material styling, persistent local collections, background playback |
| [Metrolist](https://github.com/metrolistgroup/metrolist) | GPL-3.0 | Queue-first playback, clear library navigation, per-platform controls |

No reference project names, icons, logos, screenshots, or other branding are
reused. KillaMusic is independent and is not endorsed by those projects.

## Android runtime dependencies

- [InnerTubeX v0.13.1](https://github.com/MetrolistGroup/innertubex/tree/v0.13.1),
  copyright Metrolist contributors, GPL-3.0. Existing KillaMusic integration is retained.
- [QuackJS](https://github.com/MetrolistGroup/quackjs), transitive dependency of
  InnerTubeX; preserve its upstream notices and matching source when redistributing.
- AndroidX Compose, Activity, Lifecycle, Navigation, Core, and Media3: Apache-2.0.
- Kotlin standard library, kotlinx.coroutines, kotlinx.serialization, Ktor: Apache-2.0.
- OkHttp: Apache-2.0. Guava: Apache-2.0.

Gradle resolves exact versions declared in app/build.gradle.kts; corresponding
dependency source and upstream license documents are bundled beside the release
artifacts by scripts/collect-android-sources.sh. Do not distribute the APK alone
without also providing its GPL corresponding source and build instructions.

## Desktop

- [Electron](https://github.com/electron/electron) 45.5.0: MIT, copyright Electron
  contributors and GitHub Inc. Electron's LICENSE and LICENSES.chromium.html are
  included by the packager with Chromium and other bundled dependency notices.
- electron-builder 26.18.0: MIT (build tool).
- Playwright: Apache-2.0 (development verification only).
- Open Sans font files were already present in the supplied Android project.
  These legacy static fonts are Apache-2.0; their embedded notice reads
  "Digitized data copyright © 2010-2011, Google Corporation", manufacturer
  Ascender Corporation. See licenses/OpenSans-LICENSE.txt. The same font files are used
  on desktop to keep typography consistent.
- [Radio Browser](https://www.radio-browser.info/): external community station
  directory. Requests occur only when the user opens or searches Live radio.
  Broadcasters supply their own streams; no music recordings are bundled.

## Bird mark

assets/source/bird-original.jpeg is the user-supplied photograph. The blue and
white PNGs are deterministic background removal and recoloring of its bird,
not redrawn artwork. Ownership and permission originate with the supplied asset;
no third-party reference branding is used. scripts/prepare-branding.py records
the transformation. The low-resolution source limits large-print sharpness.
