# Flowday

Flowday is a local-first work and life planner for the web and Android. Give it an outcome and it turns that outcome into a short sequence of manageable steps, estimates the effort, and groups related errands into a practical pipeline.

## What it does

- Plans across day, week, month, and year horizons
- Keeps Work and Personal spaces separate without hiding the whole day
- Composes a task into smaller, checkable steps on the device
- Shows per-task and whole-plan progress
- Groups errands into route-friendly pipelines and surfaces parallel work lanes
- Includes a 25-minute focus timer and lightweight workload insights
- Supports typed and voice-based planning
- Persists data locally in browser storage or Android preferences
- Installs as a PWA and adapts from phones to wide desktop screens

## Privacy and local intelligence

Flowday does not require an account or a hosted AI service. Task decomposition is deterministic and runs locally. The Android app uses `SpeechRecognizer.createOnDeviceSpeechRecognizer` when the phone has an on-device recognition service installed. If it does not, Flowday asks the user to type instead of silently falling back to network speech recognition.

The `LocalTaskComposer` boundary is intentionally small so a bundled LiteRT model can be added later without changing the planner UI or stored task format.

## Repository layout

```text
app/       responsive web and PWA experience
android/   native Kotlin + Jetpack Compose application
public/    web manifest, service worker, and icons
tests/     web render and local-first behavior checks
```

## Run the web app

Requires Node.js 22.13 or newer.

```bash
npm install
npm run dev
```

Then open `http://localhost:3000`.

Validation:

```bash
npm test
npm run lint
```

## Build Android

Open the `android/` directory in Android Studio, or use JDK 17 and Android SDK 36 from the command line:

```bash
cd android
./gradlew testDebugUnitTest assembleDebug
```

The debug APK is written to `android/app/build/outputs/apk/debug/app-debug.apk`.

## Product principles

1. A plan should lower anxiety, not become another inbox.
2. Progress should be visible at a glance.
3. Related errands should share a route; independent work should share a lane.
4. The useful core must continue working offline.

## License

MIT
