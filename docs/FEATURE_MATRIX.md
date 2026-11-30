# Feature matrix

Statuses use the audit's ladder verbatim, and they are **not interchangeable**:

- **Not started** — nothing exists.
- **In progress** — partly built; what is missing is named in the row.
- **Implemented** — code complete, compiles, unit tests where the logic allows.
- **Automated tests passed** — that row's tests run green in CI.
- **CI verified** — every CI job for the commit is green: lint, unit tests, debug and release
  builds, and the instrumented tests on the emulator.
- **Physical-device verified** — exercised on a real Android device through the manual checklist in
  `TESTING.md`, with the result recorded.
- **Completed** — implemented, CI verified **and** physical-device verified.

No row says **Completed** on the strength of code and CI alone. Nothing here has reached
**Physical-device verified** yet, because this workflow has no device and an emulator has no usable
camera; rows that would otherwise be finished are marked **Implemented**, and the gap is stated
rather than papered over.

Reference products informed feature research only. No proprietary code, assets or trademarks
from CamScanner, iScanner or Adobe Scan are used.

## Scanning

| Capability | Reference | Status | Implementation | Notes / acceptance |
|---|---|---|---|---|
| Live camera preview | all three | Implemented | `feature/scanner/CameraSession.kt` | CameraX Preview bound to lifecycle |
| Auto page-edge detection | CamScanner, Adobe Scan | Implemented, not device-verified | `domain/imaging/DocumentDetector.kt` | Blur + Sobel + connected-component labelling; the four corners of one closed outline, then geometric gates: inset from the frame, convex, near-rectangular in pixel space, edge support on all four sides, not darker than its surroundings. Returns null instead of guessing. **Benchmarked synthetically only** — see below |
| ML page-edge detection (bundled model) | CamScanner, Adobe Scan | Implemented, contract-tested on the emulator | `data/scan/ModelPageDetector.kt`, `domain/imaging/PageBoundaryDetector.kt`, `domain/imaging/BoundaryArbitration.kt` | DocAligner lcnet100 FP16 — 2.32 MB, Apache-2.0 — run through TensorFlow Lite on the same analysis plane as the classical detector: 256×256 RGB in, four corner heatmaps out, decoded by argmax plus a local soft-argmax centroid. Used when the classical answer is absent, when the two agree within 8 % of the frame, or when the classical answer is unconfident; a confident classical answer wins a disagreement. **Both the still and the live preview ask it** — one inference at a time off the analysis thread — so the outline can appear on a page filling the frame, the shape the classical geometry must refuse. Every failure — absent, corrupt, wrong tensor shape, interpreter error — answers `null`, so the classical path always works. **No accuracy figure is claimed**; see `docs/model-card.md` |
| Manual capture | all | Implemented | `ScannerScreen` shutter | Takes the capture lock synchronously (`beginCapture`) before opening the shutter, then processes the still independently |
| Independent crop detection on the still | all | Implemented, not device-verified | `ScanProcessor.detectPageIn`, `domain/imaging/DocumentCrop.kt`, `domain/imaging/CornerRefiner.kt` | Every capture is re-detected from its own JPEG at 704 px, its four corners refined onto the edges actually present (local search, 2 % shift guard, re-validated), then validated and grown by a 0.6% margin. Preview coordinates are never used as the crop, so a capture cannot be cropped to the previous page's outline or rotated by the analysis frame's orientation. A shape that cannot be a page becomes "no crop", not a page sliced to the wrong outline |
| Auto capture with a stability gate | CamScanner | Implemented, not device-verified | `domain/scanner/CaptureGate.kt`, `domain/scanner/FrameQuality.kt` | Pure Kotlin and unit-tested: fires only above 0.60 confidence, after 500 ms **and** three consecutive still frames (0.05 of the frame), with a 1.5 s cooldown after every capture, **and only on a usable frame** — a still but soft, dark or glared frame is vetoed without restarting the stability window. `CaptureGateTest` covers steady, never-still, empty, held, moved-away-and-back and cooldown; `CaptureGateQualityTest` covers the veto. The overlay takes the accent colour only when the page is ready, and one coaching line replaces the fixed hint. Thresholds reasoned, not calibrated on a device — and three of them were moved after a device report that the shutter never fired on a perfectly aligned page: 0.75 → 0.60 confidence, which the score cannot reach on a real frame (it was a gate nothing passed), 0.035 → 0.05 corner drift, which a hand-held phone exceeds between frames, and glare from 250/0.10 to 254/0.12, because a white page under a lamp reached a tenth of the frame at 250 on its own. The geometry gates that stop a wall being captured are unchanged, and the arbitration keeps its own 0.75 (`ARBITRATION_CONFIDENCE`) so which engine to believe did not move with when to fire |
| Review the processed capture | CamScanner, Adobe Scan | Implemented | `ScannerScreen` thumbnail tap | Opens the document in the editor so the cropped and enhanced page can be inspected and adjusted; long press removes the page |
| Prevent repeated capture of the same page | CamScanner | Implemented | `CaptureGate` held quad | Same-sheet suppression at 0.10 corner delta. The memory **expires once the page has been out of view for 900 ms**, so the next sheet laid down in the same place is still captured — before, a multi-page scan stopped after the first page. A brief occlusion does not re-arm it |
| Torch control | all | Implemented | `CameraSession.toggleTorch` | Hidden when the device has no flash |
| Camera switch | all | Implemented | `CameraSession.switchCamera` | Checks availability before rebinding |
| Zoom | all | Implemented | pinch → `setLinearZoom` | 0–1 linear zoom |
| Tap to focus and meter | all | Implemented, not device-verified | `CameraSession.focusAt` | `FocusMeteringAction` with AF and AE at the tapped point, released to continuous autofocus after 4 s; a ring marks where the tap landed |
| On-device indicator | — | Implemented | `ScannerScreen` top bar | States that the capture stays on the device, visible where the camera is rather than only in Settings |
| Low-light boost | all | Implemented, not device-verified | `CameraSession.setLowLightBoost`, `ScannerViewModel.trackLowLight` | Asked for when the analysed frame's mean luminance falls below 0.30 and released above 0.45 (hysteresis), through `CameraControl.enableLowLightBoostAsync` — CameraX 1.5+, Android 15+, ignored where unsupported. It brightens preview and analysis so the detector has something to find; night mode is a different thing (an extension, below) |
| Night mode (camera extension) | CamScanner, Adobe Scan | Implemented, not device-verified | `CameraSession.setNightMode` via `ExtensionsManager` (`camera-extensions`) | Bound at session level with `ExtensionMode.NIGHT`; enabled only when `isExtensionAvailable` **and** `isImageAnalysisSupported` pass, because a bound extension can make `ImageAnalysis` unbindable and that stream feeds detection, auto-capture and coaching. Refused with a stated reason otherwise; a failed bind falls back to the plain session, and switching lens clears it. **HDR shares the same path** below |
| HDR (camera extension) | Adobe Scan | Implemented, not device-verified | `CameraSession.setHdrMode` | The same `setExtension` mechanism with `ExtensionMode.HDR` and the same capability gate and fallbacks; the two modes exclude each other because one extension is bound at a time |
| Grid guides | Adobe Scan | Implemented | `GridGuides` | Rule-of-thirds overlay |
| Multi-page session | all | Implemented | `ScannerViewModel.pages` | Pages are persisted as captured |
| Page thumbnails in session | all | Implemented | `ScannerScreen` strip | Tap opens page actions |
| Retake / remove a page | all | Implemented | `ScannerViewModel.retake` | Deletes the page and its files |
| Device rotation / lifecycle | all | Implemented | manifest `configChanges`, `DisposableEffect` | Camera released on dispose |
| Permission-denied state | all | Implemented | `CameraPermissionPanel` | Explains, offers retry and app settings |
| Detection benchmark (precision/recall) | — | Synthetic only | `DocumentDetectionBenchmarkTest` | Seven scenario families — baseline, tilted, rotated 8°, low contrast, shadow across the page, receipt, landscape card — four frames each, plus the audit's eight false-capture shapes. Prints a per-family hit count and recall, precision and false-positive rate; a page running off the frame must be refused. Real captures are still unmeasured, so the brief's 90% target is **not** claimed |

