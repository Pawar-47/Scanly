# Implementation Status

Updated after every completed milestone and every blocked or deferred item.

## Current phase

Milestone 11 (CI, release, documentation) — with Milestone 3 now complete: the classical detector **and** a
bundled trained model, arbitrated between. Milestone 9 stays blocked on physical hardware.

## How to read the statuses

The ladder is the audit's, and the rungs are not interchangeable:

**Not started** → **In progress** → **Implemented** → **Automated tests passed** →
**CI verified** → **Physical-device verified** → **Completed**.

No row claims **Physical-device verified** on the strength of code and CI. Device runs belong to the
product owner, who tests on their own hardware whenever they choose: **they are not a gate on this work**,
and nothing here waits for one. A device run is recorded in `docs/TESTING.md` when it happens; until then a
row says exactly what it is — implemented, and backed by the tests it names.

## Completed

- [x] Single deployable Android project: Kotlin, Compose, CameraX, Room, DataStore, WorkManager
      (`app/`, `gradle/libs.versions.toml`)
- [x] Design system of this app's own (no Material 3) with colour, type, spacing and radius tokens
- [x] CI pipeline: lint, unit tests, debug APK, release APK, release AAB, instrumented tests on an
      emulator, licence-inventory and secret checks (`.github/workflows/ci.yml`)
- [x] Classical page detector with geometric gates and synthetic before/after tests
      (`domain/imaging/DocumentDetector.kt`)
- [x] Corner refinement onto the edges actually in the frame (`CornerRefiner.kt`)
- [x] Perspective correction, curvature correction, straightening in one resampling
      (`PerspectiveTransform`, `MeshDewarp`, `SkewEstimator`)
- [x] CameraX capture pipeline: preview, analysis, capture, torch, zoom, tap-to-focus and meter,
      low-light boost, lifecycle and error recovery (`feature/scanner/*`)
- [x] Capture gating: stability, confidence, frame-quality veto, coaching
      (`CaptureGate`, `FrameQuality`)
- [x] Enhancement presets with illumination flattening, shadow removal, denoise, conservative
      sharpening, adaptive thresholding and speck cleanup (`Enhancer.kt`)
- [x] On-device OCR for six scripts, per-page storage and re-run (`data/ocr/*`, `OcrProcessor`)
- [x] Searchable-PDF text layer written with PdfBox (`PdfBoxExporter`, `PdfTextLayer`)
- [x] Local library: documents, pages, folders, tags, favourites, trash, search, sort, filter,
      multi-select, duplicate detection (`data/db`, `data/repo`, `feature/library`)
- [x] Non-destructive editing as parameters (`PageEdits`, `PageEditsCodec`) with per-page undo/redo
- [x] Export: PDF, searchable PDF, JPEG, PNG, text, ZIP, DOCX; PDF page tools
      (merge, reorder, extract, rotate, split) (`data/export`, `data/pdf`)
- [x] Signatures, highlights, ink, notes, page redaction — all parameters, all reversible
- [x] App lock: PBKDF2 record sealed with an Android Keystore key, PIN or biometrics
- [x] Optional ML path with a trained model (ML Kit document scanner) beside the classical one
- [x] Named dispatchers for camera, inference, image, OCR and I/O
      (`core/common/di/AppDispatchers.kt`)
- [x] Privacy-safe structured logging with path and URI redaction
      (`core/common/log/ScanlyLog.kt`)
- [x] Model-artifact integrity gate in CI (`.github/scripts/check-model-artifacts.sh`)

- [x] **A bundled trained model.** DocAligner `lcnet100` FP16 (2,434,328 bytes, Apache-2.0 weights,
      MIT-licensed TFLite export) runs through TensorFlow Lite on the same analysis plane as the classical
      detector, behind `PageBoundaryDetector` and arbitrated by `BoundaryArbitration`
      (`data/scan/ModelPageDetector.kt`, `domain/imaging/BoundaryArbitration.kt`). Its tensor contract is
      checked at load time, its output is validated, and every failure mode answers `null` so the classical
      path always works. The exact bytes are pinned by CI.
- [x] **Emulator-executed pipeline tests** (`androidTest/ScanPipelineDeviceTest.kt`): the model loads and
      never returns an impossible quad; a capture becomes a page plus a thumbnail; a page with no detectable
      boundary still produces a page. These need a device or an emulator, so they run on demand
      (`./gradlew :app:connectedDebugAndroidTest`), not in CI.

