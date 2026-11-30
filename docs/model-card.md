# Model card

**No model is bundled in this app.** There is no `.tflite`/`.onnx` asset in the APK, no interpreter
linked into it, and no model-integrity gate in CI, because nothing of the sort ships any more. This
card records what that means for each model the app does reach.

## Page detection — Google's ML Kit document scanner

| Field | Value |
|---|---|
| Where it runs | On the device, inside Google Play services |
| Who ships it | Google, through `com.google.android.gms:play-services-mlkit-document-scanner` 16.0.0 |
| Redistributed by this app | **No.** The APK contains no weights; the first use on a device may download a module |
| What it does | Finds the page, crops, rotates, filters and cleans it, and offers its own review step |
| How this app reaches it | `data/scan/SmartScanner.kt` (options and start intent) and `feature/tools/SmartScanScreen.kt` (the flow and the import) |
| Accuracy claimed here | **None.** Nothing has been measured on a labelled fixture set in this project, and Google's own figures are theirs, not a measurement made here |
| Failure it can produce | No Play services, or one too old: the flow cannot start, and the app says so in one line. A cancelled scan closes the screen; it never falls back to a second detector, because the app has only one |
| Why it is the only path | A trained model beats classical geometry on a stain, a finger over a corner and a curled receipt, and two scan paths produced two sets of results to learn. Scanly's own viewfinder, its classical detector and the DocAligner corner model it arbitrated against were **removed** — see `CHANGELOG.md` |

## Text recognition — ML Kit

| Field | Value |
|---|---|
| Scripts | Latin, Devanagari, Chinese, Japanese |
| Where it runs | On the device, through the ML Kit recognition models |
| Accuracy claimed here | **None measured.** Arabic and Urdu have no ML Kit model at all, which is why Tesseract is there for them |

## Text recognition — Tesseract4Android

| Field | Value |
|---|---|
| Scripts | Arabic (`ara`) and Urdu (`urd`) |
| Weights | `tessdata_fast`, Apache-2.0, bundled in the APK and copied to app-private storage on first use |
| Licence | Apache-2.0 for the engine and the models; listed in `docs/OPEN_SOURCE_RESOURCES.md` |
| Accuracy claimed here | **None.** Word-error rate has not been measured, and the app says so where either language is offered |

## What has been measured, and what has not

- Measured in CI: the pure-Kotlin pixel maths that remains — enhancement, resampling, annotation
  stamping, PDF layout — by JVM unit tests. None of that involves a model.
- Measured on a device: **nothing**, for any model. Page detection and recognition quality on real
  photographs is unmeasured, and no figure is claimed anywhere in this repository.
- Removing the bundled corner model deleted its synthetic benchmark with it: a benchmark of a detector
  this app no longer runs would have been a score for code that does not ship.

## If a model is ever added again

Admitting a model into this app means, in the same change: a manifest with its licence and tensor
contract, a CI integrity gate over the exact bytes, an on-device test that it loads and answers within
that contract, and a measured figure on a labelled fixture set **against the path it replaces**.
Without those four, a model asset is a claim this project cannot support — which is why the last one
was deleted rather than left as an unused 2.3 MB in the APK.
