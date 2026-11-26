# Foldnote

A native Kotlin / Jetpack Compose / Material 3 SMS app for Android 8.0+ (API 26+). No account, internet permission, analytics, ads, remote API, or telemetry. This is an SMS-only implementation; read the limitations before making it your default messaging app.

## Version 1.3.2

Notification cards use Foldnote's full-colour logo. Existing cards receive the updated branding when the app opens. The status bar uses a monochrome Foldnote icon.

Project-specific agent guidance is in [AGENTS.md](AGENTS.md). Reusable build and SMS troubleshooting skills are included under `.agents/skills/`.

## Receiving SMS

Foldnote checks Android’s SMS store when you return to the app and updates the open inbox or conversation when it saves an incoming SMS. Tap **Refresh** beside **Conversations** to check again. The time below the button confirms when the read finished. Your search and filters stay selected. Clear the search and select **All** to see every conversation.

If delivery stops on an iQOO phone, open **App info → Battery usage** for Foldnote and allow it to run in the background. Some versions put this under **Settings → Battery → Background power control**. Open Foldnote once after a force stop. Refresh can display messages already saved on the phone. Only the carrier or sender can resend a missing SMS.

The inbox includes unread filters, animated navigation and a recent-code card. The code card stacks the copy button below the code on narrow screens or at larger font sizes. The inbox and conversations support light and dark themes.

Automatically copy OTPs is enabled in this build. A newly received SMS with a detected code can replace the clipboard while the screen is awake and unlocked and Local SMS has default SMS access. The app marks the clip sensitive. Use Settings → Automatically copy OTPs to turn this off. If a code arrives while locked, unlock and tap Copy OTP in its notification. Device clipboard policies can affect background writes.

## Open and build

1. Open this directory in Android Studio with support for Android Gradle Plugin 8.12.1.
2. Select JDK 17 or 21 for Gradle. Install Android SDK Platform 36 and Build Tools 35.0.0 through SDK Manager.
3. Let Studio create `local.properties`, or set `sdk.dir` to your Android SDK location. The delivered source archive excludes machine-specific configuration.
4. Sync and run the `app` configuration on a phone with SMS support or a telephony-capable emulator.

Windows PowerShell:

```powershell
$env:JAVA_HOME = 'C:\path\to\jdk-17'
.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest :app:lintDebug
```

macOS / Linux:

```sh
chmod +x gradlew
export JAVA_HOME=/path/to/jdk-17
./gradlew :app:assembleDebug :app:testDebugUnitTest :app:lintDebug
```

The debug APK is `app/build/outputs/apk/debug/app-debug.apk`. Install through Android Studio or `adb install -r <path-to-apk>`. A debug build is for local testing. For distribution, create your own release signing key in Studio; no signing keys or credentials are included.

Dependencies are pinned: Gradle 8.14, AGP 8.12.1, Kotlin 2.2.10, Compose BOM 2025.08.01, Material 3, AndroidX Core 1.16.0, Activity 1.10.1, Lifecycle 2.9.2, Coroutines 1.10.2. The Gradle distribution checksum is pinned. The official Gradle 8.14 wrapper JAR SHA-256 is `7d3a4ac4de1c32b59bc6a4eb8ecb8e612ccd0cf1ae1e99f66902da64df296172`.

Build tooling downloads dependencies; the installed app itself has no network permission or telemetry. The optional AndroidX downloadable emoji font initializer is disabled; text uses device fonts. Sending and receiving SMS still uses the carrier network and may incur SMS charges.

## Phone setup

### Updating / chooser does not open

Install an APK with the same package and signing certificate using `adb install -r`. Open Foldnote and use **Open default app settings** if the role chooser does not appear.

On iQOO Neo 9 Pro / Android 16, use **Open default app settings → SMS app → Foldnote**, or search for **Default apps** in the phone's Settings. Return to Foldnote afterward and grant SMS permissions if requested. If the app is absent or Android shows a restriction, record the exact on-screen message.

