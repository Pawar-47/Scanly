# Changelog

## Unreleased — the UX loop's status files, a real splash, and a scan tap you can feel

### Added

- **A splash on every supported version.** `androidx.core:core-splashscreen` 1.0.1, installed before
  `super.onCreate`, with `Theme.Scanly.Starting` as the activity theme: `windowSplashScreenBackground` is
  the app's own canvas colour (night-aware, so one style covers both themes), the icon is the launcher
  foreground, and `postSplashScreenTheme` hands over to `Theme.Scanly`. Android 12+ already showed a
  splash; Android 10 and 11 used to flash a blank canvas on a cold start.
- **`UX_STATUS.md`, `UX_BACKLOG.md` and `UX_COMPLETION_CHECKLIST.md`**, the staged loop's own status
  files. They record what is done, what is blocked on hardware, and the deliberate deviations from the
  brief — Material 3 components, Hilt, Navigation Compose, screenshot tests and the emulator CI job —
  so a decision is written down rather than silently skipped.
- **A haptic on the scan action.** The scan hands the user to Google's activity, so a light tick on the
  raised button is the only feedback this app can give before that screen appears.
- **Two launcher shortcuts** (`res/xml/shortcuts.xml`): **Scan** opens Google's scanner, **Import**
  opens the system picker with the same contract as the Tools row — images and PDFs — and imports
  through `ImportManager`. Both carry a custom action to `MainActivity`, and because the activity is
  `singleTop` the shell handles a request once and remembers that it did, so a rotation cannot reopen
  the scanner or the picker.
- **Reduced motion is honoured.** `ScanlyMotion.reduced()` flattens the ramp to zero, and
  `ScanlyTheme` supplies it when the device's animation scale is zero. Compose does not apply that
  scale to an explicit `tween`, and the navigation transition used a hardcoded 200 ms, so a device with
  animations switched off was still shown a fade; it now reads the theme's durations.
- **Screenshot coverage runs on the JVM.** `DesignScreenshotTest` renders `ScanlyTheme` in light and
  dark with Robolectric in native graphics mode, captures the frame and asserts the canvas and accent
  pixels, plus a guard that the two canvases are genuinely different colours. It is the screenshot half
  of the test plan with no emulator and no extra screenshot library, and it fails the build when a token
  changes in one theme only.
- **Crop corners can be nudged instead of dragged.** The crop was a drag-only gesture, which excludes
  TalkBack, a keyboard and a hand that cannot hold a phone steady: a corner is now chosen by name
  (TL / TR / BR / BL) and stepped a per cent per tap, and each tap applies and commits at once, so it
  is one undo step exactly like one short drag.
- **The library is two panes on an expanded window.** At 840 dp the filter pills become a navigation
  rail and the documents keep the rest, instead of a two-column grid stretched across 1200 dp with its
  controls at the far edge. The documents pane moved into one composable that both layouts compose, so
  the grid, the list, loading and the three empty states cannot drift apart. Every other screen is
  single-column and is centred at a 720 dp measure through `CenteredPane`, so a slider is never 1200 dp
  wide.

### Not claimed

- No TalkBack, font-scale, contrast or screenshot pass exists: `UX_COMPLETION_CHECKLIST.md` leaves
  those boxes open and says what each one needs.

## Unreleased — one scan path: Google's scanner, opened straight away

### Removed

- **Scanly's own viewfinder, and everything that existed only for it.** The scan tap now opens Google's
  ML Kit document scanner with nothing in between: no explanatory paragraph, no "Start smart scan"
  button, no intermediate screen. Deleted in the same change, because a second scan path meant a second
  set of results to learn:
  - `ScannerScreen`, `ScannerViewModel`, the CameraX analysis stream and its model participation;
  - the classical detector (`DocumentDetector`), corner refinement, boundary arbitration and crop
    validation (`CornerRefiner`, `BoundaryArbitration`, `DocumentCrop`, `PageBoundaryDetector`);
  - the bundled DocAligner corner model (`ModelPageDetector`) and its 2.3 MB asset and manifest;
  - the capture gate, the frame-quality veto, the coaching, the capture modes and the guides
    (`CaptureGate`, `FrameQuality`, `CaptureMode`);
  - the two-page spread splitter, the blank-page notice and the stage timings
    (`PageSplitter`, `BlankPage`, `CaptureProfiler`, `MemoryReport`);
  - their unit tests, the synthetic detection benchmark, the instrumented pipeline test, the
    model-integrity CI gate and its script, the TensorFlow Lite dependency, the CameraX extensions
    dependency and the proguard rules that existed for TFLite.

### Changed

- **The scan action is the whole scanning story.** `Dest.SmartScan` is opened by the raised scan
  button, Home, Library and the Tools row; it starts the Play services flow on first composition,
  closes itself when the scan is cancelled, and shows one line if the device cannot run it at all.
  A scan now imports its pages through `ImportManager` as an ordinary document — cropped, straightened
  and cleaned by Google's models, with its review step before the pages come back.
- **CameraX remains, for the code reader only.** `data/camera/CameraSession.kt` keeps preview, still
  capture, torch, zoom, tap-to-focus and lens switch, and nothing else; `ScanProcessor` keeps the
  rendering that the editor, the viewer and the exports need (`renderPreview`, `reprocess`).

### Not claimed

- Nothing here was seen on a device. Google's flow cannot be exercised in this workflow, and page
  detection and recognition quality remain unmeasured — `docs/model-card.md` says so, and no figure is
  claimed anywhere.

## Unreleased — Smart scan by default, and a shutter that can fire

### Changed

- **Google's ML Kit document scanner is the default scan action.** The raised scan button, Home and
  Library open a new `Dest.SmartScan`, which starts Google's flow immediately (`SmartScanScreen`'s
  `autoStart`) and imports the pages it returns through the usual `ImportManager`, so they are an
  ordinary document. Its `onFallback` replaces the screen with `Dest.Scanner` when Play services
  refuses, because leaving a scan tap on a screen that cannot scan is worse than the classical path.
- **Scanly's own viewfinder moved into Tools**, one row, so the live overlay, the coaching, the
  automatic shutter and the bundled model stay reachable — and so a device without Play services has
  somewhere to scan. The Tools row that used to open ML Kit now opens the viewfinder; the strings keep
  their keys and say what each one does.

### Fixed

- **The automatic shutter could never fire.** Two of its gates sat above what the pipeline produces for
  a real frame: `AUTO_CAPTURE_CONFIDENCE` was 0.75 while the combined score lands near 0.65 for a page
  a person calls perfectly aligned, and the stability tolerance was 0.035 of the frame, which a
  hand-held phone exceeds between two analysis frames. They are 0.60 and 0.05. Glare moved from 250
  over 0.10 of the frame to 254 over 0.12, because a white page under a lamp reaches a tenth of the
  frame at 250 by itself and was vetoing the very frame the user was told to fill with paper. The
  arbitration keeps its own 0.75 (`ARBITRATION_CONFIDENCE`), so "which engine to believe" and "when to
  fire" are separate numbers again. What still refuses a wall is the detector's geometry — one closed,
  page-shaped, edge-supported, brighter-than-its-surroundings outline — and that is untouched.

### Not claimed