## Image processing

| Capability | Status | Implementation | Notes |
|---|---|---|---|
| Perspective correction | Implemented | `domain/imaging/PerspectiveTransform.kt` | 8×8 homography + bilinear resampling, unit-tested |
| Curvature correction (curved pages) | Implemented, not device-verified | `domain/imaging/MeshDewarp.kt`, `PageEdits.curl` | A symmetric bow about the page's vertical centre applied with the homography; the border is fixed by construction and the displacement is bounded to about 4 % of the page height. `curl = 0` is byte-identical to the old path (asserted by test). Manual control in the editor, not a predicted mesh — book spines and multi-fold pages are **not** modelled |
| Straightening (tilted pages) | Implemented, not device-verified | `domain/imaging/SkewEstimator.kt`, `PageEdits.skew` | Projection-profile estimate of the text-line tilt, bounded to ±8° and answering zero when the peak is not clear. Applied as a rotation of the sampling grid inside `MeshDewarp`, so perspective, curvature and skew share one resampling rather than three that soften the page three times. *Auto straighten* in the editor measures the current preview and adds the result |
| Rotation | Implemented | `PageEdits.rotationDegrees` | 90° steps, normalised 0–359 |
| Crop quad storage | Implemented | `Quad` + `PageEditsCodec` | Normalised coordinates, clamped on decode |
| Grayscale | Implemented | `Enhancer.grayscale` | Tested |
| Black & white (adaptive) | Implemented | `Enhancer.binarize` | Bradley **ratio** threshold (86% of the local mean) via a summed-area table, then `removeSpecks`: an isolated black pixel becomes white and a one-pixel pinhole becomes black, while a one-pixel stroke keeps every pixel. The output is pure black and white. Tested |
| Automatic document enhancement (the default) | Implemented, not device-verified | `Enhancer.autoDocument` | Illumination flattening, grey-world paper balance, ink-versus-paper stretch (skipped when there is no ink to separate), cross-median denoise, then a light unsharp. Deliberately **no** saturation lift. `EnhancerDocumentTest` covers flat paper, a shadow gradient, thin ink and a hot pixel |
| Magic colour (explicit preset) | Implemented | `Enhancer.magicColor` | Grey-world balance + percentile stretch + saturation lift — the vivid option, no longer what the default runs |
| Shadow removal | Implemented | `Enhancer.shadowFree` | Divide by a large-radius blur; the same flattening the auto path uses |
| Noise reduction | Implemented | `Enhancer.denoise` | Five-point cross median of luminance with the colour scaled to it: removes a hot pixel and keeps a two-pixel stroke, which a 3x3 block does not. Tested |
| Brightness / contrast / exposure / sharpness | Implemented | `Enhancer.applyAdjustments` | Exposure in stops, unsharp mask sharpening, clamped |
| On-screen editor | Implemented | `feature/editor` | Crop handles, preset bar, brightness/contrast sliders, rotate, save-all; needs device validation |
| Before/after comparison | Implemented | `EditorScreen` "Hold to compare" | Shows the untouched original while pressed |
| Undo / redo | Implemented | `EditorViewModel` per-page stacks | One drag is one undo step; stacks are per page |
| Finger / object removal | Not started | — | Requires inpainting work; not claimed |
| Book curvature and multi-fold dewarping | Not started | — | `MeshDewarp` covers a symmetric bow only. A spine bows asymmetrically and a folded letter has two creases; both need a predicted displacement field or a mesh editor |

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
| Tags on a document | Implemented | Add and remove tags in the viewer's actions sheet; trimmed, de-duplicated, capped at 24; search matches them |
| Search inside recognised text | Implemented (engine pending) | `PageDao.documentIdsMatching` — returns matches once OCR writes `ocrText` |
| Golden corpus (generated) | Implemented | `GoldenCorpusTest` | One generated page per audit family — flat paper, a shadow gradient, thin print, a tilted page, a curled page, a two-page spread — with every stage's invariant, plus black-and-white purity and preset size. A single gate that fails when any stage regresses, with no binary fixtures. **Not photographs**, and nothing claimed about a real camera |
| Searchable PDF metadata | Implemented | `PdfBoxExporter` writes title, author and creator `Scanly`, the document's tags as subject and keywords, and the export time as creation/modification date. The plain image PDF carries none — the platform `PdfDocument` exposes no document information |
| Sort (date/name/size) | Implemented | `LibraryQuery.applySort`, tested |
| Filter (all/favourites/scanned/imported/pdf/trash) | Implemented | `LibraryQuery.applyFilter`, tested |
| Grid and list layouts | Implemented | `DocumentCard`, persisted in DataStore |
| Multi-select and bulk actions | Implemented | `LibraryViewModel` |
| Storage usage | Implemented | `SettingsScreen` |
| Duplicate detection | Implemented | `DuplicateScanner` + `DuplicateFinder`, exposed in Tools |
| Blank-page detection | Implemented, unit-tested | `domain/imaging/BlankPage.kt`: a page with no luminance structure, or under 0.4 % ink, is flagged on the finished page; `ScanProcessor.Outcome` and the session page carry it and the capture screen says so. Reported, never used to drop a page (`BlankPageTest`) |
| Automatic two-page splitting | Implemented, unit-tested | The **Spread** capture mode: `PageSplitter` finds the gutter from the ink profile (a mere margin, a left-aligned page or a full-width page is refused), `ScanProcessor.splitCapture` renders each half from the original as a crop parameter, and both pages are appended. No gutter means one page (`PageSplitterTest`) |

