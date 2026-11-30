# Architecture

Scanly is a single Gradle module with strict package layering. One module is a deliberate
choice: the app is one deployable unit, its collaborators are few, and multi-module builds
would add configuration and CI time without removing any real coupling. Packages are the
module boundaries, and the dependency direction is enforced by review, not just intent.

```
com.pawar47.scanly
├── MainActivity, ScanlyApp, ScanlyRoot      # entry points + navigation host
├── core/
│   ├── designsystem/    tokens + components (no Material 3 anywhere)
│   ├── imaging/         pure pixel maths, bitmap I/O
│   ├── navigation/      typed back stack
│   ├── share/           FileProvider share staging
│   └── ui/              composables shared across features (bitmap loading)
├── data/
│   ├── db/              Room entities, DAOs, database, mappers
│   ├── export/          JPEG/PNG/ZIP writers
│   ├── ocr/             ML Kit recognisers + document OCR
│   ├── pdf/             PDF writer, rasteriser and PdfBox text reader
│   ├── prefs/           DataStore settings
│   ├── repo/            repositories + import manager
│   ├── scan/            capture processing pipeline
│   ├── security/        Keystore cipher, PIN store, biometric unlock
│   ├── storage/         on-disk document layout
│   └── tools/           barcode reading, duplicate scanning
├── di/AppContainer      manual dependency container
├── domain/
│   ├── imaging/         detection, perspective transform, enhancement
│   ├── model/           documents, pages, edits, sort/filter logic
│   ├── ocr/             script support and text rules (Pure Kotlin)
│   ├── pdf/             page geometry and quality levels (Pure Kotlin)
│   ├── scanner/         capture modes and guide geometry (Pure Kotlin)
│   ├── security/        PIN rules and PBKDF2 derivation (Pure Kotlin)
│   └── tools/           duplicate grouping (Pure Kotlin)
└── feature/             home, library, tools, scanner, editor, viewer, lock, settings
```

Dependency direction: `feature → data/domain → core`. `domain` never imports `data`, and
`core/designsystem` imports nothing from the app.

## Key decisions

**No Material 3.** Compose is the rendering framework, not the design language. All UI is
built from `androidx.compose.foundation` primitives plus Scanly's own tokens
(`core/designsystem/token`). `BasicText` replaces `Text`; cards, sheets, switches, dialogs and
every icon are original. This is why the app does not look like every other Compose app.

**Manual dependency injection.** `AppContainer` builds the database, repositories, storage,
scanner and share manager lazily. ViewModels receive explicit constructor dependencies through
a `viewModelFactory` companion. This avoids a KSP processor and generated code while keeping
everything replaceable in tests.

**Typed navigation, hand-rolled.** `Navigator` holds a `List<Dest>` in Compose state. Back is
handled by `BackHandler`; transitions use Scanly's motion tokens. Compose Navigation would add
route strings and saved-state machinery the app does not need, and would remove control over
the transition curve.

**Non-destructive editing.** `PageEdits` (crop quad, rotation, filter preset, adjustments) is
the model of record; it is encoded to a small key/value string by `PageEditsCodec` and stored
on the page row. The original capture is never modified. A "processed" derivative is cached
beside it for fast display, and can be rebuilt at any time. Undo/redo, before/after comparison
and re-editing all fall out of this model.

**Imaging without OpenCV.** Detection runs on a blurred Sobel edge map, then labels 4-connected edge
components and takes the four extreme points of **one** component — the page's closed outline rather
than every edge in the frame — and rejects anything that is not page-shaped: not inset from the
frame, not convex, not near-rectangular in pixel space, a side with no edge support behind it, or a
shape darker than its surroundings. Perspective correction solves an 8×8 homography with Gauss-Jordan
elimination and resamples bilinearly. Both are pure Kotlin on `IntArray`, so they are unit-tested on
the JVM and add no native dependency.

