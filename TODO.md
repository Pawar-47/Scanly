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
- [ ] **Only when a device run happens:** score the bundled model against the classical detector on
      labelled photographs, and record the result in `docs/TESTING.md`. There is no fixture set here, and
      no accuracy figure is claimed until that run exists. This is **not a gate** on the build.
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

Every P0 in this file that can be done without hardware is closed: the model is bundled and arbitrated,
the pipeline runs on a real Android runtime, and the foundation pieces exist. Device verification is **not a
gate**: it belongs to the product owner, on their hardware, whenever they choose. What remains above are code
items and optional measurements, each with its reason stated, and nothing is marked verified that a CI run has
not shown.
