# Privacy and security

## Model

Scanly is local-first. Documents, thumbnails, OCR text and settings live in app-private
storage; no core feature makes a network request. There is no account, no telemetry and no
analytics SDK.

## What is stored where

| Data | Location | Protected by |
|---|---|---|
| Page images, derivatives, thumbnails | `filesDir/documents/<id>/` | Android app sandbox (per-app UID) |
| Document metadata, page rows, folders | Room database in `databases/scanly.db` | App sandbox |
| Preferences | DataStore in `files/…/scanly_settings.preferences_pb` | App sandbox |
| App-lock PIN record | `filesDir/lock.bin` | App sandbox + AES-256-GCM sealed with an Android Keystore key |
| Saved signatures | `filesDir/signatures/*.png` | App sandbox |
| Staged shares | `cacheDir/exports/` | App sandbox, cleared by the user |

`android:allowBackup="false"` plus an explicit `data_extraction_rules.xml` exclude every
domain from cloud backup and device transfer, so documents cannot leak through Google Backup.
`fullBackupContent="false"` covers the same ground on Android 10–11, where extraction rules
are not read.

## App lock

- The PIN is never stored. What is written is the PBKDF2-HMAC-SHA256 derivation record:
  iteration count, a 16-byte random salt and a 256-bit derived key.
- That record is encrypted with AES-256-GCM under a key generated in the Android Keystore
  (alias `scanly_lock_v1`, non-exportable). Copying `lock.bin` off the device is therefore not
  enough to attack the PIN, and a tampered file fails to decrypt instead of verifying against
  garbage.
- Verification compares with `MessageDigest.isEqual` and runs off the main thread.
- `PinPolicy` refuses fewer than 4 or more than 8 digits, non-digits, one repeated digit, runs
  (`1234`, `9876`) and repeated blocks (`1212`, `123123`), and is unit-tested.
- Unlocking also accepts the platform's biometric or device-credential prompt through
  `BiometricPrompt`. The app never sees a fingerprint or face: the platform reports success or
  an error code.
- The lock is checked before any screen is composed, so no title or thumbnail is drawn while
  locked. It is shown on launch; it is not re-armed on every resume.
- **Recovery:** there is no PIN reset that keeps the documents readable. A forgotten PIN means
  turning the lock off and on again from Settings with the device unlocked, or clearing the
  app's data, which deletes the documents with it. This is stated in Settings rather than
  discovered.

## Permissions

| Permission | Why | When asked |
|---|---|---|
| `CAMERA` | Scanning | On first opening the scanner |
| `INTERNET` | Reserved for the opt-in AI assistant | Never requested; no core feature uses it |
| `POST_NOTIFICATIONS` | Progress for long background jobs | Only when such a job starts (not yet implemented) |
| `USE_BIOMETRIC` | App lock | Only when the user turns the lock on |
| `VIBRATE` | Capture feedback | Never requested |

No storage permissions: imports use the Storage Access Framework and exports use FileProvider.
`android:usesCleartextTraffic="false"` blocks plaintext HTTP even if a future integration tried
it.

## Logging

No document content, OCR text, file path or credential is logged. Error paths surface
user-facing messages through state, never through `Log` with document data. This is a review
rule, not an enforced one; the next step is a lint-style check that fails CI on `Log.` calls in
`data/` and `domain/`.

## Secrets

- No API key, token or password is in source, resources or Gradle files.
- `.github/scripts/check-secrets.sh` fails CI on keystores, `local.properties`, `.env` files and
  high-signal key patterns.
- Release signing reads `SCANLY_KEYSTORE_*` environment variables from GitHub Secrets; without
  them, CI artifacts are signed with the debug key, which is documented on the release page.
- The future AI assistant stores user-supplied keys in the Android Keystore, never in DataStore
  plaintext.

## Signatures

A drawn signature is an image of ink strokes saved as a transparent PNG in `filesDir/signatures`
and placed on a page as a parameter. It carries no certificate, no timestamp and no key: it is a
visual mark that anyone could copy, and the app says exactly that wherever signatures are offered.
Nothing here should be read as an electronic signature in any legal sense.

## Redaction

Redacting a **page** burns the region to solid black before the derivative is written, and the
derivative is a JPEG with no text layer, so nothing under the rectangle survives in the saved file.
Redacting a **PDF file** is not offered: PdfBox 2.0 has no rectangle-redaction API (verified in its
documentation through this project's MCP research), and a rectangle drawn over a PDF's text would
look like redaction without being it.

## PDF text

An imported PDF's embedded text is read on the device with PdfBox `PDFTextStripper` while its pages
are rendered. Neither the file nor its text leaves the device; the extracted text is stored with the
page like any recognised text.

## Encryption at rest

Scanly does not ship its own file encryption, and this is a deliberate, documented decision
rather than an omission:

- Android encrypts app-private storage at rest itself: file-based encryption (FBE) on Android 10
  and newer, or full-disk encryption on a device upgraded from an earlier release. The keys never
  leave the device's trusted execution environment, and the files are readable only after the user
  unlocks the device. A second scheme inside the app would add a key to lose without protecting
  against the threat that matters.
- The app-lock record is the one file Scanly seals itself, with an AES-256-GCM key held in the
  Android Keystore (alias `scanly_lock_v1`), because a short PIN needs a slow derivation and a
  device-bound key, not just the sandbox.
- Consequence, stated rather than discovered: a device with a compromised OS or a rooted device
  can read the documents, and losing the keystore entry loses the app-lock record (which can be
  reset from Settings). There is no second password to remember.
- If per-file encryption is ever added, this document must state the algorithm, key management,
  rotation, recovery, the protected file set and its backup implications before it ships.

## Not implemented yet — and therefore not claimed

- **Encryption at rest.** Documents are protected by the app sandbox only. The app-lock record
  is sealed by the Keystore, but the page images themselves are not encrypted by Scanly. When
  that changes, this document will state the algorithm, key management, rotation, recovery
  behaviour, protected file set and backup implications.
- **Redaction.** No redaction feature exists, so nothing can be misrepresented as secure.

## AI assistant policy (for when it lands)

- Disabled by default; requires explicit consent before any document content leaves the device.
- The consent screen states which provider receives which content.
- Provider-agnostic: base URL + model are user settings, so a local model can be used instead.
- Every answer must carry page references, and the UI must distinguish extracted text from
  generated interpretation.

## Reporting

Security issues should be reported privately to the repository owner rather than in a public
issue.


## OCR engines and what they do with your pages

Two recognisers run, both entirely on the device:

- **ML Kit** reads Latin, Devanagari, Chinese and Japanese. Its models are inside the APK.
- **Tesseract** (Tesseract4Android 4.9.0, Apache-2.0) reads Arabic and Urdu, which ML Kit has no
  model for. The `ara` and `urd` models ship in the APK and are copied once into app-private
  storage (`files/tesseract/tessdata/`) the first time that language is used, because Tesseract
  reads its data from a real directory.

Neither engine has a network path: no page, thumbnail or recognised word is uploaded, and there is
no telemetry around them. The copy of a model in private storage is covered by the same Android
file-based encryption as the documents beside it. Deleting the app removes both the models and
their copies.
