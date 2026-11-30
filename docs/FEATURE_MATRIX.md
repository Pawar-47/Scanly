# Feature matrix

What the app does, what it does not, and where each part lives. A row says **Removed** when the
capability used to exist and was deleted on purpose; the reason is in `CHANGELOG.md` and
`docs/MASTER_WORK_PLAN.md`.

## Scanning

| Capability | Status | Implementation |
|---|---|---|
| Scan | Implemented, not device-verified | `feature/tools/SmartScanScreen.kt`, `data/scan/SmartScanner.kt` — Google's ML Kit document scanner in `SCANNER_MODE_FULL`: its trained page detector, crop, rotation, filters, cleaning, and its own review step. The raised scan button, Home, Library and Tools all open `Dest.SmartScan`, which starts the flow immediately with **no screen in between**; a cancelled scan closes it, and a device without Google Play services gets one line saying so. Pages are imported through `ImportManager`, so they are ordinary documents |
| Scanly's own viewfinder | **Removed** | The CameraX viewfinder, the classical detector (`DocumentDetector`, `CornerRefiner`, `DocumentCrop`), the bundled DocAligner corner model (`ModelPageDetector`, `BoundaryArbitration`), the capture gate (`CaptureGate`, `FrameQuality`, `CaptureMode`), the spread splitter, the blank-page notice, the stage timings and their tests are all deleted with it. One scan path means one set of results to learn |
| Camera for the code reader | Implemented | `data/camera/CameraSession.kt` — preview, still capture, torch, zoom, tap-to-focus and lens switch, and nothing else. It is the only camera in the app |

## Editing

| Capability | Status | Implementation |
|---|---|---|
| Non-destructive edits | Implemented | `domain/model/PageEdits.kt` is the model of record; the original JPEG is never rewritten |
| Crop corners | Implemented | `EditorScreen` draggable corners over the untouched original |
| Perspective correction | Implemented | `PerspectiveTransform`, `MeshDewarp` — one homography with bilinear resampling |
| Curvature correction | Implemented | `PageEdits.curl`, applied in the same resampling as the perspective map |
| Straightening | Implemented | `SkewEstimator` (text-line tilt) + `autoStraighten`, bounded to ±8° |
| Enhancement presets | Implemented | `Enhancer`: Auto, Magic colour, Grayscale, Black & white, Shadow-free, Brighten; the black-and-white path clears isolated specks without shortening a one-pixel stroke |
| Manual adjustments | Implemented | Brightness, contrast, exposure and sharpness on top of any preset |
| Rotate, undo/redo, hold-to-compare | Implemented | Per-page stacks; one gesture is one step |
| Signatures, highlights, ink, notes, page redaction | Implemented | All parameters, re-stamped from the original; a redaction burns the pixels away |
| Live preview | Implemented | `ScanProcessor.renderPreview` through the same `applyEdits` as a save; `rememberFileBitmap` is keyed by path, so a new preview replaces the one on screen |

## Import, export, sharing

| Capability | Status | Implementation |
|---|---|---|
| Import photos and PDFs | Implemented | `ImportManager`; images become one document, each PDF its own, and a PDF's own text is read with PdfBox so the import is searchable without OCR |
| Export PDF | Implemented | Platform PDF engine: A4, Letter or Fit-to-page, three compression levels, the real file size reported |
| Searchable PDF | Implemented | `PdfBoxExporter`: an invisible text layer at each line's own box; Latin in Helvetica, Arabic and Urdu shaped by ICU4J and drawn with the bundled Noto Naskh Arabic. A page carrying a redaction gets no layer, and a missing font degrades to Latin-only rather than writing mojibake |
| JPEG, PNG, TXT, ZIP, DOCX | Implemented | `DocumentExporter`, `DocxExporter` |
| PDF page operations | Implemented | `PdfPageTools`: merge, keep, reorder, rotate, extract (`1-3,5`), split one file per page |
| Cancellation and retry | Implemented | `PdfExporter` and `DocxExporter` check cancellation between pages and parts and delete their scratch file; the viewer offers a one-tap retry |
| Export history | Not built | Stated as missing rather than faked |

## OCR

| Capability | Status | Implementation |
|---|---|---|
| Latin, Devanagari, Chinese, Japanese | Implemented | ML Kit text recognition |
| Arabic and Urdu | Implemented, accuracy unmeasured | Tesseract4Android with `ara`/`urd` tessdata bundled in the APK |
| Line boxes and confidence | Implemented | Stored beside the page in `page_<id>_ocr.txt`, used to place the searchable layer and to select a line in the viewer |
| Word-error rate | Not claimed | Nothing has been measured against a fixture set |

## Library and tools

| Capability | Status | Implementation |
|---|---|---|
| Library | Implemented | Search across names, tags and recognised text; sort, filter, grid/list, folders, tags, trash, multi-select bulk actions |
| Duplicate detection | Implemented | `DuplicateScanner` + `DuplicateFinder` on first-page bytes |
| Tools hub | Implemented | Import, one PDF from many photos, PDF page operations, barcode from a photo, live code reader, duplicate detection |
| Invoice fields | Implemented | `InvoiceParser`: number, date, total and currency from recognised text; a missing field is shown as missing |

## Security and privacy

| Capability | Status | Implementation |
|---|---|---|
| App lock | Implemented, not device-verified | `LockStore`, `KeystoreCipher`, `BiometricUnlocker`: a salted PBKDF2 record sealed by an Android Keystore key, unlocked by PIN or biometrics |
| Privacy-safe logging | Implemented | `ScanlyLog` redacts absolute paths and URIs and is silent in release builds |
| Offline by default | Implemented | No network permission is used by any core feature, no analytics, backups excluded. The one exception is the scan action, which runs Google's scanner through Google Play services and may download a module on first use — `docs/offline-policy.md` states it |

## Not built

PDF-file annotations and forms (needs a PDF-file editor); redaction of a PDF's own text (PdfBox 2.0
has no such API); measurement, counting and maths recognition (need calibration); export history;
cloud OCR, backup or sync of any kind.
