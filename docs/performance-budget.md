# Performance budget

Engineering targets, not promises. **No number in the "measured" column exists yet**: this workflow has no
device, so every device-side figure is marked *unmeasured* and the app does not claim one anywhere in its UI.
What *is* fixed in code — resolutions, throttles and bounds — is stated exactly, because those are facts.

## Where the time goes, and what is fixed

| Stage | Fixed by the code | Budget on a mid-range device | Measured |
|---|---|---|---|
| Live frame analysis | `CameraSession`: one thread, one frame at a time, `STRATEGY_KEEP_ONLY_LATEST`, throttle `ANALYSIS_INTERVAL_MS = 220` (≈4.5 fps), longest side 380 px | 30–60 ms per analysed frame | Unmeasured |
| Detection (classical) | `DocumentDetector` on the ~380 px plane: box blur, Sobel, threshold, dilation, one 4-connected labelling, gate checks | 30–80 ms | Unmeasured |
| Frame quality | `FrameQuality.of`: one pass over the same plane (mean, blown-pixel count, Laplacian variance) | < 10 ms | Unmeasured |
| Auto-capture decision | `CaptureGate`: pure arithmetic, no pixels | < 1 ms | Unit-tested (logic only) |
| Capture | CameraX `ImageCapture`, `MAXIMIZE_QUALITY` | Device-dependent | Unmeasured |
| Final detection on the still | `ScanProcessor`: decode at 704 px, detect, refine corners, validate | 100–250 ms | Unmeasured |
| Corner refinement | `CornerRefiner`: 4 corners × 81 candidates × 2 sides × 7 samples, 3×3 neighbourhood | 10–30 ms | Unmeasured |
| Homography | `PerspectiveTransform`: 8×8 Gauss-Jordan + bilinear resampling | 50–150 ms at 2400 px | Unmeasured |
| Curvature + straightening | `MeshDewarp`: same loop as the homography, two extra multiplications per pixel | +10–20 % over the homography | Unmeasured |
| Classical enhancement | `Enhancer`: illumination flattening (box blur), grey-world gains, stretch, denoise, unsharp | 100–400 ms at 2400 px | Unmeasured |
| Black and white | `Enhancer.binarize` via a summed-area table + speck pass | 50–200 ms | Unmeasured |
| OCR per page | ML Kit, on device | 300–1500 ms | Unmeasured |
| Full single-page scan | End to end from capture to saved page | **Under 2 s typical** | Unmeasured |
| PDF export per document | Platform `PdfDocument`; write-to-scratch then move | 200 ms – 2 s per document | Unmeasured |

## How a device figure is produced

`CaptureProfiler` times the stages of one capture inside `ScanProcessor` (detect, render, thumbnails) and
`ScanlyLog` prints one line **in debug builds only**:

```
D/Capture: detect 42 ms, render 318 ms, thumbnails 21 ms, total 381 ms, heap 96 MB
```

Nothing is stored and nothing is uploaded; the line exists so a device run produces these numbers without a
profiler attached. The totals are the sum of the stages rather than wall clock, because overlapping stages
would be counted twice, and the heap figure is the runtime's plain used heap (`MemoryReport`) — peak heap and
per-allocation accounting are not measured.

## Bounds that are deliberately enforced in code

- **Analysis never runs at export resolution.** The live plane is at most 380 px on its long side; the
  captured still is processed at up to 2400 px (`DEFAULT_MAX_DIMENSION`), and detection on the still is at
  704 px (`DETECT_DIMENSION`).
- **Stale frames are dropped, never queued.** `STRATEGY_KEEP_ONLY_LATEST` plus a single analysis thread
  means the analysis queue cannot grow, and memory cannot grow with the frame rate.
- **One enhancement job at a time.** Preview renders are cancelled and restarted (`EditorViewModel`'s
  `previewJob`), so a slider drag cannot pile up work.
- **Curvature and skew are bounded**: at most about 4 % of the page height of displacement, so a wrong setting
  cannot tear a page.
- **Corner refinement is bounded**: 2 % of the frame per corner, and the refined quad is re-validated.
- **Every capture is one pipeline pass.** The original is decoded once per processing step; the editor's
  preview uses a 900 px decode and the saved derivative a 2400 px one, never both for the same render.

## Memory rules

- Every `ImageProxy` is closed in `finally` (`CameraSession.analyze`).
- Every decoded `Bitmap` is recycled after use; `ScanProcessor` decodes a still once, converts to an
  `IntArray`, and recycles before returning.
- Previews are cleared before a new file is written (`DocumentStorage.clearOldPreviews`), so preview files do
  not accumulate.
- Detection runs on its own 704 px decode instead of a 12 MP greyscale conversion, which is the single
  largest allocation avoided in the pipeline.

## What would have to be measured before any figure is published

1. Median and 95th-percentile latency for each row above on at least one low-, one mid- and one high-tier
   device, recorded in `TESTING.md`.
2. Peak native and Java heap for a 50-page session, to prove the buffer reuse is sufficient.
3. Frame time for live analysis at 4.5 fps with the overlay drawing, to prove the preview stays smooth.
4. Thermal state after a 10-minute session, to check the analysis throttle is not too aggressive for comfort
   or too expensive for the device.

Until those exist, the budgets in this file are engineering intent and the app claims nothing.
