# Files — Android (Jetpack Compose)

Built from the *Files App* Figma file using the `android-development` skill (NowInAndroid-style
modularisation). MaterialFiles (GPL-3.0) was used **only as a behavioural reference**; no code was copied.

## Run
1. Open in a recent Android Studio and sync. **Versions in `gradle/libs.versions.toml` were chosen offline** –
   accept Studio's suggested bumps (AGP / Kotlin / KSP / Compose BOM / Coil) if sync complains.
2. Run `app`; grant *All files access* during onboarding.
3. `./gradlew test` – unit tests (model, formatters, file ops, archives, parsers, **vault crypto + PIN policy**, Nearby protocol).
4. Screenshot tests (Roborazzi on Robolectric, 375×812 like the Figma frames):
   `./gradlew recordRoborazziDebug` once to create goldens in `*/src/test/screenshots`, then `verifyRoborazziDebug` in CI.
5. Release: put `storeFile/storePassword/keyAlias/keyPassword` in a git-ignored `keystore.properties` (or `FILES_KEYSTORE_*`
   env vars) and run `./gradlew :app:bundleRelease -PversionCode=<n> -PversionName=<x.y.z>`.

## Architecture
```
app/                       MainActivity, NavHost, nav pill, OperationHost (global progress dialog), manifest
build-logic/convention/    files.android.{application,library,library.compose,feature,screenshot}, files.hilt, files.jvm.library
core/model                 pure Kotlin: FileItem, FileTypes, FileOperation(State), Trash/Clean/Storage models, UserData
core/common                dispatchers (Hilt)
core/designsystem          Figma tokens (dark + derived light), Inter, 135 exact icon vectors, components
core/ui                    FileRow, FileGridItem, thumbnails (Coil), formatters, FileOpener/share, system-settings intents
core/database              Room v7: starred, recent searches, trash, video progress, bookmarks, safe_items (tree), folder_prefs, network_servers (MIGRATION_1_2 … 6_7)
core/datastore             Preferences DataStore: onboarding, theme, sort, view, hidden, retention, notifications
core/docs                  Pure parsers: syntax highlighter, JSON, Markdown, CSV, DOCX/XLSX/PPTX, EPUB, text decoding
core/archive               ZIP(AES)/7z/RAR/TAR*/GZ/BZ2/XZ/ISO engine: list, extract, create, split (pure JVM)
core/media                 Media3: shared music ExoPlayer, PlaybackService (MediaSession), MusicController, AudioEffects (EQ/bass), LRC parser, PiP bridge
core/security              Safe folder: AES-256-GCM streaming format, PBKDF2 PIN KDF, Android Keystore wrapping, VaultManager, VaultRepository, auto-lock
core/network               SFTP (sshj) · FTP/FTPS (commons-net) · WebDAV (OkHttp): RemoteFileSystem, RemoteSessions, RemoteTransfers, Keystore-sealed server secrets
core/cloud                 Google sign-in (Credential Manager) + Drive scope (AuthorizationClient), Drive v3 REST client (OkHttp), DriveRepository
core/data                  File/Media/Storage/Trash/FileOperations/StorageAnalysis/VideoProgress repositories,
                           FileOperationEngine + FileOperationManager + foreground FileOperationService
feature/<x>/api|impl       onboarding · home · browser (+picker) · search · settings · storage · trash · clean · music · video · image · docs · code · archive · safe · nearby · network · cloud
```

## Done
**Phase 1** – onboarding, home, browser, search, settings, light/dark theme.
**Phase 2** –
- *Icons*: all 135 icons converted from the exact Iconify sets named in Figma (`FilesIcons`).
- *File operations (Figma F1–F16)*: breadcrumb, sort & view sheet (list/grid, folders-first), multi-select + action bar,
  options sheet, rename / new folder (live conflict check) / compress / delete dialogs, details sheet,
  destination picker, share, open-with, star.
- *Copy / Move / Compress* run in `FileOperationEngine` with byte progress, cancel, cleanup of partial output,
  auto-rename conflicts, global progress dialog + "Run in background" + foreground-service notification.
- *Trash*: reversible delete, restore, delete forever, retention purge on launch (7/14/30/60 days).
- *Storage*: usage breakdown + Other storage (SD/USB). *Clean tab*: junk, duplicates, large files, installers + review screens.
- *Settings*: appearance, hidden files, default sort, trash retention, notifications, permission status, about.