**Curvature is geometry, not a filter.** A homography maps four corners onto a rectangle, which is
exact for a flat sheet and wrong for anything that curves towards the lens. `MeshDewarp` composes the
projective map with a symmetric bow about the page's vertical centre — `v' = cy + (v − cy) · (1 +
curl · 0.22 · 4t(1 − t))` — so the page's border is fixed by construction and the model cannot fold
the page over itself. It is a parameter (`PageEdits.curl`), not a second pipeline: at zero it
delegates to `PerspectiveTransform` and produces byte-identical output, which a test asserts. A
predicted displacement field (a mesh regressor) or a manual mesh editor would be the next step, and
neither is built.

**The shutter judges the frame, not only the outline.** `FrameQuality` measures focus, exposure and
glare on the same analysis plane the detector uses, and `CaptureGate` takes that as a veto. It is a
veto and nothing more: `isUsable` refuses frames that are clearly unusable and accepts everything
else, because the two errors are not equally bad — a missed capture is a retake, while a mis-fired
one is a page the user never asked for.

**The preview never decides a crop.** `CameraSession` analyses a throttled ~4 fps luminance stream to
draw the live outline and to decide when to capture, and for nothing else: that frame is downscaled,
may be rotated relative to the saved JPEG, and is up to a fifth of a second old. `ScanProcessor`
re-detects the page in the captured still (704 px), validates the outline with
`DocumentCrop.isUsable`, and grows it by a 0.6% margin before warping, so a crop cannot be the
previous page's outline and cannot clip the page's edge. A capture is a single transaction:
`ScannerViewModel.beginCapture()` takes a synchronous lock *before* the shutter opens, frames that
arrive while it is held are dropped, analysis is paused for the capture (`setAnalysisEnabled`) and
the overlay is cleared — so no coordinate, confidence or stability window crosses from one page into
the next. The auto-capture rules live in `domain/scanner/CaptureGate`: pure Kotlin with an injected
clock, so the decision to fire is tested rather than pointed at paper.

**One editing pipeline.** `ScanProcessor.applyEdits` is the only place pixels are rebuilt:
perspective correction, rotation, the filter preset, manual adjustments, then signatures,
highlights, pen ink and text notes. Capture, the editor's live preview and the editor's save all
call it, so what the editor previews is what the document ends up showing. Every mark is a
parameter in `PageEdits` — nothing is painted into the original — which is what makes undo,
re-edit and "compare with original" work. Derivatives have a deterministic path per page
(`page_<pageId>_processed.jpg`), and re-saving deletes the derivative it replaces, so storage
does not accumulate orphans. Live previews are written to the cache directory and purged as they
are replaced.

**PDF with the right engine for each job.** `data/pdf/PdfExporter` writes PDFs with
`android.graphics.pdf.PdfDocument`, `data/pdf/PdfRasterizer` renders them with `PdfRenderer`,
`data/pdf/PdfBoxText` reads the text a PDF already carries with PdfBox `PDFTextStripper`, and
`data/pdf/PdfBoxExporter` writes a searchable PDF with an invisible text layer.
`PdfDocument` writes the ordinary export because it ships with the platform; PdfBox writes the
searchable one because it is the only engine here that can draw text. Two Android traps are worth
remembering: PdfBox must register its assets once (`PDFBoxResourceLoader.init`), and
`PDImageXObject.createFromFile` does not work because it needs ImageIO — the images are built with
the PdfBox-Android `JPEGFactory`, with `LosslessFactory` as the fallback. Page geometry lives in
`domain/pdf/PdfLayout` and the text-layer rule in `domain/pdf/PdfTextLayer`, both pure Kotlin, so
they are unit-tested without a device. The choice of what each engine does came from research
through the project's MCP servers. Compression is honest: pages are downsampled to the level's render
dimension before they are embedded, and writes go to a scratch file that is moved into place only
when every page succeeded. `data/pdf/PdfPageTools` does the page-level work on PDFs that already
exist — merge, reorder, extract and rotate — through a single `PDDocument.importPage` copy routine,
so there is no second engine to keep in step; `domain/pdf/PdfPageSelection` owns the selection
grammar, which means what a user types is tested on the JVM instead of inside a PDF write. PDF-file
redaction is still not built, and the app does not offer it.

**Storage layout.** `filesDir/documents/<documentId>/` holds
`page_<token>_original.jpg`, `page_<token>_processed.jpg` and `thumb.jpg`. A document is one
directory, which makes sizing, duplicating, deleting and (later) encrypting straightforward.
Thumbnails are 512 px JPEGs; page previews are decoded on demand into an `LruCache` with a
24 MB ceiling (`core/ui/FileImage.kt`). Exported PDFs sit in the same directory, which the app's
FileProvider exposes, so sharing hands over exactly the bytes that were written.

**Local-first.** Room for metadata, DataStore for preferences, files for pixels. No network
call exists in any core path; the Android manifest declares internet permission only for the
not-yet-implemented, opt-in AI assistant.

**Android 10 and newer.** `minSdk` is 29 with `targetSdk` 36. Compatibility is enforced by lint's
`NewApi` check, so a call above the floor without a guard fails CI; the few platform APIs that need
more go through compat paths (`enableEdgeToEdge`, `WindowCompat`, a guarded
`getParcelableExtra`). Backup rules are declared for both API 31+ and 29–30.

**Tools as pipelines.** `feature/tools` holds only entry points; the work lives in
`data/tools` (barcode reading through ML Kit, duplicate scanning through SHA-256 of first-page
bytes) with the pure parts in `domain/tools`, which is what is unit-tested. Camera code reading
reuses `CameraSession` as a viewfinder and shutter, so a captured still and a picked image go
through the same `BarcodeReader` and the experimental camera frame accessor is not needed.

**Security boundary.** The app lock is the only place a credential exists: `PinPolicy` and
`PinHasher` are pure Kotlin and unit-tested, `LockStore` writes only a derivation record, and
`KeystoreCipher` seals it with a non-exportable Android Keystore key. `BiometricPrompt` needs a
`FragmentActivity`, which is the only reason `MainActivity` is not a plain `ComponentActivity`.
The gate is composed in `ScanlyRoot` before anything else, so no document title or thumbnail is
drawn while locked.

## Threading

- Camera analysis runs on a dedicated single-thread executor, throttled to roughly four
  frames per second at ~380 px longest edge, with `STRATEGY_KEEP_ONLY_LATEST`.
- Capture, decoding, warping and encoding run on `Dispatchers.Default`/`IO` inside
  `ScanProcessor`.
- Room and file work always happen off the main thread; ViewModels expose `StateFlow` built
  from `combine` over repository flows.

## Failure behaviour

- Detection returns `null` rather than a guess; auto capture simply does not fire, and manual
  shutter still works.
- A capture that fails to process deletes its orphan file and reports an error; previously
  captured pages are unaffected because each page is committed as it is taken.
- Settings reads tolerate `IOException` by falling back to defaults.
- Degenerate crop quads fall back to a straight copy so a page is never lost.
