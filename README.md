# Login Status Sentinel for Android

## Prerequisites
- Android Studio Ladybug or later (includes Android Gradle Plugin 8.5+)
- Android SDK 34 with Google Play services
- JDK 17

## Build & Run
```bash
./gradlew assembleDebug
```
If the Gradle wrapper JAR has not been generated yet, open the project in Android Studio and use *File → Sync Project with Gradle Files* or run `gradle wrapper` from a local Gradle installation to bootstrap it.

Deploy the `app` module to a device (API 26+) from Android Studio. On first launch you will be prompted for notification and media permissions.

## Manual Verification
1. Launch the app and ensure the status card shows the default endpoint.
2. Tap **Refresh Now** and confirm the last poll timestamp updates.
3. Temporarily change the endpoint to an invalid URL; within 60 seconds the alert screen should appear with sound and vibration.
4. Acknowledge the alert, then restore the correct endpoint and confirm polling resumes without alarms.
5. Use **Select Alarm Sound** to choose a custom tone and verify it plays on the next alert.
