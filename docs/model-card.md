# Model card

## Summary

**No trained model is bundled in this release.** The app ships a classical geometric detector and works
without any model file present; that path is the default and is what every test covers. This card therefore
documents (a) the classical detector as the detector actually in use, (b) the model slot the build expects,
and (c) the candidate model identified for it and the acceptance procedure it must pass before it is bundled.

## Model slot

```text
app/src/main/assets/models/
  document_segmenter_fp16.tflite   # absent in this release
  manifest.json                    # absent in this release
```

When a model is added, `manifest.json` must declare, for each file:

| Field | Meaning |
|---|---|
| `file` | File name inside `assets/models/` |
| `sha256` | Digest of the exact bytes that shipped |
| `size_bytes` | Size ceiling enforced by CI |
| `version` | Model version string, also shown in the app's diagnostics |
| `input` | Tensor name, shape, layout (NCHW/NHWC) and normalisation (mean/std or 0–1) |
| `output` | Tensor names and shapes: segmentation logits and/or corner heatmaps |
| `license` | Licence of the weights, with its source |
| `training` | One paragraph: data, augmentation, known failure cases |

`.github/scripts/check-model-artifacts.sh` runs in CI: it passes with an explicit notice while no model is
present, and fails on a missing manifest, a digest mismatch, a file above its declared ceiling, or a declared
file that is absent.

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
| Known failure cases | A shape that is not page-like may be refused (that is the point); a page filling the frame is refused by `MAX_EXTENT`; a page darker than its surroundings is refused; a low-contrast page can be missed; a page with a fold can be read as two shapes. Curved pages are handled by `MeshDewarp`, not by this detector |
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
