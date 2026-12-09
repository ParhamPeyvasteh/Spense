# Spense UI Design and Implementation

This is a handoff for the UI implemented in the source inspected on 2026-12-07. It accompanies the [project README](../README.md).

No earlier assistant conversation, design specification, or Git history was available for this app. Consequently, this document records what the existing implementation actually uses. Interpretations of design intent are explicitly labeled; they are not a claim about what the previous AI discussed or approved. Runtime appearance has not been verified in this session; see [Screenshots](#screenshots).

## Design Direction

The implemented visual language combines a warm paper background, deep green primary surfaces, muted green and peach supporting surfaces, serif headlines and amounts, and rounded Material 3 controls. The home screen leads with a bank-reported balance and a request to explain transactions, followed by the activity list.

| Existing choice | Evidence in the implementation | Interpretation of intent |
| --- | --- | --- |
| Warm, restrained palette | Fixed `Paper`, `Forest`, `Lime`, `Peach`, and `Rust` colors in `Theme.kt`. | A quieter money journal rather than a dense analytical dashboard. |
| Serif display text with default Material body text | Screen headlines, balances, and section titles use `FontFamily.Serif`; forms and body text use Material typography. | Give the overview a distinct identity while keeping forms familiar. |
| Reasons are a primary task | Attention banner, "To explain" filter, reason suggestions, and notification replies. | Make personal context part of recording a transaction. |
| Raw SMS remains visible | The editor always includes an original-message surface; setup offers a non-saving preview. | Let the user check the source before trusting or correcting a parse. |
| Advanced rules are initially collapsed | "Customize bank format" reveals keywords, decimal mode, and regex fields. | Keep ordinary onboarding short while retaining bank-specific controls. |
| Privacy is repeated in the UI | Setup's privacy card, "ON YOUR PHONE" badge, and ledger footer. | Explain why SMS access is requested and that processing stays local. |

These interpretations describe the relationship between the code and the experience. They are not additional product requirements.

## Implementation Map

All source links below are relative to the project root via this document's `docs/` directory.

| Source | UI responsibility |
| --- | --- |
| [Theme.kt](../app/src/main/java/com/spense/app/ui/Theme.kt) | Named colors, Material 3 light color scheme, default typography. |
| [SpenseApp.kt](../app/src/main/java/com/spense/app/ui/SpenseApp.kt) | Scaffold, bottom navigation, permission handling, loading, snackbars, editor selection, import dialog. |
| [LedgerScreen.kt](../app/src/main/java/com/spense/app/ui/LedgerScreen.kt) | Activity screen, reusable brand, monthly totals, rows, notices, formatting. |
| [BankSetup.kt](../app/src/main/java/com/spense/app/ui/BankSetup.kt) | Setup form, parser preview, advanced rules, permission rows, sender sheet. |
| [EntryEditor.kt](../app/src/main/java/com/spense/app/ui/EntryEditor.kt) | Reason entry, transaction corrections, original SMS, validation. |
| [MainActivity.kt](../app/src/main/java/com/spense/app/MainActivity.kt) | Edge-to-edge system bars and notification-to-entry routing. |

The app uses Kotlin, Jetpack Compose, and Material 3. There is no XML screen layout, custom navigation framework, chart library, bundled font family, or separate design-token package. Some visual values are named colors; many dimensions and type sizes remain inline at their use sites.

## Navigation

There are two main destinations, selected through Compose state rather than a navigation graph:

```mermaid
flowchart TD
    Launch[Launch / loading] --> Configured{Bank configured?}
    Configured -->|No| Setup[Bank setup]
    Configured -->|Yes| Activity[Activity ledger]
    Setup -->|Connect bank / save settings| Activity
    Activity -->|Bank setup tab| Setup
    Setup -->|Activity tab after configuration| Activity
    Setup -->|Choose from SMS inbox| Senders[Sender bottom sheet]
    Senders -->|Choose sender| Setup
    Activity -->|Tap entry| Editor[Entry editor bottom sheet]
    Notification[Transaction notification] --> Editor
    Activity -->|Import SMS| Import[Import dialog]
    Setup -->|Import SMS history| Import
```

Before a bank is configured, setup is mandatory and the bottom navigation is hidden. After configuration, the bottom bar shows **Activity** and **Bank setup**, using standard Home and Settings icons. Its background is Paper and tonal elevation is `0.dp`.

The editor and sender picker are modal bottom sheets; history import is an `AlertDialog`. The app does not implement a screen back stack or custom top-level `BackHandler`. The tab controls are the explicit way to switch main destinations. Material sheets and dialogs provide their own dismissal behavior.

## Screens and Overlays

### Bank Setup

The setup page is a vertically scrolling form with 22 dp padding, 22 dp between main sections, and a centered maximum width of 680 dp.

The page starts with the brand and one of two headlines: "A little clarity. Every transaction." before configuration, or "Your bank, your rules." when editing settings. A Lime privacy card explains SMS permission, local processing, the absence of bank login/cloud upload, and the exclusion of RCS and app notifications.

The three numbered sections are:

1. **Connect your bank sender.** Sender field, inbox picker, and currency label. Sender input is limited to 80 characters and currency to 8. Help distinguishes the actual sender identifier from a saved contact or account number. Returning users are told that switching sender/currency preserves their previous log.
2. **Make room for the reason.** SMS and notification permission descriptions, permission buttons, and a link to Android app settings. Granted rows show a check icon with the description "Allowed".
3. **Check your bank's format.** Optional sample SMS, parsed-result card, and expandable format settings. Previewing never inserts a ledger row. The preview uses Peach for review and Lime for other parser outcomes, and displays any detected amount, balance, or issue.

Advanced controls include income/expense keyword fields, horizontally scrolling chips for `Auto`, `1,234.56`, and `1.234,56`, and optional transaction/balance regex fields. Regex placeholders use monospace text. `AnimatedVisibility` controls this section; no custom page transition is implemented.

The full-width primary action is "Connect bank" initially and "Save bank settings" afterward. It rejects a blank/invalid sender, a blank currency, or invalid parser rules, displaying inline error text. On save, currency is uppercased. A returning-user card exposes "Import SMS history" and "Retry messages in review", with a reminder to save changes first. Those operations use saved settings, not the current unsaved form draft.

The page ends with Redmi/HyperOS autostart, battery, force-stop, and missed-SMS guidance.

### Sender Picker

The Paper-colored bottom sheet contains a serif heading, a note that contact permission is not needed, and a sender search field. It asynchronously loads recent normalized inbox senders, showing a spinner while loading. The list has a maximum height of 400 dp.

Selecting a sender fills the setup field and dismisses the sheet. An empty inbox and an inbox-read failure have explanatory text and leave manual entry available. Filtering a populated list down to zero matches does not have a separate no-results message.

### Activity Ledger

The Activity page is a `LazyColumn` centered within a maximum width of 760 dp. Its content order is:

1. Lowercase Spense brand and "ON YOUR PHONE" badge.
2. "Your money, with context." headline and selected sender/currency.
3. Conditional SMS-access and notification-permission notices.
4. Conditional import progress text and a linear progress indicator.
5. Forest "LAST REPORTED BALANCE" card, with amount, currency, and source timestamp.
6. Current-month heading and side-by-side "Money in" / "Money out" cards.
7. Conditional attention banner with the number of entries needing details.
8. Activity heading and "Import SMS" action.
9. Horizontally scrolling filters: All, To explain, Income, Expenses.
10. Search field when at least one entry exists.
11. Empty-state surface or date-grouped entry rows.
12. Local-privacy footer.

The balance is taken from the newest visible stored entry with a balance, even if that entry needs review. It is not calculated from the monthly totals. "Not reported" and explanatory copy appear when no balance is available.

Monthly totals use recognized income/expense entries in the current month, based on receipt time and the device timezone. Missing reasons do not exclude a transaction. Changing the search or filter does not change those totals. Tapping the attention banner selects "To explain" and clears the current search.

Search matches reason text, original message text, and the stored transaction amount string. Rows are grouped under TODAY, YESTERDAY, or a formatted date. A row shows a kind symbol, reason or fallback title, attention text or receipt time, amount/balance, and an "ADD DETAILS" label when needed. The whole row opens the editor.

Empty ledgers say "A fresh start for your finances." and offer an import action. An empty filtered result says "Nothing here. A little breathing room." and suggests changing the filter or search. Search is not shown for a completely empty ledger.

### Entry Editor

The Paper bottom sheet skips partial expansion. Its contents scroll and apply keyboard padding. It uses 24 dp horizontal padding and 16 dp vertical spacing.

The heading is "What was this for?", "Let's get this right.", or "A balance checkpoint.", according to the original entry kind. Sender, time, and an existing transaction amount appear beneath it. A stored parser issue appears in a Peach surface.

Income/expense drafts show a reason field and suggestion chips. Income suggestions are Salary, Gift, Refund, and Freelance; expense suggestions are Groceries, Food, Transport, and Bills. These are shortcuts that fill free text, not a persisted category system.

"Correct amount or transaction type" reveals type chips for Income, Expense, Balance, and Ignore, plus relevant amount/balance inputs. This section starts open for review entries and closed for other entries. The editor always shows the original SMS below the form.

Save validation requires a resolved kind, a positive transaction amount, a nonblank reason for income/expense, and a valid balance for balance-only entries. Optional transaction balances may be negative. Editor numbers use fixed dot-decimal parsing independently of the bank's SMS number format. A source comment explicitly states that this lets existing parsed values round-trip across locales.

The primary action is "Save details" or "Ignore this message". "Later" dismisses the draft without saving. Ignore hides the row and excludes it from totals; it does not delete the original SMS, and there is no restore control elsewhere in the app.

The heading and prominent amount describe the original entry, while the form contains the mutable draft. Changing the draft's type/amount does not update that original summary before saving. A balance-only entry initially has no prominent balance amount outside the raw SMS until its details are expanded.

### Import Dialog

"Bring in your bank history" explains that only the configured sender's messages will be saved and existing reasons will be kept. Chips offer 30 days, 90 days (default), and All time. Actions are "Import SMS" and "Cancel".

Confirming closes the dialog. With SMS permission, import starts; otherwise a snackbar asks the user to allow access in Bank setup. Import buttons are disabled while an import is active. Imported transactions can need reasons, but do not generate individual notifications.

## Colors

These are exact sRGB values from `Theme.kt`, without the opaque alpha prefix:

| Token / role | Hex | Current use |
| --- | --- | --- |
| Paper | `#F7F6F0` | App, navigation, and sheet background. |
| Forest | `#244E46` | Primary actions, brand, balance card, income foreground. |
| Ink | `#24342D` | Main text. |
| Muted | `#6E776E` | Supporting text and neutral entry text. |
| Lime | `#D8E4BC` | Income surfaces, step circles, privacy card, primary container. |
| Peach | `#F3E0D5` | Expense surfaces, review/warning surfaces, secondary container. |
| Rust | `#A3513C` | Expense text and attention cues. |
| Line | `#E1E4D9` | Outline variant and neutral entry tile. |
| Surface variant | `#EEEEE6` | Material surface-variant role. |
| Outline | `#B1BBAA` | Material outline role. |
| Error | `#AB382E` | Validation messages. |
| White | `#FFFFFF` | Text on primary surfaces and translucent supporting surfaces. |

Additional inline surfaces include attention background `#EEEFE5`, balance supporting text `#DBE4DB`, white at 65% for empty/import surfaces, and white at 70% for the original-message panel. Permission notices use Peach at 70%. The balance divider uses white at 16%.

The theme always uses `lightColorScheme`. There is no dark-mode branch or dynamic wallpaper color selection. Changing the device to dark mode does not select a different Spense color scheme. Unspecified Material color roles retain Material defaults.

`MainActivity` enables edge-to-edge drawing with transparent status/navigation bars and `SystemBarStyle.light`. The Compose scaffold supplies its content insets; the entry sheet additionally applies keyboard padding. There is no separate dark system-bar treatment.

## Typography and Geometry

`Typography()` supplies default Material 3 styles. Display text explicitly selects the platform serif family; there are no bundled custom font files. Important overrides are:

| Element | Implemented size / treatment |
| --- | --- |
| Brand tile / wordmark | Serif `s` at 26 sp; bold wordmark at 23 sp with -0.6 sp tracking. |
| Setup headline | Serif 35 sp, 38 sp line height, medium weight. |
| Activity headline | Serif 34 sp, 37 sp line height, medium weight. |
| Reported balance | Serif 35 sp when present, 28 sp for "Not reported". |
| Activity section / monthly totals | Serif 23 sp. |
| Editor heading / original transaction amount | Serif 29 sp / 30 sp. |
| Sender sheet heading | Serif 26 sp. |
| Small section labels | Usually 9-10 sp, bold and letter-spaced. |
| Entry amount | 15 sp, semibold. |

| Geometry | Value |
| --- | --- |
| Activity content padding | 22 dp horizontally, 24 dp top/bottom; 18 dp item gaps. |
| Setup content padding / major gap | 22 dp / 22 dp. |
| Editor / sender-sheet side padding | 24 dp. |
| Balance card | 26 dp corner radius, 23 dp internal padding. |
| Monthly total / privacy / empty card corners | 20 dp. |
| Attention / permission / import card corners | 18 dp. |
| Standard form corners | 14 dp; search and reason fields use 16 dp. |
| Entry kind tile | 45 dp square with 15 dp corners. |
| Brand tile | 31 dp square with 9 dp corners. |
| Buttons and small badges | `CircleShape`, producing pill-shaped controls. |

These values are a record of the implementation, not a centralized spacing scale. Preserve the existing relationships when editing nearby components rather than assuming every measurement is a reusable token.

Amounts use locale-aware `NumberFormat`; dates use the device locale/timezone. Display precision is capped at up to eight fractional digits, while storage uses decimal values. Editor input deliberately uses dot decimals. Labels and prose remain hard-coded English.

## State, Accessibility, and Known Gaps

- Repository state is collected with lifecycle awareness. A centered spinner appears during initial loading; imports have separate inline progress; repository notices use a snackbar.
- Permission state and repository content refresh on activity resume, including after returning from Android settings. The UI offers a route to app settings if permission needs to be changed there.
- `rememberSaveable` is used for tab/editor IDs and several draft/filter values. There is no navigation back stack with independent saved destination states or durable saved-filter preference.
- Setup and editor save callbacks close their destination/sheet before asynchronous repository writes complete. They do not show save progress or a dedicated save-failure state.
- Material components provide baseline semantics and input behavior. Form fields are labeled; permission check icons have an "Allowed" description. Several decorative icons intentionally have null descriptions next to text labels.
- Color is supplemented by text and symbols: income `+`, expense `-`, balance `=`, review `?`, and attention labels. Custom heading semantics, explicit error announcements, and a TalkBack test suite are not implemented.
- There are small metadata labels at 8-10 sp and single-line/ellipsized titles and amounts. Contrast, large font scales, long translations, keyboard behavior, TalkBack order, and small-screen clipping have not been runtime-tested in this documentation session.
- Layouts scroll, chip rows scroll horizontally, and the main pages have centered maximum widths. There are no tablet-specific navigation or multi-pane breakpoints.
- The manifest enables Android RTL support, but there are no translated string resources or explicit RTL-specific layouts. RTL rendering has not been verified here. Multilingual SMS parsing is separate from interface localization.
- Existing tests exercise parsing/models/database behavior; there are no Compose interaction or screenshot regression tests.
- There are no chart, budget, manual-add, export, saved category-management, or ignored-entry restore screens in the inspected UI. They should not appear in handoff screenshots or descriptions as existing features.

## Screenshots

### Capture Status

No screenshots were captured on 2026-12-07. Cached SDK 35 build/platform tools were available, but no emulator executable or system image was installed. There was no usable existing ADB server, and the execution sandbox denied starting a tracked ADB server. The app was not launched, so the descriptions above are verified from source rather than an observed rendering.

The bundled APK's metadata/signature were checked separately; that is not a runtime or visual test. No mockup or generated image is presented as an application screenshot.

### Capture Procedure

Use a fresh phone emulator with telephony/SMS support, preferably API 35, or a dedicated Android test device. Keep fixture data synthetic. Record the Android version, screen resolution/density, font scale, APK hash, and any relevant permission state alongside future captures. Emulator SMS injection below is available only on an Android Emulator, not on a physical phone.

The following are POSIX-shell instructions from the project root. Replace `emulator-5554` with the actual serial from `adb devices`; launch the emulator through Android Studio or your local SDK first.

```sh
adb devices
adb -s emulator-5554 install -r Spense.apk
adb -s emulator-5554 shell am start -n com.spense.app/.MainActivity
mkdir -p docs/screenshots
```

Capture the unconfigured setup page before saving a bank. Then grant SMS permission, configure sender `5551234` and currency `USD`, and save. Keep the default parser vocabulary for the examples below and verify them with the setup preview if rules have been changed.

```sh
adb -s emulator-5554 emu sms send 5551234 "USD 100.00 credited. Balance USD 1100.00."
adb -s emulator-5554 emu sms send 5551234 "USD 24.50 debited. Balance USD 1075.50."
adb -s emulator-5554 emu sms send 5551234 "Payment pending USD 9.99."
adb -s emulator-5554 emu sms send 5551234 "Available balance USD 1075.50."
```

These commands are a proposed synthetic capture fixture, not commands executed during this documentation session. Check the resulting classification in the app before using a capture as evidence. Add "Groceries" to the expense and leave the income/review entry awaiting attention to show both completed and incomplete states.

Navigate to each desired state and capture the actual device framebuffer:

```sh
adb -s emulator-5554 exec-out screencap -p > docs/screenshots/01-bank-setup.png
```

Change the output name to match the state being captured. The names below are planned capture outputs, not existing files:

| Planned filename | State to capture |
| --- | --- |
| `01-bank-setup.png` | Initial setup headline, privacy card, and sender input. |
| `02-format-preview.png` | Advanced settings open with a recognized synthetic sample. |
| `03-format-review.png` | Preview showing an ambiguous/review result and explanation. |
| `04-sender-picker.png` | Sender sheet populated with the synthetic sender. |
| `05-empty-activity.png` | Configured ledger before synthetic SMS are injected. |
| `06-activity.png` | Reported balance, monthly totals, and attention banner. |
| `07-activity-list.png` | Mixed date-grouped activity, reason text, and kind symbols. |
| `08-to-explain.png` | Attention filter and pending entries. |
| `09-entry-reason.png` | Transaction editor with original SMS and reason suggestions. |
| `10-review-editor.png` | Review editor with type and amount controls expanded. |
| `11-import-dialog.png` | History window choices and preservation explanation. |
| `12-permission-state.png` | SMS or notification permission notice on the test emulator. |

Capture scrolling screens in multiple viewport images as needed; a single screenshot will not include the entire setup page or ledger. Close the keyboard for layout captures, and optionally capture a separate keyboard-open editor state. Add a notification/inline-reply capture if notification permission is enabled. Once real images exist, link them here and record which APK/device produced them.
