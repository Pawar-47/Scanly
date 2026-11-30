# Testing plan

What is tested, what is not, and what would have to exist before a claim of "verified" is honest.
`docs/TESTING.md` holds the manual device checklist; this file is the automated half.

## Layers

| Layer | Runs where | Purpose |
|---|---|---|
| JVM unit tests | CI (`:app:testDebugUnitTest`), Desktop JVM | All pure logic: geometry, codecs, gating, OCR text rules, PDF layout, security rules |
| Android lint | CI (`:app:lintDebug`) | Resource, API-level and manifest correctness; fails the build |
| Instrumented tests | CI emulator (API 34, `main` and manual runs) | Compose composition, navigation, RTL and dark theme |
| Emulator pipeline tests | CI emulator (API 34) | The model loads and honours its contract, a capture becomes a page plus a thumbnail, and a page with no detectable boundary still produces a page (`ScanPipelineDeviceTest`). This is the only place the pipeline runs on a real Android runtime |
| Golden corpus (generated) | JVM, in the unit-test run | `GoldenCorpusTest`: one page per audit family with every stage's invariant. A single gate that fails when any stage regresses; generated from geometry, so it has no binary fixtures to rot |
| Build gates | CI | Debug APK, release APK, release AAB, signature verification, licence and secret inventories, model-artifact integrity |
| Manual device run | Human, on a phone | Everything about a camera, and real OCR accuracy |

## Coverage by milestone, with the tests that exist

| Milestone | Tests | State |
|---|---|---|
| 1 Foundation | `AppDispatchersTest`, `ScanlyLogTest` | Implemented |
| 2 Capture | `CaptureGateTest`, `CaptureGateQualityTest`, `FrameQualityTest`, `CaptureGuideTest` | Logic covered; camera unverified |
| 3 Detection | `DocumentDetectorTest` (9 cases), `DocumentDetectionBenchmarkTest` (7 families + 8 negatives), `CornerRefinerTest` (5 cases) | Implemented |
| 4 Geometry | `PerspectiveTransformTest`, `MeshDewarpTest` (7 cases incl. skew direction and bounds), `SkewEstimatorTest`, `DocumentCropTest` | Implemented |
| 5 Enhancement | `EnhancerTest`, `EnhancerDocumentTest` (flat paper, shadow gradient, thin ink, hot pixel, hard edge, speck) | Implemented |
| 6 OCR | `OcrTextTest` (script support and the searchable-layer encoding rule), `PdfTextLayerTest` | Implemented; accuracy unmeasured |
| 7 Documents | `LibraryQueryTest`, `DuplicateFinderTest`, `PageEditsCodecTest`, `AnnotationCodecTest`, `PinPolicyTest` | Implemented |
| 8 Export | `PdfLayoutTest`, `PdfPageSelectionTest`, `DocxXmlTest`, `ImageOpsRotateTest` | Implemented |
| 9 Performance | None yet | Budgets written, nothing measured — see `docs/performance-budget.md` |
| 10 UX | `DesignSystemTest`, `AppNavigationTest`, `RtlAndDarkThemeTest` | Composition covered; accessibility audit partial |
| 11 CI | The workflow itself | Every gate above runs there |

## Deliberate properties rather than pixel values

The tests assert what a scanner must be true of, not one blessed rendering, so the maths can improve without
rewriting the suite:

- paper comes out white and ink comes out dark, on a page whose lighting is uneven;
- a flat page does not speckle and a shadow gradient is flattened;
- a thin two-pixel rule stays clearly darker than the paper around it, and a hot pixel is removed by a
  cross-median while a two-pixel stroke survives;
- `curl = 0`, `skew = 0` and `crop = full frame` are byte-identical to the previous pipeline, which is what
  makes stored pages reproducible;
- a page border stays exactly where the corners put it, and a corner cannot move further than the bound.

## What is not tested, and cannot be here

1. **Anything about a camera.** Auto-capture firing, detection recall on real paper, glare handling, low-light
   boost, tap-to-focus. The emulator has no usable camera.
2. **OCR accuracy.** No fixture set with ground truth exists; no word-error-rate figure is claimed, in either
   ML Kit scripts or the Tesseract scripts.
3. **Latency, memory and thermal behaviour.** See `docs/performance-budget.md`.
4. **Golden-image regression.** No corpus of fixed inputs exists yet. When it does, the comparison must be a
   perceptual metric plus an OCR-based check, not an exact pixel diff.

## Camera frames without a device — optional, not a gate

This is here for whenever you want camera frames without picking up a phone. It is not part of the build
gate and no CI job runs it.

The emulator's camera can be given a **fixed image** instead of a scene, which is what makes a camera test
deterministic:

- `-camera-back imagefile:app/src/androidTest/assets/page.png` renders that file as the camera output;
  `videofile:` does the same with a video.
- The flag alone does **not** reliably reach the AVD (`android-emulator-runner` issue #443). The documented
  fixes are the runner's `pre-emulator-launch-script` writing
  `hw.camera.back=imagefile:…` into `$ANDROID_AVD_HOME/<avd>.avd/config.ini` **before** the emulator
  starts, or the `cores` input, which the runner writes raw into that file.
- Keep `-gpu swiftshader_indirect` (the scene needs a renderer) and add `-no-snapshot-save`; a snapshot
  restored with a stale camera backend is a classic "no frames" cause.
- If the scene fails to render, the emulator falls back to solid magenta (`#FF00FF`), so a captured frame
  that is uniformly magenta is the sentinel for "the scene never rendered", not a real capture.
- The emulated camera advertises 640×480, 352×288, 320×240, 1280×720 and 1280×960 — never assert an exact
  resolution, and never assert a frame rate; assert that at least one frame arrived.
- `ImageCapture` on an emulator back camera has a history of not resolving (Camera2 layer), so any capture
  test needs a timeout and a retry, and every `ImageProxy` must still be closed in `finally`.

Once those are in place a test can assert on real frames: `YUV_420_888`, a sane rotation, monotonic
timestamps, varying luminance over the Y plane, and no magenta frame. Useful when you want it — but a
physical device remains the only way to check the lens, focus, glare, low-light boost and latency, and none
of this stops the app from shipping.

## Manual device checklist (owned by `docs/TESTING.md`)

Different paper sizes, orientation, backgrounds, distances, lighting, shadows, curved and folded paper,
low-contrast and handwritten documents, stamps and signatures, and several consecutive captures per session;
camera interruption mid-session; and rapid repeated captures. Each row in `docs/TESTING.md` records the result
and the device it was run on. **No row has a device result yet.**

## Rules for adding tests

1. A test asserts a property a scanner must have, not a value that happens to be produced today.
2. Pure logic goes in the JVM suite under `app/src/test/`; anything that touches Compose, CameraX or storage
   goes in `app/src/androidTest/`.
3. A test that cannot fail for the reason it claims to guard is worse than no test: the detection benchmark
   was rewritten for exactly that reason, because one shape measured twelve times could not catch a landscape page.
4. Nothing is called verified on the strength of a unit test. The ladder is in `IMPLEMENTATION_STATUS.md`.
