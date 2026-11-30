# Testing

## What runs in CI

`.github/workflows/ci.yml`, job **Compile, lint and unit tests**:

| Step | Command | Purpose |
|---|---|---|
| Static analysis | `./gradlew :app:lintDebug` | Android lint with `abortOnError = true` |
| Unit tests | `./gradlew :app:testDebugUnitTest` | JVM tests for pure domain logic |
| Debug APK | `./gradlew :app:assembleDebug` | Compiles the full app |
| Release APK | `./gradlew :app:assembleRelease` | R8/minify path is exercised |
| Release AAB | `./gradlew :app:bundleRelease` | Play-ready bundle |
| Instrumented compile | `./gradlew :app:assembleDebugAndroidTest` | Test sources stay compilable |
| Artifact check | `apksigner verify` | The built APK is actually signed |

Job **Licence inventory and secret checks** enforces two policies:

- every `module =` coordinate in `gradle/libs.versions.toml` appears in
  `docs/OPEN_SOURCE_RESOURCES.md`;
- no keystore, `local.properties`, `.env` or high-signal API key pattern is committed.

`app/lint.xml` downgrades `MissingTranslation` to a warning while `values-ar` and `values-ur` are
partial and await native review; a missing translation falls back to English per string, which is
the designed behaviour. It must be tightened back to an error once the translations are complete.

**Instrumented tests are not a CI job.** They run on demand against any attached device or emulator:

```bash
./gradlew :app:connectedDebugAndroidTest
```

They cover Compose composition, navigation, RTL and dark theme (`AppNavigationTest`, `DesignSystemTest`,
`RtlAndDarkThemeTest`) and the capture pipeline on a real Android runtime (`ScanPipelineDeviceTest`: the
bundled model's tensor contract, a capture becoming a page and a thumbnail, and a page with no detectable
boundary). The `verify` job still compiles them, so a broken instrumented test cannot land unnoticed.

**Device verification is not a gate.** The pass below is the product owner's, on their own hardware,
whenever they choose; record each result in this file when it happens, and nothing in the build waits for it.

## Detection benchmark

`DocumentDetectionBenchmarkTest` measures the detector on frames whose outcome is known exactly, so a
failure is a regression rather than a threshold argument. It measures **families**, because a
benchmark of one repeated rectangle cannot say anything about a page held at an angle:

- **positives** — seven scenario families, four frames each, all with ±4 sensor noise so the noise
  floor is present but far below the edge threshold. A hit means all four corners land within 0.06 of
  the frame from the truth.

| Family | What the audit asked for | Frame |
|---|---|---|
| page on a dark desk | the baseline | 30..210 by 40..280 in a 240x320 frame |
| tilted page | photographed at an angle | quad from `DocumentDetectorTest`'s perspective case |
| page at eight degrees | a hand-held page, slightly rotated | 170x210 rectangle turned 8° about its centre |
| low contrast page | a faintly printed page | page 205 on a desk of 150 — 55 levels apart, not 190 |
| page in shadow | shadow across the paper | page ramps 235→130 across its width, desk at 45 |
| receipt | a different paper size | 70x240 narrow page |
| card in landscape | the other orientation | 200x120 wide page |

- **negatives** — the shapes reported as false captures in the audit: a single edge across the
  frame, a band, a flat wall, a shadow gradient, dark furniture on a bright wall, crossing
  scratches, pure noise, and a page running off the frame. Pure noise is measured and printed but not
  asserted: a geometric detector has no straight sides to key on there, which the detector's own
  documentation names as its hardest case.

It asserts **recall at least 0.90** over the 28 positives and **zero false captures among the seven
structured negatives**, and prints every case plus a per-family hit count into `tests.log` and the CI
run log, so a failure names the scenario:

```
Document detection (synthetic): recall=… precision=… false-positive-rate=… on 28 positives and 8 negatives
  family page on a dark desk 4/4
  family tilted page         4/4
  …
  page on a dark desk #0: hit, corner error 0.012
  …
  negative 0: refused
```

These are **synthetic** frames. A good score says the geometry still works; it is not a claim about
photographs, and the brief's 90% target on real captures remains unmeasured until a device and a
labelled photo set are available. Families that cannot be drawn honestly as a flat greyscale frame —
curved or folded paper, real specular highlights, motion blur — are **not** claimed here; they are on
the manual checklist below.

