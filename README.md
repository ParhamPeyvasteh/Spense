# Spense

Spense is an Android expense ledger that turns bank SMS messages into a local activity history. Configure a bank's SMS sender and currency, import existing messages, and review incoming transactions. Entries can be corrected and given a reason so the ledger remains understandable after the original notification arrives.

This documentation describes the source present on 2026-12-07. The [UI design and implementation guide](docs/UI_DESIGN.md) records the current screens, visual choices, interaction behavior, and screenshot capture instructions.

## What the App Does

- Imports SMS messages for the configured bank sender.
- Processes newly received bank SMS messages.
- Classifies messages as income, expense, balance, or needing review.
- Lets the user correct an entry's type and amount, add a reason, or ignore it.
- Prompts for attention on newly received transactions, including inline notification replies for reasons.
- Displays a monthly activity ledger with search and filters.
- Supports bank-specific parsing keywords, decimal formats, and optional regular expressions, with a message preview in setup.
- Stores settings and the ledger on the device.

The current configuration selects one sender and one currency at a time. Switching either changes the displayed ledger; previously stored entries remain in the database. Currency is a label used to scope records, not an exchange-rate or currency-conversion feature. Importing the same inbox under a different currency can create another set of records.

Settings are one global record rather than separate saved bank profiles. Accounts or SIMs using the same sender are not separated automatically. The app handles Android SMS; it does not read RCS or other applications' notifications.

## Install and Use

The project includes [Spense.apk](Spense.apk). At the documentation date, it is a debuggable build of `com.spense.app`, version `1.0.0` (`versionCode = 1`), for Android 8.0 / API 26 or later. It matches the existing `app/build/outputs/apk/debug/app-debug.apk` byte for byte. Its APK signature was verified; this does not establish that it was rebuilt from the current source during documentation.

To install on a connected Android device or a running emulator with Android platform tools available:

```sh
adb devices
adb install -r Spense.apk
adb shell am start -n com.spense.app/.MainActivity
```

On first use:

1. Grant the SMS permissions requested by the app. Grant notification permission on Android 13 or later if notifications are wanted.
2. Open bank setup and select or enter the bank's SMS sender. A sender identifier must match the messages the bank actually sends.
3. Set the currency and, if necessary, adjust parsing rules using the preview.
4. Save the bank configuration and import existing SMS messages.
5. Open entries that need attention, correct their type or amount, and add a reason.

Saving setup does not import history automatically. The import dialog offers the last 30 days, the last 90 days (default), or all time. The sender picker lists up to 150 recent normalized inbox senders. Matching is exact after normalization; it does not resolve contact names or infer country codes from a phone-number suffix.

The setup screen also includes advice for Redmi/HyperOS autostart and battery restrictions. Reopen Spense after force-stopping it; Android background restrictions can prevent SMS processing while an application is stopped.

## Understanding the Ledger

| Item | Meaning |
| --- | --- |
| Income / expense | A recognized transaction direction and amount. |
| Balance | An amount reported by the bank; it is not a new income or expense. |
| Review | A message whose transaction data needs confirmation or correction. |
| Reason | The user's explanation attached to an entry. |
| Ignore | Hides the stored entry from the normal ledger. It does not delete the SMS or database record. |

The displayed balance comes from the newest visible entry with a parsed balance. It is not calculated by adding and subtracting all transactions, and a message needing review can still supply that balance.

Monthly income and expense totals include recognized transactions even when a reason is missing. Search and list filters affect the visible entries without recalculating those monthly totals.

Transaction corrections require a positive amount and a nonblank reason. The editor expects dot-decimal amounts even when SMS parsing uses another decimal mode. Reasons can contain up to 1,000 characters. Dismissing the editor with Later does not save its draft.

There is no screen for restoring ignored entries. There is also no manual transaction creation, export, backup/restore, multi-account dashboard, or currency conversion in the current implementation.

## Parsing and Notifications

