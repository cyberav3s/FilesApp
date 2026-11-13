# Files

**A fast, private, all-in-one file manager for Android, built with Kotlin and Jetpack Compose.**

Browse, open, clean up, protect and share everything on your phone without switching apps. Files opens more than a hundred formats in-app, works fully offline, and keeps your private files encrypted on the device.

[![Build & Release](https://github.com/cyberav3s/FilesApp/actions/workflows/main.yaml/badge.svg)](https://github.com/cyberav3s/FilesApp/actions/workflows/main.yaml)
![Android 8.0+](https://img.shields.io/badge/Android-8.0%2B-3DDC84?logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-2.2-7F52FF?logo=kotlin&logoColor=white)
![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?logo=jetpackcompose&logoColor=white)

---

## Contents

- [Features](#features)
- [Supported formats](#supported-formats)
- [Tech stack](#tech-stack)
- [Architecture](#architecture)
- [Getting started](#getting-started)
- [Building a release](#building-a-release)
- [Continuous integration](#continuous-integration)
- [Google Drive setup](#google-drive-setup)
- [Testing](#testing)
- [Localization](#localization)

---

## Features

### Browse and organize
- **Home at a glance** — colour-coded categories (Images, Videos, Audio, Documents, Apps, Archives, APK files, Code, Contacts), storage locations, Starred, Safe folder and Recents.
- **Rich file lists** — live thumbnails for photos, videos, album art, APK icons and PDF pages; list or grid view, remembered per folder.
- **Images by folder** — switch the Images category between every photo and a folder view with cover images and counts.
- **Everyday operations** — multi-select, copy and move with an in-app paste bar, rename, new folder, compress, details, star, share and "Open with".
- **Safe deletes** — Trash with undo, restore and configurable retention (7–60 days).
- **Search** with filters and recent searches.
- **All storage** — internal storage, SD card, USB drives, and protected `Android/obb` and `Android/data` folders (where Android allows access).

### View anything in-app
- **Images** — pager, pinch and double-tap zoom, filmstrip, EXIF details, slideshow, set as wallpaper. Supports HEIC/AVIF, TIFF, PSD and camera RAW (CR2, CR3, NEF, ARW, ORF, PEF, RAF, DNG and more).
- **Image editor** — crop with aspect lock, rotate, flip, brightness/contrast/saturation and filters, saved non-destructively.
- **Video player** — gestures for brightness, volume and seeking with frame preview; subtitles (embedded, sidecar, external); audio tracks; speed; aspect modes; mute; full-screen portrait for short videos; Picture-in-Picture; resume where you left off; FFmpeg audio fallback for AC3, E-AC3, DTS and more.
- **Music player** — background playback with notification and lock-screen controls, queue, shuffle/repeat, sleep timer, equalizer and bass boost, synced `.lrc` lyrics, and a compact mini player.
- **Documents** — PDF (search, text selection with drag handles, night mode, thumbnails, password unlock, print), Word, Excel, PowerPoint, OpenDocument, RTF, EPUB, Markdown, HTML, CSV/TSV, SQLite databases, fonts, and Pages/Numbers/Keynote previews.
- **Code** — syntax highlighting for 30+ languages, line numbers, word wrap, find, go to line, JSON tree view and an encoding picker.
- **SVG** — native rendering with zoom, animation playback, custom backgrounds, export to PNG/JPG/WebP, and safe handling of scripts.
- **Contacts** — open `.vcf` files, import to the phone, export, share as QR code.

### Archives
- Browse archives without extracting, extract all or selected items, and handle passwords, conflicts, damaged files and missing split parts.
- Create **ZIP** (Deflate/Store, ZipCrypto or AES-256, split volumes), **7z** (LZMA2, solid, encrypted names), **TAR** (with GZ, BZ2 or XZ), and single-file **GZ/BZ2/XZ**.

### Clean and analyze storage
- Storage breakdown by type, with a low-space warning.
- **Clean up** finds junk, duplicates, large files and unused installers, with a review before anything is deleted.

### Privacy and security
- **Safe folder** — files and folder names are encrypted with AES-256-GCM. The key is protected by your PIN (PBKDF2) and the Android Keystore, with optional fingerprint unlock, lockout after wrong attempts, auto-lock and screenshot blocking.
- No ads, no analytics, works offline. Network connections are made only to servers or accounts you add.

### Share and connect
- **Nearby Share** — find nearby phones on a radar, pair with a code, and send files phone-to-phone without internet. Transfers keep running in the background.
- **Network storage** — SFTP (password or key), FTP/FTPS and WebDAV (Nextcloud, ownCloud, NAS), with credentials sealed in the Android Keystore.
- **Google Drive** — browse My Drive and Shared with me, open, download, upload, rename and delete.

### More tools
- **Document scanner** — automatic edge detection, perspective correction and filters; save as PDF, JPG or PNG.
- **Apps** — list installed apps, open, uninstall or save an APK, and install APK files with a full permission summary.

### Polished experience
- Dark, light and system themes; a blurred bottom navigation bar; consistent snackbars; and motion that respects **Reduce motion**.
- Text size is capped so large system fonts don't break layouts.
- Available in **English, Hindi, Spanish, French and German**.

---

## Supported formats

| Category | Formats |
|---|---|
| Images | JPG, PNG, GIF, WebP, BMP, ICO, HEIC/HEIF, AVIF, TIFF, PSD, SVG, RAW (DNG, CR2, CR3, NEF, NRW, ARW, SRW, ORF, RW2, RAF, PEF…) |
| Video | MP4, MKV, WebM, MOV, 3GP, AVI, FLV, TS/M2TS, MPEG, VOB |
| Audio | MP3, M4A/AAC, FLAC, WAV, OGG/Opus, AMR, AC3/E-AC3, MKA |
| Documents | PDF, DOCX, XLSX, PPTX, ODT/ODS/ODP, RTF, TXT, Markdown, CSV/TSV, EPUB, HTML, Pages/Numbers/Keynote (preview), TTF/OTF, SQLite |
| Archives | ZIP, 7z, RAR (4 & 5), TAR, TAR.GZ/BZ2/XZ/ZST/LZ4, GZ, BZ2, XZ, ZST, LZ4, LZMA, LZ, Z, ISO, CAB, ARJ, WIM, DEB, RPM, CPIO, XAR, DMG, VHD |
| Code & text | Kotlin, Java, Python, JS/TS, Dart, C/C++, C#, Go, Rust, Swift, PHP, Ruby, HTML/CSS, JSON, XML, YAML, TOML, SQL, shell and more |
| Other | APK/XAPK/APKS, vCard (`.vcf`) |

Files without an extension, or with a misleading one, are identified by their content before opening.

---

## Tech stack

| Area | Libraries |
|---|---|
| Language & UI | Kotlin 2.2, Jetpack Compose (Material 3), Navigation Compose, Haze |
| Architecture | Multi-module, MVVM, Kotlin Coroutines & Flow, Hilt |
| Storage | Room, DataStore |
| Media | Media3 ExoPlayer & MediaSession, Jellyfin FFmpeg decoder, Coil 3 |
| Documents | PdfRenderer, PDFBox-Android, AndroidSVG |
| Archives | Apache Commons Compress, XZ for Java, zstd-jni, Zip4j, Junrar, 7-Zip-JBinding |
| Camera & scanning | CameraX, OpenCV, ZXing |
| Networking | sshj, Apache Commons Net, OkHttp |
| Platform | Nearby Connections, Credential Manager, Google Identity, Android Keystore, BiometricPrompt |
| Testing | JUnit, Robolectric, Roborazzi, Turbine |

---

## Architecture

The project follows the [Now in Android](https://github.com/android/nowinandroid) modular architecture: shared logic lives in `core` modules, and each screen is a `feature` module split into a public `api` (routes) and a private `impl`.

```
app/                      Application, MainActivity, navigation host, global operation & message hosts
build-logic/convention/   Gradle convention plugins (application, library, compose, feature, hilt, screenshot)
core/
  model/                  File types, format detection, domain models (pure Kotlin)
  common/                 Coroutine dispatchers
  designsystem/           Theme, typography, icons, components (bars, sheets, menus, snackbars, tiles)
  ui/                     File rows & grids, thumbnails, image decoders, formatters, file opener
  data/                   Repositories, file operation engine, restricted-storage access
  database/               Room database & DAOs
  datastore/              User preferences
  archive/                Archive engine: list, extract, create
  docs/                   Document, code and data parsers
  media/                  Music playback service and controller, PiP bridge
  security/               Safe folder encryption and key management
  network/                SFTP, FTP/FTPS and WebDAV clients
  cloud/                  Google sign-in and Drive client
feature/<name>/api|impl   home, browser, search, settings, storage, trash, clean, music, video, image,
                          docs, code, svg, archive, safe, nearby, network, cloud, contacts, scanner, apk, onboarding
```

---

## Getting started

### Requirements
- Android Studio (latest stable)
- JDK 17 or newer (CI uses JDK 21)
- Android SDK 36
- A device or emulator running **Android 8.0 (API 26)** or later

### Run
```bash
git clone https://github.com/cyberav3s/FilesApp.git
cd FilesApp
./gradlew :app:installDebug
```
Or open the project in Android Studio and run the `app` configuration. Grant **All files access** during onboarding so Files can browse your storage.

The debug build installs alongside a release build as `com.cyberav3s.files.debug`.

---

## Building a release

Release builds are minified with R8 and signed when signing details are available.

1. Fill in `key.properties` in the project root (it's git-ignored; `keystore.properties` also works):
   ```properties
   storeFile=release.jks
   storePassword=••••••
   keyAlias=files
   keyPassword=••••••
   ```
   Or set the equivalent environment variables: `FILES_KEYSTORE_PATH`, `FILES_KEYSTORE_PASSWORD`, `FILES_KEY_ALIAS`, `FILES_KEY_PASSWORD`.
2. Build:
   ```bash
   ./gradlew :app:assembleRelease :app:bundleRelease -PversionCode=12 -PversionName=1.0.0
   ```
   Outputs go to `app/build/outputs/apk/release/` and `app/build/outputs/bundle/release/`.

`versionCode` and `versionName` default to the values in `app/build.gradle.kts` when not passed.

---

## Continuous integration

[`.github/workflows/main.yaml`](.github/workflows/main.yaml) runs on pull requests to `main`/`master` and on pushes to `main`, `master`, `dev` and `development`.

| Job | What it does |
|---|---|
| **Unit tests** | Runs `testDebugUnitTest` and uploads the reports. |
| **Build & Release** | Builds a signed APK and App Bundle, uploads them as artifacts and, on pushes, creates a GitHub Release tagged `v<versionName>`. If that tag already exists, it adds `-build-<run>`. Releases from `dev`/`development` are marked as pre-releases. |
| **Play Store** | On pushes to `main`/`master`, uploads the App Bundle to Google Play. |

The version code is the workflow run number, so every build is unique. The version name comes from `app/build.gradle.kts`.

### Repository secrets

| Secret | Purpose |
|---|---|
| `KEYSTORE_BASE64` | Release keystore, base64-encoded (`base64 -w0 release.jks`) |
| `KEYSTORE_PASSWORD` | Keystore password |
| `KEY_ALIAS` | Signing key alias |
| `KEY_PASSWORD` | Signing key password |
| `GOOGLE_WEB_CLIENT_ID` | Web OAuth client ID for Google Drive sign-in (optional) |
| `PLAY_CONFIG` | Google Play service account JSON, base64-encoded (needed for Play upload) |

Pull requests from forks don't receive secrets, so their builds are unsigned and skip releases.

---

## Google Drive setup

Google Drive sign-in needs your own OAuth clients:

1. In Google Cloud Console, create a project and enable the **Google Drive API**.
2. Configure the **OAuth consent screen** and add the scope `https://www.googleapis.com/auth/drive`. While in testing, add your accounts as test users.
3. Create an **Android** OAuth client for `com.cyberav3s.files` (and `com.cyberav3s.files.debug`) with each signing key's SHA-1 (`./gradlew signingReport`; for Play releases, use the Play App Signing key).
4. Create a **Web application** OAuth client and set its ID in `~/.gradle/gradle.properties`, or pass it with `-P`:
   ```properties
   googleWebClientId=1234-abc.apps.googleusercontent.com
   ```

> Full Drive access is a restricted scope. Before a public release, Google requires OAuth app verification, including a security assessment.

---

## Testing

```bash
./gradlew testDebugUnitTest          # unit tests
./gradlew recordRoborazziDebug       # record screenshot goldens
./gradlew verifyRoborazziDebug       # compare against goldens
```

Unit tests cover file types and format detection, formatters, file operations, archives, document parsers, Safe folder encryption and PIN policy, and the Nearby transfer protocol. Screenshot tests render key screens at the design's 375×812 size in light and dark themes.

---

## Localization

Strings live in `values/` with translations in `values-hi`, `values-es`, `values-fr` and `values-de`. The app follows the system language and appears under **Settings → App languages** on Android 13+. Translations were written by hand; a native-speaker review is recommended before release.

---

Detailed development history, design decisions and known limitations are kept in [`docs/DEVELOPMENT_NOTES.md`](docs/DEVELOPMENT_NOTES.md).
