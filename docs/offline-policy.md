# Offline policy

The rule is simple and it is enforced by the manifest, not by convention: **Scanly requests no network
permission**, so no core feature *can* reach the network. This document says what that guarantees, where
the single exception is, and how to keep the guarantee honest as the app grows.

## What works with airplane mode on

| Feature | Where it lives | Notes |
|---|---|---|
| Camera preview, detection, auto-capture, coaching | `feature/scanner` | CameraX only; no network code exists in the capture path |
| Perspective, curvature and straightening | `domain/imaging` | Pure Kotlin on `IntArray` |
| Enhancement presets | `Enhancer` | Pure Kotlin |
| OCR, Latin/Devanagari/Chinese/Japanese | `data/ocr/MlKitOcrEngine` | Models bundled in the APK |
| OCR, Arabic and Urdu | `data/ocr/TesseractOcrEngine` | Models bundled in the APK (2.7 MB) |
| PDF creation, searchable PDF, PDF page tools | `data/pdf` | Platform `PdfDocument` and PdfBox-Android; local files only |
| PDF import and rasterisation | `data/pdf/PdfRasterizer` | On device |
| Library, search, folders, tags, trash, duplicates | `data/db`, `data/repo` | Room |
| Export (PDF, JPEG, PNG, ZIP, TXT, DOCX) | `data/export` | Local export cache, then the share sheet |
| App lock | `data/security` | Android Keystore and BiometricPrompt; no network |
| Settings | `data/prefs` | DataStore |

A first run with no connectivity performs every one of those steps. That is the product: a scan cannot
fail because a server did.

## The one exception, stated on screen

**Tools → Smart scan** launches Google's ML Kit document scanner. It runs **on the device**, but the
scanning logic and its models are delivered by **Google Play services**, not by this APK. Consequences,
which the screen states rather than hides:

- the first use on a device may download a small module;
- a device without Google Play services cannot run it at all, and the app then reports that and keeps its own
  scanner as the fallback.

It is deliberately not the default capture path. Scanly's own viewfinder is, and it needs no Play services,
no download and no network.

## Data that never leaves the device

- Captured images, processed derivatives, thumbnails and the export cache.
- OCR text, its per-page index and the searchable-PDF text layer.
- Document titles, tags, folders, invoice fields and signature images.
- The lock record: a salted PBKDF2 hash sealed with an Android Keystore AES-GCM key. The key never leaves
  the Keystore, and the app cannot recover a forgotten PIN.

There is **no analytics SDK, no crash reporter and no telemetry**. Android backups are excluded in
`res/xml/data_extraction_rules.xml`, so documents are not copied to a cloud backup by the platform either.
The manifest keeps `INTERNET` only for the optional smart-scan integration listed above; no other code path
uses it.

## Sharing is always a user action

Nothing is shared automatically. Every export writes into the app's export cache directory, and the share
sheet appears only because the user asked for it. Shared files are handed out through `FileProvider`
(`ShareManager`), so a receiver gets a scoped `content://` URI rather than a path into app-private storage.

## Rules for new code

1. A core feature must not add a network permission. If a feature cannot work offline, it is not a core
   feature — it is an optional path, listed above with its dependency stated on screen.
2. Anything downloaded at runtime must say so in its UI and must have a local fallback.
3. A log line must never contain a path, a URI or recognised text: `ScanlyLog.sanitise` redacts absolute
   paths and `content://`/`file://` URIs, and `ScanlyLogTest` asserts it.
4. Models are either bundled in `app/src/main/assets/models/` (and validated by CI, see
   `docs/model-card.md`) or not present at all. A model that silently downloads is a network dependency
   wearing a different name.