The parser has vocabulary and digit normalization for English, Persian, and Arabic examples. That does not imply support for every bank format or translated app screens. It separates balance candidates from transaction amounts and sends ambiguous messages to review rather than guessing. Recognized OTP and failed/declined transaction messages are skipped automatically.

In Auto number mode, `1,234` and `1.234` are deliberately ambiguous: either could mean a grouped integer or a decimal. Choose an explicit decimal mode for banks with that format. Custom keywords are comma-separated literal words or phrases. Custom amount/balance regular expressions must capture the whole amount in their first capturing group; the normal ambiguity checks still apply. Previewing a sample does not create a ledger entry.

Notifications are posted for newly inserted live entries that need attention. A recognized transaction can accept a reason through an inline reply; a review message opens the editor. Balance-only messages do not prompt. History imports and retry operations do not create a notification for each entry, and enabling notifications later does not repost the existing attention queue.

## Build Requirements

| Component | Project setting |
| --- | --- |
| Android application ID | `com.spense.app` |
| Minimum Android version | API 26 / Android 8.0 |
| Compile / target SDK | API 35 |
| Android build tools | `35.0.0` |
| Gradle | `8.9`, through the included wrapper |
| Android Gradle Plugin | `8.7.3` |
| Kotlin / Compose compiler plugin | `2.0.21` |
| Java / Kotlin bytecode target | Java 17 |
| UI | Jetpack Compose and Material 3 |

Use JDK 17 as the straightforward baseline for Android Gradle Plugin 8.7.3. The bytecode target does not pin the Gradle runtime to exactly JDK 17. A compatible JDK 21 can also run Gradle 8.9; do not assume the latest system JDK is supported by this wrapper.

Install the Android SDK and these packages through Android Studio's SDK Manager or `sdkmanager`:

```sh
sdkmanager "platform-tools" "platforms;android-35" "build-tools;35.0.0"
sdkmanager --licenses
```

Point the build at the SDK using `ANDROID_HOME`, or create a machine-local `local.properties` in the project root:

```properties
sdk.dir=/absolute/path/to/Android/Sdk
```

Use your actual SDK path. Configure `JAVA_HOME` or Android Studio's Gradle JDK to select a compatible JDK. The first build needs network access to download Gradle and Maven dependencies; the installed app does not need network access.

## Build and Test

Run commands from the directory containing this README:

```sh
./gradlew :app:assembleDebug
```

The resulting APK is `app/build/outputs/apk/debug/app-debug.apk`. Rebuilding does not automatically replace the copy named `Spense.apk` at the project root.

Run the JVM tests and Android lint checks:

```sh
./gradlew :app:testDebugUnitTest :app:lintDebug
```

Run the database instrumentation tests with a compatible device or emulator connected:

```sh
./gradlew :app:connectedDebugAndroidTest
```

On Windows, use `gradlew.bat` in place of `./gradlew`. Android Studio can also open the project root, sync Gradle, and run the `app` configuration.

The source contains parser and model unit tests plus on-device database tests. There are no Compose UI or screenshot tests. The project does not define a release signing configuration or product flavors.

## Source Map

```text
app/src/main/
  AndroidManifest.xml       Permissions, activity, and SMS receiver
  java/com/spense/app/
    SpenseApplication.kt     Application-owned repository
    MainActivity.kt         Android activity and system-bar setup
    data/                   Settings, SMS parsing, SQLite, and repository
    sms/                    Incoming SMS, notifications, and reason replies
    ui/                     Compose screens, editor, and theme
  res/                      Application icon, platform theme, backup rules
app/src/test/               JVM parser and model tests
app/src/androidTest/        Android database tests
gradle/wrapper/             Pinned Gradle distribution and wrapper
```

Useful implementation entry points:

