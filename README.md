<div align="center">
  <img src="assets/brand/rg_player_logo_transparent.png" alt="RG Player Logo" width="110" />
  <h1>RG Player</h1>
  <p><strong>A Local-First Cross-Platform Music Player</strong></p>
  <p>Built with Kotlin Multiplatform &amp; Compose Multiplatform for <strong>Android</strong>, <strong>Windows</strong>, and <strong>macOS</strong></p>
  <p>
    <a href="https://github.com/A-Reghabi/RG-Player/actions/workflows/build.yml">
      <img src="https://github.com/A-Reghabi/RG-Player/actions/workflows/build.yml/badge.svg" alt="Build Status" />
    </a>
    <a href="https://github.com/A-Reghabi/RG-Player/releases">
      <img src="https://img.shields.io/github/v/release/A-Reghabi/RG-Player?include_prereleases&label=Release&color=1D9BF0" alt="Latest Release" />
    </a>
    <img src="https://img.shields.io/badge/Platform-Android%20%7C%20Windows%20%7C%20macOS-1D9BF0" alt="Platforms" />
  </p>
</div>

---

## Highlights

| Feature | Details |
| :--- | :--- |
| **100% Local Audio · Zero Duplication** | Your songs stay strictly on local storage — never uploaded. Playlists store relational links in SQLite so adding a song to multiple playlists uses **zero extra disk space**. |
| **Dark Studio UI & Electric Azure** | High-contrast dark interface with **Electric Azure (`#1D9BF0`)** default and a live Settings switch to **Emerald Green (`#1ED760`)**, smooth tab transitions, Windows 11 rounded corners, and custom geometric player controls. |
| **Turbo 64 GB+ Library Scanner** | Parallel incremental scanning with progressive batch commits, Android MediaStore fast-path, fast `DocumentsContract` SAF traversal, background Foreground Scan Service, and disconnected-folder protection. |
| **Modern Android 13–16 Media3** | Pinned Home filter chips (`All / Music / Playlists / Folders`), 8-tile Shortcuts grid, `Made for you` local mixes, Profile Drawer, Lock Screen controls, Samsung Now Bar, and Live Media Pill support. |
| **Folder Browser + Folder-to-Playlist** | Browse & play directly by local folders, convert any folder into a playlist in one tap, and attach **custom playlist covers** (persisted in SQLite and synced across devices). |
| **Dual-Layer Queue & Smart Search** | Swipe left or right on any song to add to **Next in Queue**, always playing ahead of `Next from: <Playlist>`, even with Shuffle on. Multi-word cross-field search with Persian/Arabic character normalization (`ی/ي`, `ک/ك`). |
| **Manual-Approval & Batch Tag Fixer** | Look up tags & covers (iTunes, MusicBrainz, Cover Art Archive, Deezer) per-track or in bulk with **confidence guardrails**, automatic **website URL/watermark cleaner**, and backup-verified tag writing into ID3 / FLAC / M4A / OGG files. |
| **Offline Synced Lyrics** | Downloads synced `.lrc` & plain lyrics from **LRCLIB**, stores them in SQLite for offline use, supports tap-to-seek and manual editing. |
| **Local Smart Radio & Autoplay** | 100% offline next-track engine combining on-device BPM, RMS energy, spectral brightness, Camelot harmonic key compatibility, genre affinity, and playlist co-occurrence. |
| **Credential-Free Cross-Device Sync** | Sync playlists, deletions, custom covers, lyrics, and track hashes via **Google Drive (OAuth2 PKCE)** or portable **`.rgplayer`** archives (strictly metadata & artwork — never audio bytes or auth tokens). |

---

## Automated Releases (GitHub Actions)

Every push to `main` and every version tag (`v*.*.*`) runs [`.github/workflows/build.yml`](.github/workflows/build.yml):

- **Unit Tests** (`:shared:desktopTest`)
- **Android APKs (3 ABI builds)**:
  - `RG-Player-<version>-android-universal.apk` (all devices)
  - `RG-Player-<version>-android-arm64-v8a.apk` (modern 64-bit ARM devices — smallest & fastest)
  - `RG-Player-<version>-android-armeabi-v7a.apk` (32-bit ARM devices)
- **Windows Installers & Portable ZIP** (`RG-Player-<version>-windows-setup.exe`, `.msi`, and zero-install `windows-portable.zip` with bundled JRE)
- **GitHub Releases**: Pushing a tag like `v1.0.0` automatically creates a GitHub Release with all Android & Windows downloads attached.

---

## Local Build Commands

### Prerequisites
- JDK 21+
- Android SDK 35 (`ANDROID_HOME` or `local.properties`)

```powershell
# Run shared unit tests
.\gradlew.bat :shared:desktopTest

# Build Android Release & Debug APKs
.\gradlew.bat :androidApp:assembleRelease
.\gradlew.bat :androidApp:assembleDebug

# Run Desktop app (Windows / macOS)
.\gradlew.bat :desktopApp:run

# Package native Windows / macOS installers
.\gradlew.bat :desktopApp:createDistributable
.\gradlew.bat :desktopApp:packageDistributionForCurrentOS
```
