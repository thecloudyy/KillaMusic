# KillaMusic desktop 1.2.0 build report

Built from the current source on 29 November 2026. Windows and Linux desktop
now share the InnerTubeX Kotlin/JVM search engine. Android remains the existing
native 1.1.0 app and was not rebuilt as part of this desktop update.

## Local artifacts

| Target | Artifact | Bytes | SHA-256 |
| --- | --- | ---: | --- |
| Windows x64 setup | `releases/KillaMusic-1.2.0-Setup-x64.exe` | 172,476,130 | `3f1121136eca45707acf28b0826a16acd6a8358bb773068085f4419de341ef64` |
| Linux x86_64 AppImage | `releases/KillaMusic-1.2.0-linux-x86_64.AppImage` | 181,852,212 | `c708bf3713d439555e51d78151415a65a5e22b0c5cc3034e7f91abde41a94a5d` |
| Android API 24+ APK | `releases/KillaMusic-1.1.0-android.apk` | 13,299,725 | `2be229f1347e56df11d77fdc4a3e6558016f9c7e6481508c8c2550e1ff0b457e` |

The Windows installer is an unsigned per-user NSIS setup. The Linux AppImage is
the version 1.2.0 desktop build. Android's APK is the previously verified 1.1.0
build, signed with the local release key; its YouTube search was already
verified on an API 36 emulator. These files remain local in `releases/`. No
binary was uploaded and no GitHub Release or tag was created.

## Build commands

Windows setup, from a Windows x64 host with Node.js 24 and JDK 21:

```powershell
$env:JAVA_HOME = 'C:\path\to\jdk-21'
cd desktop
npm.cmd ci
npm.cmd run prepare:music
npm.cmd test
npm.cmd run smoke:ui
npm.cmd run smoke:music
npm.cmd run build:setup
```

Linux AppImage, from Linux or WSL2 with Node.js 24 and JDK 21:

```bash
export JAVA_HOME=/path/to/jdk-21
cd desktop
npm ci
npm run prepare:music
npm test
npm run build:linux
```

The `prepare:music` step builds the Kotlin backend and creates a platform-local
runtime; run it separately for each OS before packaging. See
[BUILDING.md](BUILDING.md) for Android signing and complete environment
requirements.

## Verification

- Four deterministic desktop queue/backup unit tests passed.
- Desktop UI smoke passed playlist creation, radio URL, likes, queue editing,
  themes, persistence, and 390-pixel layout with no page errors.
- Live desktop catalog smoke returned the expected YouTube search result,
  played and sought audio, downloaded it, replayed it offline, and checked the
  equalizer and LRCLIB lyrics. No page errors were reported.
- The Windows NSIS installer was silently installed to a temporary directory;
  the installed application searched the catalog and played a real result
  through its bundled Kotlin/JVM runtime, then uninstalled successfully.
- The Linux AppImage launched under WSL2/Xvfb and rendered Discover and
  Settings. Its packaged Java executable was checked as Linux x86_64 ELF and
  the Kotlin backend libraries were present.
- The desktop audio smoke decoded a local WAV, passed pause/resume and seeking,
  returned 60 Radio Browser stations, and played a live station.
- Android lint, APK signature, emulator, local audio and YouTube playback
  evidence for the unchanged 1.1.0 APK is retained in `verification/` and
  `RELEASE_REPORT.md`.

## Limitations

YouTube uses private APIs and can change, rate-limit or restrict results by
region. Windows binaries are unsigned. Linux was verified under WSL2/Xvfb, not
on a physical Linux desktop. Android has YouTube search but retains its 1.1.0
version and native interface. Libraries do not sync. There is no casting,
account login, Premium credential flow, cloud library, crossfade or updater.
