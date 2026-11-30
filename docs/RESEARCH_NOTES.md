# Research notes — the items the app does not build itself

This file records what was looked up, what was found, and what was done about it, so the "not
adopted" entries in `FEATURE_MATRIX.md` are decisions with evidence rather than omissions.

Searched on 2026-11-19 from this workflow. The web-search MCP returned *anonymous keyless access is
unavailable*, so the primary sources below were read directly (Android reference, ML Kit reference,
Google Maven group index, one GitHub repository page) rather than through a broad search. Anything
marked **lead, unverified** has not been checked and must be verified before anyone plans around it.

---

## 1. CameraX Extensions (HDR, Night) — API known, not wired

**Source:** `ExtensionsManager` reference, <https://developer.android.com/reference/androidx/camera/extensions/ExtensionsManager>

**Found**

- Artifact `androidx.camera:camera-extensions`, available at the same versions as `camera-core`
  (Google Maven `group-index.xml` lists 1.4.2 and 1.5.x).
- `ExtensionsManager.getInstance(context, cameraProvider)` is a **suspend** function in Kotlin;
  `getInstanceAsync` only exists from 1.6.0.
- `isExtensionAvailable(selector, ExtensionMode.HDR | NIGHT | BOKEH | FACE_RETOUCH | AUTO)`.
- Binding: `getExtensionEnabledCameraSelector(selector, mode)` (1.1.0+, deprecated in 1.7.0 in
  favour of `ExtensionSessionConfig`), or `bindToLifecycle(owner, selector, ExtensionSessionConfig(...))`.
- **The catch that decides the design:** with an extension enabled, `ImageAnalysis` may not be
  bindable. `isImageAnalysisSupported(selector, mode)` answers that, and binding analysis anyway
  throws `IllegalArgumentException`. Since `ImageAnalysis` is what feeds this app's detection,
  auto-capture and coaching, an extension can only be switched on where that check passes —
  otherwise turning on night mode would silently disable the scanner.

**Decision:** not enabled in 0.3.0. The plumbing is a rebind path with a suspend manager, a
capability check that can refuse, and a UI state for "night mode is on, so live detection is off" —
that is a feature with its own verification, not a two-line switch, and this workflow cannot test
it on a device. Low-light boost (§2) was adopted instead because it keeps analysis running.

**Next step, concrete:** add `camera-extensions` at the pinned CameraX version, keep the manager in
`CameraSession`, and gate an HDR/Night toggle on `isExtensionAvailable` **and**
`isImageAnalysisSupported`; refuse with a stated reason otherwise.

---

## 2. Low-light boost — adopted

**Source:** `CameraControl.enableLowLightBoostAsync`, added in CameraX 1.5.0,
<https://developer.android.com/reference/androidx/camera/core/CameraControl#enableLowLightBoostAsync(boolean)>

**Found**

- `CameraInfo.isLowLightBoostSupported()` and `CameraControl.enableLowLightBoostAsync(true)`.
- Devices on **Android 15+**, where the vendor supports it; otherwise the state is always `OFF`
  and enabling fails with `IllegalStateException`.
- It brightens preview/video/analysis streams — precisely the stream detection runs on — and is
  mutually exclusive with the torch, "last setting wins".
- It does not need the extensions artifact.

**Done:** CameraX pinned at **1.5.3**; `CameraSession.setLowLightBoost` checks support and never
throws; `ScannerViewModel.trackLowLight` asks for it below 0.30 mean luminance and releases above
0.45 (hysteresis), so the camera does not flip modes on alternate frames. No UI was added: it is an
automatic response to a dark frame, and the coaching line already says "More light" when the frame
is unusable.

---

## 3. ML Kit Document Scanner — adopted as an optional second path

**Source:** <https://developers.google.com/ml-kit/vision/doc-scanner/android> and the API reference
for `GmsDocumentScannerOptions` / `GmsDocumentScanningResult`.

**Found**

- `com.google.android.gms:play-services-mlkit-document-scanner:16.0.0`, ~300 KB app-size increase.
- On-device: "the models, scanning logic and UI flow are **dynamically downloaded by Google Play
  services**" — so first use may download, and no Play services means no scanner.
- `SCANNER_MODE_FULL` adds image cleaning on top of crop, rotation and filters; JPEG and/or PDF
  results; `CAPTURE_MODE_AUTO` exists.
- Returns `GmsDocumentScanningResult.pages[i].imageUri` and a PDF URI.

**Done:** `data/scan/SmartScanner.kt` builds the options; `feature/tools/SmartScanScreen.kt`
launches it and imports the JPEG pages through the existing `ImportManager`, so the result is an
ordinary editable document. It is in **Tools**, not the scanner tab: its flow is a Google-owned
activity, so none of this app's overlay, coaching, auto-capture or frame-quality gating applies
inside it, and pretending otherwise would mislead. The screen states the Play-services dependency
and that the app itself uploads nothing.

---

## 4. A pretrained corner detector — a real, adoptable candidate

**Source:** <https://github.com/DocsaidLab/DocAligner> (Apache-2.0), read in full.

**Found**

- A mobile-first model (PP-LCNet backbone, 128×128 input, heatmap regression head, ONNX export for
  ONNXRuntime on CPU or GPU) that returns **four document corners**, plus a classification head for
  "is there a document at all".
- The README documents the failure mode that matters here: at 128–256 px input, predicted corners
  are **5–10 px off** when scaled back to the original, because a 10 px radius collapses into one
  pixel. Their fix is heatmap regression plus contour centroids.
