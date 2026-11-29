# Verification evidence

Screenshots are actual renders from the application, not mockups. Desktop tests
use isolated data directories; their temporary stream metadata and quiet WAV
test fixtures are not shipped in the app. Android emulator screenshots containing
"KillaMusic verification" show a WAV generated solely for playback verification.
The delivered applications start with the user's own empty or existing library.

- desktop-dark.png, desktop-light.png, mobile.png: Electron app at desktop and
  390×844 CSS pixels, from desktop/test/ui-smoke.cjs.
- windows-portable.png: actual self-extracting EXE launched on Windows.
- linux-appimage.png: actual AppImage extracted/launched on WSL Ubuntu under Xvfb.
- android-phone.png, android-player.png, android-queue.png: installed signed APK
  in an Android 16 / API 36 x86_64 emulator.
- android-wide-dark.png: same APK with 1920×1200, 160 dpi display override.
- android-background-playback.txt: system MediaSession state while activity was
  in the background playing the local test WAV.
- android-signature.txt: apksigner verification and public signing fingerprint.
- android-online-search.png and android-youtube-playback.txt: actual YouTube
  results and the media-session state from a selected search result.
- android-package.txt: SDK aapt inspection of APK metadata and permissions.
- lint-results-release.txt/html: actual release lint reports. Warnings are kept
  visible; no lint baseline or disabled failure gate was introduced.

The ATD emulator disables rendering by default. For these screenshots only,
`adb root` then `adb shell setprop debug.hwui.drawing_enabled 1` enabled rendering;
the app was restarted afterward. No application-only test rendering path exists.