A refusal is diagnosable, not just reported: `DocumentDetector.detect` takes an optional `trace` sink
and every refused candidate reports the gate that refused it with its measured value, so a miss reads
`no page (rejected: weakest side supported 0.55)` rather than leaving the cause to guesswork. That is
how the landscape-card defect recorded in `MASTER_WORK_PLAN.md` checkpoint 12 was found and fixed.

An earlier version of this benchmark failed ten consecutive CI runs. The fault was in the benchmark,
not the detector: `"a %.3f " + "b %d".format(args)` binds `format` to the second literal alone, so
`%d` received a Double and the test threw `IllegalFormatConversionException` before it reported
anything. The measurement is one literal, formatted as a whole, and the lesson is recorded because it
was about the test rather than the code under test.

## Capture pipeline

The decision to capture without the shutter lives in `domain/scanner/CaptureGate`: a pure Kotlin
class with an injected clock, so the rule can be exercised on the JVM instead of by pointing a phone
at paper. `CaptureGateTest` covers the scenarios from the audit that are expressible as logic:

| Scenario | Covered by |
|---|---|
| Document remains steady | captured exactly once |
| Document removed | state resets and nothing is captured |
| New document in the same place | captured once the previous one has been out of view |
| Brief occlusion | the sheet already captured is not captured again |
| No document present | never captured |
| Low-confidence detection | rejected before the gate sees it, so it waits |
| Rapid capture attempts | no second capture inside the 1.5 s cooldown |
| Document keeps moving | the stability window restarts on every frame |

Two things these tests cannot say: whether the detector finds the right four corners in a
photograph, and whether the camera delivers the frames the gate reasons about. Both need a device.
The crop is validated separately (`DocumentCropTest`) and the enhancement has its own property tests
(`EnhancerDocumentTest`), but none of them is evidence that the scanner works in a room.

## Unit tests today

| Test class | Covers |
|---|---|
| `PageEditsCodecTest` | Round-trip encode/decode, malformed input, unknown-key tolerance, rotation normalisation, crop clamping, neutral detection |
| `LibraryQueryTest` | Sorting (date/name/size), filters (all/trash/favourites/imported/pdf), text search over title/tags/OCR ids, title uniqueness, size formatting |
| `PerspectiveTransformTest` | Identity warp is pixel-exact, homography maps corners within 0.01 px, degenerate quads do not throw, out-of-range sampling clamps |
| `DocumentDetectorTest` | Page detection on a synthetic desk photo, corner locality, blank frame returns null, undersized frames rejected, shoelace area |
| `EnhancerTest` | Grayscale channel equality, black & white produces only 0/255, every preset preserves buffer size, neutral original is a no-op, adjustments clamp |
| `ImageOpsRotateTest` | 90/180/270 rotation on non-square ARGB buffers: dimensions swap, every pixel follows the clockwise rule, four quarter turns restore the original, negative and wrapping angles normalise |
| `PdfLayoutTest` | A4/Letter/Fit-to-page geometry, orientation following the capture, aspect preservation within a pixel, margins clamped, degenerate sources, compression levels ordering |
| `OcrTextTest` | Line-ending and blank-line normalisation, order preserved, page joining that skips empties, search flattening, preview truncation, Urdu/Arabic reported unsupported |
| `DuplicateFinderTest` | Groups by first-page hash, oldest first, ignores missing and blank hashes, ignores trashed documents, reports every group |
| `CaptureGuideTest` | Every mode keeps its shape in portrait, landscape and square frames, stays inside and centred, respects coverage, degenerates safely |
| `PinPolicyTest` | Length, digits and guessable-pattern rules; derivation determinism per salt, salt sensitivity, iteration sensitivity, verification, short-salt rejection |
| `SignatureStampTest` | Opaque placement covers exactly its rectangle, transparency leaves the page untouched, half alpha blends, the caller's buffer is never modified, out-of-page placements clamp |
| `SignaturePlacementCodecTest` | Placements round-trip through the page codec, a signed page is not neutral, malformed entries are dropped, placements clamp on decode, older pages still decode |
| `AnnotationStampTest` | A highlight tints exactly its rectangle, zero alpha changes nothing, ink lands on the stroke and not beside it, one-point strokes draw nothing, a redaction turns its rectangle solid black and clamps, buffers are never modified |
| `AnnotationCodecTest` | Highlights, ink and notes round-trip; note text with separators and newlines survives; any annotation makes a page non-neutral; malformed entries are dropped; older pages still decode |
| `PdfTextLayerTest` | Latin text is encodable by the built-in font; Urdu, Devanagari and CJK are not; lines keep order and drop blanks and non-Latin lines; missing text yields none |
| `InvoiceParserTest` | Number, date, total and currency from a typical invoice; the grand total wins over a subtotal; a symbol is reported; an unlabelled date is found; missing fields stay null |
| `PdfPageSelectionTest` | Page selection grammar (`1-3,5`, `4`, `2-`, `-2`, `all`, `*`) into 0-based indices in output order; duplicates kept; out-of-range, backwards-range and malformed refusals; rotation snapped to a quarter turn and normalised |
| `CaptureGateTest` | The automatic capture rule: a steady page captured exactly once, a page that never settles never captured, an empty frame never captured, a held sheet not re-taken, a new sheet in the same place taken after the old one leaves, a brief occlusion not re-arming, the cooldown, and a reset |
| `DocumentCropTest` | Crop validation and the safety margin: a normal outline accepted, a speck, an out-of-frame quad and a folded quad rejected, expansion grows away from the centre, clamps at the frame and never inverts, a full-frame crop stays full frame |
| `EnhancerDocumentTest` | The automatic document treatment: flat paper stays flat and does not blow out, a shadow gradient is flattened, thin ink stays clearly darker than its paper, a hot pixel is removed without erasing a two-pixel stroke, a hard edge survives denoising, and black & white keeps pure black text on pure white paper |

