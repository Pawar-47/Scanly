# Build and release

## Requirements

- JDK 17 (Temurin used in CI)
- Android SDK platform 36 and build-tools
- Gradle is not required: the wrapper (`gradlew`, Gradle 8.13) is committed

## Local commands

```bash
./gradlew :app:assembleDebug        # debuggable APK
./gradlew :app:assembleRelease      # minified release APK (R8)
./gradlew :app:bundleRelease        # release AAB
./gradlew :app:testDebugUnitTest    # JVM unit tests
./gradlew :app:lintDebug            # Android lint (fails on errors)
./gradlew :app:connectedDebugAndroidTest   # needs a device or emulator
```

Outputs:

- `app/build/outputs/apk/debug/app-debug.apk`
- `app/build/outputs/apk/release/app-release.apk`
- `app/build/outputs/bundle/release/app-release.aab`

## Versions

Everything is pinned in `gradle/libs.versions.toml`:

| Component | Version |
|---|---|
| Android Gradle Plugin | 8.11.1 |
| Kotlin | 2.2.0 |
| KSP | 2.2.0-2.0.2 |
| Gradle | 8.13 |
| Compose BOM | 2025.06.01 |
| compileSdk / targetSdk | 36 |
| minSdk | 29 (Android 10) |
| Room | 2.8.5 |
| CameraX | 1.4.2 |
| ML Kit text recognition | 16.0.0 |
| PDFBox-Android | 2.0.27.0 |

These versions were chosen to match a toolchain already proven to build on this account's
GitHub Actions runners, which removes a class of first-run failures.

## CI workflows

### `.github/workflows/ci.yml`

Runs on push to `main`, on pull requests and on manual dispatch.

Jobs:

1. **Compile, lint and unit tests** — lint, unit tests, debug APK, release APK, release AAB,
   androidTest compilation, artifact verification with `apksigner`, artifact upload. Each step
   tees its output to a log, prints the matching diagnostics on failure, and the logs are
   uploaded as the `build-logs` artifact so failures are readable. Test tasks log standard output
   and full exception messages (`app/build.gradle.kts`), so a measurement or assertion message a
   test prints appears in the run log itself, not only in the uploaded XML.
2. **Licence inventory and secret checks** — fails when a dependency is undocumented or a
   credential appears in the tree.
3. **Instrumented UI tests (API 34 emulator)** — runs on `main` and manual dispatch only, to keep
   emulator minutes predictable.

Artifacts per successful run: `Scanly-apk`, `Scanly-debug-apk`, `Scanly-aab`, `lint-report`,
`unit-test-report`, `build-logs`.

### `.github/workflows/release.yml`

Runs on tags matching `v*` and on manual dispatch: builds and tests the release variant, stages
`Scanly.apk` and `Scanly.aab`, verifies the signature, and publishes a GitHub release.

## Signing

Release signing reads these environment variables, normally supplied from GitHub Secrets:

| Variable | Meaning |
|---|---|
| `SCANLY_KEYSTORE_PATH` | Path to a `.jks` written by the workflow |
| `SCANLY_KEYSTORE_PASSWORD` | Keystore password |
| `SCANLY_KEY_PASSWORD` | Key password |
| `SCANLY_KEY_ALIAS` | Key alias |

`release.yml` decodes `SCANLY_KEYSTORE_BASE64` into `$RUNNER_TEMP/release.jks` and exports the
four variables above. When no keystore is configured, the release build falls back to the debug
signing config so CI artifacts remain installable; this is stated on the release page.

**Never commit a keystore.** The policy job fails the build if one appears.

## Versioning

`versionCode` and `versionName` live in `app/build.gradle.kts`. Release tags are `vX.Y.Z`;
`CHANGELOG.md` records what changed and which checks passed.

## Android compatibility

The app supports Android 10 (API 29) through the latest release, with `compileSdk` and `targetSdk`
36. The floor is enforced rather than assumed:

- Android lint runs with `abortOnError = true`, so a call above API 29 without a version guard
  fails the build (`NewApi`). Lowering `minSdk` is therefore a checked change, not a promise.
- APIs that need a newer platform go through compat paths: edge-to-edge via `enableEdgeToEdge`,
  `Intent.getParcelableExtra` behind an `SDK_INT >= 33` branch, `java.time` (API 26) throughout,
  and `WindowCompat` for insets.
- Backup rules are declared twice — `dataExtractionRules` for API 31+ and
  `fullBackupContent="false"` for API 29–30 — and backups are off on both.
- Pixels live in app-private storage and pickers use the Storage Access Framework, so Android 10
  (no legacy storage opt-out is requested) and Android 11+ behave the same way.
- The emulator job runs API 34. Regressions specific to Android 10–12 are covered by lint's
  version checks and by review, not by a device run; that limitation is stated rather than
  implied. Adding an API 29 emulator matrix would roughly double emulator minutes.
