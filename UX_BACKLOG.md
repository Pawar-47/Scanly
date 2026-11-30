# UX Backlog

Prioritised by what a user would notice first. Every item names its blocker when one exists, so a
blocked item stays visible instead of being quietly dropped.

## P0 — a usable app must have these

- [x] Scan action reaching Google's scanner in one tap, with no screen in between
- [x] Crop and straighten over the untouched original
- [x] Enhancement presets with live preview, plus manual adjustments
- [x] Save and export: PDF, searchable PDF, images, text, ZIP, DOCX
- [x] Library with search, sort, filter, folders, trash and restore
- [x] Splash from the launch frame (`Theme.Scanly.Starting`) on every supported version

## P1 — accessibility and polish

- [ ] **TalkBack pass on a device.** Content descriptions exist on every action; the *order* of the
      reader on the editor's crop handles has never been heard, and only hardware can tell.
- [ ] **200 % font scale pass.** Tokens and `SText` are written for scaling, but no screenshot at
      2.0 exists, so clipping is unproven rather than fixed.
- [ ] **Keyboard navigation for tablets and Chromebooks.** Focus order is visual-order by
      construction; a real focus traversal audit is not done.
- [ ] **Adaptive layouts.** The library and viewer are single-pane; a two-pane layout for expanded
      windows is designed but not built.
- [x] **App shortcuts**: Scan and Import, static in `res/xml/shortcuts.xml`, routed to the real flows
      by two custom actions the shell handles once
- [x] **Reduced motion**: `ScanlyMotion.reduced()` and a theme that supplies it when the system
      animation scale is zero; the shell's transition now reads the theme instead of a hardcoded 200 ms
- [ ] **Haptics audit**: the scan tap ticks; the editor's snap has none because snapping itself is not
      built, and the signature pad's drag has no tap feedback.

## P2 — larger work, documented and not started

- [ ] **Screenshot tests.** Would need Robolectric or a device; the CI emulator job was removed on
      purpose, so this is a decision, not a task.
- [ ] **Viewer version history** (original, cropped, enhanced variants).
- [ ] **Peak-heap accounting in debug builds** for the editor's rendering.
- [ ] **Golden images from real photographs** with a perceptual and OCR-based comparison.
- [ ] **Native review of `values-ar` / `values-ur`**, then completion of the untranslated strings.
- [ ] **Export history** with the paths and sizes of what was written.
- [ ] **detekt / ktlint** as a `quality` job with a baseline, in a change that touches no
      application code.

## Explicitly not wanted

- A second scan path: Scanly's own viewfinder, its detector and its bundled model were removed on
  the product owner's instruction, and the capture-review, coaching, auto-capture and mesh-editor
  rows of the staged brief went with them.
- Cloud OCR, cloud backup or an account.
- Material 3 components replacing the app's own design system.
