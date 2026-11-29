# KillaMusic

KillaMusic is a local music library and player with YouTube music search on
Android, Windows, and Linux. The blue-and-white bird mark comes from the image
supplied with this project.

## Features

| Feature | Android | Windows / Linux |
| --- | --- | --- |
| Music search and streaming | YouTube and YouTube Music via InnerTubeX | YouTube via the same InnerTubeX engine |
| Local audio | System file picker, persistent access, Media3 playback | Native file picker, MP3/FLAC/WAV/AAC/M4A/Ogg/Opus/WebM where Chromium supports them |
| Downloads | Save supported YouTube audio for offline playback | Download catalog audio for offline playback |
| Library | Likes, playlists, queue, history | Likes, playlists, editable queue, history and listening stats |
| Playlist import | Existing Android playlist and library support | M3U/M3U8, CSV, compatible JSON and public YouTube playlists |
| Additional sources | YouTube catalog | Radio Browser directory and user-added direct audio streams |
| Player | Background playback, media notification, seek, repeat, shuffle, sleep timer | Media keys, seek, repeat, shuffle, speed, sleep timer and volume |
| Extra listening tools | Local playback settings | LRCLIB lyrics, a 10-band equalizer and volume leveling |
| Appearance | System, light and dark themes; adaptive phone/tablet layout | System, light and dark themes; desktop and narrow-window navigation |

The apps keep separate libraries; there is no account or cloud synchronization.
Empty states lead to real file import or online search. No demo tracks or fake
search results are included.

## Build and run

- Android development: open the project in Android Studio or follow the
  [Android build instructions](BUILDING.md#android-apk).
- Desktop development: install Node.js 24 LTS, set `JAVA_HOME` to JDK 21+, then
  run `cd desktop`, `npm ci`, `npm run prepare:music`, and `npm start`.
- Windows setup installer: from `desktop`, run `npm.cmd ci`,
  `npm.cmd run prepare:music`, then `npm.cmd run build:setup`. Output:
  `releases/KillaMusic-1.2.0-Setup-x64.exe`.
- Windows setup and portable builds: use `npm.cmd run build:win`.
- Linux AppImage: on Linux or WSL2, use `npm ci`, `npm run prepare:music`, then
  `npm run build:linux`.

See [BUILDING.md](BUILDING.md) for exact toolchains, signing, test commands and
output paths. [RELEASE_REPORT.md](RELEASE_REPORT.md) covers the Android 1.1.0
build; [DESKTOP_BUILD_REPORT.md](DESKTOP_BUILD_REPORT.md) records the desktop
1.2.0 build and checks. The source build does not require API credentials.

## Online services and limits

Music search and streaming use InnerTubeX against YouTube's private APIs. This
needs internet access but no developer API key. YouTube can change or limit
availability by region, rate limit, content restrictions or API changes. There
is no account login or Premium credential flow. Download only content you have
permission to store.

Desktop lyrics use LRCLIB and may not exist for every recording. Desktop live
radio depends on Radio Browser and individual broadcasters. Codec support for
direct streams depends on Chromium. Audio files stay at their original paths;
moving or deleting them requires reimport. Library backups contain metadata,
not audio files or platform file permissions.

The Android app retains its native Kotlin, Compose and Media3 architecture. The
desktop app uses Electron with a small Kotlin/JVM music bridge and a bundled
runtime. Collections do not sync between devices. There is no casting, OTA
updater, cloud library, crossfade, or account-backed social feed. Desktop
scrobbling controls are not currently exposed.

## Licensing and references

KillaMusic is distributed under GPL-3.0-only; see [LICENSE](LICENSE) and
[THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md). InnerTubeX and QuackJS
corresponding-source archives are in `licenses/corresponding-source/`.

[ArchiveTune](https://github.com/rukamori/ArchiveTune),
[Vivi Music](https://github.com/vivizzz007/vivi-music), and
[Metrolist](https://github.com/metrolistgroup/metrolist) were reviewed under
their GPL-3.0 licenses for local playback, responsive layouts, background
playback, queue and collection behavior. No code, assets, screenshots or
branding were copied from those projects. KillaMusic is not endorsed by them.
The desktop visual polish also credits the Unslop design workflow in
`desktop/src/unslop.css`; it uses original KillaMusic styles.

## Project layout

```text
app/                   Native Android application
backend/               Kotlin/JVM bridge used by desktop catalog search
desktop/               Electron main/preload and HTML/CSS/JS renderer
assets/                Supplied bird photo and generated brand variants
licenses/              Third-party notices and corresponding source
scripts/               Android builds, branding and source packaging
verification/          Test evidence and real application screenshots
```