**Phase 3** –
- *Music*: background playback via a Media3 `MediaSessionService` (notification, lock-screen controller, headset/Bluetooth keys),
  folder-only queue with drag-to-reorder, shuffle/repeat, speed, sleep timer (incl. end of track), 5-band equalizer + bass boost,
  synced `.lrc` lyrics, embedded cover art, mini-player, Home "Now Playing" entry.
- *Video*: ExoPlayer, folder queue, resume prompt, brightness/volume/seek gestures with frame preview, double-tap ±10 s, lock,
  speed, embedded + sidecar + external subtitles, audio-track picker, aspect modes, portrait/landscape, Picture-in-Picture
  (with prev/play/next actions), error state.
- *Image*: pager over the folder, pinch/double-tap zoom, filmstrip, EXIF details, slideshow, wallpaper (home/lock/both),
  delete → Trash, editor (crop with aspect lock, rotate, flip, brightness/contrast/saturation, filters) saved non-destructively.
- Every file open is routed centrally (images/videos/audio in-app, everything else via the system chooser).

**Phase 4** –
- *Code viewer*: syntax highlighting for ~20 languages (Python, Dart, JS/TS, HTML/XML, CSS with colour swatches, JSON, Java, Kotlin, Go, C/C++, C#, Rust, Swift, PHP, Ruby, shell, SQL, YAML, TOML, Lua), line-number gutter, indent guides, word wrap,
  find with match navigation, go-to-line, status bar (Ln/Col/encoding), JSON **tree** view with expand/collapse/copy path and an invalid-JSON banner with the failing line highlighted, "load next 5,000 lines" for large files, binary-file state, three themes + font size.
- *Docs*: PDF (zoom, night mode, thumbnails, go-to-page, search, password unlock on every Android version, print), DOCX (headings, bold/italic, bullets, tables), XLSX (sheet tabs, grid), PPTX (slides + speaker notes), TXT, Markdown (rendered/source), CSV (table),
  EPUB (themed WebView, contents, bookmarks) and HTML (rendered/source); reader display settings; bookmarks; unsupported-format state.
- *Archives*: browse inside ZIP/7z/RAR/TAR/TGZ/TBZ2/TXZ/GZ/BZ2/XZ/ISO without extracting; password prompt (wrong-password retry), corrupt state, selection → Extract/Share/Info, extract options with destination chooser, low-storage dialog,
  cancellable progress, **File conflict** dialog (Skip/Replace/Keep both/Apply to all), completion snackbar with "Open"; Compress sheet with formats (ZIP, 7z, TAR, GZ, BZ2, XZ), level, ZIP AES-256 password and split volumes.

**Phase 5** –
- *Safe folder (Figma S1–S5)*: create / confirm a 4-digit PIN, enter PIN, wrong PIN with attempts left, timed lockout, contents with banner,
  empty state, add from the system picker or any file's "Add to Safe folder", open in the in-app viewers, move out (back to the
  original folder), delete permanently, change PIN, lock now, reset ("Forgot PIN?").
  **Fingerprint unlock**: offered right after the PIN is created and toggled from ⋮; the keypad's blank bottom-left key becomes
  a fingerprint key and the prompt opens automatically. It's a second, independent copy of the vault key sealed by a Keystore
  key that needs a *strong* biometric for every use (BiometricPrompt CryptoObject) and is destroyed if a new fingerprint is
  enrolled – then the app says so and falls back to the PIN. Works during a PIN lockout (biometrics have their own system limit);
  a fingerprint unlock resets the wrong-PIN counter. Changing the PIN keeps fingerprint unlock working.
  **Encryption**: a random 256-bit key encrypts every file (chunked AES-256-GCM "FSV1" format, tamper/truncation-proof) and every
  file name/path in the index. That key is sealed with a PBKDF2 key from the PIN *and* with a non-exportable Android Keystore key
  (StrongBox when available), so the PIN can only be guessed on the phone, 5 tries per lockout (30 s, doubling to 1 h).
  Files live in app-private no-backup storage; originals are deleted and removed from MediaStore only after the encrypted copy is
  fsync'd and size-verified. Locks when you leave the Safe folder or 30 s after Files goes to the background; while unlocked,
  screenshots / Recents thumbnails are blocked (`FLAG_SECURE`) and decrypted view copies are wiped on lock and at start-up.
