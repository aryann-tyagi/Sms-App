# Verification — 26 November 2026

## Version 1.3.2

The debug build, Android lint and all 28 unit tests passed. Installed and launched version 1.3.2 on an iQOO Neo 9 Pro running Android 16. Notification tests cover branding updates, retained copy actions, private previews and suppression of repeated alerts. Visual confirmation of the updated phone notification remains pending.

During version 1.3.1 diagnosis, Android recorded an incoming SMS delivered to Foldnote, stored with Foldnote as its creator and displayed first in the inbox. The user confirmed that the separate missing test message was an RCS chat. Full carrier, cross-app autofill and OEM clipboard coverage remains incomplete. Earlier sections below record historical verification at the time of each release.

## Version 1.1.0

The debug build and Android lint passed. All 22 tests passed, including simulated OTP arrival, sensitive clipboard marking, disabled copying, screen-off and lock conditions, ordinary messages, and role loss. Installed and launched the regular app on iQOO Neo 9 Pro running Android 16. The phone reports Local SMS as its SMS role holder. Visual review used synthetic messages in light and dark mode. End-to-end copying of a live carrier OTP remains unverified on this phone.

## Version 1.0.1 follow-up

The user reported no chooser / app closing on iQOO Neo 9 Pro running Android 16. No phone was connected for diagnosis, so the exact OEM failure is unconfirmed.

Changes: use `RoleManager.isRoleHeld` on Android 10+, add Android's documented SMS package-visibility query, check an already-held role before requesting it, report a canceled request, handle chooser launch failures, add an independent **Open default app settings** route, and make the setup page scrollable. Package remains `dev.localsms`; version code increased to 2. The updated APK's signing certificate matches the original for installation as an update.

Final `assembleDebug`, `testDebugUnitTest`, and `lintDebug` passed. **15 tests passed, 0 failures, 0 errors.** Five new Robolectric tests use Android API 35 simulation to check role state independently of Telephony lookup, role availability versus ownership, permission gating, role removal, and resolution/export/permissions of the four role-required components. These do not simulate iQOO's Android 16 permission controller or prove that its chooser will open. Existing device-testing limitations below remain in effect. APK permission inspection still confirms no network permission.

Versioned deliverables are `LocalSMS-1.0.1-debug.apk` and `LocalSMS-1.0.1-source.zip` in the parent outputs directory; original 1.0 deliverables are retained.

## Original 1.0 verification

The final source was built using the installed Android SDK (Platform 36, Build Tools 35.0.0), JDK 21.0.4, and the project's Gradle 8.14 wrapper. Java/Kotlin bytecode targets Java 17.

| Check | Result |
| --- | --- |
| `:app:assembleDebug` | Passed; installable debug APK produced |
| `:app:testDebugUnitTest` | Passed; 10 tests, 0 failures, 0 errors |
| `:app:lintDebug` | Passed; 0 errors, 23 nonblocking warnings |
| APK signature | Verified with Android SDK `apksigner`, v2 signature, one debug signer |
| Packaged permissions | No INTERNET or ACCESS_NETWORK_STATE; SMS, notification, and AndroidX internal signature permission only |
| Merged manifest privacy checks | Passed: backup disabled; copy/consent activities and send callback not exported |
| Downloadable emoji initializer | Removed from merged manifest; device fonts used |
| Gradle wrapper | JAR SHA-256 matched official Gradle 8.14 checksum; distribution checksum pinned |

The remaining lint warnings are dependency update suggestions (7), the intentional telephony hardware requirement (1), and optional Kotlin extension style suggestions (15). No lint error baseline or global error suppression was used. Synchronous send-receipt preference writes are narrowly annotated because they run off the main thread and must complete before releasing a broadcast.

Tests cover OTP patterns/leading zeroes, rejection of unrelated numbers, category precedence, recipient validation, five-minute freshness boundaries, multipart completion, duplicate/out-of-order callbacks, failure handling, and invalid part indexes.

No emulator system image was installed in the available SDK. No physical phone was used, installed onto, or altered. Therefore the app has **not** been exercised through a live role chooser, real carrier SMS, OEM notifications/lock screen, clipboard, or cross-app autofill session. UI rendering and accessibility were not device-tested. These checks remain listed in `TESTING.md` and must be completed on the intended devices before daily use or distribution.

The source ZIP excludes local SDK paths, build caches, generated build output, and signing keys. The separately delivered APK is a debug build, not a production-signed release. `../SHA256SUMS.txt` contains hashes for the delivered source ZIP and APK.
