# Implementation Status

Updated after every completed milestone and every blocked or deferred item.

## Current phase

Milestone 11 (CI, release, documentation) — with Milestone 3 now complete: the classical detector **and** a
bundled trained model, arbitrated between. Milestone 9 stays blocked on physical hardware.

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

- [x] **A bundled trained model.** DocAligner `lcnet100` FP16 (2,434,328 bytes, Apache-2.0 weights,
      MIT-licensed TFLite export) runs through TensorFlow Lite on the same analysis plane as the classical
      detector, behind `PageBoundaryDetector` and arbitrated by `BoundaryArbitration`
      (`data/scan/ModelPageDetector.kt`, `domain/imaging/BoundaryArbitration.kt`). Its tensor contract is
      checked at load time, its output is validated, and every failure mode answers `null` so the classical
      path always works. The exact bytes are pinned by CI.
- [x] **Emulator-executed pipeline tests** (`androidTest/ScanPipelineDeviceTest.kt`): the model loads and
      never returns an impossible quad; a capture becomes a page plus a thumbnail; a page with no detectable
      boundary still produces a page. These run on a real Android runtime in CI.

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

- [ ] **Physical-device verification** of capture, auto-capture, enhancement, signature drawing,
      redaction output, Tesseract accuracy, low-light boost, smart scan, latency and memory.
      Blocker: no physical device in this workflow. The emulator now runs the whole pipeline end to end
      (`ScanPipelineDeviceTest`); the camera itself can be fed an image with
      `-camera-back imagefile:…`, and that route is written down in `docs/testing-plan.md` for whoever
      turns it on.
- [ ] **Accuracy measurement of the bundled model against the classical detector** on labelled
      photographs. Blocker: no fixture set and no device. The model is contract-tested, not scored, and
      no accuracy figure is claimed.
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

Turn the emulator's camera on: append
`hw.camera.back=imagefile:<repo>/app/src/androidTest/assets/page.png` to the AVD's `config.ini` before the
emulator boots (the runner's `pre-emulator-launch-script`, or the documented `cores` workaround), then add a
test that binds CameraX, asserts an `ImageProxy` arrives with format `YUV_420_888`, varying luminance and no
`#FF00FF` scene-error frame. That moves camera binding, analysis delivery and capture from "unverified" to
"emulator-verified" without claiming a physical device. Then the multi-module split.