- *Share tab (Figma T1/T2)*: phone-to-phone transfer over Nearby Connections (Bluetooth discovery, Wi-Fi Direct for data, no internet):
  radar with nearby devices, Send (pick files, or "Send nearby" from any file) / Receive (visible as the device name), matching
  4-digit code + accept/decline, per-file progress, cancel, received files saved to `Download/Nearby`, "Use Android Quick Share"
  fallback for phones without Files. Transfers keep running in the background through a `connectedDevice` foreground service
  (progress notification with Cancel, partial wake lock, "Transfer complete" notification if you're elsewhere). Incoming names are sanitised (no `../`), manifests are bounded, unannounced payloads are refused.
- *Offline / not-ready states*: Play services missing, no Bluetooth, permissions needed (or permanently denied → app settings),
  Bluetooth off, location off (Android ≤ 12), Wi-Fi off warning; re-checked whenever the screen resumes.
- *Release hardening*: release signing from `keystore.properties`/env, R8 rules (log stripping, serialization, optional codecs),
  lint gate with baseline, `dataExtractionRules` excluding everything (Android 12+ device transfer ignores `allowBackup`),
  cleartext disabled via network security config, debug-only StrictMode, CI-overridable version code/name, predictive back.
- *Screenshot tests*: design-system components (dark + light), Safe S1–S5 (+ lockout, selection), Share T1 (idle, discovering,
  receiving, incoming request, light), offline states and T2 (sending, received).

**Phase 6 (previously skipped features)** –
- *Paste bar (Figma F9)*: the selection bar's Copy / Move now put items on an in-app clipboard; browse anywhere and tap
  **Paste here** in the floating bar (disabled for a folder into itself, or a move into the same folder). "Copy to… / Move to…"
  in the options sheet keep the destination picker (F8).
- *Per-folder sort & view*: sort / list-grid chosen inside a folder sticks to that folder (Room `folder_prefs`); folders without
  a choice follow Settings → Default sort. The sheet offers "Use default sort & view for this folder" once a folder has its own.
- *Folders in the Safe folder*: "Add to Safe folder" now works on folders – hidden recursively with structure kept (symlinks
  skipped), browsable inside the vault with a breadcrumb, "Add files" adds into the open folder, Move out recreates the whole
  tree, Delete removes the subtree. Folder names are encrypted like file names.
- *PDF text*: search matches are highlighted on the page (current match emphasised), and text is selectable – long-press a
  word, drag to extend, then Copy / Select page / Done. Uses PDFBox's positioned text layer over the PdfRenderer bitmap.
- *RAR5*: RAR 5 archives (detected by signature) are listed / extracted via native 7-Zip (7-Zip-JBinding-4Android from JitPack);
  RAR 4 stays on junrar. Passwords and encrypted headers are supported.

**Phase 7 (network storage)** –
- *Other storage (Figma F16)* restyled to the Figma cards; saved servers appear as cards, plus "Network · Add a server".
- *Servers*: SFTP (password or OpenSSH/PEM private key + passphrase), FTP (incl. anonymous), FTPS (explicit TLS, encrypted
  data channel), WebDAV over HTTP or HTTPS (Nextcloud / ownCloud / NAS). Form with protocol chips, default ports, start folder,
  "Test connection", edit and remove. Passwords / keys are sealed with their own Android Keystore key and never stored in clear.
- *Security*: SSH host keys are trust-on-first-use with an OpenSSH-style SHA256 fingerprint dialog; a changed key blocks the
  connection with a warning. TLS validates against system CAs with host-name checks (no user CAs, no "trust all"). Plain FTP /
  HTTP show an "unencrypted" warning. WebDAV never follows redirects with credentials; its XML parser has DOCTYPEs disabled
  (no XXE); remote file names are sanitised before anything is written on the phone.
- *Remote browser*: list with breadcrumb, open any file in the in-app viewers (private cached copy), download files / folders to
  `Download/<server>`, upload from the system picker, paste local items copied / moved with the F9 paste bar (move deletes the
  originals only after they uploaded), new folder, rename, delete (folders recursively), progress with cancel.
- *Offline / errors*: "You're offline" state that retries by itself when a network returns; separate messages and actions for
  wrong password, unreachable host, timeout, untrusted certificate, missing folder, permission denied. One pooled connection per
  server, re-opened once if it dropped, closed after 3 idle minutes.

**Phase 8 (Google Drive)** –
- *Entry points*: the Home avatar now shows the connected account's photo / initial and still opens Settings, where a new
  **Google Drive** row (e-mail or "Not connected") opens Drive; Other storage also has a Google Drive card.
- *Connect*: "Sign in with Google" via Credential Manager, then the Drive scope via Google Identity Services'
  AuthorizationClient (system consent screen). The app stores only e-mail / name / photo URL – access tokens stay in Play
  services and are refreshed silently; an expired token is dropped and retried once. Disconnect revokes the grant at Google,
  clears Credential Manager state and the cached copies.
- *Browse*: account card with storage quota, My Drive and Shared with me (shared items are read-only here), folders, open
  in the in-app viewers (Google Docs / Sheets / Slides export to DOCX / XLSX / PPTX, Drawings to PDF; Forms etc. explain
  they only open in Drive), download files / folders to `Download/Google Drive`, upload from the picker (resumable uploads),
  paste local items with the F9 paste bar (move deletes originals only after upload), new folder, rename, delete → Drive trash.
- *States*: connect hero, "not configured" (no client ID yet), offline, errors for full storage / no permission / missing
  file / rate limiting / access removed, and a consent re-prompt if Google asks again.

**Phase 9 (Figma "Flow · SVG", "Flow · Contacts", "Flow · More")** –
- *SVG viewer (V1–V10)*: opens `.svg` / `.svgz`. Preview | Code tabs, transparent (checkerboard) / dark / light / custom
  backgrounds, pinch zoom with a % badge, details sheet (size, dimensions + viewBox, shapes / gradients, scripts, location),
  export to PNG / JPG / WebP at 512 / 1024 / 2048 / custom px with "keep transparent", set as home / lock wallpaper, share.
  SMIL and CSS animations play with pause, scrubber and 1× / 1.5× / 2× / 0.5×. Files with scripts show the V8 warning and are
  always rendered with scripts, event handlers, `foreignObject` and external loads removed. Broken files show V9 with "View
  source". SVG thumbnails in grids (V10) and an SVG search filter.
- *Contacts (K1–K11)*: `.vcf` files (vCard 2.1 / 3.0 / 4.0 – folding, quoted-printable, photos, Apple labels) open in a
  contact list with search, detail page (call / message / e-mail / share / QR, fields), multi-select (import / share / remove
  from file), import sheet (Phone or a Google account already on the phone; Skip / Merge / Keep both for duplicates), progress
  with cancel, result summary, permission page with "Only view the file", QR card (save PNG / share .vcf), damaged-file page
  ("Show readable contacts" / "View as text"), duplicate dialog when adding one contact. Export phone contacts to a new `.vcf`
  (K8) from a vCard's ⋮ menu, in 3.0 / 4.0 / 2.1. Home and Search gain Code / Contacts entries (H1 / H2).
- *Document scanner (D1–D3)*: Home top bar → scan icon. CameraX preview with live page outline (OpenCV), auto-capture when the
  page is steady (or manual), flash, pick a photo instead. Drag the four corners, rotate, toggle detected edges / whole photo,
  brightness / contrast, filters Original / Auto (shadow removal) / B&W / Grayscale. Save as multi-page PDF, JPG or PNG to
  `Documents/Scans` or any folder, "Add another page".
- *Settings (G1–G3, N1, N2)*: Settings now has sub-pages. Appearance (theme, default view, show file extensions, show
  thumbnails, reduce motion – no screen transitions or zoom animations), Notifications (playback controls, file-operation
  progress, low-storage warnings – checked on start and after copies / extracts, at most daily under 10 % free), Storage &
  about (all-files access, Trash retention, Empty Trash with its size, clear thumbnail / cloud cache with its size, version,
  open-source licences). Cloud storage page with the Google Drive card and quota. The add-server form follows N1: FTP / SFTP /
  WebDAV chips, display name first, Anonymous login for FTP, one "Test & save" button ("Save anyway" after a failed test).
- *Now Playing landscape (P1)*: art on the left, controls on the right when the phone is turned.

**Phase 10 (Figma "Flow · Edge Cases" E1–E36)** –
- *File operations*: compress progress with size / format / level and percent (E1) and "Open" snackbar (E2); every copy,
  move, compress and extract is checked before writing – archive name taken (Keep both / Replace, E3), read-only
  destination (E5), not enough space with "Change folder" / "Free up space" (E6), pasting a copy into its own folder
  ("Create copy", E7). Name clashes ask per item with both dates and sizes, Keep both / Skip / Replace and "Apply to
  remaining N conflicts" (E4). Moving to Trash shows an Undo snackbar (E26).
- *Empty / missing*: Starred and Recents empty states (E10, E11); a Recents / Starred file that no longer exists offers
  Keep / Remove (E25).
- *Clean*: scanning ring with percent and items counted (E12), "You're all clean" (E13), junk reviewed in groups –
  thumbnails, temporary files, empty folders, old logs (E14), "Freed X" page with free space and "Review duplicates" (E16).
- *Safe folder*: confirmation before moving files in (E19). E17 keeps the existing reset flow (no PIN recovery, as agreed).
- *APK files (E21–E23)*: details page (icon, name, package, version, size, grouped permissions, unknown-source warning),
  "Allow installs from Files?" when Android's unknown-sources switch is off, installation through PackageInstaller with
  progress, "App installed" / "App not installed" with the specific reason and Try again.
- *Unknown file types (E24)*: Files text viewer / other apps / share, "Just once" or "Always" per extension.
- *Share (E28–E30)*: "Transfer interrupted" with "Retry remaining files", a checklist of Wi‑Fi / Bluetooth / Nearby
  devices / Location with switches, and "No devices found" after 20 s of scanning with Try again.
- *Viewers*: broken audio track dialog that skips to the next track after 5 s (E31), "Buffering… 1080p H.265" (E32),
  "Can't display this image" with Open with / Details (E33), PDF password attempts countdown (E34), empty vCard page (E35),
  text encoding picker with detected encoding, 8 encodings and "View as text anyway" for files that look binary (E36).

**Phase 11 (Figma "Flow · Archive Types")** –
- *AT0 / AT1*: an "Archive formats" page (browse / extract / create / password per format) from any archive's ⋮ menu, and a
  format badge on every archive in file lists (ZIP, 7z, RAR, TAR, TAR.GZ, GZ, BZ2, XZ, ISO).
- *Browse headers*: item count, size and "saved N %", format badges read from the file (Deflate / Store, AES‑256 /
  ZipCrypto, Zip64, split parts, LZMA2 / LZMA / BZip2, RAR4 / RAR5, solid, recovery record, POSIX / GNU TAR and its
  compression layer, ISO 9660 / UDF / bootable), "Read-only view" or "Extract only", Extract all.
- *Create options*: ZIP – Deflate or Store, None / ZipCrypto / AES‑256 with the trade-off explained; 7z – LZMA2 / LZMA / BZip2,
  solid archives, AES‑256 password and encrypted file names (through native 7-Zip); TAR – none / GZ / BZ2 / XZ layer,
  preserve permissions & owners, follow or keep symlinks; single files to GZ (level 1–9), BZ2 (block size with a time
  estimate) and XZ (preset 0–9, memory needed, extreme mode, warning + "Use preset 6" when a preset won't fit), each with
  "Keep original file". RAR is shown but explains why it can't be created and offers ZIP.
- *Single compressed files (GZ-1, BZ2-1, XZ)*: name inside, uncompressed size (GZ trailer / XZ index; BZ2 measured on
  tap), modified date, block size, CRC check, "Preview first 200 lines", Extract next to the file.
- *Damaged and partial sets*: split ZIP with a part missing and RAR volumes whose next part isn't there list Found / Not
  found and let you pick the missing file (it's copied next to the others); RAR sets and damaged RAR / ZIP files offer
  "Extract what's available". Unsafe paths (`../`, absolute) are skipped and reported afterwards with the list (TAR-3).
- *ISO (ISO-1–3)*: volume label header, image details (label, file systems, El Torito boot, creation date, publisher, size)
  and an extract sheet that says whether there's enough space before you start; long extractions show time left (BZ2-3).

### Google Drive setup (needed before sign-in works)
1. Google Cloud Console → new project → **APIs & Services → Enable APIs** → *Google Drive API*.
2. **OAuth consent screen**: app name, support e-mail, add the scope `https://www.googleapis.com/auth/drive`; while the app is
   in *Testing*, add your Google accounts as test users.
3. **Credentials → Create OAuth client ID → Android** for `com.filesapp.app` (and `com.filesapp.app.debug`) with the SHA-1 of each
   signing key (`./gradlew signingReport` for debug; the Play App Signing key from Play Console for release).
4. **Credentials → Create OAuth client ID → Web application** – copy its client ID into `gradle.properties` (or
   `~/.gradle/gradle.properties` / CI `-P`): `googleWebClientId=1234-abc.apps.googleusercontent.com`.
5. Before a public release: full `drive` access is a *restricted* scope, so Google requires OAuth app verification including an
   annual third-party security assessment. (Narrower scopes like `drive.file` don't work for a file manager that browses
   everything.)

## Assumptions & deviations — please confirm
- **Light theme is derived** (Figma is dark-only). Usage-bar legend colours are ours (Figma exports them as images).
- Icons: Figma's `icon/*` descriptions say "Iconify ic:round — …"; mapped to the matching `ic:round-*` glyphs
  (bounding boxes agree). Home glyphs use the exact sets named there. Visually verify a few.
- Navigation Compose (not Navigation 3). Selection-bar Copy/Move use the paste bar (F9); options-sheet Copy to…/Move to… use the picker (F8).
- Sort/view changed inside a folder applies to that folder only; in Images/Recents/Starred lists it changes the default.
- Conflicts on copy/move auto-rename to `name (1)`; no overwrite dialog exists in Figma.
- Clean: "Unused installers" lists *all* installer files; duplicates keep the oldest copy; clean deletes **permanently**.
- Trash entry point: Phone storage → ⋮ → Trash (Figma shows no entry point). "Phone storage" on Home opens the
  breakdown; Browse all files is in its ⋮ menu.
- "Apps" category = installers, "Android" = `/Android` folder (Android 11+ blocks `Android/data` even with all-files access).
- Phase 3: edits are saved at up to 2048 px as `<name>_edited.jpg`; the Figma "player morph" is a slide-up transition;
  embedded lyrics (ID3 USLT) aren't read – only `.lrc` files; EQ settings persist in SharedPreferences, not DataStore;
  video gesture mapping (left = brightness, right = volume) follows common convention since Figma doesn't label sides.
- Phase 4 limits: DOCX is a *reflow* reader (page numbers are estimates);
  printing uses the system print dialog instead of Figma's custom sheet; legacy .doc/.xls/.ppt/.rtf/.odt show the "can't preview" state; 7z/TAR encryption isn't supported when creating
  (password is ZIP-only); "Split volumes" writes raw `.001/.002` parts (7-Zip opens them; other tools need concatenation); empty folders aren't stored in new ZIPs.
- "Code" is added as an 8th category tile on Home (Figma shows no entry point for the Code list).
- Extraction keeps full relative paths for "Extract selected"; unsafe `../` entries are skipped.
- Phase 5: the Figma "Safe & Tabs" page was read from its frame structure (text + geometry); exact colours of the PIN keys, banner
  copy and Share buttons follow the design system rather than a pixel export – please eyeball against Figma.
  Safe-folder deviations: ⋮ stays visible on the empty state (so Change PIN / Reset are reachable); "Add files" opens the system
  picker; folders can't be hidden (files only); the vault can't be recovered without the PIN (by design). The fingerprint key
  and offer dialog aren't in Figma – they use the existing key style and the Figma `icon/fingerprint` glyph.
  Checked against Figma renders of S3 and T1: red title / grey "attempts left", blue radar rings, compact centred Send/Receive pills.
  Size, type and dates of hidden files are stored unencrypted for the list; deleted originals may survive in raw flash until reused.
- Share tab: Android's own Quick Share has no public API for an in-app radar, so the radar talks to other phones running Files
  (Nearby Connections, like Files by Google's original "Nearby Share"); the "Use Android Quick Share" button covers everyone else.
  Scanning stops when you leave the Share screen; only an active transfer keeps running in the background. Tab label stays
  "Nearby", screen title is "Share" as in Figma.
- Network storage rows omitted (per your decision). Figma onboarding copy mentioning "gameplay" was reworded.

- Phase 6: the JitPack dependency adds native 7-Zip libraries (~2–3 MB per ABI; ship an App Bundle so each phone gets one ABI).
  PDF selection works per page (not across pages) and ignores rotated pages' text; scanned PDFs have no text to select.
  The clipboard lives in memory only (cleared if Android kills the app).

- Phase 7: the server form and remote browser aren't in Figma (only the F16 row is); they reuse F1/F9 and the dialog / field
  styles. SMB was not requested and isn't included. Network transfers run while the remote screen is open (no background
  service yet). FTPS is explicit only (port 21, AUTH TLS); implicit FTPS (990) isn't offered. Self-signed HTTPS/FTPS servers
  are refused rather than offering a "trust this certificate" override. Release builds keep BouncyCastle whole (sshj needs it),
  which adds a few MB.

- Phase 8: the Drive screens aren't in Figma; they reuse the F16 cards, F1 rows, F9 paste bar and hero / dialog styles. The
  Settings row is added above the Figma T4 rows. Drive transfers run while the screen is open. Shared drives' files appear
  where Drive's API lists them; there's no separate "Shared drives" section yet. Only one Google account at a time.

- Phase 9: not built from "Flow · More" – R1–R3 (pattern unlock, 4–8 digit PINs; you chose to keep the 4-digit PIN), SMB in
  N1, Dropbox / OneDrive in N2, "Tips & updates" in G2 (there's nothing to deliver). G1's "Light (coming soon)" is a working
  Light option here. "Playback controls" off means music stops when Files leaves the screen, because Android won't keep
  background playback alive without its notification. The scanner adds OpenCV (~10 MB per ABI in an App Bundle) and CameraX.
  Contacts import writes directly to the phone's contacts (WRITE_CONTACTS, asked only when importing); Google accounts are
  the ones already holding contacts on the phone. Exported photos are the thumbnail-size photos Android keeps in contacts.
  vCard "Remove" rewrites the file in its original version.

- Phase 10: E30's "Connect with QR code" isn't built (Nearby Connections has no QR pairing). Wi‑Fi in the E29 checklist is
  shown as recommended rather than required, since transfers still work over Bluetooth. PDF password attempts reset when
  the file is reopened. E14's "App cache" row is left out – Android doesn't let apps clear other apps' caches. Empty
  top-level folders (Music, Alarms…) and camera / screenshot folders are never offered for cleaning. Installing APKs
  needs REQUEST_INSTALL_PACKAGES, which Play allows for file managers but reviews.

- Phase 11: RAR-4 "Repair" isn't possible (no open-source RAR repair) – damaged archives offer "Extract what's available"
  instead. 7z PPMd is shown disabled; solid / encrypted 7z always use LZMA2 (7-Zip's native writer). XZ "Use multiple
  cores" is left out (the Java XZ encoder is single-threaded). Old-style split RAR volumes and RAR5 sets are opened from
  their first part; RAR5 multi-volume sets aren't detected as incomplete. ISO UEFI boot isn't distinguished from BIOS.

## Next steps (suggested)
- Background service for long network / Drive transfers; more cloud providers behind the same avatar / Settings entry.
- Record the screenshot goldens on CI and wire `verifyRoborazziDebug` + `lintRelease` + `test` into the pipeline.
- Real application id, launcher icon pass and Play Console "All files access" declaration (justification is in the manifest).

## Figma audit round (all pages re-checked)

Every page was walked again (Screens, Components, Music, Video, Image, Archive, Docs, File Ops, Safe & Tabs, States & Onboarding, Code, SVG, Contacts, More, Prototype, Edge Cases, Archive Types). Gaps found and now built:

- **G6 Storage full** — Storage screen shows a warning banner and a red usage bar when free space is under 5% or 2 GB.
- **G7 Low-storage banner** — Home shows "Storage almost full · Tap to free up space" above the nav pill; tapping opens Clean, × dismisses it for the session.
- **Motion Spec (147:3948)** — new `core/designsystem/motion/FilesMotion` holds every duration/easing from the spec. Wired: nav pill slide + tint crossfade (250 ms), Home → Now Playing zoom (450 ms), artwork 295→260 shrink on pause and play/pause icon crossfade (250 ms), image double-tap zoom (350 ms), skeleton pulse (550 ms), progress fill (750 ms linear), Nearby radar (1.4 s loop), video controls fade 300/200 ms with 3 s auto-hide, wrong-PIN dot shake (±12 dp, 4×70 ms). **Reduce motion** (Settings → Display) swaps transitions for a 150 ms crossfade and freezes loops.

Still intentionally not built: E17 "Use device lock" PIN recovery, E30 QR scanning, R1–R3 roadmap frames, SMB/Dropbox/OneDrive, custom bottom-sheet timings (Material 3 `ModalBottomSheet` doesn't expose its animation specs), and the designer-only Edge Case Gallery.

## Phase 9 · Stabilize, improve, fix (24 review items)

| # | Change |
|---|---|
| 1 | Onboarding hero is centred in the space above the buttons (state screens use a compact hero; onboarding keeps the full size). |
| 2 | New **Notifications are off** step when POST_NOTIFICATIONS is denied: opens the app's notification settings, finishes automatically once allowed on return, or "Continue without". |
| 3 | Mini player shows on Home (and every screen except full-screen viewers); scrolling screens get extra bottom room via `LocalBottomOverlayPadding`. |
| 4 | Home "Now playing" button uses Figma `icon/album`, turning endlessly (4 s/turn; still under Reduce motion). |
| 5 | Opening an image from the **Images** category pages through every image (category order), not just its folder (`ImageViewerRoute.allImages`). |
| 6 | Font scale fixed at 1.0 (`LocalDensity` with `fontScale = 1f`); display size still applies. |
| 7 | Strings follow the system language: full **Hindi, Spanish, French, German** translations for all 25 string files (`values-hi/es/fr/de`), dates use localized formats, `generateLocaleConfig` lists them under Android 13+ "App languages". Also fixed resource-name collisions between modules (`error_title`, `info_path`, `op_compressing`, `password_body`) and a duplicated `arc_more`. |
| 8 | **Apps** tile → installed apps list → app details (E21 layout: Open, App info, Uninstall, Save APK, permissions). APK installer: E21 ⋮ menu (Share), clearer E22 flow (per-app "Install unknown apps" with fallbacks; message if still off), fallback to the system installer when a PackageInstaller session is rejected, result checked on return. Manifest: `REQUEST_DELETE_PACKAGES`, `<queries>` for launcher apps (no QUERY_ALL_PACKAGES). |
| 9 | Selected file rows: 2 dp gap between rows plus 10 dp vertical padding inside the selected surface. |
| 10 | **Crash fix**: the seek-preview read `player.currentMediaItem` on an IO thread (Media3 throws) – most visible when scrubbing in full screen. Now read on main; frames come from one reused, mutex-guarded `MediaMetadataRetriever`. Drag-seek ignores unknown durations. |
| 11 | Glass nav pill: 202×58 (64×48 targets), real backdrop blur via **Haze** (`hazeSource` on the NavHost), 50 % tint, gradient hairline, soft shadow, translucent active pill. |
| 12 | Unsupported audio in videos: Media3 FFmpeg audio extension (Jellyfin's Maven build) for AC3/E-AC3/DTS/TrueHD/MP2…, decoder fallback on; if nothing can decode the track, the video plays with a "… audio isn't supported · playing without sound" note. |
| 13 | SVG viewer parses markup with the WebView's XML parser (`DOMParser`) instead of pasting into HTML (prefixed/namespaced SVGs rendered blank); reloads when content changes. App-wide Coil loader registers `SvgDecoder` + `VideoFrameDecoder` explicitly. |
| 14 | File tiles match Figma: icon in the file-type colour (APK #16a34a, audio #ea580c, video #9333ea, archive #0d9488, doc #d97706, image #2563eb, code #0891b2…) over a tinted inner shadow (blur 9 / spread 6); Home recents use the same tile. |
| 15 | Home **Apps** = installed apps; **Android** = every APK file in storage (category titled "APK files"). |
| 16 | Home **Phone storage** opens the storage root folder. |
| 17 | Home Collection has a **Trash** tile. |
| 18 | Mini player per Figma: art tile, title/artist, pause/play + next, 2 dp brand progress line; swipe right to stop and dismiss. |
| 19 | Share tab: one ring that keeps expanding from "Me" and fading, on every state (faster while searching). |
| 20 | State screens use a compact hero (72 dp tile, 20 sp title). |
| 21–24 | Clean tab = **Phone storage** overview (usage + "Free up space"; checking ring instead of shimmer) → **Free up space** runs the E12 scan → cleanup cards → Review → delete; when nothing is left the review closes straight to **E13 "You're all clean"**. Every "Free up space" entry (Home banner, storage-full dialogs) goes there. |
| 22 | Cloud storage (N2): Google Drive / Dropbox / OneDrive cards with Open/Connect pills; Dropbox and OneDrive explain they aren't available yet. |
| 23 | Settings matches the prototype order, every row opens a page: Default sort (field + order), Trash retention (+ Empty Trash), Notifications (G2), Storage permission (status page), About Files (G3). |

Notes: not compiled here (no Maven access). New dependencies to sync: `dev.chrisbanes.haze:haze:1.6.0`, `org.jellyfin.media3:media3-ffmpeg-decoder:1.8.0+1` (keep its version in step with `media3`). Translations were written by hand; a native-speaker pass is recommended before release.
