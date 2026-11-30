# UX Status

Updated at the end of every UX pass. Where this file and the staged brief disagree, the row says so
and gives the reason — a deviation that is written down is a decision, not an omission.

## Current screen

Settings (Capture section: image quality) — the last screen in the staged loop that was still
carrying a control for a feature the app no longer has.

## Completed

- [x] Design system: colour, type, spacing, radius, elevation, motion and icon tokens, plus the
      component set (`core/designsystem/`, `token/Dimens.kt`, `token/Colors.kt`, `token/Typography.kt`)
- [x] Navigation shell: typed back stack, four bottom-bar destinations, raised scan action,
      predictive back (`android:enableOnBackInvokedCallback="true"`)
- [x] Splash: `installSplashScreen()` with `Theme.Scanly.Starting`, so Android 10 and 11 get the
      same launch frame as Android 12+
- [x] Scan: Google's ML Kit document scanner, opened straight from the scan action with no screen in
      between (`Dest.SmartScan`, `SmartScanScreen`)
- [x] Crop and straighten: draggable corners over the untouched original, curve and straighten
      sliders, hold-to-compare
- [x] Enhancement: preset carousel with live preview, brightness/contrast/exposure/sharpness
- [x] Page management: pager with pinch zoom, add / duplicate / rotate / delete / reorder, extract
- [x] OCR: six scripts on device, per-page text, line boxes, copy and share
- [x] Save and export: PDF, searchable PDF, JPEG, PNG, TXT, ZIP, DOCX, page-size and quality
      choice, progress, cancellation and retry
- [x] Library: search, sort, filter, grid/list, folders, tags, favourites, trash with restore,
      multi-select bulk actions, duplicate detection
- [x] Document detail: page grid and viewer, rename, tag, move, favourite, share, export, metadata
- [x] Tools: import, one PDF from many photos, PDF page operations, barcode from a photo, live code
      reader, duplicate detection
- [x] Settings: theme, image quality, OCR languages, storage usage, cache, licence, version
- [x] Dark mode: every screen, from the app's own palette and the system night flag
- [x] Destructive actions confirmed: trash and delete-forever both ask first (`SAlertDialog`,
      `destructive = true`); trash keeps a restore path
- [x] One-hand operation: primary actions are in the thumb zone; the raised scan action is the shell's
      centre control
- [x] Launcher shortcuts: **Scan** (opens Google's scanner) and **Import** (opens the system picker
      with the same contract as the Tools row), handled once even with `singleTop`
- [x] Reduced motion: `ScanlyMotion.reduced()` zeroes every duration when the system animation scale
      is zero, and the navigation transition reads the theme's durations instead of a hardcoded 200 ms
- [x] Reorder has a non-gesture path: the page actions offer Move left and Move right
- [x] Crop corners have a button alternative: pick TL / TR / BR / BL, then nudge a per cent per tap;
      each tap applies and commits at once, so it is one undo step exactly like one short drag
- [x] Adaptive layouts: the library is two panes at 840 dp — filters become a navigation rail and the
      documents keep the rest — and every single-column screen is centred at a 720 dp measure
- [x] Screenshot coverage on the JVM: `DesignScreenshotTest` renders the theme in both modes with
      Robolectric and asserts the pixels, so a token that changes in one theme only fails the build

## In progress

- [ ] Accessibility audit on a device: TalkBack order, 200 % font scale, contrast at night

## Blocked

- [ ] Physical-device passes: the scan flow cannot be exercised in this workflow, and haptics,
      camera quality and OCR accuracy need hardware

## Deliberate deviations from the staged brief

| Brief asks | What this app does, and why |
|---|---|
| Material 3 components, dynamic colour | The app has its own design system and says so in its README; Material 3 would replace the visual identity the brief also asks for. The same *rules* are honoured: 48 dp targets, WCAG AA contrast in the palette, one accent colour, type tokens |
| Hilt for DI | Manual `AppContainer`: one module, few collaborators, no KSP cost, explicitly replaceable in tests |
| Navigation Compose | A typed back stack of ~60 lines (`core/navigation/Navigator.kt`) that keeps full control of transitions and predictive back |
| Camera-first launch with live boundary overlay, auto-capture, mesh editor | **Removed on the product owner's instruction.** Scanning is Google's ML Kit scanner, opened from the scan action; a second viewfinder meant a second set of results to learn. The brief's capture-review, coaching, auto-capture and mesh rows therefore have no screen, and are recorded as removed rather than left as dead code |
| Screenshot tests, emulator CI | No emulator job: it cost up to 50 minutes per push and depended on a virtual camera. Instrumented Compose tests run on demand against a device |

## Assumptions

- Scanning is a single path and its review step belongs to Google's scanner.
- Nothing in the app needs an account, a network call or a cloud service.
- Device verification is the product owner's, whenever they choose; it is not a gate on this work.

## Next action

Everything the loop can settle without hardware is settled: tokens, splash, shortcuts, reduced
motion, confirmations, non-gesture reorder, the crop nudge pad and the adaptive layouts all exist.
What is left is the device pass (TalkBack order, 200 % text, night contrast, any measured figure) and
screenshot tests, which would need Robolectric or the emulator job that was removed on purpose —
both stated rather than faked.
