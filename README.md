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
- Syncs two Android phones directly over the same Wi-Fi with no cloud account
- Exchanges encrypted sync capsules through nearby sharing in the web/PWA version
- Persists data locally in browser storage or Android preferences
- Installs as a PWA and adapts from phones to wide desktop screens

## Privacy and local intelligence

Flowday does not require an account or a hosted AI service. Task decomposition is deterministic and runs locally. The Android app uses `SpeechRecognizer.createOnDeviceSpeechRecognizer` when the phone has an on-device recognition service installed. If it does not, Flowday asks the user to type instead of silently falling back to network speech recognition.

The `LocalTaskComposer` boundary is intentionally small so a bundled LiteRT model can be added later without changing the planner UI or stored task format.

## Local-only phone sync

Flowday has no sync backend. Each task and step carries a local edit timestamp, and the merge engine takes a deterministic union so one phone cannot replace the other phone's entire plan.

On Android, tap the sync icon on both phones. One phone chooses **Share this phone** and shows an 8-digit one-time code; the other chooses **Find nearby phone**, enters the code, and connects. Discovery stays on the same Wi-Fi. The phones create an ephemeral ECDH secret, stretch the code with PBKDF2, encrypt both plans with AES-GCM, exchange them over one direct TCP connection, merge locally, and close the socket.

On the web/PWA, choose **Local sync** to make an encrypted `.flowday` capsule. Transfer it with Quick Share or another nearby file handoff, then unlock and merge it on the second phone. Send the merged capsule back once to make both phones identical. The file and its separately displayed code are never uploaded by Flowday.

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
