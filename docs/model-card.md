# Model card

## Summary

**One trained model is bundled**: DocAligner `lcnet100` (FP16, TFLite), 2.43 MB, Apache-2.0 weights, used
for page-corner detection and arbitrated against the classical detector. It is **optional by design**: with
the asset missing, corrupt, the wrong shape, or an interpreter that will not start, the app runs the
classical detector alone, and that path is what the unit tests cover.

This card records the bundled model's provenance and contract, the classical detector it complements, the
arbitration between them, and what has and has not been measured.

## Bundled model

| Field | Value |
|---|---|
| File | `app/src/main/assets/models/docaligner_lcnet100.tflite` |
| Manifest | `app/src/main/assets/models/manifest.json` (digest, ceiling, version, tensors, licence) |
| Size | 2,434,328 bytes (2.32 MB) |
| Architecture | DocAligner heatmap regression — PP-LCNet backbone, cross-attention neck, heatmap head |
| Input | `[1,256,256,3]` NHWC, RGB, float32, pixel/255. The app stretches the analysis plane into this square and reads normalised corners back, so the aspect ratio cancels |
| Output | `[1,128,128,4]` NHWC corner heatmaps; channel order **TL, TR, BR, BL** |
| Decoding | Per-channel argmax, then a soft-argmax centroid over a 5×5 window. Peak magnitudes in this export are shallow (0.02–0.17), so magnitude is never thresholded — only the shape of the peak is used |
| Runtime | `org.tensorflow:tensorflow-lite` 2.17.0, two CPU threads, one inference at a time (a single interpreter reuses its buffers) |
| Provenance | Weights: DocAligner (DocsaidLab), Apache-2.0. TFLite FP16 export redistributed by `iotashan-llc/react-native-dl-scan` (MIT), unmodified |
| Integrity | CI verifies the exact bytes (`git_blob_sha` today, `sha256` when pinned) and the declared size ceiling before a build is allowed to ship |
| Known weakness | Upstream documents a **5–10 px corner error** at 128–256 px input: at this scale a 10 px radius collapses to one pixel |

### Why it is safe to ship

1. **It cannot take over.** `BoundaryArbitration` uses the model when the classical detector found nothing,
   when both agree within 8 % of the frame, or when the classical answer is not confident. A confident
   classical answer wins a disagreement.
2. **It cannot fabricate a page.** Its output is validated by `DocumentCrop.isUsable`, then re-refined
   against real edge evidence by `CornerRefiner` (bounded to 2 % of the frame) and validated again.
3. **It cannot break the app.** Every failure mode — missing asset, wrong tensor shape, corrupt file, device
   without a working interpreter, an inference that throws — answers `null`, and `null` means the classical
   path decides.

## Detector that remains the default: classical connected-component geometry

| Field | Value |
|---|---|
| Name | `DocumentDetector` (Scanly) |
| Input | Upright greyscale plane, longest side 380 px live and 704 px on a captured still |
| Method | Box blur → Sobel magnitude → deviation threshold → dilate → 4-connected labelling → extreme points of one component → geometric gates → confidence score |
| Output | Four corners in normalised coordinates plus confidence (0..1), or **no page** |
| Training data | None — classical geometry, with thresholds chosen by reasoning and unit tests |
| Known failure cases | A page filling the frame is refused by `MAX_EXTENT`; the bundled model answers where it does, and the live preview now asks it too, so the outline can still appear; a page darker than its surroundings is refused; low contrast can be missed; a fold can be read as two shapes |
| Failure behaviour | Returns `null` (no crop, user adjusts) rather than a wrong quadrilateral |

Measured accuracy: **none claimed for either engine on real photographs.** The synthetic benchmark measures
seven scenario families and eight false-capture negatives and gates the classical detector's recall at 0.90;
the model is covered by a device test that asserts it loads, runs, and either declines or returns a usable
quad — not that it is accurate.

## Verification status

| What | Where | Status |
|---|---|---|
| Model loads from the bundled asset and runs | `ScanPipelineDeviceTest.theBundledModelLoadsAndNeverAnswersWithAnImpossiblePage` | In the repository; run on demand with `./gradlew :app:connectedDebugAndroidTest` |
| A capture is decoded, detected, warped and enhanced on a real Android runtime | `ScanPipelineDeviceTest.aCaptureBecomesAPageAndAThumbnail` | In the repository; run on demand |
| A page with no detectable boundary still produces a page | `ScanPipelineDeviceTest.thePipelineSurvivesAPageWithNoDetectableBoundary` | In the repository; run on demand |
| Model vs classical accuracy on real paper | — | **Not claimed.** A measurement, not a gate: record it when a device run happens |
| Latency and memory of the model on CPU/GPU/NPU | — | **Not claimed.** Same: a measurement to make when convenient |

## Acceptance procedure for a replacement or an upgrade

1. Export to TFLite FP16 (and INT8 only after a measured comparison), with the same input/output contract.
2. Verify tensor names, shapes, layout and normalisation against `manifest.json`.
3. Run it on a labelled fixture set: recall and corner error per paper size, orientation, lighting and
   background, **against the classical detector on the same set**.
