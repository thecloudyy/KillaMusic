# KillaMusic Android 1.1.0 build report

This report covers the Android 1.1.0 and initial desktop builds. The later
desktop 1.2.0 search-enabled builds are documented in
[DESKTOP_BUILD_REPORT.md](DESKTOP_BUILD_REPORT.md). No GitHub Release is
created by either build procedure.

Built and verified on 29 November 2026 in
`C:\Users\user\Desktop\Projects\KillaMusic`.

## Available release artifacts

All paths below are relative to the project root. Sizes are actual file lengths.

| Target | Artifact | Bytes | MiB |
| --- | --- | ---: | ---: |
| Windows x64 | `releases/KillaMusic-1.1.0-windows-x64.exe` | 111,091,239 | 105.94 |
| Linux x86_64 | `releases/KillaMusic-1.1.0-linux-x86_64.AppImage` | 126,134,244 | 120.29 |
| Android API 24+ | `releases/KillaMusic-1.1.0-android.apk` | 13,299,725 | 12.68 |

Windows is a self-extracting portable executable. Linux is a genuine AppImage,
not a renamed ZIP. Android is a signed universal release APK with arm64-v8a,
armeabi-v7a, x86 and x86_64 native library variants. The APK package ID remains
`com.killa.music`, version code 2, version name 1.1.0, min SDK 24, target SDK 36.

`releases/KillaMusic-1.1.0-source.zip` contains KillaMusic source, wrapper and
build files, npm lockfile, original logo, branding generator, notices and
verification evidence. `releases/corresponding-source/` additionally contains:

| GPL dependency source | Bytes | Archive entries checked |
| --- | ---: | ---: |
| `innertubex-v0.13.1.tar.gz` | 403,655 | 260 |
| `quackjs-0.1.4.tar.gz` | 5,960,925 | 131 |

`releases/artifacts.json` records exact final sizes and SHA-256 hashes, including
the source ZIP. `releases/SHA256SUMS.txt` is the verification manifest.

## Changes delivered

- Preserved native Kotlin/Compose/Media3 Android code, JSON libraries, downloads,
  queue, playlists, quality settings, sleep timer and background media service.
- Added Android local audio import through the system document picker with
  persistent URI permissions and a Local library section. It needs no broad
  file-system permission and plays through the existing Media3 engine.
- Fixed the existing InnerTubeX search client: Ktor ContentNegotiation/JSON was
  missing, causing request serialization failures. Real search and streaming
  passed after the fix. Unexpected errors now use a readable message.
- Corrected Media3 opt-in declarations and API-specific splash resources so
  release lint passes. Increased wrapper network timeout/retries while retaining
  its checked distribution and the existing framework/dependency versions.
- Added an isolated Windows/Linux Electron companion with real local playback,
  radio discovery/search, genre filters, direct streams, likes, playlists,
  editable queue, shuffle/repeat, seek, volume, playback speed, sleep timer,
  history, themes, keyboard/media controls and JSON backup/restore.
- Added responsive desktop and phone navigation, a wide Android sidebar,
  shared blue/navy styling and consistent Open Sans typography.
- Removed the supplied photograph's plain background and generated transparent
  blue/white bird variants. Used them for launcher icons, Android splash,
  application branding and local-artwork fallbacks. The recognizable silhouette
  is preserved; the original source is retained.
- Reviewed ArchiveTune, Vivi Music and Metrolist; all are GPL-3.0. No reference
  code, assets or branding was copied. License notices and corresponding GPL
  dependency source accompany the deliverables.

## Verification performed

| Check | Result |
| --- | --- |
| Desktop queue/restore tests | 4 passed: duplicate-entry identity, repeat behavior, shuffle restoration, unsafe backup filtering |
| Desktop UI smoke | Passed playlists, likes, queue insertion, themes, persistence across restart, 390×844 layout without horizontal overflow; no page errors |
| Desktop real audio | WAV decoded and advanced; pause/resume and seeking passed |
| Desktop real online content | 60 stations returned from Radio Browser; selected station played and advanced |
| Actual Windows portable EXE | Launched its extracted application and rendered Discover/Settings |
| Actual Linux AppImage | Extracted/launched under WSL Ubuntu + Xvfb; Discover/Settings rendered |
| Android release compile | `:app:assembleRelease` passed |
| Android release lint | `:app:lintRelease` passed: **0 errors, 36 warnings** |
| APK alignment/signing | zipalign passed; apksigner verifies v2 and v3 signatures |
| Android install/launch | Signed APK installed and opened on API 36 x86_64 emulator |
| Android local playback | System picker imported a generated WAV; Media3 reported PLAYING with advancing position |
| Android collections/queue | Like appeared in Library; native queue displayed current track |
| Android background playback | MediaSession reported PLAYING after activity moved to Home; media pause worked |
| Android online content | Real Debussy search results returned; selected YouTube audio reached PLAYING and advanced beyond 3 seconds with matching metadata |
| Android layouts | Actual phone player and 1920×1200 / 160 dpi wide dark layout captured and visually inspected |
| Source archives | KillaMusic ZIP CRC and required build files checked; dependency tarballs read and LICENSE entries confirmed |

