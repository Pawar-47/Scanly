# Open Source Resources

Every third-party dependency, asset and reference used by Scanly is listed here with its
licence, version and purpose. `.github/scripts/check-license-inventory.sh` fails CI when a
coordinate declared in `gradle/libs.versions.toml` is missing from this file, so this
inventory cannot drift away from the build.

**Policy:** only permissive licences (Apache-2.0, MIT, BSD, ISC, CC0) are adopted for code
and assets. Nothing GPL/LGPL/AGPL is linked into the app. No proprietary source code,
trademark or asset from CamScanner, iScanner or Adobe Scan is used anywhere; those products
informed feature research only.

**Versions** are pinned centrally in `gradle/libs.versions.toml`.

## Core language and build tooling

| Coordinate | Version | Licence | Purpose | Modifications |
|---|---|---|---|---|
| `com.android.application` (Android Gradle Plugin) | 8.11.1 | Apache-2.0 | Android build plugin | None |
| `org.jetbrains.kotlin.android` | 2.2.0 | Apache-2.0 | Kotlin compilation | None |
| `org.jetbrains.kotlin.plugin.compose` | 2.2.0 | Apache-2.0 | Compose compiler plugin | None |
| `com.google.devtools.ksp` | 2.2.0-2.0.2 | Apache-2.0 | Symbol processing for Room | None |
| Gradle Wrapper 8.13 | 8.13 | Apache-2.0 | Reproducible build | `gradlew`/`gradlew.bat`/`gradle-wrapper.jar` taken from the account's working repository (Pawar-47/IssueRank) and pointed at Gradle 8.13 |

## AndroidX and Compose (Apache-2.0)

| Coordinate | Purpose |
|---|---|
| `androidx.compose:compose-bom` | Aligns all Compose artifact versions |
| `androidx.core:core-ktx` | Core Android extensions, FileProvider, WindowCompat |
| `androidx.activity:activity-compose` | Compose host activity, edge-to-edge |
| `androidx.lifecycle:lifecycle-runtime-ktx` | Lifecycle-aware scopes |
| `androidx.lifecycle:lifecycle-runtime-compose` | `collectAsStateWithLifecycle` |
| `androidx.lifecycle:lifecycle-viewmodel-compose` | `viewModel()`, saved state |
| `androidx.lifecycle:lifecycle-viewmodel-ktx` | `viewModelScope` for feature ViewModels |
| `androidx.compose.ui:ui` | Compose UI runtime |
| `androidx.compose.ui:ui-graphics` | Canvas, Path, Brush primitives for the design system |
| `androidx.compose.ui:ui-util` | Compose utility helpers |
| `androidx.compose.foundation:foundation` | Layout, gestures, lazy lists, `BasicText` |
| `androidx.compose.animation:animation` | Motion system for the custom design language |
| `androidx.compose.ui:ui-tooling-preview` | `@Preview` support |
| `androidx.compose.ui:ui-tooling` | Layout inspector (debug only) |
| `androidx.compose.ui:ui-test-junit4` | Compose UI test harness |
| `androidx.compose.ui:ui-test-manifest` | Test activity manifest (debug only) |
| `androidx.room:room-runtime` | Document/page/folder metadata persistence |
| `androidx.room:room-ktx` | Coroutines and Flow support for Room |
| `androidx.room:room-compiler` | Room code generation (KSP) |
| `androidx.datastore:datastore-preferences` | Typed user settings storage |
| `androidx.work:work-runtime-ktx` | Deferrable background jobs (OCR indexing, PDF export) |
| `androidx.biometric:biometric` | BiometricPrompt app lock |
| `androidx.camera:camera-core` | CameraX core abstractions |
| `androidx.camera:camera-camera2` | Camera2 backend |
| `androidx.camera:camera-lifecycle` | Camera bound to lifecycle |
| `androidx.camera:camera-view` | `PreviewView` and focus overlay |
| `androidx.camera:camera-extensions` | Vendor camera extensions (night, HDR, bokeh) bound at session level; used for the **Night** and **HDR** toggles, and refused on a device or lens that lacks them |
| `com.ibm.icu:icu4j` | 79.1 | Unicode License v3 (permissive) | Arabic and Urdu **shaping** (`ArabicShaping` + `Bidi`) for the searchable PDF's text layer. The platform's `android.icu` exposes `Bidi` but not `ArabicShaping`, so the same library is bundled; it is large (~13 MB) and is the documented cost of correct right-to-left output |
| `androidx.test.ext:junit` | Instrumented test runner (test only) |
| `androidx.test:runner` | Instrumented test infrastructure (test only) |
| `androidx.test.espresso:espresso-core` | Instrumented test helpers (test only) |

