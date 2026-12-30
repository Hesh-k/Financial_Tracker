# Financial Tracker

Personal Android app for recording daily income and spending. One user, one phone: Samsung Galaxy S10+, Android 12 (API 31), One UI 4.1. Not on the Play Store.

## Priorities, in order

1. **Data safety**: never lose or corrupt entries.
2. **Speed**: opens instantly, no jank, small APK.
3. **Minimalism**: few screens, few taps, no decoration without a function.

Adding an entry should take about three taps. Think twice before adding a dependency; prefer platform or AndroidX APIs, and draw simple charts with Compose Canvas.

## Requirements

- Home shows the overall status first, then two clear actions: **Credit** (money in) and **Debit** (money out). Each asks which account: cash or a bank.
- A separate Accounts tab holds cash and the banks with their balances.
- A Summary tab shows a month's credits, debits, budgets and spending by category.
- Recurring monthly entries, optional category budgets, and a month that can start on payday.
- Money lent and borrowed is tracked per person, apart from income and spending.
- Track credits and debits by category, with monthly totals. Currency is Sri Lankan rupees, shown as `Rs. 1,234.50`.
- Unlock with the phone's biometrics on every open.
- Store data in SQLite, on the device. The app must work fully offline.
- Back up to the user's Google Drive automatically, on a schedule the user sets in the app.

## Stack

Kotlin, Jetpack Compose + Material 3, Room (SQLite), Coroutines/Flow, AndroidX Biometric, WorkManager, `play-services-auth` and DataStore (WorkManager and `play-services-auth` only for Drive backup). Single activity, single `:app` module, manual dependency injection (no Hilt). Versions live only in `gradle/libs.versions.toml`.

Screens are a small saved list in `ui/AppRoot.kt`; there is no navigation library. That list and any half-typed form must survive locking, so keep screen state in `rememberSaveable`.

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
ANDROID_SERIAL=emulator-5554 ./gradlew :app:connectedDebugAndroidTest   # database, migration, backup
```

The debug build is a separate app (`.debug` suffix), so tests and experiments never touch the real app's data. On-device tests erase the debug app's data. Drive backup needs its own OAuth client to work in the debug build.

Local environment:

- The default `java` and `JAVA_HOME` on this machine are Java 8. Gradle picks JDK 21 through `gradle/gradle-daemon-jvm.properties`, so `./gradlew` works as is. Leave the system Java alone.
- The SDK is at `~/Android/Sdk`. `sdkmanager` needs `JAVA_HOME=/usr/lib/jvm/java-21-openjdk-amd64`, and fails on this machine's empty proxy variables unless run with `env -u HTTP_PROXY -u HTTPS_PROXY -u http_proxy -u https_proxy`.

## Data rules

- Money is a `Long` in minor units (cents). Never use `Float` or `Double` for amounts.
- Amounts are always positive. Whether an entry is a credit or a debit comes from its category.
- An account balance is never stored. It is the opening amount plus all entries and transfers.
- A transfer between accounts is neither income nor spending.
- A person is an account of type `PERSON`, and lending is a transfer to them. "Total money" leaves people out: use `own()` and `people()`.
- Months come from `Period`, never `YearMonth` directly, because the month may start on any day.
- Recurring entries are added on unlock by `addDueEntries`, in one transaction that also moves `next_date`, so none is added twice.
- Correcting a balance records the difference as an entry in a built-in category. Only an account with no activity has its opening amount changed instead.
- Entry dates are a `LocalDate` stored as epoch day, so they do not shift with time zones.
- Every schema change needs a version bump, a real migration, and the exported schema in `app/schemas/` committed. Never use `fallbackToDestructiveMigration`.

## App lock

- Authenticators: `BIOMETRIC_STRONG or DEVICE_CREDENTIAL`. The phone's PIN, pattern or password is the fallback, so a failed sensor cannot lock the user out of their data.
- The S10+ fingerprint reader is the expected biometric. Do not lower the requirement to weak biometrics to allow face unlock.
- Open the prompt only once the window has focus. On resume alone, Android can reject it with "Caller is not foreground".
- Lock again when the app goes to the background, but not on rotation. Fail closed: if authentication is unavailable, show no data.
- `FLAG_SECURE` stays on, to keep balances out of screenshots and the recent apps view.

## Design

- Neutral surfaces and one green accent. Colour carries meaning: accent for actions and money in, error colour for problems only.
- At most four text sizes and two weights (`ui/Theme.kt`). Values are larger than their labels. Spacing is in multiples of 4.
- Main actions sit within thumb reach at the bottom, and touch targets are at least 48dp.
- Every screen needs an empty state and must work in dark mode and at 1.3x text size.
- `mobile-app-ui-design/` is a general design skill. Where it conflicts with this file, this file wins: no glow, celebration animations, engagement hooks, or React and Tailwind advice.

## Google Drive backup

Built, but not yet tested against a real Google account. Setup steps for the user are in `docs/google-drive-setup.md`.

- **Authorization**: `Identity.getAuthorizationClient(...).authorize(...)` from `play-services-auth`. Do not use the deprecated `GoogleSignIn` API.
- **Scope**: only `https://www.googleapis.com/auth/drive.file`. It is non-sensitive and limited to files the app creates. Do not use `drive.appdata`: that folder is hidden from the user, and is deleted when the app is removed from their Drive.
- **Upload**: call the Drive REST v3 API directly. Do not add the Google API Java client; it is heavy.
- **Schedule**: a WorkManager periodic job with a network constraint. WorkManager timing is approximate, so the UI must not promise an exact minute.
- **Consent**: if the worker's `authorize()` result has `hasResolution()`, it cannot show UI. Record the failure and tell the user to reconnect.
- **Snapshot**: back up a consistent copy (`VACUUM INTO` a cache file), never the live database file, which misses data still in the WAL. The same file can be saved and restored without Drive from Settings.
- **Safety**: keep the newest 30 backups, and delete old ones only after a new upload is confirmed by checksum. Always show the time and result of the last backup. Restore must validate the file before replacing any data, and before Room opens it: Android silently deletes a damaged database and starts an empty one.
- **OAuth setup**: enable the Drive API and create an Android OAuth client with the application ID and the signing key's SHA-1. Set the publishing status to "In production", because in "Testing" authorization expires after 7 days and scheduled backups would stop.

## Security

- Never commit keystores, `keystore.properties`, `local.properties`, OAuth secrets or real financial data.
- Never log amounts, notes or tokens.
- `android:allowBackup` stays `false`; Drive backup is the only cloud copy.
- The `INTERNET` permission is for Drive backup and nothing else. No analytics, ads or crash reporting.

## Signing

Release builds are signed with the permanent key in `~/Financial-Tracker-signing-key/`, through the git-ignored `keystore.properties`. Never replace, print or commit that key or its password. Android only updates an app in place when the key matches, and Drive access is tied to it, so a different key means uninstalling, which erases local data.

If `keystore.properties` is missing, the build falls back to the debug key. Check the signer before giving the user a release APK: it must be `CN=Financial Tracker`. Raise `versionCode` for every release.
