---
name: foldnote-build
description: Build, verify and install this repository's native Android Foldnote app. Use for Kotlin or Compose changes, Gradle failures, APK preparation and device installation.
---

# Build and verify Foldnote

Read the root `AGENTS.md`, `app/build.gradle.kts` and relevant source before changing code. Determine the current version from Gradle. The project is native Android and uses the Gradle wrapper.

Use JDK 17 or 21 with SDK Platform 36 and Build Tools 35.0.0. Obtain machine paths from the environment or ignored `local.properties`. Use `--offline` when dependencies are already cached. If a dependency is missing, allow the normal dependency download within the session's network permissions.

On Windows run

```powershell
.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest :app:lintDebug --console=plain
```

On macOS or Linux run the same tasks with `./gradlew`.

The debug APK is `app/build/outputs/apk/debug/app-debug.apk`. Test results are under `app/build/test-results/testDebugUnitTest/` and lint reports under `app/build/reports/`. Tests using Robolectric do not establish carrier delivery or OEM clipboard behavior.

For an authorized installation, run `adb devices -l`, choose the intended device explicitly, and use `adb -s SERIAL install -r PATH_TO_APK`. Check installed version and launch the app. Preserve the signing identity when updating an existing install. If signatures differ, explain the mismatch before any uninstall or data removal.

For a versioned update, align `versionCode`, `versionName`, and the version shown in `SmsUi.kt`. Report the build outcome, installation outcome and any remaining device verification. Keep APKs, local properties, build caches and signing material out of the source commit.
