# Dependencies

Authoritative licence and provenance detail: [OPEN_SOURCE_RESOURCES.md](OPEN_SOURCE_RESOURCES.md).
CI fails if a coordinate in `gradle/libs.versions.toml` is missing from that inventory.

## Runtime

| Dependency | Version | Why it is here | Rejected alternatives |
|---|---|---|---|
| Jetpack Compose (`compose-bom`, ui, foundation, animation) | 2025.06.01 | UI toolkit | Views/XML (no declarative state model) |
| `androidx.core:core-ktx` | 1.16.0 | FileProvider, WindowCompat | — |
| `androidx.core:core-splashscreen` | 1.0.1 | The Android 12+ splash API on Android 10 and 11 too, from one theme (`Theme.Scanly.Starting`) | Platform splash only (Android 12+ shows it; 10 and 11 flash a blank canvas) |
| `androidx.activity:activity-compose` | 1.10.1 | Compose host, edge-to-edge, result contracts | — |
| `androidx.lifecycle:*` | 2.9.1 | ViewModel, lifecycle-aware flow collection | — |
| `androidx.room:*` | 2.8.5 | Document/page/folder metadata with compile-time query checking | Raw SQLite (error-prone, no migrations framework) |
| `androidx.datastore:datastore-preferences` | 1.3.0 | Typed settings with corruption tolerance | SharedPreferences (no Flow, no transactional writes) |
| `androidx.work:work-runtime-ktx` | 2.10.1 | Reserved for deferrable OCR/export jobs | Foreground services for every job |
| `androidx.biometric:biometric` | 1.1.0 | App lock: BiometricPrompt for biometric and device-credential unlock | Custom fingerprint API (deprecated) |
| CameraX (`camera-core`, `camera-camera2`, `camera-lifecycle`, `camera-view`) | 1.6.2 | Preview, still capture, torch, zoom and tap-to-focus for the code reader's camera. Scanning no longer goes through it: the own viewfinder was removed, and an extension (night/HDR) is no longer bound anywhere | Camera2 directly (large surface area) |
| `com.ibm.icu:icu4j` | 79.1 | Arabic and Urdu shaping for the searchable PDF's text layer. The platform's `android.icu` has `Bidi` but **no** `ArabicShaping`, and PDFBox does no complex-text layout, so without this the layer would have to stay Latin-only | HarfBuzz through the NDK (correct, but a native build to maintain); drawing unshaped RTL glyphs (wrong output, not merely poor) |
| ML Kit text recognition (Latin, Devanagari, Chinese, Japanese) | 16.0.0 | On-device OCR, bundled models | Tesseract for these four scripts (weaker Latin accuracy, needs traineddata); cloud OCR (violates local-first) |
| ML Kit barcode scanning | 17.3.0 | QR and barcode tools | ZXing (older maintenance) |
| `com.google.android.gms:play-services-mlkit-document-scanner` | 16.0.0 | **The scan path.** A trained page detector, crop, rotation, cleaning and a review flow, run on device by Google Play services | Training this project's own segmentation model (no labelled set and no way to validate here); the own CameraX viewfinder, classical detector and bundled corner model, which were **removed** because two scan paths meant two sets of results to learn |
| Tesseract4Android | 4.9.0 | Arabic and Urdu OCR, which ML Kit has no model for. Bundled `ara`/`urd` tessdata, copied to app-private storage on first use | Writing a recogniser (out of scope); cloud OCR (violates local-first); ML Kit (no model for either script) |
| PDFBox-Android | 2.0.27.0 | Reading a PDF's embedded text, writing a searchable export with an invisible text layer, and page-level operations on existing files (merge, split, reorder, extract, rotate). Redaction of a PDF's own text is **not** built: PdfBox 2.0 has no rectangle-redaction API | iText (AGPL), PdfBox-Android forks, hand-written PDF writer (too narrow) |
| `kotlinx-coroutines-android` | 1.10.2 | Structured concurrency | — |

## Test only

| Dependency | Version | Why |
|---|---|---|
| `junit:junit` | 4.13.2 | JVM unit tests (EPL-1.0, never packaged in the APK) |
| `org.robolectric:robolectric` | 4.14.1 | Renders a Compose frame in a JVM test so `DesignScreenshotTest` can assert real pixels — the screenshot coverage the removed emulator job used to be needed for | A Roborazzi/`captureRoboImage` pipeline (another dependency and plugin for the same assertions); a device-only screenshot pass (no runner in CI) |
| `kotlinx-coroutines-test` | 1.10.2 | Deterministic coroutine tests |
| `androidx.test.ext:junit`, `androidx.test:runner`, espresso-core | 1.2.1 / 1.6.2 / 3.6.1 | Instrumented tests |
| `androidx.compose.ui:ui-test-junit4` | BOM | Compose UI tests |
| `androidx.compose.ui:ui-tooling` | BOM | Layout inspector in debug builds |

## Transitive, not declared here

| Library | Comes in via | Used for |
|---|---|---|
| `androidx.fragment:fragment` | `androidx.biometric:biometric` (its public API takes a `FragmentActivity`) | `MainActivity` extends `FragmentActivity` so `BiometricPrompt` can be shown. It is not added as a direct dependency; if `biometric` ever stops exposing it, CI fails to compile and it must be declared and inventoried |

## Deliberately absent

| Not used | Reason |
|---|---|
| Material 3 components | The app has its own design language; Material would set the visual identity |
| Hilt / Dagger | One module, few collaborators; a manual container is clearer and builds faster |
| Compose Navigation | The typed back stack is ~60 lines and keeps full control of transitions |
| Coil / Glide | A small `LruCache` + `ImageDecoder` covers file thumbnails without another dependency |
| OpenCV | The perspective homography used to render a crop is pure Kotlin, unit-tested, and adds no native payload. `org.opencv:opencv` (Apache-2.0) would only be worth its ~20 MB if a page detector came back to the app; scanning is Google's scanner now, so there is nothing for it to do |
| Lottie / Rive | Motion is done with Compose animation; no weight for decorative animation |
| Analytics / crash SDKs | Local-first privacy model |

## Adding a dependency

1. Verify the licence permits redistribution (Apache-2.0, MIT, BSD, ISC, CC0 preferred).
2. Add it to `gradle/libs.versions.toml` with a pinned version.
3. Document it in `OPEN_SOURCE_RESOURCES.md`, or CI fails.
4. Wrap it behind an interface if it is load-bearing (as `TextOcrEngine` already is for ML Kit and
   Tesseract) so it can be replaced.