4. Measure latency on CPU, GPU delegate and NPU delegate where available, plus peak memory.
5. Confirm graceful degradation: absent, corrupt, wrong shape, delegate unavailable, timeout — each must fall
   back to the classical path with no user-visible failure.
6. Pin the SHA-256 in the manifest, and only then raise the version.

## Neural restoration (not included)

There is no neural enhancer model. `Enhancer` is classical and deterministic. A `NeuralRestorer`-shaped slot
would follow the same procedure with one extra requirement: its output must be comparable against the
classical preset and fully reversible, because an enhancement the user cannot undo is a destroyed scan.

## Privacy of models

A bundled model runs on the device and needs no network. A model that downloads at runtime is a network
dependency and must be declared as one — see `docs/offline-policy.md`. The only runtime-delivered scanner in
the app is ML Kit's document scanner (Tools → Smart scan), which the screen states is provided by Google Play
services and which is never the default path.


## Detector in use: classical connected-component geometry

| Field | Value |
|---|---|
| Name | `DocumentDetector` (Scanly) |
| Version | The version in `CHANGELOG.md`; no learned weights |
| Input | Upright greyscale plane, longest side 380 px for live analysis and 704 px for a captured still |
| Method | Box blur → Sobel magnitude → deviation threshold → dilate → 4-connected labelling → extreme points of one component → geometric gates → confidence score |
| Output | Four corners in normalised coordinates plus confidence (0..1), or **no page** |
| Intended use | Any flat or mildly curved page: documents, receipts, cards, book pages, whiteboards |
| Training data | None — this is classical geometry, with thresholds chosen by reasoning and unit tests |
| Known failure cases | A shape that is not page-like may be refused (that is the point); a page filling the frame is refused by `MAX_EXTENT`, though the bundled model answers where it does and the preview asks it too; a page darker than its surroundings is refused; a low-contrast page can be missed; a page with a fold can be read as two shapes. Curved pages are handled by `MeshDewarp`, not by this detector |
| Licence | Original code in this repository |
| Failure behaviour | Returns `null` (no crop, user adjusts) rather than a wrong quadrilateral; `CornerRefiner` then snaps corners onto the real edges, bounded to 2 % of the frame |

Measured accuracy: **none claimed.** The synthetic benchmark measures seven scenario families and eight
false-capture negatives and gates recall at 0.90, which says the geometry rules behave; it says nothing about
real photographs.

## Candidate model: DocAligner (document corner regression)

| Field | Value |
|---|---|
| Repository | `https://github.com/DocsaidLab/DocAligner` |
| Licence | Apache-2.0 (verified on the repository page) |
| Architecture | PP-LCNet backbone, cross-attention neck, heatmap regression head; exported to **ONNX** |
| Input | 128×128 (mobile) or 256×256 RGB |
| Output | Four document corners, plus a classification head for "is there a document" |
| Documented weakness | Its own README states that at 128–256 px input the corners are **5–10 px off** when scaled to the original, because a 10 px radius collapses to one pixel |
| Why it still fits | A 5–10 px corner error is exactly what `CornerRefiner` corrects: it snaps each corner onto local edge evidence, bounded to 2 % of the frame and re-validated. The hybrid is therefore half-built already |
| Why it is not bundled | No runtime, no weights in this repository, and no way in this workflow to measure it against the classical detector. An unmeasured model beside a working detector is worse than no model |
| Runtime options | ONNX Runtime Mobile (`com.microsoft.onnxruntime:onnxruntime-android`) or a TFLite export with LiteRT |

### Acceptance procedure before this model can be bundled

1. Export the mobile variant to ONNX (and, if adopted, to TFLite FP16 and INT8).
2. Verify input and output tensor names, shapes, layout and normalisation against the manifest above.
3. Run it on a labelled fixture set: recall and corner error, per paper size, orientation, lighting and
   background, and compare **against the classical detector on the same set**.
4. Measure latency on CPU, on a GPU delegate where available and on an NPU delegate where available; record
   peak memory.
5. Confirm graceful degradation: model absent, model corrupt, delegate unavailable, inference timeout — each
   must fall back to the classical path without a user-visible failure.
6. Only then bundle it, with its SHA-256, size ceiling and version in `manifest.json`, and flip the ML
   feature flag.

## Neural restoration (not included)

There is no neural enhancer model. `Enhancer` is classical and deterministic. A `NeuralRestorer`-shaped slot
would follow the same acceptance procedure, with one extra requirement: its output must be comparable against
the classical preset and fully reversible, because an enhancement the user cannot undo is a destroyed scan.

## Privacy of models

A bundled model runs on the device. A model that downloads at runtime is a network dependency and must be
declared as one — see `docs/offline-policy.md`. The only runtime-delivered scanner in the app is ML Kit's
document scanner (Tools → Smart scan), which the screen states is provided by Google Play services and which is
never the default path.
