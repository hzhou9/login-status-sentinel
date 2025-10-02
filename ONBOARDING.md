# Login Status Sentinel — Developer Onboarding

This document captures the current project state so another engineer can pick up where we left off.

## Project Snapshot (2025-10-02)
- **Repository**: `notification_client`
- **Android app**: `Login Status Sentinel`
- **Primary goal**: Poll `https://wc.policyagentai.com/login-status` every 60s in the background, raise an audible/vibrating alert when the `state` is `logged_out`, and silence only when the user acknowledges the alert in-app.

### Current Status
- ✅ Android app code complete (foreground service, alert UI, manual controls, settings storage).
- ✅ Gradle wrapper set up (`gradlew`).
- ✅ Local JDK 17 bundled (`jdk-17.0.11+9/`).
- ✅ Android SDK installed under `android-sdk/` with platform 34, build-tools 34.0.0, platform-tools, emulator & system image (arm64).
- ✅ Debug build passes (`./gradlew assembleDebug` or `./build_debug.sh`).
- ✅ Release build task exists (`./build.sh`) but outputs an **unsigned** APK.
- ⚠️ Emulator/ADB cannot run inside the current sandbox (permission restrictions). Use a local workstation to exercise the app.

### Key Paths & Commands
- **Debug APK**: `app/build/outputs/apk/debug/app-debug.apk`
- **Unsigned release APK**: `app/build/outputs/apk/release/app-release-unsigned.apk`
- **Debug build script**: `./build_debug.sh`
- **Release build script**: `./build.sh`
- **Local SDK root**: `${repo}/android-sdk`
- **AVD home**: `${repo}/android-avd-home`
- **Gradle user home**: `${repo}/.gradle-home`

Environment variables used in scripts:
```bash
export JAVA_HOME="${PWD}/jdk-17.0.11+9/Contents/Home"
export GRADLE_USER_HOME="${PWD}/.gradle-home"
export ANDROID_SDK_ROOT="${PWD}/android-sdk"    # for CLI usage
export ANDROID_SDK_HOME="${PWD}/android-avd-home" # for emulator/AVD configs
```

### Signing & Distribution
- Debug builds are already signed with the default debug keystore.
- To distribute a release build, create a keystore and update `app/build.gradle.kts` with a `signingConfig` for `release`. Alternatively, sign `app-release-unsigned.apk` manually using `apksigner` from the Android build-tools.

### Emulator Guidance
- AVD `SentinelAPI34` exists but cannot run in this restricted environment (Crashpad permission error).
- On a local machine with virtualization enabled, launch via:
  ```bash
  export ANDROID_SDK_ROOT="$(pwd)/android-sdk"
  export ANDROID_SDK_HOME="$(pwd)/android-avd-home"
  "$ANDROID_SDK_ROOT/emulator/emulator" -avd SentinelAPI34
  ```
- Use `adb install app/build/outputs/apk/debug/app-debug.apk` and `adb logcat` for runtime logs. Ensure `adb start-server` runs without permission issues.

### Outstanding Checks
1. Verify alert audio/vibration behavior on an actual device or emulator.
2. Confirm background polling survives Doze/standby; adjust foreground notification if required by OEM policies.
3. Add instrumentation or unit tests if we need coverage for the polling/state management logic.
4. Decide on persistence for alert/event history if long-term logging is desired.

### Helpful References
- `requirements.md` — official product requirements.
- `AGENTS.md` — contributor guidelines for this repo.
- `README.md` — build/test quickstart.

## Handoff Notes
- All tool downloads (Gradle, JDK, SDK) are committed locally for convenience. Feel free to relocate them or install system-wide equivalents.
- If disk space matters, `gradle-8.8*` and `temurin17*.tar.gz` can be deleted; they were scratch downloads.
- No emulator logs were captured here due to sandbox constraints; prioritize end-to-end validation on a development machine.
- When creating a release keystore, avoid committing secrets; use environment variables or CI secret storage.

Happy monitoring — reach out if you need a walkthrough of the alert workflow or preferences storage.
