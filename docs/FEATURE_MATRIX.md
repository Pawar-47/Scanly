# Feature matrix

Statuses: **Verified** = implemented, tested in CI and exercised end to end • **Implemented**
= code complete, unit tests where the logic allows, needs device validation • **In progress**
• **Not started** • **Blocked**.

Reference products informed feature research only. No proprietary code, assets or trademarks
from CamScanner, iScanner or Adobe Scan are used.

## Scanning

| Capability | Reference | Status | Implementation | Notes / acceptance |
|---|---|---|---|---|
| Live camera preview | all three | Implemented | `feature/scanner/CameraSession.kt` | CameraX Preview bound to lifecycle |
| Auto page-edge detection | CamScanner, Adobe Scan | Implemented | `domain/imaging/DocumentDetector.kt` | Blur + Sobel + extreme-point quad; returns null instead of guessing. **Accuracy not yet benchmarked** — see below |
| Manual capture | all | Implemented | `ScannerScreen` shutter | Writes JPEG, processes immediately |
| Auto capture with 500 ms stability | CamScanner | Implemented | `ScannerViewModel.onFrame` | Stability tolerance 0.035 of frame, 1.5 s cooldown, requires the page to move before re-firing |
| Prevent repeated capture of the same page | CamScanner | Implemented | `ScannerViewModel` `lastCapturedQuad` | Same-scene suppression at 0.10 corner delta |
| Torch control | all | Implemented | `CameraSession.toggleTorch` | Hidden when the device has no flash |
| Camera switch | all | Implemented | `CameraSession.switchCamera` | Checks availability before rebinding |
| Zoom | all | Implemented | pinch → `setLinearZoom` | 0–1 linear zoom |
| Grid guides | Adobe Scan | Implemented | `GridGuides` | Rule-of-thirds overlay |
| Multi-page session | all | Implemented | `ScannerViewModel.pages` | Pages are persisted as captured |
| Page thumbnails in session | all | Implemented | `ScannerScreen` strip | Tap opens page actions |
| Retake / remove a page | all | Implemented | `ScannerViewModel.retake` | Deletes the page and its files |
| Device rotation / lifecycle | all | Implemented | manifest `configChanges`, `DisposableEffect` | Camera released on dispose |
| Permission-denied state | all | Implemented | `CameraPermissionPanel` | Explains, offers retry and app settings |
| Detection benchmark (precision/recall) | — | **Not started** | — | Needs a labelled image set; no accuracy claim is made |

## Image processing

| Capability | Status | Implementation | Notes |
|---|---|---|---|
| Perspective correction | Implemented | `domain/imaging/PerspectiveTransform.kt` | 8×8 homography + bilinear resampling, unit-tested |
| Rotation | Implemented | `PageEdits.rotationDegrees` | 90° steps, normalised 0–359 |
| Crop quad storage | Implemented | `Quad` + `PageEditsCodec` | Normalised coordinates, clamped on decode |
| Grayscale | Implemented | `Enhancer.grayscale` | Tested |
| Black & white (adaptive) | Implemented | `Enhancer.binarize` | Bradley threshold via summed-area table, tested |
| Magic colour / Auto | Implemented | `Enhancer.magicColor` | Grey-world balance + percentile stretch + saturation |
| Shadow removal | Implemented | `Enhancer.shadowFree` | Divide by large-radius blur |
| Brightness / contrast / exposure / sharpness | Implemented | `Enhancer.applyAdjustments` | Exposure in stops, unsharp mask sharpening, clamped |
| Before/after comparison | Not started | — | Planned with the editor |
| Undo / redo | Not started | — | Model is ready (`PageEdits`), UI pending |
| Finger / object removal, book curvature | Not started | — | Requires inpainting work; not claimed |

## Documents and library

| Capability | Status | Implementation |
|---|---|---|
| Local document storage | Implemented | `data/storage/DocumentStorage.kt` |
| Room metadata + page rows | Implemented | `data/db/*` |
| Thumbnails + cache | Implemented | `DocumentStorage.writeThumbnail`, `core/ui/FileImage.kt` |
| Rename, favourite, trash, restore, delete forever | Implemented | `DocumentRepository`, `LibraryScreen` |
| Duplicate document | Implemented | `DocumentRepository.duplicate` (copies rows and files) |
| Move to folder, create folder | Implemented | `FolderRepository`, move sheet |
| Search by name and tags | Implemented | `LibraryQuery.matchesText` (unit-tested) |
| Search inside recognised text | Implemented (engine pending) | `PageDao.documentIdsMatching` — returns matches once OCR writes `ocrText` |
| Sort (date/name/size) | Implemented | `LibraryQuery.applySort`, tested |
| Filter (all/favourites/scanned/imported/pdf/trash) | Implemented | `LibraryQuery.applyFilter`, tested |
| Grid and list layouts | Implemented | `DocumentCard`, persisted in DataStore |
| Multi-select and bulk actions | Implemented | `LibraryViewModel` |
| Storage usage | Implemented | `SettingsScreen` |
| Duplicate detection | Not started | — |

## Import, export, sharing

| Capability | Status | Notes |
|---|---|---|
| Import images via system picker | Implemented | `ImportManager`, multi-select becomes one document |
| Receive shared images | Implemented | `ACTION_SEND` filter + `MainActivity` |
| Share page images | Implemented | `ShareManager` via FileProvider |
| Import PDF | Not started | Needs the PDF engine to rasterise pages |
| Export PDF | Not started | Next milestone |
| Export JPEG/PNG/ZIP, export text | Not started | — |
| Google Drive / Dropbox / OneDrive | Not started | Not claimed anywhere in the UI |

## PDF

All PDF capabilities are **not started** except dependency selection (PDFBox-Android,
Apache-2.0). Creation, viewing, editing, merge/split, compression, annotation, signatures,
redaction and searchable PDFs are planned; see `MASTER_WORK_PLAN.md`. The viewer currently
renders page images, not PDF documents.

## OCR

Not started. ML Kit's bundled recognisers (Latin, Devanagari, Chinese, Japanese) are already on
the classpath and will be wrapped behind a `TextRecognizerEngine` interface. Urdu and Arabic are
**not** supported by ML Kit text recognition v2; that will be documented and evaluated
separately (candidate: Tesseract4Android with `urd`/`ara` traineddata). No OCR accuracy claim
is made yet.

## Tools, AI, security

| Capability | Status |
|---|---|
| Specialised scanners (ID, passport, receipt, whiteboard, QR, barcode) | Not started |
| AI assistant (provider-agnostic, opt-in) | Not started; settings keys already modelled |
| App lock (PIN + biometric) | Not started; dependencies present |
| Encrypted document storage | Not started |
| Localisation (English shipped; Urdu/Arabic pending) | In progress — all UI text is in `strings.xml` |
| Accessibility pass (TalkBack labels, dynamic type) | Partially implemented — content descriptions and 48 dp targets exist; full audit pending |

## Deliberate non-claims

- Scanly does **not** verify identity documents, and does not claim to.
- Scanly does **not** provide a cryptographic digital signature; a drawn signature is visual.
- Scanly does **not** redact PDFs yet, and the app never presents a black rectangle as secure
  redaction.
- No accuracy, speed or crash-free-session figure is claimed until it has been measured on a
  device and recorded in `TESTING.md`.
