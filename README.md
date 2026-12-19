# ONVO Android

Open this directory as a Gradle project in Android Studio. Use JDK 21, Android SDK 36
and the included Gradle wrapper. The Kotlin Multiplatform project comes from
`split/android-updates` at `cf32091`. Its original source was
[ONVO Kotlin Multiplatform](https://github.com/ONVO-me/onvo-kmp) at
`6e3ec0daf1b163a7747c2e4066257189ac6e4007`. The standalone SwiftUI client
lives in [apps/ios](../ios).

## Run locally

The client adds `/v3/` to the supplied host. Without an override, it connects
to production. To use the API exposed by Docker Compose on port 1020, run
these commands from `apps/android` with a device or emulator connected.

```bash
adb reverse tcp:1020 tcp:1020
./gradlew :composeApp:assembleDebug -Ponvo.apiBaseUrl=http://127.0.0.1:1020/
adb install -r composeApp/build/outputs/apk/debug/composeApp-debug.apk
adb shell am start -n me.onvo.onvo.kmp.dev/me.onvo.composeApp.MainActivity
```

The debug package is `me.onvo.onvo.kmp.dev`. Firebase configuration is optional
for local builds. Keep signing keys and `google-services.json` out of Git.

## Client structure

- `composeApp` contains the Android entry point and dependency injection.
- `ui`, `presentation` and `domain` contain screens, view models and contracts.
- `data` implements v3 requests. `platform` provides native integrations.
- The drawing editor is bundled in `DrawingHtml.kt` and runs offline. Its source
  generator belongs to the separate web editor branch. No web build is needed.

The current API accepts PNGs through `/v3/uploads/permit` and returns CDN URLs
with messages. The client previews these URLs without sending account credentials.
`ApiFeatures.kt` keeps controls for private comment history, changing the audience
of existing posts, batch view counts and protected downloads disabled until the
corresponding routes are available. Light, dark and system appearance are supported.

## Tests

```bash
./gradlew :data:desktopTest :presentation:desktopTest :ui:desktopTest
```

These tests use local fixtures by default. Keep live contract tests pointed
at an isolated development server.
