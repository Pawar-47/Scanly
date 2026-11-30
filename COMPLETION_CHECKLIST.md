# Completion Checklist

Every required item, with its evidence. Statuses follow the audit's ladder and are never treated as
interchangeable; an item is only checked when the evidence in the third column exists.

## Required for v1

| # | Item | Status | Evidence |
|---|---|---|---|
| 1 | Offline capture | Implemented, not device-verified | `feature/scanner`; no network permission is used by any capture path. Blocked on a device for the camera itself |
| 2 | Boundary detection | Implemented | `DocumentDetector` + 9 unit cases + 7-family synthetic benchmark, CI-verified |
| 3 | Classical fallback | Implemented | The same detector **is** the fallback: it is the default path and needs no model |
| 4 | Homography | Implemented | `PerspectiveTransform`, unit-tested (identity copy lossless, degenerate quad handled) |
| 5 | Mesh dewarping | Implemented (one-dimensional bow) | `MeshDewarp` + `curl`, unit-tested row-exactly; a predicted dense mesh is **not** built and is documented as a gap |
| 6 | Enhancement presets | Implemented | `Enhancer` + preset and document tests; speck cleanup and thin-stroke preservation tested |
| 7 | OCR | Implemented | Six scripts on device; Arabic/Urdu accuracy **unmeasured** and not claimed |
| 8 | Searchable PDF | Implemented, Latin only | `PdfBoxExporter` + `PdfTextLayer` tests; right-to-left scripts are a P1 gap |
| 9 | Document library | Implemented | Room, search, sort, filter, folders, tags, trash, duplicates — `LibraryQueryTest`, `DuplicateFinderTest` |
| 10 | Export | Implemented (progress/cancel/retry missing) | PDF, searchable PDF, JPEG, PNG, ZIP, DOCX; cancellation and retry are P0 gaps in `TODO.md` |
| 11 | CI | CI-verified | `.github/workflows/ci.yml`: lint, unit tests, debug and release builds, AAB, instrumented tests, licence and secret checks, model-artifact gate |
| 12 | Documentation | Current | `README`, `docs/ARCHITECTURE.md`, `docs/offline-policy.md`, `docs/performance-budget.md`, `docs/testing-plan.md`, `docs/model-card.md`, `docs/RESEARCH_NOTES.md`, `docs/FEATURE_MATRIX.md`, `docs/MASTER_WORK_PLAN.md`, `CHANGELOG` |

Additional v1 requirements from the brief, and where they stand:

| Item | Status | Evidence / blocker |
|---|---|---|
| Auto-capture with quality gate | Implemented, not device-verified | `CaptureGate`, `FrameQuality`, `CaptureCoach` + three test classes |
| Tap-to-focus and exposure | Implemented, not device-verified | `CameraSession.focusAt`; needs a camera to prove it helps |
| Low-light capture | Implemented, not device-verified | `CameraControl.enableLowLightBoostAsync` (CameraX 1.5.3), capability-checked |
| HDR capture | **Not built** | Needs CameraX extensions; with an extension bound, `ImageAnalysis` may be unbindable, so it needs its own gate — see `docs/RESEARCH_NOTES.md` §1 |
| Multi-page session | Implemented | `ScannerViewModel`, pages persisted as captured |
| Corner and mesh editing | Implemented (corners); mesh is the one-parameter bow | `EditorScreen` crop mode, `PageEdits.curl`/`skew` |
| Non-destructive editing | Implemented | `PageEdits` is the model of record; the original is never rewritten |
| Undo/redo | Implemented | Per-page stacks, one gesture is one step |
| Signatures, marks, redaction | Implemented | Parameters, re-stamped from the original; page redaction burns pixels |
| App lock | Implemented, not device-verified | PBKDF2 + Keystore; not yet exercised on a device |
| Named-dispatcher strategy | Implemented | `core/common/di/AppDispatchers.kt` + `AppDispatchersTest` |
| Privacy-safe logging | Implemented | `core/common/log/ScanlyLog.kt` + `ScanlyLogTest` (paths and URIs redacted) |
| Model integrity gate | Implemented | `.github/scripts/check-model-artifacts.sh`, run by CI |

## Not required for v1

- [ ] Cloud OCR
- [ ] Cloud backup
- [ ] Server-side editing
- [ ] Account system

These are deliberately out of scope: the product is offline-first, and the app uses no network
permission for any core feature.

## Open blockers

1. **No segmentation model weights.** The app is designed to work without them, and does. Until a model is
   exported and measured per `docs/model-card.md`, the ML detection row stays **Implemented, not adopted**.
2. **No physical device.** Capture, auto-capture, enhancement output, signature drawing, redaction output,
   OCR accuracy, low-light boost, smart scan, latency and memory are all unverified.
3. **No Android SDK in this workflow.** Compilation and tests run only in GitHub Actions; nothing is claimed
   that a CI run has not shown.