## Import, export, sharing

| Capability | Status | Notes |
|---|---|---|
| Import images via system picker | Implemented | `ImportManager`, multi-select becomes one document |
| Receive shared images | Implemented | `ACTION_SEND` filter for images and PDFs + `MainActivity` |
| Share page images | Implemented | `ShareManager` via FileProvider |
| Import PDF | Implemented | `data/pdf/PdfRasterizer.kt` — pages rendered on device with `PdfRenderer` and stored as images, so an imported PDF can be viewed, edited and re-exported. The text already embedded in each page is read with PdfBox `PDFTextStripper` (after `PDFBoxResourceLoader.init`) and stored as the page's recognised text, so an import is searchable without an OCR run |
| Real redaction on a page | Implemented | `Redaction` is a `PageEdits` parameter and `AnnotationStamp.applyRedactions` burns the region to solid black (unit-tested). The saved derivative is a JPEG with no text layer, so nothing under the rectangle survives in the file. This is redaction of a page image; redaction of a PDF that still carries its text is **not** built, and the app does not present a rectangle over a PDF as secure |
| Redaction of a PDF file | Not started | PdfBox 2.0 has no rectangle-redaction API (confirmed in its docs through the project's MCP research); doing it by hand needs content-stream surgery and device validation |
| Optional PDF watermark | Implemented | The viewer's actions sheet offers **PDF with watermark**: the document title is drawn across each page, rotated and faint, after the image, and only when chosen. It is painted, never written into the text layer, and the ordinary export is unchanged |
| Export PDF | Implemented | `data/pdf/PdfExporter.kt` — A4/Letter/Fit-to-page, margins, three compression levels, measured size, share sheet, and **cancellation checked between pages** with the scratch file removed; the viewer offers cancel while it runs and a one-tap retry after a failure or a cancellation. A **searchable PDF** with an invisible text layer is a separate export (`PdfBoxExporter`) and is Latin-only |
| Export JPEG, PNG and ZIP | Implemented | `data/export/DocumentExporter.kt` — JPEG copies the processed page, PNG re-encodes losslessly, ZIP packs the selection |
| Export recognised text | Implemented | The viewer's OCR sheet shares plain text, and the library export sheet writes one `.txt` per selected document that has recognised text |
| Google Drive / Dropbox / OneDrive | Not started | Not claimed anywhere in the UI |

## PDF

| Capability | Status | Notes |
|---|---|---|
| Images → PDF, multi-page | Implemented | Platform `PdfDocument`; write-to-scratch then move |
| Page size, orientation, margins | Implemented | `PdfLayout.geometry`, unit-tested; orientation follows the capture |
| Compression levels with reported size | Implemented | High / Balanced / Small map to render dimension + JPEG quality; size is reported after writing |
| PDF viewing | Implemented for imported PDFs | An imported PDF is rasterised into pages and read in the page viewer; there is no PDF-file viewer for files outside the library |
| Merge, reorder, extract, rotate and split PDF pages | Implemented | Tools → PDF pages (`data/pdf/PdfPageTools.kt`): pick one PDF and write the pages named in a selection — `1-3,5`, `all`, `2-` — in the order written, rotated by 0/90/180/270; pick several and merge them in the order picked; or split one into a PDF per page, shared as a ZIP. Every path copies pages with `PDDocument.importPage`, so there is one copy routine. `domain/pdf/PdfPageSelection.kt` (the grammar and the rotation snapping) is unit-tested. Picked files are copied to the cache and deleted when the sheet closes; results go to the export cache. **Not built**: inserting pages into the middle of another file's list, and any page-content editing |
| Signatures on a page | Implemented (page editor) | A drawn signature saved as a transparent PNG cropped to its ink, placed as a `SignaturePlacement` parameter so it is draggable, resizable, rotatable, undoable and re-stamped from the original on save. `SignatureStamp` (including rotation in pixel space) and `InkBounds` are unit-tested. The UI says it is a visual mark, not a cryptographic signature |
| Highlights, pen ink and text notes on a page | Implemented (page editor) | `Highlight`, `InkStroke` and `TextNote` are `PageEdits` parameters; highlights and ink are pure IntArray blending (`AnnotationStamp`, unit-tested), notes use the platform text rasteriser. All are undoable and re-stamped from the original |
| Annotation editors on a PDF file, and form fields | Not started | The app has no PDF-file editor; fields and PDF annotations need that first |
| Real redaction | In progress | Redaction of a **page** is genuine: the pixels are burned to black, the region can be moved and resized after drawing, the saved page is an image with no text layer, and a redacted page contributes no searchable layer or text export. Redaction of a **PDF file** is not built, because PdfBox 2.0 has no rectangle-redaction API, and a black rectangle over a PDF's text will never be called redaction here |
| Searchable PDF text layer | Implemented, Latin only | `PdfBoxExporter` writes each page's recognised text with `RenderingMode.NEITHER`; `PdfTextLayer` decides what Helvetica can encode, and a page whose text is not Latin keeps its image without a layer. A page carrying a redaction gets **no** layer, so the words it removed are not written back |

## OCR

| Capability | Status | Notes |
|---|---|---|
| On-device text recognition | Implemented | `data/ocr/MlKitOcrEngine.kt` behind `TextOcrEngine`; one recogniser per script, created once and reused, no network |
| Scripts offered | Implemented | Latin (English, French, German, Spanish…), Devanagari, Chinese and Japanese through ML Kit's four bundled models, plus Arabic and Urdu through the adopted Tesseract4Android engine and its bundled `ara`/`urd` models |
| Language selection | Implemented | Settings → Text recognition toggles; the first enabled script is used, and OCR refuses to run with none enabled instead of guessing |
| Page-level and whole-document OCR | Implemented | `data/ocr/OcrProcessor.kt`; writes `ocrText` per page, marks pages `Done`/`Failed`, sets `ocrIndexed` |
| Search over recognised text | Implemented | The library already queries `PageDao.documentIdsMatching`; OCR is what fills that column |
| Copy and share extracted text | Implemented | Text sheet with Copy (system clipboard) and Share (plain text) |
| Urdu and Arabic | Implemented, accuracy unmeasured | ML Kit has no model for either, so the app adopts Tesseract4Android (Apache-2.0, Tesseract 5.5.1) with the `ara` and `urd` `tessdata_fast` models bundled in the APK and copied to app-private storage on first use. `CompositeOcrEngine` routes each language to the engine that can read it, so the rest of the app is unchanged. **No word-error-rate figure is claimed**: Urdu and Arabic must be measured on a fixture set before their quality is stated. The searchable-PDF layer does carry them (bundled Noto Naskh Arabic plus ICU4J shaping), with that same accuracy caveat |
| Selectable text in the viewer | Implemented | A tap on the page selects the recognised line under the finger and offers **Copy** (`OcrLine.at` picks the smallest containing box, because boxes overlap). The tap is undone through the zoom and pan first, so a line is selectable at any zoom. A tap on bare paper, an unrecognised page and a line with no box answer nothing (`OcrLineAtTest`) |
| Line boxes and confidence | Implemented | `domain/ocr/OcrLine.kt`, `MlKitOcrEngine.recogniseLines`: text, normalised box and ML Kit's confidence from one inference, kept in `page_<id>_ocr.txt` beside the page (no schema change). A model that reports no confidence keeps `UNMEASURED`. Tesseract reports no boxes, so the row fallback remains (`OcrLineCodecTest`) |
| Searchable PDF text layer | Implemented | `PdfBoxExporter` writes each page's recognised text with PdfBox `RenderingMode.NEITHER` (invisible but selectable): at the **line's own box** when boxes exist, otherwise on its own row. **Latin** is drawn with Helvetica; any other script is shaped by ICU4J (`ArabicShaping` + `Bidi`, so Arabic and Urdu come out in their presentation forms in visual order) and drawn with the bundled Noto Naskh Arabic. A line the shaper or the font refuses is left out rather than written as mojibake, a page carrying a redaction gets **no** layer, and a missing font degrades to the Latin-only layer |
| Word-error-rate benchmark | Not started | **No accuracy figure is claimed.** A fixture set with fonts, resolutions and conditions must be measured before any number is published |

## Tools, AI, security

| Capability | Status | Notes |
|---|---|---|
| Tools hub | Implemented | `feature/tools` — fourth bottom-bar destination; every row is a real pipeline |
| Smart scan (ML Kit document scanner) | Implemented, not device-verified | `data/scan/SmartScanner.kt`, `feature/tools/SmartScanScreen.kt` — launches Google's on-device scanner (`SCANNER_MODE_FULL`: crop, rotation, filters, cleaning), imports the returned JPEG pages through the same `ImportManager` as the picker, so the result is an ordinary document. **It is the default scan action**: the raised scan button, Home and Library all open it, and `Dest.SmartScan` starts it immediately. Its flow is a Google-owned activity, so Scanly's overlay, coaching, auto-capture and frame-quality gate do not apply inside it, and it needs Google Play services, which may download a module on first use. A device that cannot start it falls back to the app's own viewfinder (`Dest.Scanner`) rather than to a dead screen. The own viewfinder is kept in Tools for the live overlay, the coaching and the automatic shutter, and for the pages Google's scanner gets wrong |
| Import files (photos + PDFs) | Implemented | `ImportManager.importSelection`; images become one document, each PDF its own |
| Images → one PDF | Implemented | `ToolsViewModel.imagesToPdf` — import, export with the PDF defaults, share |
| QR and barcode reading | Implemented | `data/tools/BarcodeReader.kt` on a still image or on a camera capture (QR, Data Matrix, Aztec, PDF417, EAN, Code 128/39). The camera mode is a viewfinder and shutter, not a continuous video stream |
| Duplicate document detection | Implemented | `data/tools/DuplicateScanner.kt` hashes first-page bytes; `domain/tools/DuplicateFinder` groups and orders (unit-tested). "Keep the oldest, trash the rest" |
| Bulk PDF export | Implemented | Library multi-select → PDF for each document, paths recorded, files shared |
| ID card, receipt and whiteboard capture modes | Implemented | `domain/scanner/CaptureMode.kt` — a dashed guide sized to the mode, its starting preset (Auto, Shadow-free, Magic colour) and its document title; geometry unit-tested. The ID card mode states on screen that it does not verify identity |
| Passport and business-card capture modes | Implemented | `CaptureMode` entries with their own guides and titles; the same pipeline as every other capture |
| Invoice capture mode and field extraction | Implemented | `CaptureMode.Invoice` plus `domain/tools/InvoiceParser.kt`: number, date, total and currency read from recognised text, shown in the viewer; missing fields stay null rather than guessed |
| Page measurement, object counting, maths recognition | Not started | Needs calibration and an honest accuracy statement; not claimed |
| AI assistant (provider-agnostic, opt-in) | Not started | Settings keys are modelled; no network code exists |
| App lock (PIN + biometric) | Implemented | PIN stored as a salted PBKDF2 hash sealed by an Android Keystore AES-GCM key (`data/security`); unlock by PIN or the platform biometric/device-credential prompt; the gate is composed before any screen. `PinPolicyTest` covers the PIN rules. Not yet exercised on a device |
| Encrypted document storage | Not started | — |
| Localisation (en, ur, ar) + RTL | In progress | All UI text is externalised and `supportsRtl` is on; `values-ar` and `values-ur` now cover navigation, common actions, states, the library, the home screen and the top of Settings (about 70 strings each), with English filling in the rest per string. `RtlAndDarkThemeTest` composes in RTL. **Not native-reviewed yet** |
| Accessibility pass (TalkBack labels, dynamic type) | Partially implemented — content descriptions and 48 dp targets exist; full audit pending |

## Compatibility

Android 10 (API 29) through the latest release, `targetSdk` 36. The floor is enforced by lint's
`NewApi` check, so an unguarded newer API fails CI. Behaviour on Android 10–12 is not exercised
by the API 34 emulator job; that gap is recorded in `BUILD_AND_RELEASE.md`.

## Deliberate non-claims

- Scanly does **not** verify identity documents, and does not claim to.
- Scanly does **not** provide a cryptographic digital signature; a drawn signature is visual.
- Scanly does **not** redact PDFs yet, and the app never presents a black rectangle as secure
  redaction.
- No accuracy, speed or crash-free-session figure is claimed until it has been measured on a
  device and recorded in `TESTING.md`.