All of these run on the JVM with no Android dependencies, which is why the imaging pipeline is
written against `IntArray`/`ByteArray` rather than `Bitmap`.

## Not yet automated

- Camera capture → processed page (needs a device; an emulator has no usable camera).
- Screen-level Compose tests (navigation, empty states, RTL). The suite has three classes:
  `DesignSystemTest` composes single components (no database, camera or files), `AppNavigationTest`
  launches the real app and checks the four destinations, tab switching and the Documents empty
  state, and `RtlAndDarkThemeTest` composes components in RTL with Arabic and Urdu text in the dark
  palette. The scan flow and the lock screen are still covered only by the manual checklist below.
- PDF output assertions: the writer needs an instrumented test that opens the produced file and
  checks page count and size (the geometry it is built from is unit-tested).
- PdfBox on Android: `PdfBoxText` (embedded-text extraction) needs a device run before it is called
  verified; the research that shaped it is recorded in `MASTER_WORK_PLAN.md` checkpoint 8.
- PDF page tools against real files: `PdfPageSelection` is unit-tested, but `PDDocument.load`,
  `importPage` and `save` need a device run — on an ordinary PDF, one with rotated pages and one
  whose pages inherit their resources — before merge, extract and rotate are called verified.
- Page redaction against a real capture: the fill and clamp are unit-tested, but that the saved
  derivative really carries no recoverable content needs an instrumented test that re-reads the
  derivative.
- Detection accuracy benchmark. **No accuracy figure is claimed anywhere in this project**,
  because none has been measured. When it is, the protocol will be: a labelled set of at least
  200 real photos (even lighting, low light, angled, receipts, cards, whiteboards), reported as
  precision, recall and false-positive rate, with difficult cases reported separately.

## Manual regression checklist

Run before every release and record the result in `CHANGELOG.md`.

1. Cold start to Home < 2.5 s (measure with `adb shell am start -W`).
2. Scan a page with auto capture, with manual capture, and with auto capture off.
3. Scan three pages, leave the scanner with back, confirm all three are in the library.
4. Discard a scan; confirm the library is unchanged.
5. Deny camera permission twice, confirm the panel offers app settings.
6. Rotate the device in the scanner; the preview must survive.
7. Import three images at once; confirm one document with three pages.
8. Search for a word inside a document name; confirm filtering.
9. Multi-select, favourite, move to a new folder, duplicate, trash, restore, delete forever.
10. Open a document, pinch zoom, long-press a page to delete it, confirm the counter updates.
11. Share a document; confirm the system sheet shows image targets only.
12. Toggle dark mode, reopen every screen; no unreadable text.
13. Clear the export cache; confirm the action reports a size.
14. Kill the app from the scanner with pages captured; reopen and confirm the document exists.
15. Open a document, crop a page, rotate it, change the filter, save; reopen and confirm the
    editor shows the saved state and the page counter and thumbnail are updated.