- None of this was seen on a device: the thresholds are reasoned from the score's own arithmetic, not
  measured on captures, and Google's flow still cannot be exercised in this workflow.

## Unreleased — a preview shows its edit, and the preview asks the model

### Fixed

- **An editor preview now shows the edit it was made for.** `rememberFileBitmap` loaded inside
  `produceState`, guarded by `if (value == null)`. `produceState` restarts its block when a key changes
  but **keeps the value it already produced**, so once one bitmap had been loaded every later path kept
  displaying it — and the editor writes each preview under a new path by design. The crop, every filter
  preset and every adjustment slider were applied, written and never shown. The load is now keyed by the
  path itself (`remember` + `LaunchedEffect`), and the cache lookup uses the key the cache stores under
  (`path@size`), so it hits instead of always decoding again.
- **A model failure no longer discards the still's classical answer.** `ScanProcessor.detectPageIn`
  asked both detectors inside a single `try` whose `catch` answered "no page" for the whole still, so an
  inference that threw cost the capture a perfectly good classical outline. The two are asked
  separately now, cancellation propagates instead of being swallowed, and a debug build's log names the
  gate that refused the still next to what each engine said.

### Changed

- **The live preview asks the bundled model too.** `CameraSession` takes the same
  `PageBoundaryDetector` the still uses and runs one inference at a time off the analysis thread
  whenever the classical answer is absent or below the auto-capture gate; `BoundaryArbitration` then
  decides and the answer is published at display confidence. That is what covers the case the classical
  geometry must refuse — **a page filling the frame**, which `docs/model-card.md` has always listed as a
  known failure — so the outline can appear and the still can crop where only "no page" was possible
  before. The shutter still needs the classical detector's confidence: a model with an opinion about
  every frame must not be able to take a picture on its own.

### Not claimed

- None of this was seen on a device. The preview-load bug is demonstrated by the code path, not by a
  screenshot, and whether the bundled model's output decodes into four usable corners on this hardware
  is still unmeasured (`docs/model-card.md`).

## Unreleased — the fold is split down its middle

### Fixed

- **The split goes down the middle of the fold.** `PageSplitter.split` reported the *emptiest column* of
  the ink profile, which on a real spread is the fold's left edge: the left page then kept the whole fold as
  a strip of border and the right page lost it. It now takes the whole band of columns that carry as little
  ink as the emptiest one and returns its centre, so each half gets its own border. `PageSplitterTest` pins
  this with a fold a full 40 % of the page wide.
- **A skewed crop is cut along its own edges.** `PageSplitter.half` interpolated the cut's x along the crop's
  top and bottom edges but took a corner's y, so on a tilted capture the cut left the paper at one end and
  the crop carried a slice of the neighbouring page. Both ends of the cut are now interpolated in y as well.
  The two assertions in `PageSplitterTest` that expected the corner's y were encoding that bug, so they
  were corrected to the points on the edges rather than kept.

## Unreleased — HDR beside night, through the same gated extension path

### Added

- **An HDR toggle** in the capture chrome. Night and HDR share one session-level mechanism
  (`CameraSession.setExtension`) and differ only in the `ExtensionMode` bound, so HDR inherits the whole gate:
  it is enabled only when `isExtensionAvailable` **and** `isImageAnalysisSupported` both pass, refused with a
  stated reason otherwise, and a vendor extension that fails to bind falls back to the plain session.
- The two modes are exclusive, because one extension can be bound at a time: turning one on turns the other off
  in the state, and the screen applies both effects in order.

### Not claimed

- Nothing here was seen on a device: availability, the bind path and the still quality of HDR are unverified,
  exactly as night mode is.

## Unreleased — the searchable layer carries Arabic and Urdu too

### Added

- **A bundled script font** (`app/src/main/assets/fonts/NotoNaskhArabic.ttf`, 300 KB, SIL OFL 1.1 with its
  `OFL.txt` beside it): it covers the Arabic presentation forms that the built-in Helvetica cannot encode at
  all, so the searchable PDF no longer has to leave those pages without a layer.
- **Right-to-left shaping** (`data/pdf/ScriptText.kt`): PDFBox writes glyphs in the order it is given with no
  complex-text layout, so logical Arabic would come out as isolated forms in reverse — wrong, not merely poor.
  ICU4J does both jobs (`ArabicShaping` for the contextual forms, `Bidi` for the visual order) because the
  platform's own `android.icu` has no `ArabicShaping` at all, and a line the shaper refuses is left out
  rather than drawn mis-shaped.
- **Per-line font choice** (`PdfBoxExporter`): Helvetica for a Latin line, the bundled font for anything else,
  and a missing font degrades to the old Latin-only layer instead of failing the export.

### Not claimed

- One line at a time: full paragraph bidi is not run, so a line mixing a long Latin run with an RTL script may
  order its parts imperfectly. ICU4J is pure Java, so the shaping is covered by a JVM test
  (`ScriptTextTest`).

## Unreleased — an optional watermark on the PDF

### Added

- **PDF with watermark**, a row beside the ordinary PDF export in the viewer's actions sheet: the document's
  title is drawn across every page, rotated, in faint grey, **after** the page image so it cannot be mistaken
  for the document's own content. It is painted only, never written into the text layer, and the plain PDF export
  stays untouched — the watermark exists only because the user chose it.

### Not claimed

- Drawn with the platform canvas, so it is a visual mark and nothing more: it carries no certificate and proves
  nothing about who made the file, which is the same stance the app takes on signatures.

## Unreleased — a line is selectable at any zoom

### Changed