| File | Responsibility |
| --- | --- |
| [SpenseApp.kt](app/src/main/java/com/spense/app/ui/SpenseApp.kt) | Screen selection, UI state, permission and action wiring. |
| [LedgerScreen.kt](app/src/main/java/com/spense/app/ui/LedgerScreen.kt) | Activity overview, totals, search, filters, and entry list. |
| [BankSetup.kt](app/src/main/java/com/spense/app/ui/BankSetup.kt) | Sender, currency, parsing configuration, preview, and help. |
| [EntryEditor.kt](app/src/main/java/com/spense/app/ui/EntryEditor.kt) | Entry corrections, reasons, and ignore action. |
| [BankRepository.kt](app/src/main/java/com/spense/app/data/BankRepository.kt) | Settings and ledger operations shared by the UI and SMS processing. |
| [SmsParser.kt](app/src/main/java/com/spense/app/data/SmsParser.kt) | Keyword/regex matching, number normalization, and classification. |
| [LedgerDatabase.kt](app/src/main/java/com/spense/app/data/LedgerDatabase.kt) | SQLite storage, entry identity, queries, and updates. |

Incoming and imported SMS messages pass through the parser before being stored. Duplicate detection allows live receipts and later inbox imports to match rather than producing another transaction. Reimporting an existing record preserves user edits and reasons; it is not a command to reparse every saved entry. The retry operation targets review entries and only writes back a successful classification out of review.

Duplicate matching uses provider IDs and a fingerprint of sender, currency, time, and message text, with a fallback for missing provider timestamps. It is not a guarantee against duplication after arbitrary changes to an SMS provider. Imports commit records individually, so an interrupted import can leave a partial result that can be imported again.

## Permissions and Data

| Permission | Purpose |
| --- | --- |
| `READ_SMS` | Read historical messages and identify senders for import/setup. |
| `RECEIVE_SMS` | Process new bank SMS broadcasts. |
| `POST_NOTIFICATIONS` | Deliver app notifications on Android 13 and later. |

The application does not declare the `INTERNET` permission. The reviewed source has no account login, server API, analytics, or cloud synchronization.

History import reads inbox rows within the selected time window and filters by sender in the app. Only matching, non-automatically-ignored messages are saved. It would be inaccurate to say the app reads only the chosen sender's rows from Android.

Ledger data is stored in the app-private SQLite database `spense.db`; settings are stored in SharedPreferences named `bank`. Stored content includes SMS text, parsed amounts, reasons, and bank configuration. There is no additional application-level encryption or app lock. Android's app isolation and the device's own security settings still apply.

Android backup and device-transfer rules exclude the app's data. Because Spense has no export/restore workflow, uninstalling it or clearing its app storage loses reasons, corrections, and settings. Reimporting SMS can recover messages that are still in the inbox, but cannot restore those user annotations.

## Troubleshooting

| Symptom | Check |
| --- | --- |
| No messages appear | Grant SMS permission, verify the sender identifier, save setup, and run an import. Confirm the selected currency matches the ledger you intend to view. |
| An amount or direction is wrong | Inspect the original SMS, use the setup preview, and correct the entry. A custom amount regex must capture the complete amount in its first capturing group. |
| Old entries do not change after changing rules | Import preserves existing records. The retry operation handles review entries rather than replacing all saved classifications and edits. |
| Incoming messages stop appearing | Reopen the app after a force stop and check Android/OEM autostart and battery settings. |
| An entry disappears after Ignore | It is hidden in storage; the current UI has no restore action. |
| A build fails with a new system Java version | Select a JDK compatible with Gradle 8.9, preferably JDK 17, and confirm the Android SDK path and API 35 packages. |

For maintenance, note that the database is schema version 1 with no implemented upgrade migration. A future schema change needs an explicit migration. UI save actions currently close their screen or sheet before asynchronous storage completes, without a dedicated save-progress or failure display.

## Verification and Screenshots

On 2026-12-07, documentation work verified the bundled APK's metadata and signature, confirmed that the bundled and existing debug APKs have the same SHA-256, and checked that cached Gradle 8.9 launches under JDK 21. A fresh build and test run were not performed as part of these documentation changes.

The app could not be launched in that session: no emulator/system image was installed, and the execution sandbox denied starting the ADB server. No screenshots were captured. See the [UI guide's screenshot section](docs/UI_DESIGN.md#screenshots) for the capture checklist and commands to use on a device or emulator.
# Spense
