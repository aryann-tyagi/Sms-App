# Working on Foldnote

Foldnote is a native Kotlin Android application using Jetpack Compose and Material 3. The application ID is `dev.localsms`. Open the repository root in Android Studio.

## Project map

- `MainActivity.kt` owns the activity, role and permission flow, and inbox state.
- `SmsUi.kt` and `DesignSystem.kt` implement screens, animations and themes.
- `SmsRepository.kt` reads and writes Android's shared SMS provider.
- `SmsComponents.kt` handles incoming SMS, send results and role changes.
- `Notices.kt` builds private notifications and updates their branding.
- `PhoneDirectory.kt` resolves contact names and active SIMs.
- `AutoOtpCopy.kt`, `CopyActivity.kt`, and the autofill classes handle sensitive codes.

These Kotlin files are under `app/src/main/java/dev/localsms/`. Regression tests are under `app/src/test/java/dev/localsms/`.

## Product constraints

Keep messages and OTP processing local. The app has no Internet permission or telemetry. Build tooling may download dependencies.

Persist incoming SMS through the default SMS receiver before optional clipboard or notification work. Preserve the platform SMS role contract, permission checks and multipart send accounting.

Preserve sensitive clipboard marking, lock-screen notification privacy and confirmation before cross-app autofill. Automatic copying applies while the phone is awake and unlocked. Light theme is the default.

The current product supports SMS. RCS and MMS require separate product and integration work. The WAP receiver satisfies the SMS role contract and displays an unsupported-MMS warning.

## Agent skills

- Read [.agents/skills/foldnote-build/SKILL.md](.agents/skills/foldnote-build/SKILL.md) for build, verification and installation work.
- Read [.agents/skills/foldnote-sms-debug/SKILL.md](.agents/skills/foldnote-sms-debug/SKILL.md) when diagnosing missing messages, notifications, contacts or SIM selection.

## Verification

Use the checked-in Gradle wrapper. Run checks appropriate to the edited behavior and distinguish automated results from physical-phone validation. Preserve existing user changes. Keep signing keys, local SDK paths, device data and build output outside Git.
