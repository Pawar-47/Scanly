# Scanly

An offline-first document scanner and PDF workspace for Android 10 (API 29) and newer,
built with Kotlin and Jetpack Compose on a design system written for this app — not Material 3.

[![CI](https://github.com/Pawar-47/Scanly/actions/workflows/ci.yml/badge.svg)](https://github.com/Pawar-47/Scanly/actions/workflows/ci.yml)

## What it does today

- **Scan with Google's ML Kit scanner by default**: one tap on Scan opens its on-device document
  scanner — auto-crop, rotation, cleaning and its own review step — and the pages come back as an
  ordinary document. It needs Google Play services; a device that cannot run it lands on Scanly's
  own viewfinder instead of a dead screen, and the viewfinder stays one tap away in Tools.
- **Scan** with CameraX: live preview, page-edge detection that refuses walls, doors and floors
  instead of capturing them, **a bundled trained corner model** (DocAligner `lcnet100`, 2.3 MB,
   Apache-2.0, on-device TensorFlow Lite) arbitrated against the classical detector, corners refined
  onto the edges actually in the frame, automatic capture
  only at high confidence and only when the frame is sharp, lit and glare-free, automatic cropping
  of the captured still, manual shutter, torch, zoom, **tap to focus and meter at the point you
  touch**, the camera's own **low-light boost** switched on when the frames say the room is dim,
  camera switch, multi-page sessions, and a tap on a captured thumbnail to review the processed page
  in the editor.
- **Correct** captures in pure Kotlin: homography perspective correction with bilinear resampling,
  **curvature correction** for a page that bows towards the camera and **straightening** measured
  from the tilt of the text lines — all three in one resampling, so the page is never softened
  twice — plus enhancement presets (Auto, Magic colour, Grayscale, Black & white, Shadow-free,
  Brighten) and manual brightness/contrast/exposure/sharpness.
- **Edit** pages on screen: draggable crop corners over the untouched original, live filter
  preview through the same pipeline that saves, rotate, hold-to-compare, per-page undo/redo and an
  unsaved-changes guard.
- **Export PDF** with the platform PDF engine: A4, Letter or Fit-to-page with the sheet following
  the capture, three compression levels, the real file size reported, and the share sheet offered
  on success. **Import PDF** renders an existing PDF into pages on device, and reads the text the PDF
  already carries with PdfBox so the import is searchable without OCR.
- **Recognise text** on device: Latin, Devanagari, Chinese and Japanese through ML Kit, and
  **Arabic and Urdu** through an adopted Tesseract engine with its models bundled in the APK —
  nothing is uploaded. Text is stored per page, becomes searchable in the library, and can be
  copied or shared. Urdu and Arabic accuracy is not yet measured and no figure is claimed.
- **Organise** a local library: search across names, tags and recognised text, filter,
  sort, grid/list, multi-select with bulk favourite / move / duplicate / trash / **export**,
  folders, and duplicate-document detection by first-page bytes.
- **Export** what you need: PDF per document, a **searchable** PDF whose invisible text layer
  carries the recognised Latin text, JPEG or lossless PNG pages, one `.txt` of recognised text, or
  a single ZIP of the selection — all staged in the export cache, never in the document
  directory.
- **Tools** that do real work on device: import files, **Scanly's own viewfinder** for the pages
  Google's scanner gets wrong and for the device it will not run on, one PDF from many photos,
  **PDF page operations** (merge several files, keep, reorder,
  rotate or extract pages with a selection like `1-3,5`, split one file into a PDF per page), QR and
  barcode reading from a photo or from the camera, and duplicate detection with "keep the oldest,
  trash the rest".
- **Read** documents in a pager with pinch zoom; rename, favourite, share pages, delete
  single pages.
- **Sign** a page: draw a signature once, then place it as a parameter that moves, resizes,
  rotates, undoes and re-saves with the page. It is a visual mark, not a cryptographic signature,
  and the app says so.
- **Mark** a page: highlight, pen, text notes and redaction are parameters too, so they undo and
  re-stamp from the original capture. A redaction can be moved and resized, burns the pixels away,
  and is kept out of the searchable text layer and text exports; redaction of a PDF file is not
  built, and the app says so.
- **Read an invoice**: an Invoice capture mode, and number, date, total and currency extracted
  from recognised text — missing fields are shown as missing, never guessed.
- **Non-destructive by construction:** every page keeps its original capture; edits are
  stored as parameters (`PageEdits`) and re-applied on demand.
- **Lock it** with a PIN or the device's biometrics: the PIN is kept as a salted PBKDF2 hash
  sealed by an Android Keystore key, never in plaintext, and the lock screen is composed before
  any document title or thumbnail.
- **Private by default:** no network permission is used by any core feature, no analytics,
  backups are excluded, and documents live in app-private storage.

See [docs/MASTER_WORK_PLAN.md](docs/MASTER_WORK_PLAN.md) for the exact status of every
planned feature, including what is **not** built and why (PDF-file annotations and forms need a
PDF-file editor; redaction of a PDF's own text is not offered because PdfBox has no such API;
measurement, counting and maths recognition need calibration; benchmark figures need devices), and
what is only partial (Arabic and Urdu translations, Latin-only text layers).

## Install

The `CI` workflow publishes `Scanly.apk` (release, signed with the debug key unless signing
secrets are configured) and `Scanly-debug.apk` as artifacts on every successful run.
Download the artifact from the latest run on the Actions tab and sideload it.

## Build

```bash
./gradlew :app:assembleDebug     # debug APK
./gradlew :app:testDebugUnitTest # JVM unit tests
./gradlew :app:lintDebug         # Android lint
```

Requires JDK 17 and the Android SDK 36 platform. Versions are pinned in
`gradle/libs.versions.toml`.

## Try it on your device

Device testing is yours to do whenever you like, on whatever hardware you like — it is **not a gate** on
this work. Sideload `Scanly.apk` from the latest successful CI run and work through `docs/TESTING.md`: each
row is one scenario (paper size, orientation, lighting, shadow, glare, consecutive captures, camera
interruption) with a place to record what happened.

CI runs lint, the unit tests, the debug and release builds, the licence and secret checks and the
model-integrity gate. The instrumented tests are in the repository and run on demand against any attached
device:

```bash
./gradlew :app:connectedDebugAndroidTest
```

## Documentation

- [Architecture](docs/ARCHITECTURE.md)
- [Offline policy](docs/offline-policy.md)
- [Performance budget](docs/performance-budget.md)
- [Testing plan](docs/testing-plan.md)
- [Model card](docs/model-card.md) — the bundled model, its provenance, its contract and what is not measured
- [Research notes](docs/RESEARCH_NOTES.md) — what was looked up for the parts this app does not build
- [Feature matrix](docs/FEATURE_MATRIX.md)
- [Master work plan and progress checkpoints](docs/MASTER_WORK_PLAN.md)
- [Testing](docs/TESTING.md)
- [Privacy and security](docs/PRIVACY_AND_SECURITY.md)
- [Build and release](docs/BUILD_AND_RELEASE.md)
- [Open source inventory](docs/OPEN_SOURCE_RESOURCES.md)
- [Changelog](CHANGELOG.md)
- Status board: [implementation status](IMPLEMENTATION_STATUS.md), [TODO](TODO.md),
  [completion checklist](COMPLETION_CHECKLIST.md)

## Licence

Application source: proprietary, all rights reserved. Third-party components and their
licences are listed in [docs/OPEN_SOURCE_RESOURCES.md](docs/OPEN_SOURCE_RESOURCES.md).
