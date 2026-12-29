# Baby AI — Personal Smart Assistant (Android)

- **App Name**: Baby AI
- **Package Name**: `com.rehman.babyai`
- **Version**: `1.0` (`versionCode = 1`)
- **Minimum Android**: Android 8.0 (API 26)
- **Target SDK**: API 37
- **Creator Reply**: *"Mujhe Rehman ne banaya hai."*

## Implemented Features (Default 100% Offline Mode)
- **Offline Brain (`OfflineAssistantEngine`)**: Built-in YouTube content packs (titles/hooks/outlines), video editing workflows, AI prompt blueprints, 60-second short scripts, Kotlin/Python/HTML code templates, Android troubleshooting checklists, unit conversions (`km/miles`, `kg/lbs`, `C/F`, `GB/MB`, `ft/cm`, `hours/min`), educational concept cards, and local search over saved notes, tasks & memories.
- **Voice Assistant (`VoiceEngine`)**: On-device `SpeechRecognizer` (preferring offline packs), smart female/Urdu `TextToSpeech` selection, adjustable speed/pitch/volume/mute, voice interruption, and foreground `"Hey Baby"` wake listening.
- **Offline Storage**: Room database (chat history, notes, tasks, reminders, local memory) + DataStore preferences.
- **Device Actions**: Open installed apps, Android settings shortcuts, alarms/timers, flashlight toggle, media volume, opt-in local notification reader, and zero-broad-permission SAF file browsing.
- **Optional Online AI Boost**: Firebase AI Logic (no API key in APK, App Check attestation) — **OFF by default** until the user toggles Online mode on.

## Building & Signing the Release APK
The project compiles and passes all unit tests and `lintVitalRelease` cleanly. To produce a signed Release APK (`app-release.apk`):

### Option A — Export from AI Studio
Use the AI Studio **Settings / Export** menu to generate a signed APK or AAB directly with your release signing key.

### Option B — Build Locally with Android Studio / Gradle
1. Generate a secure release keystore (keep it backed up safely for all future updates):
   ```bash
   keytool -genkeypair -v -keystore my-upload-key.jks -alias upload -keyalg RSA -keysize 2048 -validity 10000
   ```
2. Set signing environment variables (do not commit passwords to git):
   ```bash
   export KEYSTORE_PATH=/path/to/my-upload-key.jks
   export STORE_PASSWORD='your_store_password'
   export KEY_PASSWORD='your_key_password'
   ```
3. Build the signed Release APK:
   ```bash
   ./gradlew :app:testDebugUnitTest :app:assembleRelease
   ```
   Output: `app/build/outputs/apk/release/app-release.apk`

## Installing the APK on Android 8.0+
1. Copy the built `.apk` (`app-release.apk` or `app/build/outputs/apk/debug/app-debug.apk`, 24 MB) to your Android phone.
2. Open the APK file and enable **Install unknown apps** if prompted.
3. Grant **Microphone** permission when using voice input, and optionally download offline Urdu/English TTS packs inside **Settings → Download Offline Urdu / English Voice Pack**.

## Honest Status & Limitations
- **Signed Release APK in this cloud environment**: Not packaged here because `my-upload-key.jks` and signing credentials (`KEYSTORE_PATH`, `STORE_PASSWORD`, `KEY_PASSWORD`) are not present in the build container.
- **Debug APK verified**: `app/build/outputs/apk/debug/app-debug.apk` (24 MB) built and ready.
- **On-device install/launch test**: Cannot run `adb install` here because no Android emulator is attached to the server container.
- **Future native modules**: Running arbitrary `.gguf`/`.task` LLMs fully offline requires integrating a native C++ runtime (`llama.cpp`/MediaPipe via NDK), and screen-off `"Hey Baby"` detection requires a dedicated DSP hotword engine.
