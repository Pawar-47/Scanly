# Changelog

## [0.2.0] — editor, PDF and OCR (checkpoint 2)

Engineering milestone. Not a store release.

### Added

- **On-screen editor** (`feature/editor`): page strip, crop with four draggable corner handles
  over the untouched original, live enhancement preview rendered through the same pipeline that
  saves, rotate, brightness/contrast sliders, hold-to-compare, per-page undo/redo, unsaved-change
  guard, and a save that rebuilds each changed page from its original.
- **PDF export** (`domain/pdf/PdfLayout`, `data/pdf/PdfExporter`): A4, Letter and Fit-to-page with
  the sheet orientation following the capture, centred margins, high/balanced/small compression,
  scratch-file write then move, recorded `pdfPath`, share sheet on success, non-blocking failure
  notice.
- **PDF import** (`data/pdf/PdfRasterizer`): a picked or shared PDF is rendered page by page with
  the platform `PdfRenderer` and stored as a normal document, so it can be viewed, cropped,
  enhanced and exported again. The picker and the `ACTION_SEND` filter now accept PDFs.
- **PDF settings** in Settings: default page size and compression.
- **On-device OCR** (`data/ocr`, `domain/ocr`): ML Kit recognisers behind a `TextOcrEngine`
  interface for Latin, Devanagari, Chinese and Japanese; whole-document recognition that stores
  text per page and feeds the existing library search; a text sheet with copy and share; language
  toggles in Settings. Urdu and Arabic are reported as unsupported because no on-device model
  exists, and the UI says so.
- **Tests**: `ImageOpsRotateTest` (non-square ARGB rotation), `PdfLayoutTest` (page geometry and
  compression levels) and `OcrTextTest` (text normalisation, joining, previews, script support).

### Changed

- `ScanProcessor` is now one pipeline for capture, preview and editor saves; page derivatives have
  deterministic paths and stale derivatives are deleted.
- `PdfPageSize` and `PdfQuality` moved from `data/prefs` to `domain/pdf`.
- `ViewerViewModel` gained PDF export state; the viewer exposes export in the toolbar and the
  actions sheet.

### Fixed

- CI static analysis failed on `CameraSession` because it read the experimental
  `ImageProxy.image` accessor; it now reads `ImageProxy.planes`.
- `ImageOps.rotateArgb` used the source row stride for rotated output, which corrupted rotation of
  any non-square image; the mapping and stride are corrected and covered by tests.

### Known limitations

- Camera behaviour has not been validated on a physical device.
- PDF support is creation only: no PDF viewer, import, page operations, text layer, annotations,
  signatures or redaction yet.
- An exported PDF is not invalidated automatically when its pages change later.
- No OCR, specialised tools, AI assistant, app lock or encryption at rest.
- English only; Urdu and Arabic translations are pending.
- No detection-accuracy, performance or crash-free-session measurements have been taken, and
  none are claimed.

## [0.1.0] — foundation + scanner (checkpoint 1)

First engineering milestone. Not a store release.

### Added

- **Design system**: colour, typography, spacing, radius, elevation, motion and icon tokens;
  text, button, card, pill, badge, sheet, dialog, input, toggle, empty/loading/error components;
  ~70 original glyphs; light and dark palettes; no Material 3 anywhere.
- **Data layer**: Room schema (documents, pages, folders, signatures), DataStore settings,
  per-document storage directory, repositories, import manager, share manager, manual DI.
- **Imaging**: greyscale operations, separable box blur, Sobel, summed-area tables, document
  detector with plausibility validation, homography perspective correction with bilinear
  resampling, enhancement presets (Auto, Magic colour, Grayscale, Black & white, Shadow-free,
  Brighten) and manual brightness/contrast/exposure/sharpness.
- **Scanner**: CameraX preview, analysis and capture; live page-edge overlay; auto capture with
  500 ms stability, cooldown and same-scene suppression; torch, pinch zoom, camera switch;
  multi-page session with per-page processing; permission and error states; keep/discard sheet.
- **Library**: search by name/tag/recognised text, filters, sort, grid/list, multi-select with
  bulk favourite/move/duplicate/trash/restore/delete, folder creation and move targets.
- **Home**, **viewer** (pager, pinch zoom, page deletion, rename, favourite, share) and
  **settings** (theme, auto capture, default enhancement, image quality, storage, licences).
- **CI/CD**: lint, unit tests, debug APK, release APK, release AAB, androidTest compilation,
  `apksigner` verification, artifact upload, licence-inventory and secret policy jobs, emulator
  job, tag-driven release workflow with optional keystore secrets.
- **Tests**: edits codec, library query, homography/warp, detector and enhancer (JVM).
- **Docs**: README, architecture, feature matrix, master work plan, testing, privacy and
  security, build and release, dependency inventory, open-source inventory.

### Known limitations

- Camera behaviour has not been validated on a physical device.
- No OCR, no PDF engine, no on-screen editor, no specialised tools, no AI assistant, no app
  lock, no encryption at rest.
- English only; Urdu and Arabic translations are pending.
- No detection-accuracy, performance or crash-free-session measurements have been taken, and
  none are claimed.