## Google ML Kit

| Coordinate | Licence | Purpose | Notes |
|---|---|---|---|
| `com.google.mlkit:text-recognition` | Google ML Kit Terms of Service (free, on-device) | Latin-script on-device OCR | Model bundled in APK; no network at recognition time |
| `com.google.mlkit:text-recognition-devanagari` | Google ML Kit Terms of Service | Hindi OCR | Bundled model |
| `com.google.mlkit:text-recognition-chinese` | Google ML Kit Terms of Service | Chinese OCR | Bundled model |
| `com.google.mlkit:text-recognition-japanese` | Google ML Kit Terms of Service | Japanese OCR | Bundled model |
| `com.google.mlkit:barcode-scanning` | Google ML Kit Terms of Service | QR and barcode reading | Bundled model |
| `com.google.android.gms:play-services-mlkit-document-scanner` | Google ML Kit Terms of Service | The optional **Smart scan** path: page detection, crop, rotation, cleaning and its own review step, all on device | The scanning logic and models are **delivered by Google Play services**, not bundled in the APK: the first use may download a small module (~300 KB of app-size increase, more in Play services cache) and a device without Play services cannot run it. The app's own CameraX pipeline remains the default and needs neither |

ML Kit ships no Arabic or Urdu text-recognition model, so those two scripts are read by the
adopted Tesseract engine below. What is measured and what is not is recorded in
`docs/FEATURE_MATRIX.md` and `TESTING.md`.

Two ML Kit entries are worth separating: the **text-recognition and barcode models are bundled**,
so those features work with no network and no Play services; the **document scanner is a Play
services module**, so its first use may download and a device without Play services cannot use it.
That is why it is an optional tool rather than the app's scanner, and why the app says so on the
screen that launches it.

## Tesseract OCR (Apache-2.0)

| Coordinate | Version | Licence | Purpose | Modifications |
|---|---|---|---|---|
| `cz.adaptech.tesseract4android:tesseract4android` | 4.9.0 | Apache-2.0 | Arabic and Urdu text recognition, which ML Kit has no model for | None; used through the app's own `TextOcrEngine` interface |

Tesseract4Android (Adaptech s.r.o., Robert Pösel) bundles Tesseract OCR 5.5.1, Leptonica 1.85.0,
libjpeg v9f and libpng 1.6.48, each under its own permissive licence. It is published on JitPack,
so `settings.gradle.kts` adds that repository behind a content filter that admits only this group.
Its native library is reached over JNI, so `proguard-rules.pro` keeps the wrapper classes.

| Bundled asset | Source | Licence | Use |
|---|---|---|---|
| `ara.traineddata` | `tesseract-ocr/tessdata_fast` | Apache-2.0 | Arabic model, copied to app-private storage on first use |
| `urd.traineddata` | `tesseract-ocr/tessdata_fast` | Apache-2.0 | Urdu model, copied to app-private storage on first use |

Both models ship in the APK (about 2.7 MB) so recognition needs no network. **Their accuracy is
not measured** — see `docs/TESTING.md`.

## PDF

| Coordinate | Version | Licence | Purpose | Modifications |
|---|---|---|---|---|
| `com.tom-roush:pdfbox-android` | 2.0.27.0 | Apache-2.0 | Reading, editing, merging, splitting, compressing, redacting and text-extracting PDFs; invisible text layers for searchable PDFs | None; wrapped behind `PdfEngine` so it can be replaced |
| `org.tensorflow:tensorflow-lite` | 2.17.0 | Apache-2.0 | Runs the bundled document-corner model on the device. LiteRT is the successor name for the same engine; this is its published Gradle artifact | None; used only by `ModelPageDetector`, which requires a manifest-declared model asset |

