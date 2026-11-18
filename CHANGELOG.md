# Changelog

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