- Apache-2.0, so it can be shipped; the weights are PyTorch/ONNX, not TFLite.

**Why this fits this app's shape:** a 5–10 px corner error is exactly what `CornerRefiner` exists to
correct — it snaps each corner onto the local edge evidence, guarded to a 2 % shift. The hybrid the
brief asks for is therefore already half-built: classical detector → (optional) model corners →
local refinement → validation.

**Not adopted yet, and why:** shipping it means picking a runtime (ONNX Runtime Mobile or a TFLite
conversion), adding ~10–25 MB of native libraries and weights, and — critically — *measuring* it
against the classical path on real paper, which this workflow cannot do. Adding a model that has
never been compared against the detector already in place would be worse than not adding it.

**Next step, concrete:** add `com.microsoft.onnxruntime:onnxruntime-android`, export the LCNet
variant to ONNX, run it on the existing 704 px analysis plane, feed its corners through
`CornerRefiner`, and choose per-frame between model and classical by the detector's confidence and
the refined quad's edge support. Keep the classical path as the fallback it already is.

---

## 5. Dense-mesh dewarping — research exists, deployment does not

**Found (paper-level, not verified as shippable code here)**

- The rectification literature the brief names — DocUNet/DIR300/UVDoc style benchmarks and
  `DocTr++` — pushes pixel-wise backward mappings predicted by a network, typically ResNet/ViT
  encoders with a grid or flow head: tens of megabytes, seconds per page on a phone CPU.
- This app already implements the *consumer* half of that design: `MeshDewarp` composes a
  homography with a displacement along the page and applies it in one resampling, so a predicted
  field could be dropped in without touching anything downstream.
- **Lead, unverified:** repositories for UVDoc/DocTr under the names I expected returned 404 from
  GitHub in this session; the correct locations must be found and licence-checked before planning.

**Decision:** the shipped model stays the one-parameter symmetric bow plus manual straightening.
A mesh that is wrong is visibly worse than no mesh, and nothing here can validate one.

**Next step, concrete:** evaluate UVDoc-class models on the standard benchmarks, export the smallest
variant to ONNX, and only then extend `MeshDewarp` to consume a control grid. The parameter surface
(`PageEdits`) would need a compact mesh encoding at that point, not before.

---

## 6. Static analysis (detekt / ktlint) — planned, deliberately not in this change

**Found:** both are Apache-2.0, Gradle-native, and the standard pairing for Kotlin; detekt adds
complexity/duplication rules, ktlint formatting.

**Why not now:** introducing either into an existing codebase produces a first run of hundreds of
findings. Landing that together with behavioural changes would make the CI signal useless exactly
when it is being relied on. The honest sequence is a separate change that adds the plugin, a
baseline, and a `quality` job, with no application code touched — so a red build means the new gate
found something, not that the last feature broke.

---

## 7. The remaining items — what the research says, and what is doable here

### Memory: PSS instead of "peak heap" — adopted

`android.os.Debug.getMemoryInfo` is available from API 23 and needs no permission, so `MemoryReport.totalPssMegabytes`
puts the process's PSS on the same debug line as the stage timings. **Peak** heap is a different measurement and is
not claimed: it needs a sampling profiler running across the capture, which is a tool and a device, not a line of code.

### detekt and ktlint: the baseline is the trick, but the coordinates could not be verified

The effective approach, if the plugins are added: **generate the baseline in CI, then run the gate** — `detektBaseline`
followed by `detekt`, so the gate is green on the code as it stands and red only on *new* findings. That is a
regression gate rather than a style audit, and it avoids the hundreds-of-first-run-findings problem entirely.

What blocked it in this session: the Maven Central metadata paths for both plugin markers returned **404** here, so the
plugin id, version and Kotlin 2.2 compatibility were not verified. Adding an unverified build plugin is exactly how a
green build stops being green, so this stays a tracked item rather than a guess.

### Export history: plain code, no research needed

`ExportState` already carries the last result's size; history is a small append-only list beside it, written where the
export succeeds. It is the last plain code item on the board and needs no new dependency.

### Multi-module split: the last P0, and why it goes last

The packages are already layered as `core:*` and `feature:*`. The split itself is mechanical: `com.android.library`
modules, `api`/`implementation` wiring, and package names unchanged so imports move without a rewrite. It goes last
because it is the one change that can break every module at once, and it therefore wants the one verification pass.

### Not code at all

Golden images from photographs, native review of `values-ar`/`values-ur`, device latency and a model accuracy score:
each needs a device or a person, and none is a gate on the build.

## 8. Summary table

| Item | Status after this round | Evidence |
|---|---|---|
| Searchable layer for Arabic and Urdu | **Adopted**: bundled OFL font + ICU4J shaping (platform `android.icu` has no `ArabicShaping`) | `ScriptText`, `NotoNaskhArabic.ttf`, §RTL above |
| HDR | **Adopted**: same gated extension path as night | `CameraSession.setExtension` |
| Selectable text at any zoom | **Adopted** | `OcrLine.at`, viewer tap |
| PSS on the debug line | **Adopted** | `MemoryReport.totalPssMegabytes` |
| Export history | Plain code, next | `ExportState` |
| detekt / ktlint with a baseline | Planned; **plugin coordinates unverified (404 here)** | §7 |
| Multi-module split | Planned, last | §7 |
| Peak heap, golden photographs, native review, device figures | Not code here | §7 |

