# Building KillaMusic

Commands below run from `C:\Users\user\Desktop\Projects\KillaMusic` on
Windows, or from the project root on Linux. The root Gradle project builds the
Android app and the desktop catalog bridge; Electron packages the platform UI.

## Windows setup installer

Requires Windows 10/11 x64, Node.js 24 LTS, npm, JDK 21+, and network access to
download pinned Gradle/Maven/npm dependencies. The music backend is compiled
and a small private Java runtime is produced before Electron packaging, so the
installed app does not depend on a separately installed Java.

```powershell
$env:JAVA_HOME = 'C:\path\to\jdk-21'
cd desktop
npm.cmd ci
npm.cmd run prepare:music
npm.cmd test
npm.cmd run build:setup
```

Output: `releases\KillaMusic-1.2.0-Setup-x64.exe` (NSIS installer). It installs
per user, lets the user choose a folder, and creates Start Menu and desktop
shortcuts. The binary is unsigned because no commercial signing certificate
was supplied. `npm.cmd run build:win` also emits
`releases\KillaMusic-1.2.0-Portable-x64.exe`.

## Linux x86_64 AppImage

Build on Linux or WSL2 with Node.js 24 LTS, npm and JDK 21+. Use a Linux
environment for `npm ci`; do not share platform-specific `node_modules` between
Windows and Linux.

```bash
export JAVA_HOME=/path/to/jdk-21
cd desktop
npm ci
npm run prepare:music
npm test
npm run build:linux
```

Output: `releases/KillaMusic-1.2.0-linux-x86_64.AppImage`.

```bash
chmod +x releases/KillaMusic-1.2.0-linux-x86_64.AppImage
./releases/KillaMusic-1.2.0-linux-x86_64.AppImage
# If FUSE is unavailable:
./releases/KillaMusic-1.2.0-linux-x86_64.AppImage --appimage-extract-and-run
```

An ordinary Linux desktop session and Electron system libraries are required
(GTK3, NSS3, ALSA, GBM, X11 or Wayland). Ubuntu 24.04+ is a practical baseline.
The AppImage includes Electron, not the entire operating system. Keep normal
Chromium sandboxing enabled as a regular user. Automated WSL smoke tests run as
root in Xvfb and disable the sandbox only for that test process.

## Android APK

Requires JDK 21+, Android command line tools, SDK platform **37.0**, build tools
36.0.0, and platform-tools. Gradle can also install required Android build
tools. The project pins AGP 9.5.0, Kotlin Compose 2.4.21 and Gradle 9.8.2 with
a checked wrapper. `compileSdk = 37`, target SDK 36, minimum SDK 24.

```bash
sdkmanager 'platforms;android-37.0' 'build-tools;36.0.0' 'platform-tools'
sdkmanager --licenses
```

Set `ANDROID_HOME` and `JAVA_HOME`. Create a release key once, keep it private,
and reuse it for future updates:

```bash
keytool -genkeypair -keystore /private/killamusic-release.jks \
  -alias killamusic -keyalg RSA -keysize 3072 -validity 10000
```

Linux:

```bash
export JAVA_HOME=/path/to/jdk-21
export ANDROID_HOME=/path/to/android-sdk
export KILLA_KEYSTORE=/private/killamusic-release.jks
export KILLA_KEY_ALIAS=killamusic
read -rs KILLA_STORE_PASSWORD; export KILLA_STORE_PASSWORD
export KILLA_KEY_PASSWORD="$KILLA_STORE_PASSWORD"
bash scripts/build-android.sh
```

Windows PowerShell (set passwords privately in the shell):

```powershell
$env:JAVA_HOME='C:\path\to\jdk-21'
$env:ANDROID_HOME='C:\path\to\android-sdk'
$env:KILLA_KEYSTORE='C:\private\killamusic-release.jks'
$env:KILLA_KEY_ALIAS='killamusic'
# Set KILLA_STORE_PASSWORD and KILLA_KEY_PASSWORD in this shell.
powershell -ExecutionPolicy Bypass -File scripts/build-android.ps1
```

The scripts run `gradlew --no-daemon :app:assembleRelease :app:lintRelease`,
then `zipalign`, `apksigner sign`, and `apksigner verify`. The signed output is
`releases/KillaMusic-1.1.0-android.apk`; the Android module still has version
name 1.1.0 while desktop packaging is version 1.2.0. The previously built APK
uses a local KillaMusic release key stored outside this repository. Preserve
that key and its password file to install updates over that specific APK.

## Verification

From `desktop`:

```powershell
npm.cmd test
npm.cmd run smoke:ui
npm.cmd run smoke:music
npm.cmd run smoke:audio
```

`test` runs deterministic queue and backup tests. `smoke:ui` launches the
application and checks collections, likes, queue, theme changes, a 390-pixel
layout and persistence. `smoke:music` uses the live YouTube catalog to verify
search, real stream playback, seek, download/offline replay, equalizer and lyric
lookup; it requires online service availability. `smoke:audio` checks local
audio, pause/resume, seeking and live radio. These checks are not substitutes
for a real device or region-specific service testing.

For Linux AppImage smoke verification, after building on Linux:

```bash
xvfb-run -a node test/linux-smoke.cjs
```

Screenshots and Android emulator evidence are under `verification/`. The
smoke-test WAV files are generated only in temporary test directories and are
not packaged.

## Source and notices

The source build includes the Gradle wrapper and npm lockfile. `npm run
prepare:music` downloads/builds the pinned Kotlin/JVM backend and uses `jlink`
to create a platform-specific runtime. Generated runtime files are ignored by
Git and must be regenerated for each target OS. `scripts/package-source.py`
creates an optional source ZIP; it excludes build outputs, caches, toolchains,
keys and release binaries. The InnerTubeX and QuackJS source archives and their
license notices are in `licenses/corresponding-source/`.

Restricted networks may require HTTP(S) proxy configuration for npm, Electron
downloads, SDK Manager and Gradle. Do not commit proxy credentials or signing
keys. Build signatures, timestamps and platform toolchains mean byte-for-byte
identical output is not promised.
