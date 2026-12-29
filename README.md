<p align="center">
  <img src="assets/readme/banner.png" width="100%" alt="RG Player for Android, Windows and macOS">
</p>

<p align="center">
  <a href="README.fa.md" lang="fa" dir="rtl">فارسی</a> &nbsp; · &nbsp;
  <a href="#download"><strong>Download</strong></a> &nbsp; · &nbsp;
  <a href="#screenshots">Screenshots</a> &nbsp; · &nbsp;
  <a href="#build-from-source">Build from source</a>
</p>

<p align="center">
  <a href="https://github.com/A-Reghabi/RG-Player/releases/latest">
    <img src="https://img.shields.io/github/v/release/A-Reghabi/RG-Player?label=Latest%20Release&color=1D9BF0&style=for-the-badge" alt="Latest Release">
  </a>
  <a href="https://github.com/A-Reghabi/RG-Player/releases">
    <img src="https://img.shields.io/github/downloads/A-Reghabi/RG-Player/total?label=Downloads&color=0F6CBD&style=for-the-badge" alt="Total Downloads">
  </a>
  <a href="https://github.com/A-Reghabi/RG-Player/actions/workflows/build.yml">
    <img src="https://img.shields.io/github/actions/workflow/status/A-Reghabi/RG-Player/build.yml?label=Build&style=for-the-badge" alt="Build Status">
  </a>
</p>

<h1 align="center">Turn your music folder into an offline radio station</h1>

<p align="center">
  RG Player plays the music on your device. Pick a song and let Smart Radio choose the next one<br>
  based on tempo, key and the songs you put together in playlists. No account required.
</p>

## Download

All links below always point to the **latest release** automatically — you can share any link directly and it will keep serving the newest version.

