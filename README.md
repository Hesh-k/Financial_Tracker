# Financial Tracker

A small, private Android app for recording daily income and spending in Sri Lankan rupees. It works offline, opens with your fingerprint, and can back itself up to your own Google Drive.

It is a personal app, built for a Samsung Galaxy S10+ and installed directly rather than from the Play Store. It needs Android 12 or later.

| Home | Summary | Accounts |
|---|---|---|
| ![Home screen with total money, account balances and recent entries](docs/screenshots/home.png) | ![Summary screen with budgets and spending by category](docs/screenshots/summary.png) | ![Accounts screen with cash, a bank and money lent](docs/screenshots/accounts.png) |

*The names and amounts are sample data.*

## Features

- **Credit and debit:** enter an amount, choose cash or a bank, choose a category and save.
- **Accounts:** cash and any number of banks, with transfers and balance corrections. A credit card is a bank with a minus balance.
- **History:** search, filter, edit, and delete with undo.
- **Summary:** money in, out and kept for any month, with spending by category.
- **Budgets:** an optional monthly limit for each debit category.
- **Recurring entries:** salary, rent or subscriptions, added when you open the app on or after the day.
- **Lent and borrowed:** who owes whom, kept apart from income and spending.
- **Payday months:** a month can start on any day.
- **Backup:** daily or weekly to Google Drive, or to a file without internet.

## Status

Version 1.0.0. The automated tests pass, and the main features were checked on an Android 12 emulator. Not yet tested:

- the fingerprint reader on a real phone (the emulator was unlocked with a PIN)
- backup to a real Google account

## Privacy and security

- Your data stays in a database on the phone. There is no app server, account, advertising or analytics.
- The app uses the internet only for Google Drive backup, and can only see the Drive files it created.
- It locks whenever you leave it. Your fingerprint opens it, with the phone's PIN, pattern or password as fallback.
- Screenshots are blocked, and balances are hidden in the recent apps view.
- **Backups are not encrypted.** Anyone who can open your Google account or a saved backup file can read them.

## Build and install

You need:

- JDK 21
- The Android SDK with platform 37.1 and build tools 36.0.0
- A phone with USB debugging turned on

Tell Gradle where the SDK is, either with the `ANDROID_HOME` environment variable or in a `local.properties` file in the project folder:

```properties
sdk.dir=/path/to/Android/Sdk
```

Then build the app and install it on the connected phone:

```bash
./gradlew :app:assembleRelease
adb install -r app/build/outputs/apk/release/app-release.apk
```

### Signing

Release builds use the key described in `keystore.properties`, which is never committed:

```properties
storeFile=/path/to/release.jks
storePassword=...
keyAlias=...
keyPassword=...
```

Without that file, the build uses your computer's Android debug key. That is fine for trying the app, but not for real data: Android only updates an app when the key matches, and uninstalling erases its data.

### Google Drive

Drive backup works only after the app is registered with Google, which is free. See [Set up Google Drive backup](docs/google-drive-setup.md).

## Tests

```bash
./gradlew :app:testDebugUnitTest          # calculations, dates, Drive requests
./gradlew :app:connectedDebugAndroidTest  # database, upgrades, backup (needs a device or emulator)
./gradlew :app:lintDebug
```

The debug build installs as a separate app, so tests never touch your real data.

## How it is built

Kotlin, Jetpack Compose with Material 3, Room (SQLite), DataStore and WorkManager, in one module.

| Folder in `app/src/main/kotlin/com/financialtracker/app` | Contents |
|---|---|
| `data` | Database, queries, upgrades and settings |
| `backup` | Backup files, Google Drive and scheduling |
| `lock` | Fingerprint lock |
| `ui` | Screens, theme and formatting |

The project's rules and design decisions are in [CLAUDE.md](CLAUDE.md). `mobile-app-ui-design` is a third-party design guide used as a reference; it is not part of the app.
