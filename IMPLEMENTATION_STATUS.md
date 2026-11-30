# Implementation Status

Updated after every completed milestone and every blocked or deferred item.

## Current phase

Milestone 11 (CI, release, documentation) — **state files and quality gates**, with
Milestone 3 partially satisfied (classical detector complete, no bundled model) and Milestone 9
blocked on hardware.

## How to read the statuses

The ladder is the audit's, and the rungs are not interchangeable:

**Not started** → **In progress** → **Implemented** → **Automated tests passed** →
**CI verified** → **Physical-device verified** → **Completed**.

No row is **Completed** on the strength of code and CI alone. This workflow has no Android SDK on
the device and no camera, so the camera, OCR-accuracy and performance rows cannot leave
**Implemented**.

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

## Blocked

- [ ] **A bundled segmentation model** (`app/src/main/assets/models/document_segmenter_fp16.tflite`).
      Blocker: no trained weights exist for this project, and none can be trained or validated in this
      workflow. The candidate identified in `docs/model-card.md` (DocAligner, Apache-2.0) needs an
      export, a runtime and a measured comparison against the classical detector before it can be
      bundled. The app works with the model absent — that path is tested.
- [ ] **Physical-device verification** of capture, auto-capture, enhancement, signature drawing,
      redaction output, Tesseract accuracy, low-light boost, smart scan, latency and memory.
      Blocker: no device and no camera in this workflow; the emulator's camera is unusable.
- [ ] **On-device compile and test run.** Blocker: no Android SDK or shell in this environment; the
      build runs only in GitHub Actions, which is where every result in this file comes from.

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

The multi-module split (P0 in `TODO.md`): extract `core:common`, `core:model`, `core:image`,
`core:testing`, then the `feature:*` modules, keeping every package name unchanged so imports move
without a rewrite; verify each extraction with a green CI run before the next. Everything else on the
critical path is blocked on weights or on a device.
