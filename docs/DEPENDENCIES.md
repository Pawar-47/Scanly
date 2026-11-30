# Dependencies

Authoritative licence and provenance detail: [OPEN_SOURCE_RESOURCES.md](OPEN_SOURCE_RESOURCES.md).
CI fails if a coordinate in `gradle/libs.versions.toml` is missing from that inventory.

## Runtime

| Dependency | Version | Why it is here | Rejected alternatives |
|---|---|---|---|
| Jetpack Compose (`compose-bom`, ui, foundation, animation) | 2025.06.01 | UI toolkit | Views/XML (no declarative state model) |
| `androidx.core:core-ktx` | 1.16.0 | FileProvider, WindowCompat | — |
| `androidx.activity:activity-compose` | 1.10.1 | Compose host, edge-to-edge, result contracts | — |
| `androidx.lifecycle:*` | 2.9.1 | ViewModel, lifecycle-aware flow collection | — |
| `androidx.room:*` | 2.8.5 | Document/page/folder metadata with compile-time query checking | Raw SQLite (error-prone, no migrations framework) |
| `androidx.datastore:datastore-preferences` | 1.3.0 | Typed settings with corruption tolerance | SharedPreferences (no Flow, no transactional writes) |
| `androidx.work:work-runtime-ktx` | 2.10.1 | Reserved for deferrable OCR/export jobs | Foreground services for every job |
| `androidx.biometric:biometric` | 1.1.0 | App lock: BiometricPrompt for biometric and device-credential unlock | Custom fingerprint API (deprecated) |
| CameraX (`camera-core`, `camera-camera2`, `camera-lifecycle`, `camera-view`, `camera-extensions`) | 1.6.2 | Preview, analysis and capture with lifecycle binding; the extensions artifact binds a vendor **night** or **HDR** mode at session level. 1.6 is the floor for `ExtensionsManager.getInstanceAsync`, and 1.5 was the floor for `CameraControl.enableLowLightBoostAsync`, which brightens preview and analysis in a dim room — without it the detector has nothing to find in poor light | Camera2 directly (large surface area); 1.4.2 (no extensions manager, no low-light boost) |
| `com.ibm.icu:icu4j` | 79.1 | Arabic and Urdu shaping for the searchable PDF's text layer. The platform's `android.icu` has `Bidi` but **no** `ArabicShaping`, and PDFBox does no complex-text layout, so without this the layer would have to stay Latin-only | HarfBuzz through the NDK (correct, but a native build to maintain); drawing unshaped RTL glyphs (wrong output, not merely poor) |
| ML Kit text recognition (Latin, Devanagari, Chinese, Japanese) | 16.0.0 | On-device OCR, bundled models | Tesseract for these four scripts (weaker Latin accuracy, needs traineddata); cloud OCR (violates local-first) |
| ML Kit barcode scanning | 17.3.0 | QR and barcode tools | ZXing (older maintenance) |
| `com.google.android.gms:play-services-mlkit-document-scanner` | 16.0.0 | The optional **Smart scan** path: a trained page detector, crop, rotation, cleaning and review flow, run on device by Google Play services | Training this project's own segmentation model (no labelled set and no way to validate here); OpenCV-only (cannot clean stains or fingers). **Not** the default scanner: it is a Google-owned activity, so the app's overlay, coaching, auto-capture and frame-quality gate do not apply inside it, and it needs Play services |
| Tesseract4Android | 4.9.0 | Arabic and Urdu OCR, which ML Kit has no model for. Bundled `ara`/`urd` tessdata, copied to app-private storage on first use | Writing a recogniser (out of scope); cloud OCR (violates local-first); ML Kit (no model for either script) |
| PDFBox-Android | 2.0.27.0 | Reading a PDF's embedded text, writing a searchable export with an invisible text layer, and page-level operations on existing files (merge, split, reorder, extract, rotate). Redaction of a PDF's own text is **not** built: PdfBox 2.0 has no rectangle-redaction API | iText (AGPL), PdfBox-Android forks, hand-written PDF writer (too narrow) |
| `org.tensorflow:tensorflow-lite` | 2.17.0 | Runs the bundled DocAligner corner model. LiteRT is the same engine's successor name; this is its published Gradle artifact | `com.google.ai.edge.litert:litert` is the newer coordinate, but its versioning and API surface are still moving; ONNX Runtime would want a different model export. Whichever is adopted, the model stays optional and the classical detector stays the default |
| `kotlinx-coroutines-android` | 1.10.2 | Structured concurrency | — |

## Test only

| Dependency | Version | Why |
|---|---|---|
| `junit:junit` | 4.13.2 | JVM unit tests (EPL-1.0, never packaged in the APK) |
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
| OpenCV | Detection and homography are pure Kotlin here, unit-tested, and add no native payload. `org.opencv:opencv` (Apache-2.0) is a credible replacement for the detector if real-device accuracy proves inadequate; it is not adopted while the Kotlin detector passes its tests and no device exists to justify the ~20 MB of native libraries |
| Lottie / Rive | Motion is done with Compose animation; no weight for decorative animation |
| Analytics / crash SDKs | Local-first privacy model |

## Adding a dependency

1. Verify the licence permits redistribution (Apache-2.0, MIT, BSD, ISC, CC0 preferred).
2. Add it to `gradle/libs.versions.toml` with a pinned version.
3. Document it in `OPEN_SOURCE_RESOURCES.md`, or CI fails.
4. Wrap it behind an interface if it is load-bearing (as `TextOcrEngine` already is for ML Kit and
   Tesseract) so it can be replaced.
