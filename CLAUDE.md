# Financial Tracker

Personal Android app for recording daily income and spending. One user, one phone: Samsung Galaxy S10+, Android 12 (API 31), One UI 4.1. Not on the Play Store.

## Priorities, in order

1. **Data safety**: never lose or corrupt entries.
2. **Speed**: opens instantly, no jank, small APK.
3. **Minimalism**: few screens, few taps, no decoration without a function.

Adding an entry should take about three taps. Think twice before adding a dependency; prefer platform or AndroidX APIs, and draw simple charts with Compose Canvas.

## Requirements

- Track income and expenses by category, with monthly totals.
- Unlock with the phone's biometrics on every open.
- Store data in SQLite, on the device. The app must work fully offline.
- Back up to the user's Google Drive automatically, on a schedule the user sets in the app.

## Stack

Kotlin, Jetpack Compose + Material 3, Room (SQLite), Coroutines/Flow, AndroidX Biometric. Single activity, single `:app` module, manual dependency injection (no Hilt). Versions live only in `gradle/libs.versions.toml`.

To be added with the feature that needs them, not before: WorkManager and `play-services-auth` (Drive backup), DataStore (settings).

- `minSdk` is 31. Do not add compatibility code for older versions.
- `compileSdk` is 37.1 because current Compose releases require it. Check library and AGP requirements before changing it.
- AGP 9 has built-in Kotlin: do not apply `org.jetbrains.kotlin.android`. Use KSP, never kapt.

## Commands

```bash
./gradlew :app:assembleDebug       # debug APK
./gradlew :app:installDebug        # install on the connected phone
./gradlew :app:assembleRelease     # shrunk with R8; judge speed and size on this one
./gradlew :app:testDebugUnitTest   # unit tests
./gradlew :app:lintDebug           # lint
```

Local environment:

- The default `java` and `JAVA_HOME` on this machine are Java 8. Gradle picks JDK 21 through `gradle/gradle-daemon-jvm.properties`, so `./gradlew` works as is. Leave the system Java alone.
- The SDK is at `~/Android/Sdk`. `sdkmanager` needs `JAVA_HOME=/usr/lib/jvm/java-21-openjdk-amd64`, and fails on this machine's empty proxy variables unless run with `env -u HTTP_PROXY -u HTTPS_PROXY -u http_proxy -u https_proxy`.

## Data rules

- Money is a `Long` in minor units (cents). Never use `Float` or `Double` for amounts.
- Amounts are always positive. Whether an entry is income or expense comes from its category.
- Entry dates are a `LocalDate` stored as epoch day, so they do not shift with time zones.
- Every schema change needs a version bump, a real migration, and the exported schema in `app/schemas/` committed. Never use `fallbackToDestructiveMigration`.

## App lock

- Authenticators: `BIOMETRIC_STRONG or DEVICE_CREDENTIAL`. The phone's PIN, pattern or password is the fallback, so a failed sensor cannot lock the user out of their data.
- The S10+ fingerprint reader is the expected biometric. Do not lower the requirement to weak biometrics to allow face unlock.
- Lock again when the app goes to the background, but not on rotation. Fail closed: if authentication is unavailable, show no data.
- `FLAG_SECURE` stays on, to keep balances out of screenshots and the recent apps view.

## Google Drive backup (not built yet)

- **Authorization**: `Identity.getAuthorizationClient(...).authorize(...)` from `play-services-auth`. Do not use the deprecated `GoogleSignIn` API.
- **Scope**: only `https://www.googleapis.com/auth/drive.file`. It is non-sensitive and limited to files the app creates. Do not use `drive.appdata`: that folder is hidden from the user, and is deleted when the app is removed from their Drive.
- **Upload**: call the Drive REST v3 API directly. Do not add the Google API Java client; it is heavy.
- **Schedule**: a WorkManager periodic job with a network constraint. WorkManager timing is approximate, so the UI must not promise an exact minute.
- **Consent**: if the worker's `authorize()` result has `hasResolution()`, it cannot show UI. Record the failure and tell the user to reconnect.
- **Snapshot**: back up a consistent copy (`VACUUM INTO` a cache file), never the live database file, which misses data still in the WAL.
- **Safety**: keep several dated backups and delete an old one only after a new upload succeeds. Always show the time and result of the last backup. Restore must validate the file before replacing any data.
- **OAuth setup** (done by the user in Google Cloud Console): enable the Drive API and create an Android OAuth client with the application ID and the signing key's SHA-1. Set the publishing status to "In production", because in "Testing" authorization expires after 7 days and scheduled backups would stop.

## Security

- Never commit keystores, `keystore.properties`, `local.properties`, OAuth secrets or real financial data.
- Never log amounts, notes or tokens.
- `android:allowBackup` stays `false`; Drive backup is the only cloud copy.
- Request the `INTERNET` permission only when Drive backup is added, and use it for nothing else. No analytics, ads or crash reporting.

## Signing

Release builds use `keystore.properties` if present, otherwise the debug key. Android only updates an app in place when the key matches, and Drive access is tied to it too. Changing the key means uninstalling, which erases local data, so settle on a permanent key before entering real data.
