# Reference review and architecture decisions

Reviewed 29 November 2026 from each project's public default branch. Each
reference identifies its code as GPL-3.0. KillaMusic's top-level LICENSE is
GPL-3.0-only. No reference source files, artwork, icons, screenshots or names
are included in the implementation.

| Reference | Product direction considered | KillaMusic implementation |
| --- | --- | --- |
| [ArchiveTune](https://github.com/rukamori/ArchiveTune) | Local files and YouTube Music discovery in an adaptive Android player | Retained Android's Compose/Media3 flow; added persistent local-file import and a shared YouTube catalog search across desktop and Android |
| [Vivi Music](https://github.com/vivizzz007/vivi-music) | Material styling and a cohesive personal YouTube Music library | Shared KillaMusic colors and branding; local playlists, likes, history, downloads and responsive controls remain owned by each device |
| [Metrolist](https://github.com/metrolistgroup/metrolist) | Queue-first playback and native per-platform media integration | Retained Android's MediaSession and queue; desktop has editable queue, keyboard/media controls, playlist imports, downloads and a Kotlin/JVM catalog bridge |

These products have feature sets larger than KillaMusic's architecture and the
reference list was not treated as a requirement to clone them. The work adopts
compatible music-player patterns; it does not merge repositories. Account
login, cloud synchronization, casting, OTA updates, crossfade and social feeds
are not implemented. Android and desktop libraries remain separate.

## Project assessment

The supplied project was a Kotlin/Jetpack Compose/Media3 Android app with
InnerTubeX, a hand-wired app container, persistent library/settings JSON,
playlists, queue, download/image caches, and background playback. It did not
contain a .NET MAUI implementation, desktop app or multi-platform shared module.
The native Android architecture and existing playback code were kept.

Desktop is an Electron companion with a sandboxed HTML/CSS/JS renderer. A small
Kotlin/JVM process reuses the existing InnerTubeX adapter for live YouTube
search, streaming resolution and public playlist imports. Electron supervises
the child process over JSON stdin/stdout; release builds bundle a target-specific
runtime made by `jlink`, so no local Java installation is needed at run time.
The implementation adds no localhost server or renderer-side Node access.

Desktop also supports imported local audio, Radio Browser and user-entered audio
streams. Lyrics come from LRCLIB. Downloaded catalog streams, when available,
are stored on that computer for offline replay. These services are network- and
region-dependent. Login, Premium, cloud sync, casting and account-backed
features are absent. Backups contain library metadata, not audio or original
file permissions.

## Existing integration fixes

Android's existing InnerTubeX integration initially constructed Ktor without
ContentNegotiation, so JSON search requests could not be serialized. Adding the
JSON plugin made live search and playback work in the emulator. The same shared
adapter is used by the desktop JVM bridge. Android Media3 opt-in declarations
and API-specific splash resources were corrected without suppressing lint.

Directly turning the Android app into a JVM desktop binary would require
replacing Android Context, content URI, Media3, UI lifecycle and notification
APIs. The Electron companion preserves those working Android pieces while
providing desktop-native audio playback, menus and dialogs. Android-only
notifications and file permissions remain native Android behavior.

## Design and licensing

The bird mark is the supplied image with a removed background and blue/white
variants; it was not redrawn. The desktop styling pass retained the KillaMusic
brand and used quiet neutral surfaces, deliberate spacing and search results as
the color-bearing content. The Unslop workflow by Damir Sokolovsky is credited
in `desktop/src/unslop.css`; no skill template, code or artwork was copied.

See [THIRD_PARTY_NOTICES.md](../THIRD_PARTY_NOTICES.md) for runtime
dependencies. InnerTubeX and QuackJS matching source archives and license text
are in `licenses/corresponding-source/`.
