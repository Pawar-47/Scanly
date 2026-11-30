# UX Completion Checklist

A box is ticked only when the claim behind it is true of the code in this repository. Anything that
needs a device says so and stays open; anything the staged brief asks for that this app decided against
is listed under **Deliberate deviations** in `UX_STATUS.md`, not ticked here.

- [x] Design system complete — colour, type, spacing, radius, elevation, motion and icon tokens, plus
      the shared component set (own design system, **not** Material 3)
- [x] First launch and permissions — splash on every supported version; camera permission requested
      in context; gallery and PDF import work without the camera permission
- [x] Scan — Google's ML Kit document scanner in one tap from the scan action, no screen in between
- [ ] Capture review — **removed** with the own viewfinder; Google's scanner has its own review step
- [x] Crop and straighten — draggable corners, curve, straighten, reset, hold-to-compare
- [x] Enhancement — presets with live preview, manual adjustments, cancel-stale-work debounce
- [x] Page management — zoom, add, duplicate, rotate, delete, reorder, extract
- [x] OCR — six scripts on device, text stored per page, copy, share, searchable PDF
- [x] Save and export — PDF, searchable PDF, images, text, ZIP, DOCX; progress, cancellation, retry
- [x] Library — search, sort, filter, folders, tags, trash with restore, multi-select, duplicates
- [x] Document detail — page grid and viewer, rename, tag, move, share, export, metadata
- [x] Tools — import, one PDF from many photos, PDF page operations, barcode, code reader
- [x] Settings — every row applies immediately and persists; destructive actions confirm
- [ ] Accessibility audit on a device — content descriptions and 48 dp targets exist; TalkBack order,
      200 % text scale and night contrast are unverified without hardware
- [x] Dark mode — every screen, from the app's palette and the system night flag
- [x] Reduced motion — the theme zeroes every duration when the system animation scale is zero
- [x] Launcher shortcuts — Scan and Import, routed to the real flows, handled once under `singleTop`
- [x] Non-gesture alternatives — page reorder has Move left/right; delete and trash confirm first;
      crop corners are nudged by name one per cent per tap instead of dragged
- [x] Adaptive layouts — the library is two panes at 840 dp (filters become a rail), and every
      single-column screen is centred at a 720 dp measure on expanded windows
- [x] Screenshot tests — `DesignScreenshotTest` renders the theme in both modes with Robolectric and
      asserts the pixels; the emulator job stays removed because no screenshot now needs one
- [x] UI tests — three instrumented Compose suites (`AppNavigationTest`, `DesignSystemTest`,
      `RtlAndDarkThemeTest`); they run on demand against a device, never in CI
- [ ] Performance review — no figure has been measured on a device; `docs/performance-budget.md`
      states what is fixed in code and what is unmeasured
- [ ] Final polish — blocked on the device passes above

## Not on this list, and why

- The staged brief's camera-first viewfinder, live boundary overlay, auto-capture, coaching, capture
  modes, mesh editor and gallery-suggestion pipeline describe a second scan path that was removed by
  the product owner's instruction (`CHANGELOG.md`, `docs/MASTER_WORK_PLAN.md` checkpoint 17).
- Material 3 components, Hilt and Navigation Compose are deliberately replaced by the app's own design
  system, manual container and typed back stack — see `UX_STATUS.md`.