- **The text tap follows the zoom.** The page is drawn with a zoom and a pan on top of the fitted rect, so the
  tap is now undone through that same transform before it is mapped to the page
  (`graphicsLayer` scales about the layer's centre and then translates, and the inverse is the same in reverse).
  The earlier version refused a tap on a zoomed page; that refusal is gone, and reading a word at 4× now works.

### Not claimed

- The mapping is arithmetic and unit-testable only through the sheet's behaviour; nothing here is verified on a
  device.

## Unreleased — tap a line in a page and take its text

### Added

- **Selectable text on a recognised page.** A tap on the fitted page selects the recognised line under the
  finger and shows it in a sheet with **Copy** (`ViewerViewModel.selectLine`, `OcrLine.at`). The most
  specific containing box wins, because boxes overlap — a line inside a paragraph, a word inside a line.
- **Honest refusals:** a tap on bare paper, a page that was never recognised, and a line with no box all
  answer nothing rather than the nearest word; and a **zoomed** page reads with the pinch gesture, because
  mapping a tap through the zoom would point at a box that is not where the word is.
- `OcrLineAtTest` covers the overlap rule, the empty page, a line with no box, and the box edge counting as
  inside.

### Not claimed

- The tap is measured on the fitted page only, so a zoomed page does not select text; that would need the box
  mapping to go through the same transform as the zoom. Nothing is verified on a device.

## Unreleased — OCR line boxes, so the searchable layer sits on the words

### Added

- **Line boxes and confidence from the recogniser** (`domain/ocr/OcrLine.kt`, `MlKitOcrEngine.recogniseLines`):
  one inference returns the text, each line's normalised box and ML Kit's own confidence; a line whose model
  reports no confidence keeps `UNMEASURED` rather than passing 0 off as a measurement.
- **Stored beside the page, not in a column**: `DocumentStorage` writes `page_<id>_ocr.txt` through
  `OcrLineCodec`, so OCR output stays separate from the image and the page row, re-running recognition is a
  file swap, and deleting a document deletes its boxes with it — no Room migration, no schema change.
- **The searchable PDF places each line where it was read** (`PdfBoxExporter`): font size follows the line's own
  box height, so a reader's selection lands on the words. Redaction still removes the layer entirely, and a line
  the Latin-1 font cannot encode is left out rather than written as mojibake. A page with no boxes falls back to
  the row layout exactly as before.
- **One inference per page**: `OcrProcessor` asks for the lines first and derives the text from them, falling
  back to `recognise` only for an engine without boxes (Tesseract), so no page is recognised twice.

### Not claimed

- Selectable-text regions in the viewer are still to come; the boxes are stored and used by the export.
  Tesseract's lines report no boxes, which is why the fallback exists. `OcrLineCodecTest` covers the format,
  malformed entries, clamping and the unmeasured confidence.

## Unreleased — the searchable PDF carries metadata, and a generated golden corpus gates the stages

### Added

- **PDF metadata on the searchable export** (`PdfBoxExporter`): title, author and creator `Scanly`, the
  document's tags as subject and keywords, and the export time as creation/modification date. The plain image
  PDF cannot carry metadata at all — the platform `PdfDocument` exposes no document information — and the model
  card says so rather than pretending both exports are equal.
- **A generated golden corpus** (`GoldenCorpusTest`): one page per audit family — flat paper, a shadow
  gradient, thin print, a tilted page, a curled page, a two-page spread — with every stage's invariant on it,
  plus the black-and-white purity rule and a size check for every preset. It is a single gate that fails when
  any stage regresses, done without binary fixtures: each page is generated from its geometry, so the corpus is
  reviewable and cannot rot into screenshots nobody can explain. What it is **not**: a substitute for
  photographs, and nothing in it is claimed about a real camera.
- **Used heap in the debug capture line**: `CaptureProfiler`'s report now ends with the runtime's used heap in
  MiB (`MemoryReport`), so one debug log line carries both the stage timings and the memory cost of a page.

### Not claimed

- Peak heap and per-allocation accounting are not measured; `MemoryReport` is the plain runtime figure.
- Still no device figure of any kind.

## Unreleased — the camera's night extension, gated so it cannot blind the scanner

### Added

- **A Night toggle** in the capture chrome, bound through CameraX Extensions: the vendor extension
  combines a burst of frames into one cleaner still, which low-light boost cannot do because it has to keep a
  live stream running. The two are complementary and both are offered.
- **The gate the research demanded.** With an extension bound, `ImageAnalysis` may not be bindable at all,
  and that stream is what feeds detection, auto-capture and coaching. Night mode is therefore enabled only
  when `isExtensionAvailable` **and** `isImageAnalysisSupported` both pass; otherwise the session refuses
  with a stated reason and stays exactly as it was, rather than silently turning the scanner blind.
- **A vendor extension that fails to bind** falls back to the plain session once, and the lens switch clears
  the extension, because the other lens may not have it.

### Not claimed

- Nothing here was seen on a device: availability, the bind path and the still quality are unverified. HDR is
  not offered — only night is wired, and claiming HDR without the same evidence would be a claim about a
  capability that was never bound.

## Unreleased — a capture reports its own stage timings, locally

### Added

- **`CaptureProfiler`**, a local, telemetry-free stage timer for one capture: detect, render and
  thumbnails are timed in `ScanProcessor` and logged as one line in **debug builds only**. Nothing is stored
  and nothing is uploaded, and the clock is injectable so the arithmetic and the line format are unit-tested
  with a fake clock instead of a stopwatch (`CaptureProfilerTest`).
- The report is the sum of the stages, not wall-clock start to finish, and it says so: overlapping stages
  would otherwise be counted twice.

### Not claimed

- Still no device timing figure. This is the instrument that produces one when a capture runs on a phone; the
  budgets in `docs/performance-budget.md` remain targets, not measurements.

## Unreleased — an export can be cancelled, and a failure can be retried

### Added

- **Cancellation that actually stops.** `PdfExporter` checks for cancellation between pages and
  `DocxExporter` between package parts, and both delete their scratch file in `finally`, so a cancelled
  export leaves no truncated PDF or DOCX where the user expects a readable one. Cancellation is rethrown rather
  than swallowed by the `catch (Exception)` that reports a failure.
- **Cancel and retry in the viewer.** A cancel button appears beside the progress ring while an export runs;
  the notice distinguishes *cancelled* from *failed*, because only one of them is worth investigating; and a
  failure or a cancellation offers a one-tap **Try again** that repeats the same export with the settings the
  user already chose (`ViewerViewModel.cancelExport`/`retryExport`).

### Not claimed

- Progress is a spinner, not a percentage: the platform `PdfDocument` writer reports no per-page progress,
  and inventing one would be a fake number. Per-page progress needs a counting callback around the loop,
  which is a small change to `PdfExporter` and its callers.

## Unreleased — a two-page spread becomes two pages

### Added

- **The Spread capture mode.** A guide twice as wide as a page for an open book, a fold-out or two sheets
  side by side; each capture is split at the gutter it finds, and both pages are appended.
- **`PageSplitter`.** The gutter is the column band carrying the least ink in the middle of the page, with
  two refusals that keep an ordinary page whole: the gutter column must carry under 30 % of the ink an
  average column carries, and **both** halves must carry at least 12 % of the page's ink. So a margin
  between paragraphs is not a fold, and a left-aligned page is not cut in two.
- **The split is a parameter, not a pixel copy.** The gutter is measured on the rectified page and
  expressed as a crop of the original capture, interpolated along the crop's own top and bottom edges, so
  each half is editable, undoable and re-rendered from the original like any other page. No gutter found
  means one page — guessing a split would be worse than not making one.

### Not claimed

- The thresholds are reasoned and unit-tested, not calibrated against real books; `PageSplitterTest` covers a
  spread, a left-aligned page, a full-width page, an empty page, a tiny frame and the half geometry.

## Unreleased — a blank page is reported, never silently dropped

### Added

- **Blank-page detection** (`domain/imaging/BlankPage.kt`). Two measurements in order: a page with almost
  no luminance structure — a flat sheet, or a shadow across it — is blank whatever its ink coverage, and a
  page with structure but under 0.4 % ink is blank too. Measured on the **finished** page, after cropping
  and enhancement, so the notice describes what was saved rather than the raw capture.
- **The notice.** `ScanProcessor.Outcome` and `SessionPage` carry the flag, and the capture screen says
  "That page looks blank. It is kept — long-press its thumbnail to retake it." It is reported, never used
  to drop a page: a divider or a back side can be deliberate, and deleting a user's page is not a scanner's
  decision. `BlankPageTest` covers flat, shaded, text, a single stamp, a tiny frame and a buffer that does
  not match its dimensions.

### Not claimed

- The two thresholds (28 luminance deviation, 0.4 % ink) are reasoned and unit-tested, not calibrated
  against real captures; a page with a single short line of print is deliberately **not** called blank.

## Unreleased — device verification handed to the product owner, not a CI gate

### Changed

- **CI no longer runs an emulator.** The instrumented job cost up to 50 minutes of emulator time on every
  push to `main` and made a green build depend on a virtual camera. Device verification belongs to the
  product owner, on their own hardware, whenever they choose — so the job is gone. The tests stay in
  `app/src/androidTest` and run on demand with `./gradlew :app:connectedDebugAndroidTest`; the `verify` job
  still compiles them, so a broken instrumented test cannot land unnoticed.
- **No device run is a gate anywhere.** `IMPLEMENTATION_STATUS.md`, `TODO.md`, `COMPLETION_CHECKLIST.md`,
  `docs/testing-plan.md` and `docs/model-card.md` no longer treat a physical-device pass as a blocker. Each
  says what is implemented, what the tests cover, and what a device run would *add* rather than what it
  holds up.
- `docs/testing-plan.md` reframes the emulator-camera recipe as an optional convenience, not a step that must
  happen before anything else can.

### Not claimed

- Still no physical-device result, no model accuracy score and no latency figure. Those are now recorded in
  `docs/TESTING.md` when the owner runs them, not prerequisites for the build.

## Unreleased — a real trained page model, bundled and arbitrated

Engineering milestone, not a store release.

### Added

- **The bundled page-corner model.** `app/src/main/assets/models/docaligner_lcnet100.tflite` — DocAligner
  `lcnet100` FP16, 2,434,328 bytes, Apache-2.0 weights (TFLite export redistributed under MIT by
  `iotashan-llc/react-native-dl-scan`), run through TensorFlow Lite 2.17.0 on the same analysis plane the
  classical detector uses: 256×256 RGB in, `[1,128,128,4]` corner heatmaps out, decoded by per-channel
  argmax plus a local soft-argmax centroid.
- **A detector interface and a real arbitration rule.** `PageBoundaryDetector` gives both engines one shape,
  and `BoundaryArbitration` decides between them: the model is used when the classical detector found
  nothing, when the two agree within 8 % of the frame, or when the classical answer is unconfident — and a
  confident classical answer wins a disagreement. Whatever wins is refined by `CornerRefiner` and re-validated,
  so the model can add an answer but never fabricate a page.
- **Failure is `null`, always.** Missing asset, corrupt file, unexpected tensor shape, an interpreter that
  will not start, an inference that throws: each answers `null`, and `null` leaves the classical detector in
  charge. The app works with the model deleted, and that configuration is what the unit tests cover.
- **Emulator-executed pipeline tests** (`androidTest/ScanPipelineDeviceTest.kt`): the model loads and never
  returns an impossible quad; a capture becomes a page plus a thumbnail; a page with no detectable boundary
  still produces a page. These run on a real Android runtime in CI.
- **The model-integrity gate is now enforcing**, not just prepared: `check-model-artifacts.sh` verifies the
  bundled file's exact bytes (`git_blob_sha`, and `sha256` once pinned), its size ceiling, its manifest and
  its licence, and prints the SHA-256 so it can be pinned on the next run.
- `docs/model-card.md` now documents the bundled model, its provenance, its contract, its documented
  5–10 px weakness, the arbitration policy, and the acceptance procedure for a replacement.

### Not claimed

- **No accuracy figure.** The model is contract-tested on the emulator; it has not been scored against the
  classical detector on labelled photographs.
- **No physical-device verification.** The emulator runs the pipeline; a lens, focus, glare, low-light boost,
  latency and OCR accuracy are still device questions. The emulator-camera route that would extend this is
  written down in `docs/testing-plan.md`.
- **The multi-module split** is still the first P0 in `TODO.md`.

## Unreleased — the execution loop's state board, and the foundation it asks for

Engineering milestone, not a store release. **Nothing here has been verified on a device.**

### Added

- **`IMPLEMENTATION_STATUS.md`, `TODO.md`, `COMPLETION_CHECKLIST.md`.** The loop's state files: what is
  implemented, what is blocked and by what, and what is deferred. They say plainly that no row is
  **Completed** on code and CI alone, and that two P0 items (a bundled model, a device run) cannot be
  closed in this workflow.
- **Named dispatchers** (`core/common/di/AppDispatchers.kt`). Camera analysis, inference, pixel maths,
  OCR and file I/O are separate names with production defaults, so a caller says what it is doing and a test
  can replace one kind of work without replacing the others. `ScanProcessor` now runs its pixel maths on
  `dispatchers.image` instead of an unnamed `Dispatchers.Default`.
- **Privacy-safe logging** (`core/common/log/ScanlyLog.kt`): severity, tag and a message on one line, with
  absolute paths, `file://` and `content://` URIs redacted before anything reaches logcat; silent in release
  builds (`BuildConfig.DEBUG` enables it). `ScanlyLogTest` asserts the redaction and the one-line format.
- **A model-integrity gate in CI** (`.github/scripts/check-model-artifacts.sh`): presence, SHA-256, a size
  ceiling and a manifest declaring version, tensors, normalisation and licence for every bundled model. With no
  model present it passes with an explicit "classical-only build" notice, because a build without a model is a
  valid build.
- **The four documents the loop requires**: `docs/offline-policy.md` (what works in airplane mode, the one
  Play-services exception, and what never leaves the device), `docs/performance-budget.md` (budgets and the
  bounds enforced in code, with every device figure marked unmeasured), `docs/testing-plan.md` (what each
  test layer covers and what cannot be tested here) and `docs/model-card.md` (the detector in use, the model
  slot, and the candidate model with its acceptance procedure).

### Not claimed

- **No multi-module split yet.** The packages are already layered as `core:*` and `feature:*` would be, but
  the Gradle boundaries are not split: a restructure of that size cannot be attempted without a compiler, so
  it is the first P0 in `TODO.md` with a step-by-step plan and one green CI run per step.
- **No bundled model.** `docs/model-card.md` records the slot, the manifest schema and the acceptance
  procedure; `TODO.md` records the blocker (no weights, no training data, no device to validate on).
- **No device run.** Capture, auto-capture, enhancement output, OCR accuracy, latency and memory remain
  unverified, exactly as `IMPLEMENTATION_STATUS.md` says.

## Unreleased — a trained-model path, low-light boost, and the research behind the rest

Engineering milestone, not a store release. **Nothing here has been verified on a device.**

### Added

- **Smart scan (ML Kit document scanner).** An optional second capture path in Tools, running
  Google's on-device scanner (`SCANNER_MODE_FULL`: crop, rotation, filters, image cleaning) and
  importing the returned pages through the same `ImportManager` as the picker, so the result is an
  ordinary document. It is not the default: its flow is a Google-owned activity, so Scanly's
  overlay, coaching, auto-capture and frame-quality gate do not apply inside it, and the scanning
  module is delivered by Google Play services, which may download on first use. The screen says so,
  and a device without Play services falls back to the app's own scanner.
- **Low-light boost.** `CameraControl.enableLowLightBoostAsync` (CameraX 1.5+, Android 15+, vendor
  dependent) is asked for when the analysed frame's mean luminance falls below 0.30 and released
  above 0.45, so the camera brightens the preview *and the analysis stream* — the stream detection
  runs on — instead of leaving a dark page undetectable. No UI: it is an automatic response, and
  the coaching line already asks for more light when the frame is unusable.
- **`docs/RESEARCH_NOTES.md`.** What was looked up for the parts this app does not build: the
  CameraX extensions API and the constraint that decides its design, the ML Kit scanner's Play
  services dependency, a licensed pretrained corner detector whose 5–10 px error is exactly what
  `CornerRefiner` corrects, and why dense-mesh dewarping still needs a model.

### Changed

- **CameraX 1.4.2 → 1.5.3.** The floor for low-light boost. No other camera behaviour was changed.

### Not claimed

- No device run, so the smart scan flow, the boost and CameraX 1.5.3 itself are unverified here.
- The pretrained corner model is **identified and licence-checked, not shipped**: it needs a
  runtime, weights, and a measurement against the classical detector on real paper.
- CameraX HDR/Night extensions are **not wired**: with an extension bound, `ImageAnalysis` may not
  be bindable, so enabling one can silently disable detection unless it is gated and explained.
- detekt/ktlint still absent; adding them as their own change is the honest sequence.

## Unreleased — corners refined, pages straightened, focus where you tap

Engineering milestone, not a store release. **Nothing here has been verified on a device**: the
refiner and the estimator are unit-tested against synthetic pages whose geometry is known to the
pixel, which says the arithmetic is right, not that a phone in a room agrees.

### Added

- **Corner refinement (`CornerRefiner`).** The detector returns the extreme points of a *dilated*
  edge mask, so each corner sits a pixel or two outside the boundary a user can see. Every captured
  still is now refined before it is used as a crop: each corner searches a small window for the
  position where the two edges meeting there have the most support. It is a local search, not a
  second detector, and it refuses to move a corner more than 2% of the frame, returns the original
  quad when no corner finds better evidence, and re-validates the result.
- **Straightening (`SkewEstimator`, `PageEdits.skew`).** The classic projection profile: ink is
  projected onto an axis perpendicular to each candidate angle and the angle whose projection is
  sharpest is the tilt of the text lines. Reported in degrees, bounded to ±8, and applied as a
  rotation of the **sampling grid** inside `MeshDewarp` — so perspective, curvature and skew cost
  one resampling between them rather than three passes that soften the page three times. The
  editor's Enhance panel gains a *Straighten* slider and an *Auto straighten* button; Auto measures
  the current preview and adds the result, and does nothing when the page has no text lines to
  measure.
- **Tap to focus and meter.** A tap on the preview focuses and meters at that point
  (`FocusMeteringAction`, AF and AE together) and shows a ring where it landed. The far side of a
  page held at an angle is the part that comes out soft, and it is never the frame's centre. The
  lock releases back to continuous autofocus after four seconds.
- **An "On device" indicator** on the capture screen, so the privacy claim is visible where the
  camera is, not only in Settings.

### Not claimed

- No device run: whether the estimator agrees with a real page of print, whether the refiner helps
  or hurts on a low-contrast page, and whether tap-to-focus feels right are all untested.
- Straightening cannot tell a deliberately slanted subject from a bad capture, so it is a parameter
  the user can set back to zero rather than a silent bake-in.
- Still no ML segmentation model, no dense mesh prediction and no NPU delegates: those need weights
  trained and validated outside this workflow.

## Unreleased — the frame is judged as well as the outline, and a curled page can be straightened

Engineering milestone, not a store release. As with every checkpoint before it, **nothing here has
been verified on a device**: the thresholds are reasoned rather than measured, and a passing unit
test says the arithmetic is right, not that a phone in a dim room agrees.

### Added

- **Capture gating on the frame itself.** `FrameQuality` measures the analysis frame the detector
  already sees — focus as the standard deviation of the Laplacian, mean luminance, and the fraction
  of blown pixels that means glare — and `CaptureGate.onFrame` takes that verdict as a default-true
  veto. A page that is perfectly still but out of focus, too dark or behind a highlight no longer
  fires the shutter, and recovering the focus does **not** restart the stability window, so the
  capture happens on the first good frame.
- **Coaching instead of one fixed hint.** `CaptureCoach` turns the gate and the measurement into a
  single instruction — *more light*, *avoid glare*, *hold still, the page is not in focus*, *move
  closer*, *hold steady* — and the capture screen shows exactly that line.
- **Curvature correction (`MeshDewarp`).** A symmetric bow about the page's vertical centre, applied
  in the same step as the perspective map and bounded so a maximum setting moves a row by about four
  per cent of the page height. `curl = 0` delegates to `PerspectiveTransform` and produces
  byte-identical output, asserted by test, so no existing page changes.
- **`PageEdits.curl`**, the parameter behind it: one more codec key, zero when absent (so a spec
  written by an older build decodes to a flat page), and cleared with the rest of the geometry by
  Reset. The editor's Enhance panel gains a *Page curve* slider.
- **Speck cleanup for the black-and-white preset.** `Enhancer.removeSpecks` clears a pixel that is
  genuinely alone and fills a one-pixel pinhole, without the majority filter that would eat
  one-pixel print.

### Not claimed

- **No device run**, so auto capture with these thresholds is unverified. The thresholds are
  deliberately loose: a scanner that refuses a readable page is worse than one that takes a soft
  photo the user can see and retake.
- **The curvature model is one-dimensional.** It straightens a sheet that bows symmetrically away
  from the camera. A book spine bows asymmetrically and a folded letter has two creases; both need
  a predicted displacement field or a mesh editor, and neither is built — the app says so beside
  the slider.
- No figure for detection recall, capture reliability or latency is claimed anywhere.

## Unreleased — detection measured across scenarios, and the defect that found

Engineering milestone. Not a store release. **Nothing here has been verified on a device**, and the
benchmark is still synthetic: what follows is a better regression net and one real detector fix, not
a claim about photographs.

### Fixed

- **A page wider than it is tall was refused.** The benchmark's new landscape-card family returned
  *no page* for all four frames (200x120 in a 240x320), so recall fell to 24/28 while every other
  family was detected — the ordinary way a card, receipt or ID is photographed, and the audit's own
  table lists orientation. The cause was in `sideSupport`: a quad's corners are the extreme points of
  a mask **dilated by two pixels**, so each side sits up to that far outside the edge it traces, and
  the support search reached only ±2 px — putting the real edge exactly on the boundary of its
  window. It now reaches `DILATE_RADIUS + 2`.
- **A failed first capture left an empty document** in the library, with no pages and no thumbnail,
  plus a stray derivative file. The session document is created lazily by the first capture, so it is
  now deleted when that capture produces nothing.
- **Five unnamed buttons in the library's multi-select bar.** Every bar action passed
  `contentDescription = null`, so TalkBack announced them with no name; each now takes the existing
  action string as its label. The viewer's page image, a long-press target, had no description
  either.
- **The camera chrome's controls were 44 dp** against the design system's own 48 dp minimum touch
  target; they are 48 dp now.

### Added

- **`DocumentDetector.detect` takes an optional `trace` sink.** Every refused candidate reports the
  gate that refused it with its measured value, and a run that produces nothing says so, so a
  refusal can be diagnosed from a log instead of guessed at. `DocumentDetectorTest` and every caller
  are unchanged, because the parameter defaults to null.
- **The detection benchmark measures seven scenario families** — baseline, tilted, rotated 8°, low
  contrast (55 levels apart), shadow across the page, receipt, landscape card — four frames each,
  with a per-family hit count, instead of the same rectangle twelve times. It found the card defect
  on its first run.

### Not claimed

- No real-photo recall, capture-reliability or latency figure. The brief's 90% target on photographs
  remains unmeasured, and the seven families do not narrow that: curved or folded paper, specular
  highlights and motion blur cannot be drawn honestly as a flat greyscale frame and stay on the
  manual checklist.
- Nothing is physical-device verified.

## Unreleased — scanner pipeline: independent still detection, one lock, no stale state

Engineering milestone. Not a store release. **Nothing here has been verified on a device**: it is
implemented and covered by JVM tests, which is a different claim.

### Fixed

- **The crop no longer comes from the preview.** `ScannerViewModel` used to pass the live preview
  quad to `ScanProcessor.processCapture`, and the processor only ran detection on the still when no
  preview quad existed — so the ordinary capture path cropped with preview coordinates. Those come
  from a throttled, downscaled analysis frame whose geometry is not guaranteed to match the saved
  JPEG: a different rotation, a different aspect and a frame that is a fifth of a second old are all
  reachable. Every capture is now detected independently from its own file
  (`ScanProcessor.detectPageIn`, 704 px), validated (`DocumentCrop.isUsable`) and grown by a 0.6%
  margin (`DocumentCrop.expand`) so the page's edge is not clipped. A shape that cannot be a page
  becomes "no crop, adjust it in the editor", never a page sliced to the wrong outline.
- **The capture lock is taken before the shutter.** It used to be taken inside `saveCapture`, which
  only runs once the JPEG exists, so a second shutter press or a second automatic request could
  start an overlapping capture. `beginCapture()` is synchronous, is the first thing the screen
  calls, and `saveCapture` shares that one lock.
- **A frame can no longer leak across a capture.** While the lock is held, `onFrame` ignores
  analysis results, the overlay's detection is cleared when the lock is taken, and `CameraSession`
  pauses analysis (`setAnalysisEnabled`) so nothing analysed before the shutter is delivered after
  it. Detection resumes on the next frame with the throttle cleared, which is what stops the
  previous page's outline appearing over the new scene.
- **Multi-page scanning no longer stops after the first page.** The "same document" memory was kept
  forever, so the next sheet laid down in the same position was suppressed. It now expires after
  900 ms of frames without a page; a brief occlusion does not re-arm it, so the sheet just captured
  cannot be taken twice.
- **A decoder hiccup no longer holds the shutter back.** A failed analysis frame used to report "no
  detection", which restarted the stability window. It is now dropped silently.

### Added

- `domain/scanner/CaptureGate.kt` — the stability, cooldown and duplicate rules, extracted from the
  ViewModel so they can be tested: `CaptureGateTest` covers a steady page, a page that never settles,
  an empty frame, a held sheet, a new sheet in the same place, a brief occlusion, the cooldown, and
  a reset. Consecutive **still samples** (three) are now required, not elapsed time alone.
- `domain/imaging/DocumentCrop.kt` — crop validation and the safety margin, with `DocumentCropTest`.
- `Enhancer.autoDocument` — the default document treatment, replacing `magicColor(0.55)` for
  `FilterPreset.Auto`: flatten the lighting, neutralise the paper colour, stretch ink against paper
  (only when there is real separation), median-denoise, then sharpen. No saturation lift — that
  belongs to the explicit Magic colour preset. `Enhancer.denoise` is a five-point cross median, which
  removes a hot pixel but keeps a two-pixel stroke, which a 3x3 block does not.
- `EnhancerDocumentTest` — flat paper does not speckle or blow out, a shadow gradient is flattened,
  thin ink stays clearly darker than its paper, a hot pixel is removed, a hard edge survives, and
  black & white keeps pure black text on pure white paper.
- `Enhancer.binarize` now compares each pixel with 86% of its local mean (Bradley's ratio) instead of
  the local mean minus eight, which printed faint grey text as white.
- **Capture readiness is now visible.** With auto capture on, the page outline takes the accent
  colour only when the detection is confident enough to be taken on its own, and a line above the
  shutter reads "Hold steady" or "Fit the whole page in the frame". Previously a page that was merely
  detected and a page that was ready to capture looked identical.

### Not claimed

- **No device verification.** Camera behaviour, real-photo detection accuracy, the automatic capture
  feel and the enhancement result on real paper are all unverified. CI runs the JVM suite and an
  emulator with no usable camera; the manual checklist in `docs/TESTING.md` is still the gate.
- No accuracy or latency figure is claimed for detection or enhancement.

## Unreleased — PDF page tools: merge, reorder, extract, rotate

Engineering milestone. Not a store release.

### Added

- **Page-level PDF operations** for PDFs the user already has. Tools → PDF pages opens the system
  picker: one file can be written with any selection of its pages in any order, several files can be
  merged in the order they were picked, and a single file can be split into one PDF per page and
  shared as a ZIP. Every page can be rotated by 0/90/180/270 on the way out.
  - `data/pdf/PdfPageTools.kt` copies pages with `PDDocument.importPage` for both merging and
    extraction, so there is one copy routine rather than a second engine, and no `PDFMergerUtility`
    path to keep in step with it. Picked files are copied into the app's cache because a content
    provider only hands out a stream while PdfBox needs random access; those copies are deleted when
    the sheet closes, and the written PDF lives in the export cache, so cleaning up can never remove
    the result.
  - `domain/pdf/PdfPageSelection.kt` parses the selection grammar — `1-3,5`, `4`, `2-`, `-2`,
    `all`/`*` — into 0-based indices **in the order written**, and snaps a rotation to a quarter
    turn. Duplicates are kept on purpose: one parser serves both "keep these pages" and "put them in
    this order".
  - `PdfPageSelectionTest` covers the grammar, the refusals (out of range, backwards range, junk,
    nothing written) and the rotation snapping.

### Not claimed

- **No PDF-file redaction.** Moving pages cannot remove text from a page, and the app still never
  presents a black rectangle over a PDF's text as redaction.
- **No page-content editing, form fields or PDF annotations.** The tool moves whole pages.
- Inserting pages into the middle of another file's list is the same copy routine with a different
  selection, but it has no button yet.
- Nothing here has run on a device: PdfBox `PDDocument.load` and `importPage` are unverified at
  runtime, and the minified release build has not been exercised with them.

## Unreleased — adopted Tesseract for Arabic and Urdu OCR

Engineering milestone. Not a store release.

### Added

- **Arabic and Urdu text recognition**, by adopting a mature open-source engine instead of writing
  one: Tesseract4Android 4.9.0 (Apache-2.0, Tesseract 5.5.1) with the `ara` and `urd` models from
  `tesseract-ocr/tessdata_fast` bundled as assets. Both scripts were previously reported as
  "Blocked — no ML Kit model"; they are now offered.
  - `data/ocr/TesseractOcrEngine.kt` copies each model into app-private storage on first use,
    reuses one `TessBaseAPI` per language, serialises calls through a `Mutex` because the API is
    not thread-safe, and never leaves a half-written model behind.
  - `data/ocr/CompositeOcrEngine.kt` routes a language to the engine that can actually read it, so
    ML Kit keeps Latin, Devanagari, Chinese and Japanese and nothing else changes.
  - `settings.gradle.kts` adds JitPack behind a content filter that admits only this one group;
    `proguard-rules.pro` keeps the JNI wrapper classes in minified release builds.
- `OcrLanguage.Arabic` and `OcrLanguage.Urdu` are now `supported`, so Settings offers them and
  `OcrProcessor` runs them.

### Not claimed

- **No Urdu or Arabic accuracy figure.** Tesseract's quality on these scripts must be measured on
  a fixture set before any number is published; the feature is offered, not scored.
- The searchable-PDF text layer still cannot carry Arabic or Urdu, because the built-in Helvetica
  font is Latin-only. Extraction, search and copy work; a layered PDF for RTL scripts needs a
  bundled Unicode font, which is not done.
- Nothing here has run on a device, so Tesseract initialisation, model extraction and recognition
  are unverified at runtime.

## Unreleased — application audit: detection, review, signatures, redaction, palette

Engineering milestone. Not a store release.

### Fixed

- **False-positive document detection.** The detector took the extreme points of every edge pixel in
  the frame, so walls, doors, floors, curtains and furniture were detected as pages and auto
  captured. It now labels connected edge components and takes the corners of one closed outline,
  refusing candidates that are not inset from the frame, convex, near-rectangular in pixel space,
  supported by edges on all four sides, or not brighter than their surroundings. Auto capture needs
  0.75 confidence; the preview outline still draws at 0.45.
- **Automatic cropping** relied on a confident preview quad, so a manual shutter press often saved
  an uncropped page. A capture without one is now analysed on its own small decode and cropped.
- **Signature drawing.** The pad's gesture handler sat on the weighted remainder of a column shared
  with spacers, so only the strip below the hint text accepted a finger, and the saved bitmap used
  the whole card. The pad is one full-size canvas taking every pointer event from touch-down, with
  undo and redo, and the PNG is cropped to the ink (`InkBounds`).
- **Redaction leaks.** A redacted page's recognised text was still written into the searchable PDF
  layer and the `.txt` export. Both now omit it, with a `[redacted page]` marker in text exports.
- **Gestures that barely moved.** Crop corners, the signature box and the redaction box keyed their
  drag detectors on the value being dragged, so the detector restarted after each frame and the
  handle advanced one step per touch. They key on a constant and read the latest value.

### Added

- **Capture review**: tapping a session thumbnail opens the document in the editor; long press
  removes the page (previously the only action was removal).
- **Signature rotation** (15° per tap) stored on the placement and honoured by the stamp in pixel
  space.
- **Redaction move and resize** after drawing, with the region outlined on the preview.
- **Synthetic detection benchmark** (`DocumentDetectionBenchmarkTest`): recall, precision and
  false-positive rate over generated positives and the shapes that were reported as false captures,
  printed in the unit-test log. Real-photo accuracy remains unmeasured and is not claimed.
- Tests: `InkBoundsTest`, `SignatureRotationTest`, five new detector cases.

### Changed

- **Palette**: cool grey canvas, white cards, a single blue accent, with AA contrast ratios recorded
  in `core/designsystem/token/Colors.kt`. Hardcoded teal highlights in the editor now use the accent.
- `docs/FEATURE_MATRIX.md` and `docs/MASTER_WORK_PLAN.md` (checkpoint 10) record what is
  device-verified and what is not. Nothing in this entry has been exercised on a device.

## [0.3.0] — Android 10 floor and the Tools hub (checkpoint 4)

Engineering milestone. Not a store release.

### Added

- **Tools hub** (fourth bottom-bar destination): import files (photos and PDFs), images → one PDF
  with the share sheet, QR/barcode reading from a still image with ML Kit, and duplicate detection
  with "keep the oldest, trash the rest". Every row runs a real pipeline; the screen states that
  nothing leaves the device.
- **Duplicate detection** (`data/tools/DuplicateScanner`, `domain/tools/DuplicateFinder`): first
  page bytes hashed with SHA-256, groups ordered oldest first, pure grouping unit-tested.
- **Bulk PDF export** from the library selection bar, with each document's path recorded.
- **Editor page management**: move earlier/later, duplicate and delete pages from a long-press on a
  page thumbnail, without discarding drafts or undo stacks.
- `DocumentRepository.movePage`, `DocumentRepository.duplicatePage`, `ShareManager.shareFiles`.
- **Capture modes** in the scanner: Document, ID card, Passport, Business card, Receipt and
  Whiteboard, each with a dashed guide sized to its shape, its own starting enhancement and
  document title. The ID card mode states that it does not verify identity.
  `CaptureGuideTest` covers the guide geometry.
- **App lock**: PIN set from Settings (4–8 digits, guessable patterns refused), stored as a salted
  PBKDF2-HMAC-SHA256 record sealed with an AES-256-GCM key in the Android Keystore; unlock by
  keypad or by the platform biometric/device-credential prompt. The gate is composed before any
  screen, so nothing is drawn while locked. `PinPolicyTest` covers the PIN rules.
- **Export formats** from the library export sheet: PDF, JPEG pages, lossless PNG pages and a
  single ZIP of the selection (`data/export/DocumentExporter.kt`), staged in the export cache.
- **Arabic and Urdu**, partially: `values-ar` and `values-ur` translate the navigation labels and
  the common document actions, English fills in the rest per string, and `locales_config.xml`
  offers all three in Android's per-app language picker. **Not native-reviewed** — see
  `docs/TESTING.md`.
- **Signatures**: a signature pad draws with a finger, saves a transparent PNG, and places it on a
  page as a `SignaturePlacement` parameter — draggable, resizable, undoable and re-applied from
  the original on save. `SignatureStamp` (pure blending) and the codec extension are unit-tested.
  The UI states that a drawn signature is a visual mark, not a cryptographic signature.
- **Camera code reading** in Tools: the rear camera as a viewfinder and shutter, with torch,
  camera switch and a results sheet. The captured still goes through the same `BarcodeReader`
  as a picked image.
- **Bulk text export**: one `.txt` per selected document that has recognised text.
- **`AppNavigationTest`**: launches the app on the emulator and checks the four destinations,
  tab switching and the Documents empty state.
- **Tags**: add and remove a document's tags in the viewer's actions sheet; trimmed,
  de-duplicated, capped at 24, and matched by the library search.
- **Page marks**: highlights, pen ink and text notes as `PageEdits` parameters, drawn on the live
  preview in a new Mark mode, undoable and re-stamped from the original. Highlights and ink are pure
  IntArray blending (`AnnotationStamp`, `AnnotationStampTest`), notes use the platform text
  rasteriser, and `AnnotationCodecTest` covers the new codec fields.
- **Invoice capture and field extraction**: an Invoice capture mode, and `InvoiceParser` reading
  number, date, total and currency from recognised text shown in the viewer
  (`InvoiceParserTest`).
- **`RtlAndDarkThemeTest`**: components compose in RTL with Arabic and Urdu text in the dark
  palette.
- **Arabic and Urdu, still partial but wider**: navigation, common actions, states, the library,
  the home screen and the top of Settings (about 70 strings each), with per-string English
  fallback. **Still not native-reviewed**, and `RtlAndDarkThemeTest` now composes in RTL.
- **Imported PDFs are searchable without OCR**: `PdfBoxText` reads each page's embedded text with
  PdfBox `PDFTextStripper` (after `PDFBoxResourceLoader.init`) while the page is rendered, and the
  import stores it as the page's recognised text.
- **Page redaction**: a `Redaction` parameter and `AnnotationStamp.applyRedactions`, which burns the
  region to black; the saved page is an image with no text layer, so nothing under it survives. The
  editor's Mark mode gained a Redact tool. **PDF-file redaction is still not built** — research
  through DeepWiki confirmed PdfBox 2.0 has no rectangle-redaction API, and the app does not claim it.
- **Searchable PDF export**: `PdfBoxExporter` writes each page's recognised text as an invisible,
  selectable layer (`RenderingMode.NEITHER`), with `PdfTextLayer` deciding what the built-in font
  can encode (Latin only, unit-tested); a non-Latin page keeps its image without a layer rather
  than writing mojibake. Offered from the library export sheet.
- **Lint policy**: `app/lint.xml` treats `MissingTranslation` as a warning while Arabic and Urdu
  are partial, and `app_name` is marked non-translatable. It must be tightened once they are
  native-reviewed.
- The unit-test step now echoes the detection benchmark line, its misses and false captures into
  the run log, because they were only in `tests.log`, which cannot be downloaded from here.
- `OcrTextTest` asserts that Arabic and Urdu are supported through the adopted Tesseract engine`.
- `DuplicateFinderTest`.

### Changed

- **Android 10 (API 29) is now the floor**, `targetSdk` stays 36. The used API surface was audited;
  backup rules are declared for API 31+ and for 29–30 (`fullBackupContent="false"`).
- Version `0.3.0` (`versionCode` 3).

### Known limitations

- Camera, OCR accuracy, PDF rendering and barcode behaviour have not been validated on a device.
- No ID/passport/business-card/receipt/invoice/whiteboard capture presets, no measurement, object
  counting or maths recognition.
- Barcode reading works on still images only; there is no live camera barcode mode.
- PDF support is creation, import and page-image viewing: no text layer, annotations, signatures or
  redaction.
- AI assistant, app lock, encryption at rest and Urdu/Arabic translations are not built.
- No accuracy, performance or crash-free-session measurements have been taken, and none are claimed.

## [0.2.0] — editor, PDF and OCR (checkpoint 2)

Engineering milestone. Not a store release.

### Added

- **On-screen editor** (`feature/editor`): page strip, crop with four draggable corner handles
  over the untouched original, live enhancement preview rendered through the same pipeline that
  saves, rotate, brightness/contrast sliders, hold-to-compare, per-page undo/redo, unsaved-change
  guard, and a save that rebuilds each changed page from its original.
- **PDF export** (`domain/pdf/PdfLayout`, `data/pdf/PdfExporter`): A4, Letter and Fit-to-page with
  the sheet orientation following the capture, centred margins, high/balanced/small compression,
  scratch-file write then move, recorded `pdfPath`, share sheet on success, non-blocking failure
  notice.
- **PDF import** (`data/pdf/PdfRasterizer`): a picked or shared PDF is rendered page by page with
  the platform `PdfRenderer` and stored as a normal document, so it can be viewed, cropped,
  enhanced and exported again. The picker and the `ACTION_SEND` filter now accept PDFs.
- **PDF settings** in Settings: default page size and compression.
- **On-device OCR** (`data/ocr`, `domain/ocr`): ML Kit recognisers behind a `TextOcrEngine`
  interface for Latin, Devanagari, Chinese and Japanese; whole-document recognition that stores
  text per page and feeds the existing library search; a text sheet with copy and share; language
  toggles in Settings. Urdu and Arabic are reported as unsupported because no on-device model
  exists, and the UI says so.
- **Tests**: `ImageOpsRotateTest` (non-square ARGB rotation), `PdfLayoutTest` (page geometry and
  compression levels) and `OcrTextTest` (text normalisation, joining, previews, script support).

### Changed

- `ScanProcessor` is now one pipeline for capture, preview and editor saves; page derivatives have
  deterministic paths and stale derivatives are deleted.
- `PdfPageSize` and `PdfQuality` moved from `data/prefs` to `domain/pdf`.
- `ViewerViewModel` gained PDF export state; the viewer exposes export in the toolbar and the
  actions sheet.

### Fixed

- `InvoiceParser` looked up its label with the case-sensitive `substringAfter`, so an
  "Invoice No:" line never matched and a later date line was returned as the invoice number. The
  lookup is case-insensitive now, and a test with a lower-case label pins it.
- `CameraSession` no longer reads the experimental `ImageProxy.image` accessor, which is what failed
  lint; `rotateArgb` uses the correct row stride for non-square buffers.

### Known limitations

- Camera behaviour has not been validated on a physical device.
- PDF support is creation only: no PDF viewer, import, page operations, text layer, annotations,
  signatures or redaction yet.
- An exported PDF is not invalidated automatically when its pages change later.
- No OCR, specialised tools, AI assistant, app lock or encryption at rest.
- English only; Urdu and Arabic translations are pending.
- No detection-accuracy, performance or crash-free-session measurements have been taken, and
  none are claimed.

## [0.1.0] — foundation + scanner (checkpoint 1)

First engineering milestone. Not a store release.

### Added

- **Design system**: colour, typography, spacing, radius, elevation, motion and icon tokens;
  text, button, card, pill, badge, sheet, dialog, input, toggle, empty/loading/error components;
  ~70 original glyphs; light and dark palettes; no Material 3 anywhere.
- **Data layer**: Room schema (documents, pages, folders, signatures), DataStore settings,
  per-document storage directory, repositories, import manager, share manager, manual DI.
- **Imaging**: greyscale operations, separable box blur, Sobel, summed-area tables, document
  detector with plausibility validation, homography perspective correction with bilinear
  resampling, enhancement presets (Auto, Magic colour, Grayscale, Black & white, Shadow-free,
  Brighten) and manual brightness/contrast/exposure/sharpness.
- **Scanner**: CameraX preview, analysis and capture; live page-edge overlay; auto capture with
  500 ms stability, cooldown and same-scene suppression; torch, pinch zoom, camera switch;
  multi-page session with per-page processing; permission and error states; keep/discard sheet.
- **Library**: search by name/tag/recognised text, filters, sort, grid/list, multi-select with
  bulk favourite/move/duplicate/trash/restore/delete, folder creation and move targets.
- **Home**, **viewer** (pager, pinch zoom, page deletion, rename, favourite, share) and
  **settings** (theme, auto capture, default enhancement, image quality, storage, licences).
- **CI/CD**: lint, unit tests, debug APK, release APK, release AAB, androidTest compilation,
  `apksigner` verification, artifact upload, licence-inventory and secret policy jobs, emulator
  job, tag-driven release workflow with optional keystore secrets.
- **Tests**: edits codec, library query, homography/warp, detector and enhancer (JVM).
- **Docs**: README, architecture, feature matrix, master work plan, testing, privacy and
  security, build and release, dependency inventory, open-source inventory.

### Known limitations

- Camera behaviour has not been validated on a physical device.
- No OCR, no PDF engine, no on-screen editor, no specialised tools, no AI assistant, no app
  lock, no encryption at rest.
- English only; Urdu and Arabic translations are pending.
- No detection-accuracy, performance or crash-free-session measurements have been taken, and
  none are claimed.
