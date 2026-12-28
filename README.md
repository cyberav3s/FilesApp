# Files

**An open-source, all-in-one file manager for Android, built with Kotlin and Jetpack Compose.**

Browse, open, clean up, protect and share what's on your phone without switching apps. Files opens more than a hundred formats in-app, works offline, and encrypts the files you put in its Safe folder. It has no ads and no analytics.

[![Build & Release](https://github.com/cyberav3s/FilesApp/actions/workflows/main.yaml/badge.svg)](https://github.com/cyberav3s/FilesApp/actions/workflows/main.yaml)
![Android 8.0+](https://img.shields.io/badge/Android-8.0%2B-3DDC84?logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-2.2-7F52FF?logo=kotlin&logoColor=white)
![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?logo=jetpackcompose&logoColor=white)
[![License: GPL v3](https://img.shields.io/badge/License-GPLv3-blue.svg)](LICENSE)

## Contents

- [Features](#features)
- [Supported formats](#supported-formats)
- [Getting started](#getting-started)
- [Architecture](#architecture)
- [Tech stack](#tech-stack)
- [Testing](#testing)
- [Contributing](#contributing)
- [Translations](#translations)
- [Security](#security)
- [License](#license)

## Features

### Browse and organize
- **Home screen** with colour-coded categories (Images, Videos, Audio, Documents, Apps, Archives, APK files, Code, Contacts), storage locations, Starred, Safe folder and Recents.
- **File lists** with thumbnails for photos, videos, album art, APK icons and PDF pages. List or grid view is remembered per folder.
- **Images by folder**, with cover images and counts.
- **File operations**: multi-select, copy and move with a paste bar, rename, new folder, compress, details, star, share and "Open with".
- **Trash** with undo, restore and a retention period of 7 to 60 days.
- **Search** with filters and recent searches.
- **All storage**: internal, SD card, USB drives, and `Android/obb` and `Android/data` where Android allows it.

### View files in-app
- **Images**: pinch and double-tap zoom, filmstrip, EXIF details, slideshow and set as wallpaper. Supports HEIC/AVIF, TIFF, PSD and camera RAW.
- **Image editor**: crop, rotate, flip, adjustments and filters, saved non-destructively.
- **Video**: brightness, volume and seek gestures, frame preview, subtitles, audio tracks, speed control, Picture-in-Picture and resume. FFmpeg handles AC3, E-AC3, DTS and other audio fallbacks.
- **Music**: background playback, lock-screen controls, queue, shuffle and repeat, sleep timer, equalizer, bass boost and synced `.lrc` lyrics.
- **Documents**: PDF (search, text selection, night mode, password unlock, print), Office, OpenDocument, RTF, EPUB, Markdown, HTML, CSV/TSV, SQLite, fonts and Pages/Numbers/Keynote previews.
- **Code**: highlighting for 30+ languages, find, go to line, JSON tree view and an encoding picker.
- **SVG**: zoom, animation playback, custom backgrounds, PNG/JPG/WebP export and safe handling of scripts.
- **Contacts**: open `.vcf` files, import, export and share as a QR code.

### Archives
- Browse without extracting, then extract all or selected items. Handles passwords, conflicts, damaged files and missing split parts.
- Create ZIP (Deflate or Store, ZipCrypto or AES-256, split volumes), 7z (LZMA2, solid, encrypted names), TAR (GZ, BZ2 or XZ), and single-file GZ, BZ2 or XZ.

### Storage cleanup
- Storage breakdown by type and a low-space warning.
- **Clean up** finds junk, duplicates, large files and unused installers. You review the list before anything is deleted.

### Privacy and security
- **Safe folder** encrypts files and folder names with AES-256-GCM. Your PIN (PBKDF2) and the Android Keystore protect the key. It also offers fingerprint unlock, attempt lockout, auto-lock and screenshot blocking.
- Network connections go to the servers and accounts you add. Nearby Share works phone to phone without internet.

### Share and connect
- **Nearby Share**: find phones on a radar, pair with a code and send files in the background.
- **Network storage**: SFTP, FTP/FTPS and WebDAV (Nextcloud, ownCloud, NAS), with credentials sealed in the Android Keystore.
- **Google Drive**: browse, open, download, upload, rename and delete.

### More
- **Document scanner** with edge detection, perspective correction and filters. Saves to PDF, JPG or PNG.
- **App manager** to open, uninstall, save or install APKs, with a permission summary before install.
- Light, dark and system themes, Reduce motion support and capped text scaling.
- English, Hindi, Spanish, French and German.

## Supported formats

| Category | Formats |
|---|---|
| Images | JPG, PNG, GIF, WebP, BMP, ICO, HEIC/HEIF, AVIF, TIFF, PSD, SVG, RAW (DNG, CR2, CR3, NEF, NRW, ARW, SRW, ORF, RW2, RAF, PEF and more) |
| Video | MP4, MKV, WebM, MOV, 3GP, AVI, FLV, TS/M2TS, MPEG, VOB |
| Audio | MP3, M4A/AAC, FLAC, WAV, OGG/Opus, AMR, AC3/E-AC3, MKA |
| Documents | PDF, DOCX, XLSX, PPTX, ODT/ODS/ODP, RTF, TXT, Markdown, CSV/TSV, EPUB, HTML, Pages/Numbers/Keynote (preview), TTF/OTF, SQLite |
| Archives | ZIP, 7z, RAR (4 and 5), TAR, TAR.GZ/BZ2/XZ/ZST/LZ4, GZ, BZ2, XZ, ZST, LZ4, LZMA, LZ, Z, ISO, CAB, ARJ, WIM, DEB, RPM, CPIO, XAR, DMG, VHD |
| Code and text | Kotlin, Java, Python, JS/TS, Dart, C/C++, C#, Go, Rust, Swift, PHP, Ruby, HTML/CSS, JSON, XML, YAML, TOML, SQL, shell and more |
| Other | APK/XAPK/APKS, vCard |

Files with a missing or misleading extension are identified by their content.

## Getting started

### Requirements
- Android Studio (latest stable)
- JDK 17 or newer (CI uses JDK 21)
- Android SDK 36
- A device or emulator running Android 8.0 (API 26) or later

### Build and run
```bash
git clone https://github.com/cyberav3s/FilesApp.git
cd FilesApp
./gradlew :app:installDebug
```
You can also open the project in Android Studio and run the `app` configuration. Grant **All files access** during onboarding.

You don't need a keystore or any API keys for a debug build. It installs as `com.cyberav3s.files.debug`, next to any release build.

### Google Drive (optional)
To use Drive in your own build, create your own OAuth clients:

1. In Google Cloud Console, create a project and enable the **Google Drive API**.
2. Configure the **OAuth consent screen**, add the scope `https://www.googleapis.com/auth/drive`, and add your accounts as test users.
3. Create an **Android** OAuth client for `com.cyberav3s.files.debug` (and `com.cyberav3s.files` for release) with your signing key's SHA-1 (`./gradlew signingReport`).
4. Create a **Web application** client and put its ID in `~/.gradle/gradle.properties`:
   ```properties
   googleWebClientId=1234-abc.apps.googleusercontent.com
   ```

Full Drive access is a restricted scope. Publishing a build that uses it requires Google's OAuth verification and a security assessment.

## Architecture

The project follows the modular architecture of [Now in Android](https://github.com/android/nowinandroid). Shared logic lives in `core` modules. Each screen is a `feature` module with a public `api` (routes) and a private `impl`.

```
app/                      Application, MainActivity, navigation host
build-logic/convention/   Gradle convention plugins
core/
  model/                  File types, format detection, domain models (pure Kotlin)
  common/                 Coroutine dispatchers
  designsystem/           Theme, typography, icons, components
  ui/                     File rows and grids, thumbnails, formatters, file opener
  data/                   Repositories, file operations, restricted-storage access
  database/               Room database and DAOs
  datastore/              User preferences
  archive/                List, extract and create archives
  docs/                   Document, code and data parsers
  media/                  Playback service and controller, PiP bridge
  security/               Safe folder encryption and keys
  network/                SFTP, FTP/FTPS and WebDAV clients
  cloud/                  Google sign-in and Drive client
feature/<name>/api|impl   home, browser, search, settings, storage, trash, clean, music, video, image,
                          docs, code, svg, archive, safe, nearby, network, cloud, contacts, scanner, apk, onboarding
```

Design decisions and known limitations are in [`docs/DEVELOPMENT_NOTES.md`](docs/DEVELOPMENT_NOTES.md).

## Tech stack

| Area | Libraries |
|---|---|
| Language and UI | Kotlin 2.2, Jetpack Compose (Material 3), Navigation Compose, Haze |
| Architecture | Multi-module MVVM, Coroutines and Flow, Hilt |
| Storage | Room, DataStore |
| Media | Media3 ExoPlayer and MediaSession, Jellyfin FFmpeg decoder, Coil 3 |
| Documents | PdfRenderer, PDFBox-Android, AndroidSVG |
| Archives | Apache Commons Compress, XZ for Java, zstd-jni, Zip4j, Junrar, 7-Zip-JBinding |
| Camera and scanning | CameraX, OpenCV, ZXing |
| Networking | sshj, Apache Commons Net, OkHttp |
| Platform | Nearby Connections, Credential Manager, Google Identity, Android Keystore, BiometricPrompt |
| Testing | JUnit, Robolectric, Roborazzi, Turbine |

## Testing

```bash
./gradlew testDebugUnitTest          # unit tests
./gradlew recordRoborazziDebug       # record screenshot goldens
./gradlew verifyRoborazziDebug       # compare against goldens
```

## Contributing

Bug reports, fixes, features and translations are welcome.

1. Search [existing issues](https://github.com/cyberav3s/FilesApp/issues) first. For a large change, open an issue before writing code so we can agree on the approach.
2. Fork the repository and create a branch from `dev`.
3. Keep each pull request to one change. Add tests for new logic, and screenshots for UI changes.
4. Run `./gradlew testDebugUnitTest verifyRoborazziDebug`.
5. Open a pull request against `dev`.

In bug reports, include your Android version, device, app version and steps to reproduce. Remove personal file names and server details from logs and screenshots.

By contributing, you agree that your contribution is licensed under the project's license.

## Translations

Strings are in `values/`, with translations in `values-hi`, `values-es`, `values-fr` and `values-de`. The current translations were written by hand and haven't had a native-speaker review, so corrections are especially helpful.

## Security

Please don't report vulnerabilities in public issues. Use **Report a vulnerability** under the repository's [Security tab](https://github.com/cyberav3s/FilesApp/security).

## License

Files is licensed under the [GNU General Public License v3.0](LICENSE). Third-party libraries keep their own licenses.