16. Press back in the editor with unsaved edits; confirm it asks before discarding.
17. Export a PDF at each page size and compression level; confirm the file opens in another
    reader with the expected page count, orientation and readable text, and that the reported
    size matches the shared file.
18. Import a PDF from the picker and share a PDF into the app from another app; confirm the page
    count matches, the orientation is right and the pages open in the viewer.
19. Recognise text on a clean printed page; confirm the text sheet content matches the page, copy
    puts it on the clipboard, sharing reaches a text target, and a library search for a word that
    only exists inside the document now finds it.
20. Turn every OCR language off in Settings, run "Recognise text", and confirm the app explains
    that a language must be enabled instead of returning an empty result.
21. On an Android 10 device: launch, scan a page, export a PDF, import a PDF, read a barcode from a
    photo, run duplicate detection and confirm no crash and no missing surface.
22. Reorder a page in the editor with unsaved edits on another page; confirm the unsaved edits
    survive, then duplicate a page and delete it again.
23. Select three documents in the library, export PDFs from the selection bar, and confirm three
    files reach the share sheet and each document is marked PDF-ready.
24. Turn the app lock on with a PIN, kill and reopen the app: the lock screen must appear before
    any title or thumbnail; a wrong PIN clears the entry and shows the error; the right PIN
    unlocks; the biometric prompt unlocks, and cancelling it leaves the app locked.
25. Turn the lock off with a wrong PIN and confirm it refuses; then with the right PIN and
    confirm the lock screen no longer appears on the next launch.
26. Switch the device to Arabic and to Urdu: confirm the navigation labels and the common
    actions are translated, the list order mirrors, and untranslated strings fall back to English
    without broken layout.
27. Draw a signature, place it on a page, drag and resize it, save, reopen the page and confirm
    the signature is where it was left; undo the placement and confirm it disappears.
28. Read a code with the camera: point it at a QR code, tap the shutter, confirm the value is
    read and copy works; also read the same code from a photo through the image path.
29. Add two tags to a document, search for one in the library and confirm it matches, then
    remove a tag and confirm it stops matching.

## Scanner pipeline checklist (device only, not yet run)

Everything in this section is **unverified**. It is the device pass that must happen before the
automatic scanning experience can be called working: the JVM tests cover the decision rules, not the
camera. Record each result, with the device and Android version, in `CHANGELOG.md`.

| # | Scenario | Expected |
|---|---|---|
| 1 | Page enters the frame | Outline appears within a second, in white while the detection is weak |
| 2 | Page is steady | Outline turns the accent colour, "Hold steady" appears, then exactly one automatic capture |
| 3 | Page is at an angle | The saved page is rectangular, with no keystone left and no edge of the sheet missing |
| 4 | Page is tilted in the frame | Text is upright, or one rotation press away — no quarter-turn error |
| 5 | Uneven lighting, lamp on one side | Paper reads evenly white across the page; text on the dark side stays legible |
| 6 | A shadow falls across the paper | No grey band left in the saved page |
| 7 | Dark background (dark desk, tablecloth) | The page is found; the desk is not |
| 8 | Bright wall, door frame, window, monitor | The outline may appear, but the shutter must not fire on furniture |
| 9 | Three consecutive captures | Each page is processed independently: no stale outline, no crop from the previous page, thumbnails differ |
| 10 | Page removed from view | Outline disappears; nothing is captured |
| 11 | Nothing on the table | No capture, and no hint claiming a page is ready |
| 12 | Page partially outside the frame | No automatic capture; the hint asks for the whole page |
| 13 | New page laid down in the same position | Captured — this is the multi-page case that used to fail |
| 14 | Hand passes over the camera | The sheet just captured is not taken again |
| 15 | Shutter pressed twice quickly | One page, not two |
| 16 | Shutter pressed during an automatic capture | Ignored; the capture in flight completes |
| 17 | Retake a page | The old page and its files are replaced, and the same position can be scanned again |
| 18 | Crop adjusted after capture | The editor's crop matches what was saved, and saving updates the thumbnail |
| 19 | Camera interrupted (call, home, lock screen) | Returning shows a live preview, not the last frame, and detection resumes |
| 20 | Paper sizes: A4, A5, receipt, ID card | Auto crop follows the paper edge on all four sides |
| 21 | Curved or folded paper | No crash; the crop is close, and the editor can correct it |
| 22 | Low-contrast paper (newsprint, grey receipt) | Detected when the contrast allows it; nothing captured when it does not |
| 23 | Handwriting, stamps, coloured logos | Enhancement keeps them — nothing becomes a black blob or a neon colour |
| 24 | Black & white on a receipt | Text legible, no grey background, no dots from the paper texture |
| 25 | Preview smoothness while detecting | No stutter at roughly four analyses per second on a mid-range device |

