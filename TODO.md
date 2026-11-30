# TODO

Prioritised backlog for the execution loop. Every item names its blocker when one exists, so a P0 that
cannot move is still visible rather than silently dropped.

## P0 — release blocker

- [ ] **Split the Gradle build into the required modules.** Planned order:
      `core:common` (dispatchers, logging, profiler, result types) → `core:model` (documents, pages,
      edits) → `core:image` (pixel maths) → `core:testing` (shared fixtures) → `feature:*` (capture, detect,
      geometry, enhance, ocr, documents, export) → `native:scanner`. Package names stay unchanged, so imports
      move without being rewritten. **Do this last, in one step, immediately before the end-of-loop CI run**, and
      keep one CI run available to fix what the restructure breaks.
- [ ] **Only when a device run happens:** score the bundled model against the classical detector on
      labelled photographs, and record the result in `docs/TESTING.md`. There is no fixture set here, and
      no accuracy figure is claimed until that run exists. This is **not a gate** on the build.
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
- [ ] **Memory instrumentation in debug builds.** Stage timings are recorded now
      (`CaptureProfiler`, logged in debug builds); peak heap and bitmap accounting are not.

## Done when the loop is read again

Every P0 that can be done without hardware is closed: the model is bundled and arbitrated, the pipeline runs
on a real Android runtime, splitting and blank-page detection are wired, and export can be cancelled and
retried. The **module split is deliberately last**, immediately before the end-of-loop CI run: a restructure
touching every file must be verified by a build, and running that build before the rest of the loop is finished
would spend the one verification pass too early. Device verification is **not a gate** — it belongs to the product
owner, on their hardware, whenever they choose. Nothing above is marked verified that a CI run has not shown.