## Bundled model weights

| Asset | Source | Licence | Size | Use |
|---|---|---|---|---|
| `models/docaligner_lcnet100.tflite` | DocAligner (DocsaidLab) weights, TFLite FP16 export redistributed by `iotashan-llc/react-native-dl-scan` | Weights **Apache-2.0**; export repository MIT | 2,434,328 bytes | Four-corner document detection, run through TensorFlow Lite, refined by `CornerRefiner` and arbitrated against the classical detector |

| `fonts/NotoNaskhArabic.ttf` | Noto Naskh Arabic (Google Fonts, `google/fonts`) | SIL Open Font License 1.1, with `fonts/OFL.txt` bundled beside it | 307,592 bytes | The searchable PDF's font for Arabic and Urdu, which Helvetica cannot encode. Shaping is done by the platform ICU, not by the font |

The weights are unmodified. Apache-2.0 §4 requires attribution and notice retention, which is in
`docs/model-card.md`, `app/src/main/assets/models/manifest.json` and this inventory. CI verifies the
exact bytes (`git_blob_sha`, or `sha256` once pinned) and the declared size ceiling with
`.github/scripts/check-model-artifacts.sh`.

## Other

The OCR models for the app itself are the ML Kit bundled models and the Tesseract `traineddata`
listed above; both work offline and neither needs Google Play services.

Attribution: PDFBox is developed by the Apache Software Foundation; the Android port is
maintained by Tom Roush. Apache-2.0 requires preserving the licence notice — the full text is
included in the app's licence screen.

## Kotlin and testing

| Coordinate | Version | Licence | Purpose |
|---|---|---|---|
| `org.jetbrains.kotlinx:kotlinx-coroutines-android` | 1.10.2 | Apache-2.0 | Structured concurrency, Flow |
| `org.jetbrains.kotlinx:kotlinx-coroutines-test` | 1.10.2 | Apache-2.0 | Deterministic unit tests |
| `junit:junit` | 4.13.2 | Eclipse Public License 1.0 | JVM unit test runner |

JUnit 4 is EPL-1.0, which is compatible with this project because it is a **test-only**
dependency: it is never compiled into the distributed APK/AAB.

## Assets and design

| Asset | Source | Licence | Use |
|---|---|---|---|
| App launcher icon | Original vector artwork created for Scanly | Own work | Adaptive icon, monochrome icon |
| Icon set | Original vector paths drawn in `core/designsystem/components/Icons.kt` | Own work | Every in-app glyph |
| Typography | Platform system font family | System | Type scale defined in `token/Typography.kt` |

No third-party icon pack, UI kit, template or font file is bundled. Material 3 is
deliberately **not** used: the UI is built on `androidx.compose.foundation` primitives plus
Scanly's own tokens, so no third-party design language defines the app's identity.

## Research references (no code reused)

- CamScanner — App Store listing, feature research only.
- iScanner — App Store listing, feature research only.
- Adobe Scan — App Store listing, feature research only.

## Security and maintenance review

- All adopted libraries are actively maintained or stable-final: AndroidX/Compose (Google),
  CameraX (Google), Room (Google), ML Kit (Google), PDFBox-Android (Apache port),
  Tesseract4Android (Apache-2.0, Tesseract 5.5.1).
- No dependency requires network access to function; ML Kit models and the Arabic/Urdu Tesseract
  models are all bundled.
- PDFBox and Tesseract are the two large dependencies: PDFBox is ~10 MB of bytecode, Tesseract
  adds native libraries for every ABI plus 2.7 MB of traineddata. They are the main contributors to
  APK size and are the first place to look if size becomes a problem.
- Licence obligations: Apache-2.0 notices retained in-app; EPL JUnit is test-only; ML Kit terms
  permit on-device use of the bundled models; Tesseract4Android and the tessdata models are
  Apache-2.0 and require their notice to be preserved.
