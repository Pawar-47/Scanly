# TODO

Prioritised backlog for the execution loop. Every item names its blocker when one exists, so a P0 that
cannot move is still visible rather than silently dropped.

## P0 — release blocker

- [ ] **Split the Gradle build into the required modules.** Planned order, one green CI run per step:
      `core:common` (dispatchers, logging, result types) → `core:model` (documents, pages, edits) →
      `core:image` (pixel maths) → `core:testing` (shared fixtures) → `feature:*` (capture, detect,
      geometry, enhance, ocr, documents, export) → `native:scanner`. Package names stay unchanged, so
      imports move without being rewritten. Blocker: a restructure of this size cannot be attempted
      without a compiler; this workflow has no Android SDK, so each step must be verified by CI before the
      next one starts.
- [ ] **Measure the bundled model against the classical detector.** The model is bundled and
      contract-tested; what is missing is a labelled fixture set and a device to score recall and corner
      error per paper size, orientation, lighting and background. Until then no accuracy figure is
      claimed in `docs/model-card.md`.
- [ ] **Emulator camera frames.** Append `hw.camera.back=imagefile:…` to the AVD `config.ini` before boot
      (runner `pre-emulator-launch-script`, or the documented `cores` workaround), then assert on a captured
      `ImageProxy`: format, varying luminance, no `#FF00FF` scene-error frame. This is the step that turns
      camera binding and analysis delivery from "unverified" into "emulator-verified".
- [ ] **Blank-page detection.** Pure Kotlin: ink coverage and contrast on the processed page. Small,
      testable, and required by Milestone 7.
- [ ] **Automatic two-page splitting.** Pure Kotlin: find a vertical gutter from the ink profile, split a
      capture into two pages. Required by Milestone 7; also testable without a device.
- [ ] **Export progress, cancellation and retry.** Export runs in a coroutine but reports completion only;
      cancellation and retry are required by Milestone 8 and are not built.
- [ ] **Version history per page** (original, cropped, enhanced variants). The originals are preserved
      and edits are parameters, so this is a UI and storage-composition task rather than a data problem.

## P1 — high value

- [ ] **detekt and ktlint** as a `quality` job with a baseline, in a change that touches no application
      code. Landing hundreds of first-run findings beside feature work is how a green build stops meaning
      anything.
- [ ] **OCR bounding boxes, block/line structure and confidence.** ML Kit exposes them; the app stores
      text only. Needed for selectable text regions and for placing a searchable layer at the text's real
      position instead of on its own row.
- [ ] **CameraX HDR/Night extensions.** API and its constraint are recorded in `docs/RESEARCH_NOTES.md`;
      with an extension bound, `ImageAnalysis` may not be bindable, so this needs a capability check that
      can refuse, plus a clear state for "night mode is on, so live detection is off".
- [ ] **Export metadata and optional watermark** (title, author, creation date, keywords, page count).
- [ ] **Export history** with the paths and sizes of what was written.
- [ ] **Searchable-PDF text layer for right-to-left scripts.** Blocked on an embeddable Arabic/Urdu font
      with a permissible licence; the layer is Latin-only today and the app says so.
- [ ] **Native review of `values-ar` / `values-ur`**, then completion of the untranslated strings.

## P2 — improvement

- [ ] Additional OCR scripts beyond the six supported.
- [ ] Advanced export presets (per-page DPI, colour profiles).
- [ ] Device-tier profiles for low-, mid- and high-end hardware, with adaptive analysis resolution.
- [ ] Golden-image corpus and the CI job that compares against it.
- [ ] Memory and performance instrumentation in debug builds.

## Done when the loop is read again

Two of the three original P0 items are closed: the model is bundled, and the pipeline runs on a real Android
runtime in CI. What remains cannot be bought with code — a physical device for camera, latency and OCR
accuracy, and (for the model) a labelled fixture set to score it against the classical detector. Both are
tracked above with their blocker named; nothing is marked verified that a CI run has not shown.