Failures belong in the detector or the pipeline, and a threshold is the last thing to move, not the
first. It was moved once, deliberately, after row 12 was reported from a device: `AUTO_CAPTURE_CONFIDENCE`
sat at 0.75, above what the combined score produces for a real frame, so the shutter never fired on a
page a person had aligned — a gate nothing passes is not a gate, it is a shutter that never fires.
It is 0.60 now, and what still refuses a wall is the detector's geometry (one closed, page-shaped,
edge-supported, brighter-than-its-surroundings outline), which this change did not touch. The
stability tolerance (0.035 → 0.05) and the glare pair (250/0.10 → 254/0.12) moved with it, for the
same reported symptom and with the same reasoning: a hand-held phone exceeds 3.5 % corner drift
between frames, and a white page under a lamp reaches a tenth of the frame at 250 on its own.

## Translation review status

`res/values-ar` and `res/values-ur` are **partial and not reviewed by a native speaker**. They
cover the navigation, common actions, states, the library, the home screen and the top of Settings
— about 70 strings each — and Android falls back to the English string for everything else. They
must not be described as complete localisation until a native review has checked terminology,
plurals and RTL layout on a device. `RtlAndDarkThemeTest` proves the components compose in RTL
with Arabic and Urdu text in the dark palette; it cannot judge whether the wording is right.

## Performance targets (not yet measured)

| Area | Target | Status |
|---|---|---|
| Cold start | < 2.5 s | Not measured |
| Warm start | < 1 s | Not measured |
| Crop + rotate | < 500 ms | Not measured |
| Standard enhancement on ~12 MP | < 2 s | Not measured |
| Camera preview during analysis | smooth, no stall | Not measured |
| Crash-free sessions | ≥ 99.5 % | Not measured |

Measurements will be taken on a mid-range device at 2200 px working resolution (the app's
current decode ceiling) and recorded here with device, resolution and timings.


## Arabic and Urdu OCR (adopted Tesseract engine)

`OcrLanguage.Arabic` and `OcrLanguage.Urdu` are now offered because Tesseract4Android and its
bundled models are in the build. **No accuracy figure exists for either script.** Nothing below
has been run; it is the checklist that must be run before any quality claim is made.

1. Scan a printed Urdu page and a printed Arabic page at three resolutions (screen, 150 dpi,
   300 dpi) and record the word error rate per script, separately. Do not average the two.
2. Test mixed Urdu/English pages and mixed Arabic/English pages. Record where the scripts'
   direction changes break word order.
3. Test Arabic-Indic digits inside Urdu prose, and Latin digits inside Arabic prose.
4. Copy recognised text out of the app into another editor and check the characters survive and
   the reading direction is correct.
5. Confirm the model extraction path: first run with no network, and confirm
   `files/tesseract/tessdata/{ara,urd}.traineddata` appear and recognition succeeds on the second
   run too.
6. Confirm a page in a script with no model is still reported as unsupported rather than silently
   read by the wrong engine.
7. Recognised Arabic/Urdu text is searchable in the library and exported in the `.txt` file, but
   the searchable-PDF text layer cannot carry it (Helvetica is Latin-only). Verify the PDF export
   keeps the page image and adds no corrupted layer.

Known limits, stated rather than hidden: the text layer for RTL scripts needs a bundled Unicode
font; the models are the `tessdata_fast` variants (smaller and quicker, less accurate than
`tessdata_best`); and Tesseract runs single-threaded inside the app.