- [x] **The live preview asks the bundled model too.** `CameraSession` runs one inference at a time off
      the analysis thread whenever the classical answer is absent or unconfident, and publishes the
      arbitrated answer at display confidence: the outline — and the still's crop — can come from the
      model on a page filling the frame, which the classical geometry refuses. The shutter still needs
      the classical detector's confidence.

- [x] **Smart scan is the default scan action, and the own viewfinder is the fallback.** The raised
      scan button, Home and Library open `Dest.SmartScan`, which starts Google's ML Kit document
      scanner immediately; a device it refuses lands on `Dest.Scanner` rather than on a screen that
      cannot scan. The own viewfinder — overlay, coaching, automatic shutter — is kept in Tools.

- [x] **The automatic shutter can now actually fire.** Its gates were set above what the pipeline can
      reach on a real frame: 0.75 confidence (the combined score lands near 0.65 for an aligned page,
      so nothing ever passed) and a 0.035 corner drift a hand-held phone exceeds between frames. They
      are 0.60 and 0.05, glare counts 254 over 0.12 rather than 250 over 0.10 because a white page
      under a lamp reached the old pair on its own, and the arbitration keeps 0.75
      (`ARBITRATION_CONFIDENCE`) so "which engine to believe" did not move with "when to fire".

- [x] **A preview shows its own edit.** `rememberFileBitmap` is keyed by the path, so a new preview
      file replaces the one on screen. Before it, the editor applied every crop, preset and slider,
      wrote the result, and kept displaying the first bitmap it had ever loaded.

- [x] **Blank-page detection, reported not dropped.** `BlankPage` measures structure and ink coverage on
      the finished page; `ScanProcessor.Outcome` and the session page carry the flag, and the capture
      screen says "That page looks blank" with the way to retake it. A blank sheet can be deliberate, so
      nothing is deleted (`BlankPageTest`).

- [x] **Automatic two-page splitting.** `PageSplitter` finds the gutter from the ink profile (two
      refusals keep an ordinary page in one piece), `ScanProcessor.splitCapture` renders both halves from
      the original as crop parameters, and the new **Spread** capture mode appends both pages. No gutter
      means one page. `PageSplitterTest` covers the spread, a left-aligned page, a full-width page, an
      empty page, a tiny frame, and the geometry of the two halves.

- [x] **Export cancellation and retry.** `PdfExporter` checks for cancellation between pages and
      `DocxExporter` between package parts, both deleting their scratch file in `finally`; the viewer shows a
      cancel button while an export runs, says "cancelled" rather than "failed", and offers a one-tap *Try
      again* for either outcome (`ViewerViewModel.cancelExport`/`retryExport`).

- [x] **Local stage timing.** `CaptureProfiler` times detect, render and thumbnails for one capture and
      logs one line in debug builds only — telemetry-free, stored nowhere, and unit-tested with a fake
      clock (`CaptureProfilerTest`). It is the instrument that produces a device timing figure; no figure is
      claimed yet.

- [x] **The camera's night extension**, behind the gate the research asked for: `ExtensionMode.NIGHT` is
      bound only when `isExtensionAvailable` **and** `isImageAnalysisSupported` both pass, refused with a
      stated reason otherwise, with a fallback to the plain session when a vendor extension will not bind and
      a reset on the lens switch. HDR is not offered. Unverified on a device.

- [x] **Searchable-PDF metadata.** `PdfBoxExporter` writes title, author and creator `Scanly`, tags as
      subject and keywords, and the export time as creation/modification date; the plain image PDF cannot
      carry any (the platform `PdfDocument` exposes no document information) and that is stated.
- [x] **A generated golden corpus.** `GoldenCorpusTest` holds one page per audit family with every stage's
      invariant, generated from geometry so there are no binary fixtures to explain or rot.
- [x] **Used heap in the debug capture line.** `MemoryReport` appends the runtime's used heap to
      `CaptureProfiler`'s report, so one debug line carries timings and cost. Peak heap is not measured.

- [x] **OCR line boxes and confidence**, stored beside the page (`OcrLine`, `OcrLineCodec`,
      `DocumentStorage.ocrLinesFile`) and used by the searchable PDF to place each line where it was read.
      One inference per page: the text is derived from the lines, with the Tesseract path falling back to
      text-only. Selectable regions in the viewer are still to come.