Evidence is in `verification/`. Temporary test libraries and audio fixtures are
isolated and excluded from release packages and source archives. The applications
ship with no fake music catalog, recommendations or bundled recordings.

## Exact build commands

For Windows, from the project root:

```powershell
cd desktop
rtk proxy npm.cmd ci
rtk proxy npm.cmd test
rtk proxy npm.cmd run build:win
```

For Linux, from a Linux checkout with Node.js 24 LTS:

```bash
cd desktop
npm ci
npm test
npm run build:linux
```

The actual Linux packaging here ran under WSL Ubuntu using Node 24.12.0 and:

```bash
cd /mnt/c/Users/user/Desktop/Projects/KillaMusic/desktop
/opt/killamusic-node/bin/node node_modules/electron-builder/cli.js --linux AppImage --x64
```

For Android on Linux/WSL, with a private signing key and password environment
variables as described in BUILDING.md:

```bash
cd /mnt/c/Users/user/Desktop/Projects/KillaMusic
export JAVA_HOME=/usr/lib/jvm/java-21-openjdk-amd64
export ANDROID_HOME=/root/.local/share/killamusic/android
bash scripts/build-android.sh
```

The script runs these build steps and checks all exit statuses:

```bash
bash ./gradlew --no-daemon :app:assembleRelease :app:lintRelease
"$ANDROID_HOME/build-tools/36.0.0/zipalign" -f -p 4 \
  app/build/outputs/apk/release/app-release-unsigned.apk \
  releases/KillaMusic-1.1.0-android.apk.aligned
"$ANDROID_HOME/build-tools/36.0.0/apksigner" sign \
  --ks "$KILLA_KEYSTORE" --ks-key-alias "$KILLA_KEY_ALIAS" \
  --ks-pass env:KILLA_STORE_PASSWORD --key-pass env:KILLA_KEY_PASSWORD \
  --out releases/KillaMusic-1.1.0-android.apk \
  releases/KillaMusic-1.1.0-android.apk.aligned
"$ANDROID_HOME/build-tools/36.0.0/apksigner" verify --verbose --print-certs \
  releases/KillaMusic-1.1.0-android.apk
```

The Android build used OpenJDK 21.0.13.1, Gradle 9.8.2, AGP 9.5.0, Compose
compiler 2.4.21 and SDK platform 37.0. Desktop used Electron 45.5.0 and
electron-builder 26.18.0; Windows Node was 24.22.0. The session's restricted
network required proxy configuration and resumable Gradle/JDK downloads, with
distribution checksums verified. Proxy details are intentionally excluded.

## Remaining limitations

- Windows executable is unsigned: no Windows code-signing certificate was
  supplied. The Android APK has a new local release signing identity. Keep its
  private key/password outside the repository to produce installable updates;
  its location and public fingerprint are documented in BUILDING.md and
  verification/android-signature.txt.
- Android and desktop have separate code/storage and online providers; they
  do not synchronize collections. Desktop uses radio/direct streams, Android
  uses YouTube/InnerTubeX. This is stated in the UI and README.
- YouTube's private APIs and station availability can change. No credentials
  or API keys are required for the implemented anonymous access. Paid, private,
  age-restricted and region-blocked content may be unavailable.
- Download/offline streaming features were preserved but a full download and
  subsequent airplane-mode replay were not tested in this session. Physical
  Android devices, API 24, Bluetooth/headset behavior and every audio codec were
  not exhaustively tested. Linux was exercised in WSL/Xvfb, not on every distro.
- Android lint retains 36 warnings (dependency update suggestions, legacy icon
  placement/shape, optional Kotlin conveniences, target-API advice and the
  intentionally exported media-session service). No errors were suppressed.
- Desktop does not include YouTube extraction, radio recording, lyrics, EQ,
  casting, cloud sync or an automatic updater. Those are not represented by
  placeholder controls.
- The source bird is about 166×160 pixels after cropping. Upscaling preserves
  its shape but cannot invent vector-quality detail for large printed uses.

## Archive size interpretation

The small source ZIP is a **source distribution**, not a backup of the full
working-directory footprint. SDKs, JDKs, Gradle caches, node_modules, emulator
images, signing material and compiled releases account for most disk usage and
are intentionally excluded. The packaging script inspects required source and
build files and checks ZIP integrity; it does not claim that a small archive
contains gigabytes of excluded generated data. No purported 20 GB input archive
was supplied during this task.
