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
| Staged shares | `cacheDir/exports/` | App sandbox, cleared by the user |

`android:allowBackup="false"` plus an explicit `data_extraction_rules.xml` exclude every
domain from cloud backup and device transfer, so documents cannot leak through Google Backup.

## Permissions

| Permission | Why | When asked |
|---|---|---|
| `CAMERA` | Scanning | On first opening the scanner |
| `INTERNET` | Reserved for the opt-in AI assistant | Never requested; no core feature uses it |
| `POST_NOTIFICATIONS` | Progress for long background jobs | Only when such a job starts (not yet implemented) |
| `USE_BIOMETRIC` | App lock | Only when the user enables the lock (not yet implemented) |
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

## Not implemented yet — and therefore not claimed

- **App lock.** `appLockEnabled` / `biometricUnlock` exist in settings but no gate is shown.
  Until BiometricPrompt and PIN verification are implemented and tested, the app does not
  pretend to lock anything.
- **Encryption at rest.** Documents are protected by the app sandbox only. When encryption is
  added, this document will state the algorithm (planned AES-256-GCM via Keystore), key
  management, rotation, recovery behaviour, protected file set and backup implications.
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