- [x] **Selectable text in the viewer.** A tap on the fitted page selects the recognised line under the
      finger and copies it from a sheet (`ViewerViewModel.selectLine`, `OcrLine.at`, `OcrLineAtTest`). A
      zoomed page refuses the tap rather than pointing at the wrong box, and a page that was never
      recognised selects nothing.

- [x] **Optional PDF watermark.** The viewer's actions sheet offers **PDF with watermark**: the document's
      title is drawn across each page, rotated and faint, after the image, only when chosen. It is painted, never
      written into the text layer, and the ordinary export is unchanged.
- [x] **Selectable text at any zoom.** The tap is undone through the zoom and pan before it is mapped to the
      page, so a recognised line can be copied at 4× as well as at fit.

- [x] **Right-to-left searchable layers.** The bundled Noto Naskh Arabic (OFL) plus the ICU4J
      shaper (`ArabicShaping` + `Bidi`; the platform's `android.icu` has no `ArabicShaping`) let Arabic and Urdu
      lines be drawn in their presentation forms in visual order; a line the shaper refuses is left out, and a
      missing font degrades to Latin-only. Full paragraph bidi is not run.

- [x] **HDR, through the same gated extension path as night.** One mechanism (`CameraSession.setExtension`),
      two modes, the same capability gate, refusals and fallbacks; the two exclude each other. Unverified on a
      device, exactly as night mode is.

## In progress

- [ ] **Multi-module split** (`core:common`, `core:image`, `core:model`, `feature:*`, `native:scanner`).
      The packages are already layered exactly as those modules would be, and the layering is documented
      in `docs/ARCHITECTURE.md`; the Gradle boundaries are not split yet. Plan and blockers in `TODO.md` (P0).
- [ ] **Detection accuracy benchmark on real photographs.** The synthetic benchmark measures seven
      scenario families and its gate passes, but no real-photo recall is claimed.
- [ ] **Performance budgets on hardware.** The budgets are written in `docs/performance-budget.md`;
      every device-side number is unmeasured.
- [ ] **Static analysis beyond Android lint** (detekt, ktlint). Planned as its own change so a red build
      means the new gate found something, not that a feature broke (P1 in `TODO.md`).
- [ ] **Arabic and Urdu native review** of the partial translations.

## Not a gate: the product owner's device run

These are **not blockers and not gates**. The build is handed over as it stands, and the device pass
happens on your hardware, whenever you choose:

- [ ] **The device pass** over capture, auto-capture, enhancement, signature drawing, redaction output,
      Tesseract accuracy, low-light boost, smart scan, latency and memory. The checklist is
      `docs/TESTING.md`: one row per scenario with a place for the device it ran on.
- [ ] **An accuracy figure for the bundled model** against the classical detector on labelled photographs.
      The model is contract-tested, not scored, and no accuracy number is claimed until that run exists.
- [ ] **Instrumented tests**, run on demand on any attached device or emulator:
      `./gradlew :app:connectedDebugAndroidTest`. They are no longer a CI job, so no emulator time is
      spent on them unless you ask for it.

## Deferred

- [ ] Cloud OCR, cloud backup, server-side editing, accounts — **intentionally out of scope**: the
      product is offline-first, and no core feature uses the network.
- [ ] Richer neural restoration and dense-mesh prediction — behind `NeuralRestorer`-shaped work that
      needs weights and validation.

## Assumptions

- Android 10 (API 29) is the floor and is never raised; `targetSdk` 36.
- The classical detector is the default and must stay excellent on its own; ML is an *additional* path,
  never a replacement.
- ML Kit's document scanner needs Google Play services and may download a module; it is therefore not the
  default capture path, and the screen that launches it says so.
- OCR language packs for ML Kit's four scripts are bundled in the APK; Arabic and Urdu use the bundled
  Tesseract models.
- Encryption at rest is the platform's file-based encryption; the app seals only its lock record with a
  Keystore key.

## Next action

Nothing waits on a device any more. The remaining code work is the multi-module split (P0 in `TODO.md`),
then the feature gaps listed there. A device run is yours to make when you want it: work through
`docs/TESTING.md`, then lift the matching rows in `docs/FEATURE_MATRIX.md` and record the result there.
CI now runs lint, unit tests, the debug and release builds, the licence and secret checks and the model
integrity gate — and nothing that needs an emulator.
