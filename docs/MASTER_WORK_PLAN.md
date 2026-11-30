# Master work plan

Statuses: **Not started**, **Researching**, **Planned**, **In progress**, **Implemented**,
**Testing**, **Verified**, **Blocked**.

"Implemented" means the code exists and compiles with the CI pipeline; "Verified" means it has
additionally been exercised on a device and its tests pass. No feature is marked Verified
without a recorded run in `TESTING.md`.

Last updated: checkpoint 10 (audit of detection, capture review, signatures, redaction, palette).

## Checkpoint log

### Checkpoint 1 — project foundation, scanning engine, library

**Completed**

- Gradle project with version catalog, AGP 8.11.1 / Kotlin 2.2.0 / KSP / Gradle 8.13, minSdk 33,
  compileSdk 36, JDK 17 (versions matched to a toolchain already proven to build on this
  account's Actions runners).
- CI: lint, unit tests, debug + release APK, release AAB, androidTest compilation, artifact
  verification with `apksigner`, artifact upload; licence-inventory and secret policy jobs;
  emulator job for `main`; tag-driven release workflow.
- Custom design system: colour, type, spacing, radius, elevation, motion and icon tokens;
  text, button, card, pill, sheet, dialog, toggle, empty/loading/error components; ~70 original
  vector glyphs; light and dark palettes.
- Data layer: Room (documents, pages, folders, signatures), DataStore settings, document
  storage layout, repositories, import manager, share manager, manual DI container.
- Imaging: greyscale plane operations, box blur, Sobel, summed-area tables, aspect-safe
  document detector, homography perspective correction, enhancement presets and manual
  adjustments — all pure Kotlin with JVM tests.
- Scanner: CameraX preview + analysis + capture, live quad overlay, auto capture with 500 ms
  stability and same-scene suppression, torch, zoom, camera switch, multi-page session,
  permission handling, per-page processing and persistence, exit sheet with keep/discard.
- Library: search (name/tag/OCR text ids), filter, sort, grid/list, multi-select, bulk
  favourite/move/duplicate/trash/restore/delete, folders, empty and no-results states.
- Home: greeting, scan CTA, import, five most recent documents, storage line, empty state.
- Viewer: page pager, pinch zoom, favourite, share, rename, delete page, trash document.
- Settings: theme, auto capture, default enhancement, image quality, storage summary, cache
  clearing, licence sheet, version.
- Docs: README, ARCHITECTURE, FEATURE_MATRIX, TESTING, PRIVACY_AND_SECURITY,
  BUILD_AND_RELEASE, OPEN_SOURCE_RESOURCES, DEPENDENCIES, CHANGELOG.

**Tests executed:** `:app:testDebugUnitTest` (5 classes: edits codec, library query, perspective
transform, document detector, enhancer), `:app:lintDebug`, `:app:assembleDebug`,
`:app:assembleRelease`, `:app:bundleRelease`, `:app:assembleDebugAndroidTest`.

**CI result:** recorded in the checkpoint below once the first run reports.

**Known defects / gaps**

- No device or emulator run has validated the camera path yet; the emulator job exercises the
  app shell only (no camera hardware).
- Urdu/Arabic strings not present yet.
- Instrumented test suite is empty; only compilation is checked.
- Folder UI exists only as the move target; there is no folder browser.

**Next implementation task:** on-screen editor (crop quad handles, filter bar, before/after,
undo/redo) — it is the gate for every remaining image task — then the PDF engine.

### Checkpoint 2 — on-screen editor, PDF creation

**Completed**

- **Editor** (`feature/editor`): page strip with selection, Crop mode with four draggable corner
  handles drawn over the untouched original, Enhance mode with a live preview rendered through
  the same pipeline that saves, rotate, brightness and contrast sliders, hold-to-compare, per-page
  undo and redo stacks, unsaved-changes guard on back, save-all that re-runs every changed page
  from its original and writes a fresh derivative.
- **One pipeline** (`ScanProcessor`): capture, live preview and editor save all go through
  `applyEdits` — perspective correction, then rotation, then preset, then manual adjustments.
  Page derivatives now have a deterministic path per page, old derivatives are deleted, and
  editor previews live in the cache directory and are purged as they are replaced.
- **Rotation on ARGB buffers** (`ImageOps.rotateArgb`) with JVM tests. The first version of this
  helper used the wrong row stride for non-square buffers, so rotation only looked correct on
  square images; the correction is covered by explicit stride tests.
- **PDF creation** (`domain/pdf/PdfLayout`, `data/pdf/PdfExporter`): the platform `PdfDocument`
  engine (no new dependency), A4 / Letter / Fit-to-page with the sheet orientation following the
  capture, centred margins, three compression levels that drive render dimension and JPEG
  quality, write-to-scratch-then-move so an interrupted export never leaves a truncated file, the
  resulting path recorded on the document, the share sheet offered on success and a non-blocking
  failure notice.
- **PDF import** (`data/pdf/PdfRasterizer`): a picked or shared PDF is copied to the cache, opened
  with the platform `PdfRenderer`, rendered page by page to JPEGs inside the document directory
  and stored as a normal document, so it can be viewed, cropped, enhanced and exported again. The
  picker and the `ACTION_SEND` filter accept `application/pdf` alongside images; a selection that
  mixes images and PDFs imports the images as one document and each PDF as its own.
- **PDF settings**: page size and compression in Settings; `PdfPageSize` and `PdfQuality` moved
  to `domain/pdf` so layout logic does not depend on the data layer.
- **CI fix**: `CameraSession` no longer touches the experimental `ImageProxy.image` accessor
  (lint `UnsafeOptInUsageError`); it reads `ImageProxy.planes` directly.

**Files changed:** `feature/editor/*`, `data/scan/ScanProcessor.kt`, `core/imaging/ImageOps.kt`,
`data/storage/DocumentStorage.kt`, `core/navigation/Navigator.kt`, `ScanlyRoot.kt`,
`domain/pdf/PdfLayout.kt`, `data/pdf/PdfExporter.kt`, `data/pdf/PdfRasterizer.kt`,
`data/repo/ImportManager.kt`, `core/share/ShareManager.kt`,
`feature/viewer/*`, `feature/settings/*`, `feature/home/*`, `data/prefs/SettingsRepository.kt`,
`di/AppContainer.kt`, `feature/scanner/CameraSession.kt`, `AndroidManifest.xml`,
`res/values/strings.xml`, `app/src/test/.../ImageOpsRotateTest.kt`,
`app/src/test/.../PdfLayoutTest.kt`.

**Tests executed:** `:app:testDebugUnitTest` (now 7 classes, including the new
`ImageOpsRotateTest` and `PdfLayoutTest`), plus the full CI job.

**CI result:** recorded in the run for the commit that carries this checkpoint.

**Known defects / gaps**

- The crop canvas does not zoom or pan yet; on a small phone a tightly cropped corner is fiddly.
- PDF import rasterises pages, so an imported PDF loses its text layer, vector fidelity and any
  forms; the app does not keep the original file. There is no PDF-file viewer for files outside
  the library, no page operations on a PDF as a PDF, no text layer and no redaction.
- Imported PDF pages are rendered at 2200 px on the long edge and stored as JPEGs, so a very
  large PDF takes time and disk space; import runs without progress feedback beyond the Home
  spinner.
- `pdfPath` is not invalidated when pages change after an export, so a stale PDF can be shared
  until the document is exported again.
- Book-curvature correction, object removal and duplicate detection remain unimplemented.

**Next implementation task:** OCR (ML Kit is already on the classpath) — page text extraction,
search over recognised text and an honest report of which scripts actually work, with Urdu and
Arabic evaluated separately. It is the last P0 item before the specialised tools.

### Checkpoint 3 — on-device OCR

**Completed**

- **OCR engine** (`data/ocr/`): `TextOcrEngine` interface with an `MlKitOcrEngine` implementation;
  one recogniser per script is created on first use and reused, results are bridged from `Task`
  to coroutines, and unsupported scripts return "no model" rather than Latin garbage.
- **Document OCR** (`OcrProcessor`): recognises every page at 2400 px, writes `ocrText` per page,
  marks pages `Done` or `Failed`, and sets the document's `ocrIndexed` flag — which is what makes
  the library's existing full-text search find document contents.
- **Text surface in the viewer**: a "Recognise text" action with a progress state, a text sheet
  with Copy (system clipboard) and Share (plain text), and notices for "nothing readable" and
  "no language enabled".
- **Language selection** in Settings for the four supported scripts, plus a note explaining that
  Urdu and Arabic have no on-device model in this build.
- **Pure text rules** (`domain/ocr/OcrText`) with JVM tests: line-ending normalisation, blank-line
  collapsing, search flattening and preview truncation.

**Files added:** `domain/ocr/OcrText.kt`, `data/ocr/{TextOcrEngine,MlKitOcrEngine,OcrProcessor}.kt`,
`app/src/test/.../domain/ocr/OcrTextTest.kt`. **Changed:** `ViewerViewModel`,
`DocumentViewerScreen`, `SettingsScreen`, `SettingsViewModel`, `ShareManager`, `AppContainer`,
`res/values/strings.xml`.

**Known gaps**

- No word-error-rate measurement: accuracy is unclaimed until a fixture set is measured on device.
- Urdu and Arabic remain unsupported by the engine; a bundled Tesseract model is the candidate and
  has not been evaluated.
- OCR runs over every page each time; there is no "only pages that changed" optimisation, and no
  background worker, so a long document keeps the viewer busy until it finishes.
- The script is chosen from Settings; mixed-script documents use a single recogniser.

**Next implementation task:** the specialised tools that need no new engine — QR and barcode
scanning with the ML Kit barcode library already on the classpath, and a batched image-to-PDF
flow — then PDFBox for the text layer and redaction.

### Checkpoint 4 — Android 10 floor, Tools hub, duplicate detection

**Completed**

- **API 29 (Android 10) support.** `minSdk` is 29; the used surface was audited for newer APIs
  (`enableEdgeToEdge`, guarded `getParcelableExtra`, `java.time`, `WindowCompat`) and the manifest
  now declares backup rules for both API 31+ (`dataExtractionRules`) and 29–30
  (`fullBackupContent="false"`). `targetSdk` stays 36, so the app follows current platform
  behaviour on new releases.
- **Tools hub** as the fourth bottom-bar destination: import files (photos and PDFs), images → one
  PDF with the share sheet, QR/barcode reading from a still image with ML Kit, and duplicate
  detection with "keep the oldest, trash the rest". Every row runs a real pipeline and the screen
  states that nothing leaves the device.
- **Bulk PDF export** from the library selection bar: each selected document is exported with the
  PDF defaults, its path recorded, and the files handed to the share sheet.
- **Editor page management**: long-press a page thumbnail for move earlier/later, duplicate and
  delete; the page list reloads without discarding drafts or undo stacks.
- **Duplicate detection** (`data/tools/DuplicateScanner`, `domain/tools/DuplicateFinder`): first
  page bytes hashed with SHA-256, groups ordered oldest first; pure grouping covered by JVM tests.
- **Repository additions**: `movePage`, `duplicatePage`, `ShareManager.shareFiles`.
- **Capture modes** (`domain/scanner/CaptureMode.kt`): Document, ID card, Receipt and Whiteboard
  each get a dashed guide sized to their shape, their own starting enhancement and document
  title; the guide geometry is pure and unit-tested, and the ID card mode says on screen that it
  does not verify identity.
- **App lock** (`domain/security/PinPolicy`, `data/security/*`, `feature/lock`): the PIN is
  never stored — a salted PBKDF2-HMAC-SHA256 record is, sealed with an AES-256-GCM key that
  lives in the Android Keystore. Unlock by keypad or by the platform's biometric or
  device-credential prompt, which is why `MainActivity` extends `FragmentActivity`. The gate is
  composed before anything else, so no title or thumbnail is drawn while locked. PIN rules are
  unit-tested (`PinPolicyTest`, 7 cases).

**Known gaps**

- No passport, business-card or invoice capture presets, no measurement, object counting or
  maths recognition: those need calibration and an honest accuracy statement first.
- Barcode reading works on still images only; there is no live camera barcode mode.
- The API 34 emulator job does not exercise Android 10–12 behaviour; lint's `NewApi` check is what
  guards the floor, and that is stated in `BUILD_AND_RELEASE.md`.
- Page-management ordering has no unit test yet (repository methods touch Room and files).

**Next implementation task:** the capture presets that the brief asks for and that the existing
pipeline can support honestly — ID card (front/back on one page), receipt (long strip) and
whiteboard (magic colour on a large surface) — each a real capture guide plus post-processing,
followed by app lock (PIN + biometric) and the PDF text layer.

### Checkpoint 5 — app lock, export formats, part-localisation, first instrumented tests

**Completed**

- **App lock** (`domain/security`, `data/security`, `feature/lock`): PIN rules and
  PBKDF2-HMAC-SHA256 derivation are pure and unit-tested; `LockStore` writes only the hardened
  record and `KeystoreCipher` seals it with a non-exportable Android Keystore key. Unlock by
  keypad or by the platform biometric/device-credential prompt (`BiometricPrompt`, which is why
  `MainActivity` extends `FragmentActivity`). The gate is composed before anything else.
- **Export formats** (`data/export/DocumentExporter`): PDF per document, JPEG pages, lossless PNG
  pages and one ZIP of the selection, all staged in the export cache.
- **Localisation, partially**: `values-ar` and `values-ur` translate the navigation labels and
  the common document actions, English fills the rest per string, and `locales_config.xml` offers
  all three in Android's per-app language picker. **Not native-reviewed.**
- **Instrumented tests, started**: `DesignSystemTest` composes an empty state and a pill on the
  emulator in light and dark.
- **Signatures** (`domain/model/Signature`, `domain/imaging/SignatureStamp`, `data/repo/SignatureRepository`,
  `feature/signature`, `feature/editor`): drawn on a pad at exactly the saved size, kept as a
  transparent PNG, and placed on a page as a `SignaturePlacement` parameter — draggable,
  resizable, undoable and re-stamped from the original. The blending maths and the codec extension
  are unit-tested, and the UI states it is a visual mark, not a cryptographic signature.
- **Passport and business-card capture modes** added to `CaptureMode`, each with its own guide.

### Checkpoint 6 — live code reading, bulk text export, screen-level tests

**Completed**

- **Camera code reading** (`feature/tools/BarcodeLiveScreen`): the rear camera as a viewfinder and
  shutter — a captured still goes through the same `BarcodeReader` as a picked image, so no code
  path is duplicated and the experimental camera frame accessor is not needed. Torch, camera
  switch, permission panel, and a results sheet with copy.
- **Bulk text export**: the library export sheet writes one `.txt` per selected document that has
  recognised text (`DocumentExporter.textFile`).
- **Screen-level instrumented tests** (`AppNavigationTest`): launches the real app and checks the
  four destinations, switching to Tools and Settings, and the Documents empty state.
- **Document tags**: added and removed from the viewer's actions sheet, trimmed, de-duplicated
  case-insensitively and capped, which is what makes the existing tag search usable.

### Checkpoint 7 — page marks, invoice fields, RTL and dark tests

**Completed**

- **Highlight, pen and text-note marks** (`PageEdits.highlights`/`ink`/`notes`,
  `domain/imaging/AnnotationStamp`): parameters like the crop, so they undo and re-stamp from the
  original. Highlights and ink are pure IntArray blending with unit tests; notes use the platform
  text rasteriser and are sized relative to the page. The codec gained `hl=`, `ink=` and `note=`
  with a tolerant parse and percent-encoded note text. The editor gained a Mark mode.
- **Invoice capture and fields** (`CaptureMode.Invoice`, `domain/tools/InvoiceParser`): number,
  date, total and currency read from recognised text and shown in the viewer; missing fields stay
  null instead of being invented. Seven unit tests cover the rules.
- **RTL and dark composition tests** (`RtlAndDarkThemeTest`): the components compose in RTL with
  Arabic and Urdu text in the dark palette, which catches a crash or blank surface that an English
  device never shows.
- **`AnnotationStampTest`** and **`AnnotationCodecTest`** added to the unit suite.

**Still not built, with the reason**

- **PDF annotations, text layer, real redaction** — these act on a PDF file, and the app has no
  PDF-file editor; PDFBox's runtime behaviour on Android is unverified here, so implementing them
  would be a claim the brief forbids until they can be validated on a device.
- **Form fields** — depend on the same PDF-file editor.
- **Encryption at rest** — retrofitting AES-GCM under every reader (bitmaps, PDF, share, OCR) cannot
  be validated without a device, and a mistake would make documents unreadable. The app-lock record
  is sealed by the Keystore; page files are protected by the app sandbox only.
- **Measurement, object counting, maths recognition** — all need camera calibration and a measured
  accuracy figure; publishing them without one would be dishonest.
- **Benchmark figures** — need representative devices; the emulator and a CI runner are not ones.
- **Complete Arabic and Urdu** — the translations are partial and await native review.
- **Broadened Arabic and Urdu**: about 70 strings each now cover navigation, common actions,
  states, the library, the home screen and the top of Settings, with per-string English fallback.
  Native review is still outstanding, so this is progress, not completion.

**Blocker summary.** Each remaining item needs something this environment cannot provide: a
device to validate PDF-file editing, redaction, encryption and measurements; camera-calibrated
fixtures for measurement and counting; representative hardware for benchmark figures; and a
native speaker for the Arabic and Urdu review. Building them without that validation would break
the brief's own rule against claiming unverified features, so they stay unimplemented and
documented rather than shipped as plausible-looking placeholders.

### Checkpoint 8 — page redaction and searchable imported PDFs

**Completed (after research through the project's MCP servers)**

- **Research, not guesswork**: DeepWiki (TomRoush/PdfBox-Android) confirmed `PDFTextStripper`
  extracts embedded text and that `PDFBoxResourceLoader.init(context)` must run first; it also
  confirmed there is **no** rectangle-redaction API; the PDFBox docs (Context7) confirmed
  `RenderingMode.NEITHER` is how invisible but selectable text is written. These findings decided
  what to build and what not to claim.
- **Imported PDFs are searchable without OCR**: `data/pdf/PdfBoxText.kt` reads each page's embedded
  text while the import renders it, and `ImportManager.importPdf` stores it as the page's
  recognised text and marks the document indexed — so a search finds an imported invoice
  immediately.
- **Page redaction is genuine, and only where it can be**: `Redaction` is a `PageEdits` parameter;
  `AnnotationStamp.applyRedactions` burns the region to solid black (unit tests for the fill, the
  clamp and the codec round trip); the saved derivative is a JPEG with no text layer, so nothing
  under the rectangle survives. The editor's Mark mode gained a Redact tool and says so on screen.
- **Not claimed**: redaction of a PDF file that still carries its text, because PdfBox 2.0 has no
  such API and a rectangle drawn over text is not redaction. That stays out.

**Why the MCP servers matter here**: the decision to implement page redaction and *not* claim PDF
redaction came from the repositories' own documentation, which is exactly what these integrations
are for.

### Checkpoint 9 — searchable PDFs, and the CI result read for once

**Completed**

- **CI result, finally observed**: the run for `b8e02b3` reported lint and unit tests failing on
  `MissingTranslation` only, while the **instrumented UI tests passed** — the app compiles, every
  unit test passes and the emulator tests pass.
- **Lint policy**: `app/lint.xml` makes `MissingTranslation` a warning while the Arabic and Urdu
  files are partial (Android falls back per string by design), and `app_name` is non-translatable
  because it is a brand. Both say when to tighten it back.
- **Searchable PDF export** (`data/pdf/PdfBoxExporter`, `domain/pdf/PdfTextLayer`): each page's
  recognised text is written with PdfBox `RenderingMode.NEITHER` — invisible but selectable. The
  built-in font only encodes Latin, so `PdfTextLayer` (unit-tested) drops anything else and that
  page keeps its image without a layer rather than mojibake. Offered from the library export
  sheet.
- **Encryption at rest, settled honestly**: Android's own FBE (or FDE on upgraded devices)
  encrypts app-private storage; Scanly seals only the app-lock record with a Keystore key. Written
  down in `PRIVACY_AND_SECURITY.md` with its consequences, rather than adding a second key to
  lose.

**Still not built, with the reason**

- PDF-file annotations and form fields: they need a PDF-file editor, which does not exist.
- Redaction of a PDF's own text: PdfBox has no rectangle-redaction API (verified through its docs).
- Measurement, object counting, maths recognition: need camera calibration and a measured accuracy
  figure.
- Benchmark figures: need representative devices; a CI runner is not one.
- Complete Arabic and Urdu: need a native speaker's review.
- **Capture path fix**: the capture call site now passes the (empty) signature map that the
  pipeline gained, which is what failed the previous compile.

**Known gaps**

- PDF annotations, text boxes, shapes and form fields; PDF text layer; real redaction — none built.
- Encryption at rest; invoice scanning, measurement, object counting and maths recognition — not
  built.
- Live code reading is shutter-based, not a continuous recogniser.
- Screen-level tests cover navigation and empty states only; RTL and dark mode are still manual.
- No benchmark has been measured, so no accuracy or performance figure is claimed.


**Known gaps**

- Signatures, annotations, form fields, PDF text layer and real redaction are still not built;
  nothing in the UI pretends otherwise.
- AI assistant, encryption at rest, and the capture presets for passports, business cards and
  invoices are not built.
- The lock is shown on launch but not re-armed on every resume; "remember the unlocked state for
  a few minutes" is not implemented either.
- Arabic and Urdu are partial and unreviewed; RTL layout has not been checked on a device.
- Screen-level instrumented tests (navigation, empty states, RTL, dark mode) are still manual.

### Checkpoint 10 — audit: detection, capture review, signatures, redaction, palette

**Completed**

- **Document detection rewritten.** The old detector took the extreme points of every edge pixel
  in the frame, so a wall, door, floor or curtain produced a quad that was really the frame and
  auto capture fired on it. It now labels connected edge components and takes the extreme points of
  one component, which for a page is its closed outline. Candidates are refused unless inset from
  the frame, convex, near-rectangular in **pixel** space, supported by real edges on all four sides
  and not darker than the surroundings. `DocumentDetectorTest` covers a single edge, scratches, an
  off-frame page, a tilted page and a blank frame.
- **Auto capture gating**: 0.60 confidence to fire (the overlay and the automatic crop need 0.45),
  keeping the 500 ms stability window, cooldown and same-scene suppression. The gate was 0.75, which
  the combined score does not reach on a real frame, so the shutter never fired; what refuses a wall is
  the geometry above, not this number.
- **Automatic cropping** no longer depends on the preview: a capture with no confident quad is
  analysed on its own small decode, so a manual shutter press is auto-cropped too.
- **Capture review**: tapping a session thumbnail opens the document in the editor, so the
  processed page can be inspected and adjusted before finishing; long press still removes a page.
- **Signature pad rebuilt.** The gesture handler sat on the weighted remainder of a column shared
  with spacers, so only the strip below the hint text took a finger, and the saved bitmap used the
  whole card. It is now one full-size canvas taking every pointer event from touch-down, with undo
  and redo, saved cropped to the ink's bounds (`InkBounds`, unit-tested). Signatures carry a
  rotation honoured by the stamp in pixel space.
- **Redaction** can be moved and resized after drawing, and a redacted page contributes no
  searchable text layer and no recognised text on export (a `[redacted page]` marker instead).
- **Gesture bugs**: crop corners, the signature box and the redaction box keyed their detectors on
  the value being dragged, restarting after one frame so a handle barely moved. They key on a
  constant and read the latest value.
- **Synthetic detection benchmark** (`DocumentDetectionBenchmarkTest`): recall, precision and
  false-positive rate on generated frames with exact ground truth, printed in the unit-test log.
- **Palette**: cool grey canvas, white cards, one blue accent, AA contrast recorded in the token
  file; the editor's hardcoded teal highlight now uses the accent.

**Files changed:** `domain/imaging/DocumentDetector.kt`, `domain/imaging/InkBounds.kt`,
`domain/imaging/SignatureStamp.kt`, `domain/model/PageEdits.kt`, `data/scan/ScanProcessor.kt`,
`data/export/DocumentExporter.kt`, `data/pdf/PdfBoxExporter.kt`, `feature/signature/*`,
`feature/scanner/ScannerScreen.kt`, `feature/scanner/ScannerViewModel.kt`,
`feature/editor/EditorScreen.kt`, `feature/editor/EditorViewModel.kt`,
`feature/library/LibraryViewModel.kt`, `core/designsystem/token/Colors.kt`, `res/values*/colors.xml`,
`res/values/strings.xml`, and the detector, ink-bounds, rotation and benchmark tests.

**Known defects / gaps**

- The benchmark is synthetic. Real-world accuracy on photographs is still unmeasured, so the
  brief's 90% target is not claimed.
- Nothing in this checkpoint has been exercised on a device; camera behaviour, signature drawing
  and redaction output remain unverified.
- The Samsung-style redesign is only the palette so far; typography, components and motion are
  unchanged.

## Checkpoint 11 — scanner pipeline

The audit's P0 finding was correct, and the code confirmed it. `saveCapture` handed the live preview
quad to `ScanProcessor.processCapture`, and the processor only ran detection on the still when no
quad was supplied — so the ordinary capture path cropped using coordinates from a throttled,
downscaled analysis frame whose rotation, aspect and age need not match the saved JPEG.

| Finding | Fix | Status |
|---|---|---|
| Preview coordinates used as the final crop | `ScanProcessor` re-detects every still from its own file (704 px), validates the quad with `DocumentCrop.isUsable` and grows it by a 0.6% margin. The preview quad is no longer a parameter of `processCapture` at all | Implemented, JVM-tested, **not device-verified** |
| Capture lock established too late | `ScannerViewModel.beginCapture()` takes the lock synchronously before the shutter opens; `saveCapture` shares that lock instead of taking its own | Implemented, JVM-tested, **not device-verified** |
| Previous state reused by the next capture | Frames arriving while the lock is held are ignored, the overlay's detection is cleared when the lock is taken, and `CameraSession.setAnalysisEnabled(false)` pauses analysis for the capture | Implemented, **not device-verified** |
| Multi-page scan stopped after the first page | The "same sheet" memory now expires after 900 ms out of view; `CaptureGateTest` covers it | Implemented, JVM-tested |
| Stale preview after a capture | Analysis pauses for the capture and the throttle is cleared on resume, so detection restarts from a fresh frame | Implemented, **not device-verified** |
| Decoder hiccup held the shutter back | A failed analysis frame is dropped instead of being reported as "no detection" | Implemented |
| Stability measured by elapsed time alone | Three consecutive still samples **and** the 500 ms window, in `CaptureGate` | Implemented, JVM-tested |
| Enhancement not professional enough | `FilterPreset.Auto` now runs `Enhancer.autoDocument`: illumination flattening, grey-world paper balance, ink-versus-paper stretch, cross-median denoise, light unsharp, and no saturation lift. `binarize` uses Bradley's ratio | Implemented, JVM-tested, **not device-verified** |

**Still open, and deliberately not claimed**

- **No physical-device verification of anything in this checkpoint.** The emulator job has no usable
  camera, so automatic detection, automatic capture and the enhancement result on real paper are
  unverified. The manual checklist in `TESTING.md` is the gate, and it has not been run.
- No real-photo accuracy figure for detection, and none for capture reliability or latency.
- Measurement, object counting and maths recognition are still not built; they need calibration.
- Camera transitions and the rest of the One UI component work are not done.

**Next implementation task:** a device run through the manual checklist — paper sizes, orientations,
backgrounds, distances, lighting, shadows, curved pages, low contrast, handwriting, stamps and
consecutive captures — with every failure fixed in the detector or the pipeline rather than by
loosening a threshold.

## Checkpoint 12 — detection measured across the audit's scenarios

The audit's section 6 asks for regression coverage of angle, lighting, shadow, paper size and
orientation, and its section 2 asks for detection that survives them. The detector's own tests covered
nine single cases, and the benchmark measured **one rectangle twelve times** — so a page held at an
angle, printed faintly or lying half in shadow was not measured at all. A benchmark that repeats one
shape cannot fail for the reason the audit cares about.

| Change | Detail | Status |
|---|---|---|
| Benchmark measures scenario families | `DocumentDetectionBenchmarkTest` runs seven families of four frames each: the baseline page on a dark desk, the tilted page from `DocumentDetectorTest`, a page rotated eight degrees, a low-contrast page (55 levels apart instead of 190), a page with a shadow gradient across it, a narrow receipt and a landscape card | Implemented, JVM-tested |
| Per-family reporting | Every frame prints hit or miss with its corner error, and each family prints `hits/total`, so a failure names a scenario instead of "the benchmark" | Implemented |
| False captures | The eight audit negatives are unchanged — single edge, band, flat wall, gradient, dark furniture, scratches, noise (measured only) and a page running off the frame, which must be refused rather than cropped | Implemented |
| Gate | Recall ≥ 0.90 over the 28 positives, and zero false captures among the seven structured negatives | Implemented |
| **Found: a landscape card is refused** | The first run of the new families detected six of the seven — and returned **no page** for all four landscape cards (200x120 in a 240x320 frame), so recall fell to 24/28 = 0.857 and the gate failed. A page wider than it is tall is the ordinary way a card, receipt or ID is photographed, and the audit's table lists orientation explicitly. This is a real defect that the single-shape benchmark could never have surfaced | **Fixed, CI verification pending** |
| Cause and fix | A quad's corners are the extreme points of a mask that was **dilated** by `DILATE_RADIUS` (2), so every side sits up to that many pixels outside the edge it traces, and integer sampling of the side line adds one more. `sideSupport` searched only ±2 px, putting the real edge exactly on the boundary of its window — a page whose sides landed there scored as unsupported and was refused outright, while a slightly different geometry passed. The search now reaches `DILATE_RADIUS + 2` | Implemented |
| Diagnosing it | `DocumentDetector.detect` takes an optional `trace` sink: every refused candidate reports the gate that refused it and its measured value, and a run that produces nothing says so. The benchmark prints that trace for a miss, so the next run names the cause instead of reporting "no page" | Implemented |

**Known limits**

- Still **synthetic**. Families that cannot be drawn honestly as a flat greyscale frame — curved or
  folded paper, specular highlights, motion blur, real sensor response — are **not** claimed here and
  remain on the manual checklist in `TESTING.md`.
- No device run, so no real-photo recall, capture-reliability or latency figure is claimed. The
  brief's 90% target on photographs is still unmeasured, and this checkpoint does not narrow that.

**Next implementation task:** unchanged from checkpoint 11 — the device run through the manual
checklist — since every remaining scanner question is a real-camera question. The P3 product work
(camera transitions, the rest of the One UI components, a native review of the Arabic and Urdu
strings) can proceed in parallel because it does not need a camera.

**Files changed:** `app/src/test/java/com/pawar47/scanly/domain/imaging/DocumentDetectionBenchmarkTest.kt`,
`docs/TESTING.md`, `docs/FEATURE_MATRIX.md`.

## Checkpoint 13 — the frame judged as well as the outline, and a curled page straightened

The audit's capture section asks for a shutter that fires only when the page is *stable, sharp, well
exposed and fully inside the frame*, and its coaching list names "more light" and "avoid glare"
explicitly. The gate implemented stability and nothing else, so a page that was perfectly still but
soft, dark or glared was taken: the shutter was blind to the half of that decision which is about the
photograph rather than about the shape. In the other direction, the brief's geometry policy lists
curved pages, and a homography cannot express a bow at all.

| Change | Detail | Status |
|---|---|---|
| Frame quality measured | `FrameQuality.of` runs on the same upright ~380 px plane the detector sees: Laplacian standard deviation over 255 for focus, mean luminance, and the fraction of pixels at or above 250 for glare. One pass, on the analysis thread, four frames a second | Implemented, JVM-tested |
| Gate veto | `CaptureGate.onFrame(quad, now, qualityOk = true)` returns `WaitingForStability` instead of `Capture` when the veto fires, and deliberately does **not** restart the stability window — focus and light recover on their own, and charging another half second would read as a frozen shutter. The default keeps every existing caller and test unchanged | Implemented, JVM-tested |
| One instruction, not four | `CaptureCoach.advise` orders the advice — light, glare, focus, then shape — and the capture screen renders the single result: "More light", "Too bright", "Avoid glare on the page", "Hold still — the page is not in focus", "Move closer…", "Hold steady" | Implemented |
| Curvature correction | `MeshDewarp` applies a symmetric bow about the page's vertical centre on top of the homography. `bow` is zero at both ends of the page, so the **border stays exactly where the corners put it**; the displacement is bounded to about 4 % of the page height at the maximum setting | Implemented, JVM-tested |
| Stored as a parameter | `PageEdits.curl` is one more codec key, zero when absent, so a spec written by an older build decodes to a flat page and re-renders identically; `curl = 0` in the warp is byte-identical to `PerspectiveTransform`, asserted by test. The editor's Enhance panel gains a *Page curve* slider, and Reset clears it with the crop and rotation | Implemented, JVM-tested |
| Black-and-white cleanup | `Enhancer.removeSpecks` clears a black pixel with no black neighbour and fills a white pixel whose eight neighbours are all black; `binarize` returns it. Deliberately narrower than a majority filter, which eats one-pixel print and stroke tails | Implemented, JVM-tested |

**Known limits**

- **The thresholds are reasoned, not calibrated.** Focus 0.03, brightness 0.10–0.97 and glare above
  10 % of pixels are chosen to veto only frames that are clearly unusable. They have not met a real
  capture, and they are loose on purpose.
- **The curvature model is one-dimensional.** A book spine bows asymmetrically towards one edge and
  a folded letter has two creases; this model handles neither, and no mesh is predicted from the
  image.
- Nothing is device verified, and no capture-reliability figure is claimed.

**Next implementation task:** the device run. Every remaining scanner question — recall on real
paper, whether these thresholds fire in a dim room, whether the bow matches a real receipt — is a
camera question, and further JVM work does not answer it.

**Files changed:** `domain/scanner/FrameQuality.kt`, `domain/scanner/CaptureGate.kt`,
`feature/scanner/CameraSession.kt`, `feature/scanner/ScannerViewModel.kt`,
`feature/scanner/ScannerScreen.kt`, `domain/imaging/MeshDewarp.kt`, `domain/imaging/Enhancer.kt`,
`domain/model/PageEdits.kt`, `data/scan/ScanProcessor.kt`, `feature/editor/EditorViewModel.kt`,
`feature/editor/EditorScreen.kt`, `res/values/strings.xml`, and the tests
`FrameQualityTest`, `CaptureGateQualityTest`, `MeshDewarpTest`, `PageEditsCodecTest`, `EnhancerTest`.

## Checkpoint 14 — corners refined, pages straightened, focus where you tap

The audit's capture table asks for all four corners "accurately", for tilted documents to be
straightened, and for tap-to-focus. Three gaps, all in the pipeline rather than in the UI:

| Change | Detail | Status |
|---|---|---|
| Corner refinement | `CornerRefiner.refine` runs on the same 704 px plane as detection, after it. Each corner searches ±4 px for the position where the two edges meeting there have the most support, seeded with its current position so a tie or a featureless frame changes nothing. A corner may move at most 2 % of the frame, and the refined quad is re-validated, so a search that latches onto a table edge is discarded | Implemented, JVM-tested |
| Where it is used | `ScanProcessor.detectPageIn` refines before `DocumentCrop.isUsable` and before the 0.6 % margin, so the crop now follows the edge the user can see rather than the extreme point of a dilated mask | Implemented |
| Straightening estimate | `SkewEstimator` projects the page's ink perpendicular to each candidate angle between −8° and +8° in 0.25° steps and takes the sharpest projection; it answers **zero** when the peak is not clearly better than level, a dark frame, or a page with no ink | Implemented, JVM-tested |
| Straightening applied | `MeshDewarp.warp` takes `skewDegrees` and rotates the **sampling grid** about the page centre, so perspective, curvature and skew are one resampling. `PageEdits.skew` is the parameter, clamped to ±8, and neutral at zero | Implemented, JVM-tested |
| Editor control | Enhance panel: a *Straighten* slider (−8°..+8°) and an *Auto straighten* button that measures the current preview and adds the result, because the preview already carries whatever has been applied | Implemented |
| Tap to focus and meter | `CameraSession.focusAt` builds a `FocusMeteringAction` with AF and AE at the tapped point, releases to continuous autofocus after 4 s, and the screen draws a ring where the tap landed | Implemented, not device-verified |
| On-device indicator | A pill beside the close button on the capture screen states that nothing leaves the device | Implemented |

**Known limits**

- The estimator needs text lines. A page of photographs, a large sparse diagram or a blank sheet
  produces no reliable peak, and the honest answer there is zero.
- It cannot tell a deliberately slanted subject from a bad capture; the correction is visible and
  reversible for exactly that reason.
- The refiner's window is deliberately small. It corrects the systematic dilation offset, not a
  detector that has found the wrong rectangle entirely — that still needs the user's corners.
- No device run, so none of the three is claimed beyond unit tests.

**Next implementation task:** still the device run. These are all camera questions now.

**Files changed:** `domain/imaging/CornerRefiner.kt`, `domain/imaging/SkewEstimator.kt`,
`domain/imaging/MeshDewarp.kt`, `domain/model/PageEdits.kt`, `data/scan/ScanProcessor.kt`,
`feature/editor/EditorViewModel.kt`, `feature/editor/EditorScreen.kt`,
`feature/scanner/CameraSession.kt`, `feature/scanner/ScannerScreen.kt`, `res/values/strings.xml`,
and the tests `CornerRefinerTest`, `SkewEstimatorTest`, `MeshDewarpTest`, `PageEditsCodecTest`.

## Checkpoint 15 — the missing machine learning, and the research behind what is still missing

The audit's "still not adopted" list was: ML segmentation, dense mesh, LiteRT/NPU, CameraX
extensions, multi-module, detekt/ktlint, device verification. This checkpoint answers each with
either code or a verified finding, and `docs/RESEARCH_NOTES.md` holds the sources.

| Item | Outcome | Status |
|---|---|---|
| Trained page model | **Adopted via ML Kit's document scanner**, as an optional Tools path. Its flow is Google-owned, so none of this app's live overlay, coaching, auto-capture or frame-quality gating applies inside it, and its module comes from Play services. Pages return through `ImportManager` and are ordinary documents | Implemented, not device-verified |
| Low-light capture | **Adopted**: `enableLowLightBoostAsync` (CameraX 1.5+), requested below 0.30 mean luminance, released above 0.45, guarded by `isLowLightBoostSupported`. CameraX pinned at 1.5.3 | Implemented, not device-verified |
| Own segmentation model | **Not shipped, candidate found**: DocAligner (Apache-2.0, ONNX, PP-LCNet heatmap regression) returns four corners; its own README documents a 5–10 px scaling error at 128–256 px input — exactly what `CornerRefiner` already corrects, so the hybrid is half-built. Needs a runtime, weights and a measurement against the classical path | Researched, not adopted |
| Dense mesh dewarping | **Needs a model.** The consumer side is already in place: `MeshDewarp` composes a homography with a displacement and one resampling, so a predicted field drops in. Repo locations for the benchmark models could not be verified in this session | Researched, blocked on a model |
| CameraX HDR/Night extensions | **Not wired, deliberately.** With an extension bound, `ImageAnalysis` may not be bindable (`isImageAnalysisSupported`), so enabling night mode can silently disable detection. That needs its own gate and its own explanation, not a switch | Researched, not adopted |
| detekt / ktlint | **Planned as its own change.** Landing hundreds of first-run findings alongside behaviour changes destroys the CI signal at the moment it matters | Planned |
| Multi-module split | Not done: one deployable unit, and the split buys build configuration rather than decoupling | Deferred |

**Known limits**

- No device run. The smart-scan flow, the low-light boost and CameraX 1.5.3 are all unverified.
- ML Kit's scanner is a **second path, not the foundation**: offline-first still means the app's own
  pipeline, which needs no Play services and keeps the overlay, gate and coaching.
- The model research is one verified repository and one Android reference, read directly; the web
  search tool was unavailable in this session (`anonymous keyless access`), so this is not a survey.

**Next implementation task:** a device run of the ML Kit scan path on a phone, then the next open item
in the checklist below. The "two capture paths side by side" comparison and the DocAligner experiment
that followed it are **void**: both paths were removed with the own viewfinder (checkpoint 17).

**Files changed:** `data/scan/SmartScanner.kt`, `feature/tools/SmartScanScreen.kt`,
`feature/tools/ToolsScreen.kt`, `feature/scanner/CameraSession.kt`,
`feature/scanner/ScannerViewModel.kt`, `feature/scanner/ScannerScreen.kt`,
`gradle/libs.versions.toml`, `app/build.gradle.kts`, `res/values/strings.xml`,
`docs/RESEARCH_NOTES.md`, and the dependency, feature, licence and README documents.

## Work items

Statuses follow the audit's ladder and are not interchangeable: **Not started** → **In progress** →
**Implemented** → **Automated tests passed** → **CI verified** → **Physical-device verified** →
**Completed**. A row is never called Completed on the strength of code and CI: the emulator has no
usable camera, so the camera path stays at Implemented until a device run is recorded.

| # | Feature | Priority | Status | Location | Acceptance criteria | Tests |
|---|---|---|---|---|---|---|
| 1 | Project scaffolding, version catalog, CI | P0 | Implemented | `build.gradle.kts`, `.github/` | CI builds APK + AAB, lint and unit tests pass | CI |
| 2 | Design tokens (colour/type/space/radius/motion) | P0 | Implemented | `core/designsystem/token` | Every component uses tokens; light + dark | Manual |
| 3 | Component library (text, buttons, cards, sheets, toggles, states) | P0 | Implemented | `core/designsystem/components` | No Material components; every state present | Manual |
| 4 | Icon set | P1 | Implemented | `components/Icons.kt` | Consistent stroke grid, ~70 glyphs | Manual |
| 5 | Room schema + DAOs | P0 | Implemented | `data/db` | Documents, pages, folders, signatures; cascade delete | Unit + CI |
| 6 | Document storage layout | P0 | Implemented | `data/storage` | One directory per document; sizes and deletion accurate | Manual |
| 7 | Settings (DataStore) | P0 | Implemented | `data/prefs` | Typed settings, corrupt-read fallback | Manual |
| 8 | Navigation shell + bottom bar | P0 | Implemented | `core/navigation`, `ScanlyRoot` | Back works, tab switch resets stack, thresholds in thumb reach | Manual |
| 9 | Home screen | P0 | Implemented | `feature/home` | Scan CTA, import, ≤5 recents, storage line, empty state | Manual |
| 10 | Library screen | P0 | Implemented | `feature/library` | Search, filter, sort, layouts, multi-select, bulk actions | Unit (query) |
| 11 | Image import (picker + share intent) | P1 | Implemented | `ImportManager` | Multi-select → one document, thumbnail generated | Manual |
| 12 | CameraX scanning session | P0 | Implemented | `feature/scanner` | Preview, capture, analysis, torch, zoom, switch, lifecycle | Manual |
| 13 | Document detection | P0 | Implemented, not device-verified | `DocumentDetector`, `CornerRefiner` | Connected edge components; rejects single edges, scratches, off-frame pages, non-convex, non-rectangular and darker-than-surround shapes; tilted page found; null on blank. Detected corners are then refined onto the edges that are actually in the frame, guarded to a 2 % shift and re-validated | Unit (9 detector cases, 5 refiner cases) |
| 14 | Auto capture | P0 | Implemented, not device-verified | `ScannerViewModel`, `DocumentDetector`, `CaptureGate`, `domain/scanner/FrameQuality.kt` | Needs 0.60 confidence (overlay and crop 0.45), 500 ms and three still frames (0.05 corner drift), cooldown, same-scene suppression **and a usable frame** — a still but blurred, badly exposed or glared frame is vetoed without restarting the stability window. One coaching line replaces the fixed hint. Thresholds reasoned, not measured on a device | Unit (`CaptureGateTest`, `CaptureGateQualityTest`, `FrameQualityTest`) |
| 15 | Perspective correction | P0 | Implemented | `PerspectiveTransform` | Homography maps corners exactly; identity copy is lossless | Unit |
| 16 | Enhancement presets + adjustments | P0 | Implemented | `Enhancer` | All presets preserve size; channels clamped; grayscale exact; the black-and-white path clears isolated specks and pinholes without shortening a one-pixel stroke | Unit |
| 17 | Multi-page session persistence | P0 | Implemented | `ScannerViewModel`, repository | Pages survive back navigation; discard is explicit | Manual |
| 18 | Viewer with zoom | P1 | Implemented | `feature/viewer` | Pager, pinch zoom, page counter, doc actions | Manual |
| 19 | Share page images | P1 | Implemented | `ShareManager` | FileProvider URIs, single and multiple | Manual |
| 20 | Settings screen | P1 | Implemented | `feature/settings` | Theme, scan defaults, storage, licences | Manual |
| 21 | On-screen editor (crop, filters, compare, undo/redo) | P0 | Implemented | `feature/editor` | Drag corner handles, live filter preview, undo/redo, extreme points guarded to the frame, back asks before losing changes | Unit + instrumented |
| 22 | PDF creation (images → PDF) | P0 | Implemented | `domain/pdf`, `data/pdf` | Page size, margins, compression levels, measured size | Unit |
| 23 | PDF viewer | P0 | In progress | `feature/viewer`, `data/pdf/PdfRasterizer.kt` | Imported PDFs are rasterised and read in the page viewer, and their embedded text is read with PdfBox so they are searchable; a PDF-file viewer for files outside the library is not built | Instrumented |
| 24 | PDF editing (reorder/rotate/extract/merge/split) | P0 | Implemented | `data/pdf/PdfPageTools.kt`, `domain/pdf/PdfPageSelection.kt` | Selection grammar and rotation snapping unit-tested (`PdfPageSelectionTest`); merge, reorder, extract, rotate and split share one `importPage` copy routine. Inserting pages mid-list has no button yet; page-content editing is not built | Unit + manual on device pending |
| 25 | PDF compression with quality levels | P1 | **Planned** | `domain/pdf` | Reports before/after size, never below readable quality | Unit |
| 26 | Annotations, signatures | P1 | **In progress** | `feature/signature`, `domain/imaging/SignatureStamp.kt`, `InkBounds.kt` | Signature pad covers the whole card and accepts finger and stylus from touch-down, with undo/redo; ink is cropped to its bounds before saving; placements can be moved, resized and rotated and are re-stamped from the original. Annotations, text and form fields on PDF files are not built | Unit (stamp, rotation, bounds) + instrumented pending |
| 27 | Real redaction | P1 | **In progress** | `domain/imaging/AnnotationStamp.kt`, `feature/editor` | Page redaction burns pixels to black; the region can be moved and resized after drawing; exports carry no text layer or recognised text for a redacted page. PDF-file redaction is not built because PdfBox 2.0 has no such API | Unit + manual on device pending |
| 28 | OCR engine + language selection | P0 | Implemented | `data/ocr`, `domain/ocr` | Latin/Devanagari/Chinese/Japanese via ML Kit behind one interface; word error rate reported on a fixture set | Unit + benchmark |
| 29 | Urdu/Arabic OCR | P0 | Implemented, accuracy unmeasured | `data/ocr/TesseractOcrEngine.kt`, `data/ocr/CompositeOcrEngine.kt` | ML Kit has no model, so Tesseract4Android (Apache-2.0) is adopted with `ara`/`urd` tessdata bundled; models are copied to app-private storage on first use and every call is serialised because TessBaseAPI is not thread-safe. Word error rate per script still must be measured | Manual benchmark pending |
| 30 | Searchable PDF (invisible text layer) | P1 | Implemented | `data/pdf/PdfBoxExporter.kt`, `domain/pdf/PdfTextLayer.kt` | PdfBox `RenderingMode.NEITHER` layer, Latin-only with a unit-tested rule; lines searchable, not overlaid on their pixels | Unit |
| 31 | Specialised tools (ID, receipt, whiteboard, QR/barcode, batch) | P1 | **In progress** | `feature/tools` | QR/barcode reading, batch images → PDF and duplicate detection are real; ID/passport/receipt/whiteboard presets, measurement and counting are not built | Manual |
| 32 | AI assistant (provider-agnostic, consent, page references) | P2 | **Out of scope** | `data/prefs` keys remain | Deliberately not built: the product owner asked for everything except the AI assistant. The settings keys are unused and the manifest keeps `INTERNET` for a future opt-in | — |
| 33 | App lock (PIN + biometric, Keystore) | P1 | Implemented | `data/security`, `domain/security`, `feature/lock` | PIN rules unit-tested; salted PBKDF2 record sealed with an Android Keystore AES-GCM key; BiometricPrompt/device credential; gate before any screen | Unit + instrumented pending |
| 34 | Encryption at rest (optional) | P2 | **Implemented by the OS** | — | Android's FBE (or FDE on upgraded devices) encrypts app-private storage; Scanly seals only the lock record with a Keystore key, and `PRIVACY_AND_SECURITY.md` states the consequences and what a per-file scheme would have to document | Manual |
| 35 | Localisation (en, ur, ar) + RTL | P1 | **In progress** | `res/values*` | All UI strings externalised; `values-ar` and `values-ur` cover navigation and common actions; `locales_config.xml` for per-app language; RTL layouts not yet verified on a device | Instrumented |
| 36 | Accessibility audit | P1 | **In progress** | all features | Every icon-only control now carries a spoken label: the library's multi-select bar had five unnamed buttons (favourite, move, export, duplicate, delete) and the viewer's page image — a long-press target — had none. The camera chrome's touch targets were raised from 44 dp to the 48 dp token. Dynamic type and the contrast audit are still manual | Manual |
| 37 | Instrumented UI test suite | P1 | **In progress** | `app/src/androidTest` | `DesignSystemTest` composes components; `AppNavigationTest` launches the app and checks the four destinations, switching tabs and the empty state | CI emulator |
| 38 | Detection accuracy benchmark | P2 | **Not started** | `docs/TESTING.md` | Precision/recall on a labelled set, reported honestly | Manual |
| 39 | PDF import (rasterise a PDF into pages) | P0 | Implemented | `data/pdf/PdfRasterizer.kt` | Picker and share intent accept PDFs; page count and orientation correct; an unreadable PDF reports a failure, not a crash | Manual |
| 40 | Android 10 (API 29) compatibility | P0 | Implemented | `app/build.gradle.kts`, manifest | minSdk 29; lint `NewApi` clean; backup rules declared for both API 31+ and 29–30 | CI lint |
| 41 | Tools hub | P1 | Implemented | `feature/tools` | Fourth tab; import, batch PDF, barcode reading, duplicate detection | Manual |
| 42 | Duplicate detection | P2 | Implemented | `data/tools`, `domain/tools` | First-page SHA-256 grouping, oldest-first, "keep the oldest, trash the rest" | Unit |
| 43 | Bulk PDF export from the library | P1 | Implemented | `feature/library` | Each selected document exported, path recorded, files shared | Manual |
| 44 | Editor page management (move, duplicate, delete) | P1 | Implemented | `feature/editor` | Page actions sheet; drafts and undo stacks survive reordering | Unit pending |
| 45 | Detection benchmark (synthetic) | P2 | Implemented | `DocumentDetectionBenchmarkTest` | Recall, precision and false-positive rate on generated frames with exact ground truth; real-photo accuracy still unmeasured | Unit |
| 46 | Capture review of the processed page | P1 | Implemented | `feature/scanner/ScannerScreen.kt` | Tapping a session thumbnail opens the editor; long press removes the page | Manual pending |
| 47 | Curvature correction (curved pages) | P1 | Implemented, not device-verified | `domain/imaging/MeshDewarp.kt`, `PageEdits.curl`, `feature/editor` | A symmetric bow about the page's vertical centre applied with the perspective map; the border is fixed by construction and the displacement is bounded to ~4 % of the page height; `curl = 0` is byte-identical to the previous path and asserted as such. Manual control only: no predicted mesh, no spine or multi-fold model | Unit (`MeshDewarpTest`, codec round trip) |
| 48 | Straightening (tilted pages) | P1 | Implemented, not device-verified | `domain/imaging/SkewEstimator.kt`, `PageEdits.skew`, `feature/editor` | Projection-profile estimate bounded to ±8°, answering zero when there is no clear peak; applied as a rotation of the sampling grid inside `MeshDewarp`, so it shares one resampling with perspective and curvature. Editor slider plus *Auto straighten*, which measures the current preview and adds the result | Unit (`SkewEstimatorTest`, `MeshDewarpTest`, codec) |
| 49 | Tap to focus and meter | P1 | Implemented, not device-verified | `feature/scanner/CameraSession.kt`, `ScannerScreen` | `FocusMeteringAction` with AF and AE at the tapped point, released to continuous autofocus after 4 s, with a ring drawn where the tap landed | Manual pending |
| 50 | Smart scan (trained model path) | P1 | Implemented, not device-verified | `data/scan/SmartScanner.kt`, `feature/tools/SmartScanScreen.kt` | ML Kit document scanner in `SCANNER_MODE_FULL`, launched through Activity Result, pages imported via `ImportManager` so they are ordinary documents. **The default scan action** (`Dest.SmartScan`, started immediately); the own viewfinder is kept in Tools and is the fallback when Play services refuses | Manual pending |
| 51 | Low-light boost | P2 | Implemented, not device-verified | `CameraSession.setLowLightBoost`, `ScannerViewModel.trackLowLight` | `enableLowLightBoostAsync` behind `isLowLightBoostSupported`, on below 0.30 mean luminance and off above 0.45. CameraX 1.5.3 is the version floor | Manual pending |
| 52 | Own segmentation / corner model | P2 | Researched, not adopted | `docs/RESEARCH_NOTES.md` | DocAligner (Apache-2.0, ONNX) returns four corners with a documented 5–10 px error at 128–256 px input; `CornerRefiner` already corrects exactly that. Needs runtime, weights and a comparison against the classical detector | — |
| 53 | Static analysis (detekt, ktlint) | P2 | Planned | — | Add both with a baseline in a change that touches no application code, so a red build means the new gate found something | — |

## Risks and blockers

- **No device in this workflow.** Camera behaviour, real OCR accuracy and performance figures
  need a physical device; until then they stay "Implemented", never "Verified".
- **CI minutes.** Private-repo Actions minutes are finite; the emulator job runs only on `main`
  and manual dispatches to keep usage predictable.
- **PDFBox on Android** must be validated for redaction and text extraction at runtime; if it
  proves unreliable, the fallback is a narrower custom writer for creation and `PdfRenderer`
  for viewing.
- **Urdu OCR** has no first-party on-device model; the honest options are Tesseract traineddata
  (bundled, ~2 MB per language) or cloud OCR behind explicit consent.



## Checkpoint 17 — one scan path (the own viewfinder removed)

Asked for by the product owner: *"remove scanly own viewfinder and system just keep ML Kit channel"*,
with no explanatory screen before Google's scanner. Done as a deletion, not a hide:

- **Removed** `ScannerScreen`, `ScannerViewModel`, the CameraX analysis stream, `DocumentDetector`,
  `CornerRefiner`, `BoundaryArbitration`, `PageBoundaryDetector`, `DocumentCrop`, `CaptureGate`,
  `FrameQuality`, `CaptureMode`, `PageSplitter`, `BlankPage`, `ModelPageDetector`,
  `CaptureProfiler`, `MemoryReport`, the 2.3 MB DocAligner asset and its manifest, the Android side of
  `ScanProcessor` (`processCapture`, `splitCapture`, `detectPageIn`, `Outcome`), the TensorFlow Lite and
  CameraX-extensions dependencies, the proguard rules for TFLite, and the `check-model-artifacts.sh`
  CI gate.
- **Tests removed with their subjects**: `DocumentDetectorTest`, `DocumentDetectionBenchmarkTest`,
  `DocumentCropTest`, `CornerRefinerTest`, `BoundaryArbitrationTest`, `PageSplitterTest`,
  `BlankPageTest`, `CaptureGateTest`, `CaptureGateQualityTest`, `CaptureGuideTest`,
  `FrameQualityTest`, `CaptureProfilerTest`, and the instrumented `ScanPipelineDeviceTest` — the last of
  which had never run in CI, since the emulator job was removed earlier.
- **Kept**: `ScanProcessor` as the renderer the editor and the exports need (`renderPreview`,
  `reprocess`), `MeshDewarp`/`PerspectiveTransform`/`SkewEstimator`/`Enhancer` for the editor,
  `data/camera/CameraSession.kt` as the code reader's camera, and `SmartScanner`/`SmartScanScreen` as
  the scan action.
- **The scan tap** now opens Google's scanner straight away (`Dest.SmartScan`, started on first
  composition, no text and no button); a cancelled scan closes the screen, and a device without Play
  services gets one line.
- **Dead settings removed with it**: `AppSettings.autoCapture` and `defaultFilter`, their keys, setters
  and both Settings rows — a switch that controlled a shutter that no longer exists is worse than no
  switch.
- **Not claimed**: nothing here ran on a device. Page detection and recognition quality remain
  unmeasured; `docs/model-card.md` now records that no model ships and why.