| Platform | Variant | Direct Download (Always Latest) | Notes |
| :--- | :--- | :---: | :--- |
| **Android** (8.0+) | **Universal APK** | [![Universal APK](https://img.shields.io/badge/Download-Universal_APK-1D9BF0?style=for-the-badge&logo=android&logoColor=white)](https://github.com/A-Reghabi/RG-Player/releases/latest/download/RG-Player-android-universal.apk) | Recommended if unsure — works on all devices |
| **Android** (8.0+) | **ARM64 (`arm64-v8a`)** | [![ARM64 APK](https://img.shields.io/badge/Download-ARM64_APK-157DC4?style=for-the-badge&logo=android&logoColor=white)](https://github.com/A-Reghabi/RG-Player/releases/latest/download/RG-Player-android-arm64-v8a.apk) | Modern 64-bit phones — smallest & fastest |
| **Android** (8.0+) | **ARMv7 (`armeabi-v7a`)** | [![ARMv7 APK](https://img.shields.io/badge/Download-ARMv7_APK-157DC4?style=for-the-badge&logo=android&logoColor=white)](https://github.com/A-Reghabi/RG-Player/releases/latest/download/RG-Player-android-armeabi-v7a.apk) | Older 32-bit Android devices |
| **Windows** (10/11) | **Setup (`.exe`)** | [![Windows EXE](https://img.shields.io/badge/Download-Setup_EXE-0078D4?style=for-the-badge&logo=windows&logoColor=white)](https://github.com/A-Reghabi/RG-Player/releases/latest/download/RG-Player-windows-setup.exe) | Standard Windows installer with shortcuts |
| **Windows** (10/11) | **MSI Installer (`.msi`)** | [![Windows MSI](https://img.shields.io/badge/Download-Installer_MSI-0078D4?style=for-the-badge&logo=windows&logoColor=white)](https://github.com/A-Reghabi/RG-Player/releases/latest/download/RG-Player-windows-setup.msi) | Windows Installer package |
| **Windows** (10/11) | **Portable (`.zip`)** | [![Windows Portable](https://img.shields.io/badge/Download-Portable_ZIP-102A46?style=for-the-badge&logo=windows&logoColor=white)](https://github.com/A-Reghabi/RG-Player/releases/latest/download/RG-Player-windows-portable.zip) | No installation — extracts cleanly into `RG Player/` folder |
| **macOS** (Apple Silicon) | **Apple Silicon (`.dmg`)** | [![macOS ARM64 DMG](https://img.shields.io/badge/Download-macOS_ARM64_DMG-2A2A2A?style=for-the-badge&logo=apple&logoColor=white)](https://github.com/A-Reghabi/RG-Player/releases/latest/download/RG-Player-macos-arm64.dmg) | M1 / M2 / M3 / M4 Macs — right-click → Open on first launch |
| **macOS** (Intel) | **Intel x64 (`.dmg`)** | [![macOS Intel DMG](https://img.shields.io/badge/Download-macOS_Intel_DMG-3A3A3A?style=for-the-badge&logo=apple&logoColor=white)](https://github.com/A-Reghabi/RG-Player/releases/latest/download/RG-Player-macos-x64.dmg) | Intel-based Macs — right-click → Open on first launch |

<p align="center">
  Looking for older versions or versioned filenames? Browse <a href="https://github.com/A-Reghabi/RG-Player/releases">all releases</a>.
</p>

## Screenshots

### Desktop (Windows & macOS)

[![RG Player desktop home screen with sample playlists, recently added tracks and Blue Hour playing](assets/readme/desktop.png)](assets/readme/desktop.png)

### Android (UI Previews)

<p align="center">
  <a href="assets/readme/android-home.png"><img src="assets/readme/android-home.png" width="31%" alt="RG Player Android Home preview"></a>
  &nbsp;
  <a href="assets/readme/android-playing.png"><img src="assets/readme/android-playing.png" width="31%" alt="RG Player Android Now Playing preview"></a>
  &nbsp;
  <a href="assets/readme/android-search.png"><img src="assets/readme/android-search.png" width="31%" alt="RG Player Android Search preview"></a>
</p>

<p align="center"><sub>Android UI previews rendered from the app's Compose UI with sample data (Home, Now Playing &amp; Search).</sub></p>

## Play your first song

On the home screen, choose **Scan Music Folder** on Android or **Add Music Folder** on desktop. Select a folder and play a track. You can turn the whole folder into a playlist, give it a cover and reuse songs in other playlists without copying the audio files.

> **Audiobooks & AAC (`.m4b`, `.m4a`, `.aac`) on Desktop:** Android plays `.m4b` / `.m4a` natively via Media3. On **Windows**, install [FFmpeg](https://ffmpeg.org/) on your `PATH` (e.g. `winget install Gyan.FFmpeg`) to play `.m4b` / `.m4a` / `.aac` files. On **macOS**, tracks under 3 hours decode automatically via built-in `afconvert`; for multi-hour `.m4b` audiobooks, install FFmpeg (`brew install ffmpeg`) for instant streaming playback.

## What plays next?

Swipe two songs into the queue while a playlist is on shuffle. RG Player plays your picks in order, then returns to the playlist. When the playlist ends, Smart Radio can keep playing music from your library, even in airplane mode.

| While you listen | Try this |
| --- | --- |
| Find a song | Type part of the title and the artist together. Persian search finds <span dir="rtl">کیهان</span> even if the tag says <span dir="rtl">كيهان</span>. |
| Replay a verse | Tap a line in synced lyrics to jump to it. Fetch lyrics from LRCLIB once and read them offline, or add your own. |
| Fix album details | Review suggested tags and cover art for one track or a batch before writing changes to your files. |
| Control playback on desktop | Press <kbd>Space</kbd> to pause or resume. Hold <kbd>Ctrl</kbd> or <kbd>⌘</kbd> and press <kbd>←</kbd> or <kbd>→</kbd> to change tracks. |

## Take your playlists with you

Export a `.rgplayer` backup on one device and import it on the other. It carries playlists, artwork, track details and saved lyrics — without exporting any account tokens. **Copy the audio files separately** and scan them on the second device. RG Player matches tracks by file content, even when the folder names differ.

Playback and local backups work offline. You can also connect an **Auto-Sync Folder** (e.g., Syncthing, OneDrive, iCloud Drive, or Google Drive Desktop) with zero login, or use **1-click Google Drive Sync** (`drive.appdata` private app folder). Online lyrics and tag searches need internet access.

## Build from source

RG Player uses Kotlin Multiplatform and Compose Multiplatform. Install JDK 21 and Android SDK Platform 35. Set `ANDROID_HOME` or add `sdk.dir` to `local.properties`.

Run these commands from the repository root. On macOS, use `sh ./gradlew` in place of `.\gradlew.bat`.

```powershell
# Launch the desktop player
.\gradlew.bat :desktopApp:run

# Build a debug APK
.\gradlew.bat :androidApp:assembleDebug

# Run the shared tests
.\gradlew.bat :shared:desktopTest
```

<details>
<summary>Package a release</summary>

```powershell
.\gradlew.bat :androidApp:assembleRelease
.\gradlew.bat :desktopApp:createDistributable
.\gradlew.bat :desktopApp:packageDistributionForCurrentOS
```

The [build workflow](.github/workflows/build.yml) runs the shared tests before packaging Android, Windows and macOS. Pushing a version tag such as `v1.2.0` automatically publishes both versioned and stable-name assets to GitHub Releases so every download link in this README stays up to date.

</details>

<p align="center">
  <a href="https://github.com/A-Reghabi/RG-Player/issues">Report a bug or suggest a feature</a> &nbsp; · &nbsp;
  <a href="https://github.com/A-Reghabi/RG-Player/actions/workflows/build.yml">Build history</a> &nbsp; · &nbsp;
  Built with <strong>Google Antigravity</strong>
</p>
