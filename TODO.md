# TODO

Prioritised backlog for the execution loop. Every item names its blocker when one exists, so a P0 that
cannot move is still visible rather than silently dropped.

## P0 — release blocker

- [ ] **Split the Gradle build into the required modules.** Planned order:
      `core:common` (dispatchers, logging, result types) → `core:model` (documents, pages,
      edits) → `core:image` (pixel maths) → `core:testing` (shared fixtures) → `feature:*` (camera,
      geometry, enhance, ocr, documents, export). The `native:scanner` module and the detector feature
      modules left the plan with the own viewfinder. Package names stay unchanged, so imports
      move without being rewritten. **Do this last, in one step, immediately before the end-of-loop CI run**, and
      keep one CI run available to fix what the restructure breaks.
- [ ] **Version history per page** (original, cropped, enhanced variants). The originals are preserved
      and edits are parameters, so this is a UI and storage-composition task rather than a data problem.

## P1 — high value

- [ ] **detekt and ktlint** as a `quality` job with a baseline, in a change that touches no application
      code. Landing hundreds of first-run findings beside feature work is how a green build stops meaning
      anything.
- [ ] **Export history** with the paths and sizes of what was written.
- [ ] **Native review of `values-ar` / `values-ur`**, then completion of the untranslated strings. The
      searchable layer carries Arabic and Urdu now; the interface still falls back to English per string.

## P2 — improvement

- [ ] Additional OCR scripts beyond the six supported.
- [ ] Advanced export presets (per-page DPI, colour profiles).
- [ ] Device-tier profiles for low-, mid- and high-end hardware, with adaptive image resolution.
- [ ] **Golden images from photographs.** The generated corpus exists (`GoldenCorpusTest`); a corpus of real
      captures with a perceptual and OCR-based comparison is still to be built, and it needs a device.
- [ ] **Peak-heap accounting in debug builds.** Used heap was logged by the capture pipeline, which was
      removed; peak heap and per-allocation accounting remain unbuilt for the editor's rendering.

## Done when the loop is read again

Every P0 that can be done without hardware is closed: scanning is Google's ML Kit scanner and no
model ships, the editor renders through one pipeline, and export can be cancelled and retried. The
**module split is deliberately last**, immediately before the end-of-loop CI run: a restructure
touching every file must be verified by a build, and running that build before the rest of the loop is finished
would spend the one verification pass too early. Device verification is **not a gate** — it belongs to the product
owner, on their hardware, whenever they choose. Nothing above is marked verified that a CI run has not shown.
