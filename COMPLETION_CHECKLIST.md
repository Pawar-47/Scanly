# Completion Checklist

Every required item, with its evidence. Statuses follow the audit's ladder and are never treated as
interchangeable; an item is only checked when the evidence in the third column exists.

## Required for v1

| # | Item | Status | Evidence |
|---|---|---|---|
| 1 | Offline capture | Implemented | `feature/scanner`; no network permission is used by any capture path. The device pass is the product owner's, on their hardware, whenever they choose |
| 2 | Boundary detection | Implemented | `DocumentDetector` + 9 unit cases + 7-family synthetic benchmark, CI-verified. **Plus a bundled trained model** (DocAligner lcnet100 FP16, 2.32 MB, Apache-2.0) behind `PageBoundaryDetector`, arbitrated by `BoundaryArbitration` and contract-tested on the emulator |
| 3 | Classical fallback | Implemented | The same detector **is** the fallback: it is the default path, runs first, and needs no model. A model that is absent, corrupt, the wrong shape or unable to start answers `null` |
| 4 | Homography | Implemented | `PerspectiveTransform`, unit-tested (identity copy lossless, degenerate quad handled) |
| 5 | Mesh dewarping | Implemented (one-dimensional bow) | `MeshDewarp` + `curl`, unit-tested row-exactly; a predicted dense mesh is **not** built and is documented as a gap |
| 6 | Enhancement presets | Implemented | `Enhancer` + preset and document tests; speck cleanup and thin-stroke preservation tested |
| 7 | OCR | Implemented | Six scripts on device; line boxes and confidence are stored beside each page and used to place the searchable layer. Arabic/Urdu accuracy **unmeasured** and not claimed; selectable regions in the viewer not built |
| 8 | Searchable PDF | Implemented | `PdfBoxExporter` + `PdfTextLayer` tests: each line drawn invisibly at its own box, row layout as the fallback, no layer for a redacted page, and metadata written. Latin uses Helvetica; Arabic and Urdu are shaped by the platform ICU and drawn with the bundled Noto Naskh Arabic (OFL), with a refusal rather than mojibake. Full paragraph bidi is not run |
| 9 | Document library | Implemented | Room, search, sort, filter, folders, tags, trash, duplicates — `LibraryQueryTest`, `DuplicateFinderTest` |
| 10 | Export | Implemented | PDF, searchable PDF, JPEG, PNG, ZIP, DOCX; cancellation is checked between pages and parts with the scratch file removed, and a failed or cancelled export offers a one-tap retry from the viewer. Per-page progress is not claimed (the platform writer reports none) |
| 11 | CI | CI-verified | `.github/workflows/ci.yml`: lint, unit tests, debug and release builds, AAB, instrumented tests, licence and secret checks, model-artifact gate |
| 12 | Documentation | Current | `README`, `docs/ARCHITECTURE.md`, `docs/offline-policy.md`, `docs/performance-budget.md`, `docs/testing-plan.md`, `docs/model-card.md`, `docs/RESEARCH_NOTES.md`, `docs/FEATURE_MATRIX.md`, `docs/MASTER_WORK_PLAN.md`, `CHANGELOG` |

Additional v1 requirements from the brief, and where they stand:

| Item | Status | Evidence / blocker |
|---|---|---|
| Auto-capture with quality gate | Implemented, not device-verified | `CaptureGate`, `FrameQuality`, `CaptureCoach` + three test classes |
| Tap-to-focus and exposure | Implemented, not device-verified | `CameraSession.focusAt`; needs a camera to prove it helps |
| Low-light capture | Implemented, not device-verified | `CameraControl.enableLowLightBoostAsync` (CameraX 1.5.3), capability-checked |
| HDR capture | **Night implemented, HDR not built** | Night mode is bound through CameraX Extensions (`CameraSession.setNightMode`), gated on `isExtensionAvailable` **and** `isImageAnalysisSupported` so it cannot make `ImageAnalysis` unbindable; refusal is stated, a failed bind falls back, and the lens switch clears it. HDR uses the same mechanism but is not offered, because it has not been bound or seen |
| Multi-page session | Implemented | `ScannerViewModel`, pages persisted as captured |
| Corner and mesh editing | Implemented (corners); mesh is the one-parameter bow | `EditorScreen` crop mode, `PageEdits.curl`/`skew` |
| Non-destructive editing | Implemented | `PageEdits` is the model of record; the original is never rewritten |
| Undo/redo | Implemented | Per-page stacks, one gesture is one step |
| Signatures, marks, redaction | Implemented | Parameters, re-stamped from the original; page redaction burns pixels |
| App lock | Implemented, not device-verified | PBKDF2 + Keystore; not yet exercised on a device |
| Named-dispatcher strategy | Implemented | `core/common/di/AppDispatchers.kt` + `AppDispatchersTest` |
| Privacy-safe logging | Implemented | `core/common/log/ScanlyLog.kt` + `ScanlyLogTest` (paths and URIs redacted) |
| Model integrity gate | Implemented | `.github/scripts/check-model-artifacts.sh`, run by CI |
| Blank-page detection | Implemented, reported not dropped | `domain/imaging/BlankPage.kt` → `ScanProcessor.Outcome` → session page → capture-screen notice, with `BlankPageTest` |
| Automatic two-page splitting | Implemented | `domain/imaging/PageSplitter.kt` finds the gutter (two refusals keep an ordinary page whole), `ScanProcessor.splitCapture` renders both halves as crop parameters of the original, and the **Spread** capture mode appends both; no gutter means one page. `PageSplitterTest` |

## Not required for v1

- [ ] Cloud OCR
- [ ] Cloud backup
- [ ] Server-side editing
- [ ] Account system

These are deliberately out of scope: the product is offline-first, and the app uses no network
permission for any core feature.

## Handed to the product owner's device run — not a gate

Nothing on this checklist is waiting for a device to be allowed to ship. What a device pass would add:

1. **The camera pass** — auto-capture firing, detection on real paper, glare and low light, focus, capture
   latency. Run it whenever you like: `docs/TESTING.md` is the checklist, one row per scenario, with a place
   for the device it ran on.
2. **A scored accuracy figure for the bundled model**, and OCR accuracy per script. Neither is claimed today,
   and both are measurements rather than code.
3. **Instrumented tests on demand** — `./gradlew :app:connectedDebugAndroidTest`. They are no longer a CI job,
   so they cost nothing unless you run them.