Android's role request may return canceled without showing a chooser when the role is unavailable or the app is ineligible. See [Android's role documentation](https://android.googlesource.com/platform/packages/modules/Permission/+/refs/heads/main/PermissionController/src/com/android/permissioncontroller/role/Role.md). The older lookup also needs [SMS package visibility on Android 11+](https://developer.android.com/reference/android/provider/Telephony.Sms#getDefaultSmsPackage(android.content.Context)). Neither observation alone proves the cause on a particular OEM build.

### First installation

1. Open Foldnote and choose **Make Foldnote your default**. Read the SMS-only warning, then confirm in Android's system chooser.
2. If asked, allow SMS permissions. The app requests them only after it holds the default role. A denied role or permission leaves the setup screen usable. If repeatedly denied, use **Open app settings**.
3. In Foldnote **Settings → Notifications**, allow notifications. Check the notification channel if messages arrive without alerts.
4. Allow Phone permission to choose an active SIM in the composer, or select a default SMS SIM in Android's settings. Allow Contacts permission to show saved contact names.
5. Existing SMS conversations appear from the shared system SMS provider. No import, duplication, server sync, or separate message database is used.

Default SMS is required to persist incoming messages and maintain outgoing status. The manifest implements the SMS delivery receiver, WAP push receiver, `SENDTO` activity, and permission-protected quick-response service required for the role. Only the system chooser can grant the role. Device policy, installer permission allowlisting, Android version, and OEM behavior may still prevent access. The app does not attempt to bypass these restrictions.

## Features

- Inbox conversations with unread counts, latest-message search, conversation history, and read marking.
- New messages and replies to a single number or short code, using the default SMS SIM.
- Multipart SMS assembly on receive; multipart send with distinct per-part callbacks and persistent progress metadata. Duplicate/out-of-order success callbacks cannot mark a partially completed message sent.
- Outgoing states: awaiting result, sent to carrier, or failed / possibly partially sent. No delivery receipt claim is made.
- `sms:` / `smsto:` links prefill a composer. They never automatically send. System-protected respond-via-message requests support the phone app's quick SMS response.
- Notification actions for **Copy SMS** and, when detected, **Copy OTP**. They reference a stored message ID rather than embedding its body in an intent.
- Optional local conversation categories: Personal, Codes, Transactions, Offers. The latest message determines a conversation's category. Search covers sender and latest body, not all historical messages.
- Light/dark Material 3 UI with system font scaling and scrollable conversation/settings content.

## Privacy and clipboard behavior

- Notification previews are off by default. Notifications use `VISIBILITY_SECRET`; the channel requests hidden lock-screen content. Android/OEM user settings still govern notification presentation.
- Copy actions launch a private activity, require an unlocked device, and wait for foreground focus before copying. Android 12+ actions additionally request system authentication. On older versions the activity remains behind the lock screen until the user unlocks.
- All copied text is marked `ClipDescription.EXTRA_IS_SENSITIVE`, including full messages. Supported Android versions hide the clipboard content preview. This flag is not encryption, a clipboard access-control mechanism, or a guaranteed clipboard erase timer. Destination apps receive text when the user pastes. Keyboards and OEM clipboard histories may retain copies.
- App and consent windows use `FLAG_SECURE` to block normal screenshots and recent-task previews. This is intentional; a screenshot of the app may be blank.
- App cloud backup and device transfer are disabled. SMS belongs to Android's shared provider, whose backup policy is controlled by the OS and other authorized apps. Disable system SMS backup separately if required. Other authorized SMS apps can access the provider.
- No message bodies, OTPs, recipient numbers, or UI contents are logged. Preferences contain feature switches and temporary outgoing-part identifiers, not a second copy of SMS text. Autofill handles exist only in process memory.
- Removing the default SMS role clears this app's notifications and pending autofill handles. Read/send/copy/autofill entry points recheck role and permission access.
- Messages are not end-to-end encrypted by this app. Storage protection comes from Android's system SMS provider and device security. No biometric app vault is implemented.

## Optional official Android autofill

Open **Settings → Set up autofill**, read the disclosure, then explicitly select **Local SMS OTP** in Android's provider settings. This can replace the user's password-manager autofill service. **Disable** turns off the in-app feature and deselects this service; choose your previous provider again in Android Settings if needed.

The service only matches a focused native text field exposing `smsOTPCode` or `oneTimeCode` autofill hints. It excludes web-domain trees and does not infer code fields from numeric keyboards, password fields, labels, or page contents. A compatible app may need to request autofill again after an SMS arrives.

The suggestion opens a protected confirmation activity showing the destination application/package and up to eight detected codes received in the past five minutes. The user selects a sender and confirms the code. The original message is re-read and its age/access checked before returning a dataset through Android's Autofill Framework. Request handles expire after 60 seconds; process death cancels them safely. No values are saved from other apps.

**Limits:** This cannot fill every app or website, bypass app restrictions, simulate typing, or fill all split-digit OTP widgets. No Accessibility Service, notification listener, overlay, clipboard watcher, or cross-app injection is used. The destination app decides whether to expose compatible fields. SMS Retriever / SMS User Consent are APIs for the receiving app's own integration, not universal cross-app filling. An OTP sender cannot be reliably bound to a destination package, so confirmation is required every time. Sender names can be spoofed; approve only codes you requested.

Detection is a conservative English-keyword heuristic for 4–8 digit numeric codes near OTP/verification/security/passcode wording. Leading zeroes are preserved. Alphanumeric codes, other languages, and unusual formatting may be missed; false positives remain possible. Copy the full SMS when detection fails. The five-minute window is an app freshness rule, not proof that a server still accepts the code.

## Important scope limits

- **MMS and RCS are not implemented.** No images, attachments, MMS group threads, MMS storage/download, or RCS transport. The role-required WAP receiver alerts about unsupported incoming MMS; it cannot recover that MMS. Switch to an MMS-capable default app and ask the sender to resend. The onboarding warning is deliberate; do not use this as your primary app if you need these features.
- Allow Contacts access to see saved names. Allow Phone access to select an active SIM in the composer. Leaving a composer discards its in-memory draft. Existing SMS remains in the provider when this app is uninstalled.
- A missing carrier callback can leave a message awaiting result after reboot. The app does not automatically retry, because retrying can send duplicates. A multipart failure may still have sent some parts.
- Inbox summaries scan the SMS provider off the main thread and retain one summary per thread. Conversations initially show the latest 100 messages. Tap **Load older messages** for earlier history.
- Runtime behavior needs validation on the intended device/carrier. Android 15+ sensitive-content protections and OEM policy can affect OTP visibility. No privileged permission is assumed or forcibly granted.
- This project is not a claim of Play Store eligibility or a production security audit. Review applicable distribution requirements and complete device tests before wider release.

## Source map

- `MainActivity.kt`: Compose UI, role/setup, permission and settings flow, content observer, inbox model.
- `SmsRepository.kt`: shared-provider reads/writes, single-SIM sending, multipart status persistence.
- `SmsComponents.kt`: SMS receive, send callback, role change, WAP warning, quick response service.
- `Notices.kt`, `CopyActivity.kt`: private notifications and sensitive clipboard handling.
- `OtpAutofillService.kt`, `OtpConsentActivity.kt`: official opt-in autofill and per-fill consent.
- `MessageRules.kt`, `SendProgress.kt`: testable detection, categorization, validation, and multipart accounting.
- `app/src/test`: JVM regression tests. See `TESTING.md` for device checks and `VERIFICATION.md` for actual results.

## Platform references

- [Default SMS app contract and provider behavior](https://developer.android.com/reference/android/provider/Telephony)
- [Building an Android autofill service](https://developer.android.com/identity/autofill/autofill-services)
- [Sensitive clipboard flags](https://developer.android.com/develop/ui/views/touch-and-input/copy-paste)
- [Notification action authentication](https://developer.android.com/reference/android/app/Notification.Action.Builder#setAuthenticationRequired(boolean))
