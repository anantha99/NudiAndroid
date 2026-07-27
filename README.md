# Nudi Android

Nudi is an Android dictation app for speaking anywhere you can type. It runs a small floating bubble over other apps, records only when the user starts dictation, transcribes the audio, and inserts the resulting text into the active text field.

The name Nudi means "speak" in Kannada.

## App Details

- App name: `Nudi`
- Android package: `com.apps.nudi`
- Main activity: `com.apps.nudi/.MainActivity`
- Minimum SDK: 30
- Target SDK: 36
- Current APK output: `app/build/outputs/apk/debug/app-debug.apk`

## What It Does

- Shows a guided onboarding flow for required permissions.
- Stores the user's API keys (Groq, Sarvam, Gemini) encrypted on-device.
- Displays a draggable foreground-service bubble over other apps.
- Records audio only after the user taps or slides the Nudi bubble.
- Transcribes online through the selected engine: Sarvam `saaras:v3` (22 Indian languages, code-mixed speech) or Groq Whisper.
- Offers a speech-language setting (auto-detect plus 11 Indic languages) used by both online engines.
- Auto-stops Sarvam recordings just before the provider's 30-second per-request cap.
- Inserts dictated text through Android Accessibility into the focused editable field.
- Includes an offline Whisper path wired through `whisper.cpp` and the Android NDK.
- Registers as a share target and text-selection action: share files, images, links, or selected text to Nudi and it lands in an on-device tray, shown as a count badge on the bubble.
- Ask Nudi: long-press the bubble (or tap it while the tray has items) and speak a command in any supported language — "translate this to Hindi", "summarize this and put it in the field". Gemini plans the action, an overlay panel shows what was heard and the result, and side-effecting actions will ask for confirmation before running. Requires a Gemini API key; without one Nudi stays dictation-only.
- File tasks by voice: convert images between formats, combine images into a PDF, split a PDF into page images, or turn text into a PDF. If the request named a target the file goes straight to the share sheet; otherwise it lands in `Downloads/Nudi`, with a result notification and a Recent results list in the app for getting back to it.
- Device actions by voice, each behind a Confirm card on the overlay panel: set an alarm or timer, prefill a calendar event, open a link, or open a prefilled SMS/email/WhatsApp draft (nothing is sent without the user).

## Permissions

Nudi asks for sensitive permissions because it works across apps:

- `RECORD_AUDIO`: records speech after the user starts dictation.
- `SYSTEM_ALERT_WINDOW`: shows the floating Nudi bubble over other apps.
- Accessibility Service: finds the active editable field and inserts dictated text when requested.
- `POST_NOTIFICATIONS`: shows the bubble foreground-service notification on Android 13+.
- `FOREGROUND_SERVICE` and `FOREGROUND_SERVICE_MICROPHONE`: keep the bubble service alive while microphone dictation is available.
- `INTERNET`: calls the selected transcription provider (Groq or Sarvam) and model-related network operations.

Nudi should not record passively. Recording should start only from explicit user interaction with the bubble.

## Requirements

- Android Studio or Android SDK command-line tools.
- JDK 11 or newer.
- Android SDK 36.
- Android NDK and CMake for the native Whisper build.
- A physical Android device or emulator.
- A Groq or Sarvam API key for online transcription testing.

## Build

From this folder:

```bash
./gradlew assembleDebug
```

On Windows PowerShell or Command Prompt:

```bat
gradlew.bat assembleDebug
```

Run unit tests:

```bash
./gradlew testDebugUnitTest
```

## Privacy Policy

Privacy policy source: `docs/privacy-policy.html`.

Play Console privacy policy URL:

```text
https://anantha99.github.io/NudiAndroid/privacy-policy.html
```

To make this URL live, enable GitHub Pages for this repository from the `main` branch `/docs` folder after the policy file is merged.

## Install And Run

Install the latest debug APK on a connected device:

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Launch Nudi:

```bash
adb shell am start -n com.apps.nudi/.MainActivity
```

Reset app data to test onboarding from a clean state:

```bash
adb shell pm clear com.apps.nudi
adb shell am start -n com.apps.nudi/.MainActivity
```

## First-Run Verification

1. Launch the app after clearing `com.apps.nudi` data.
2. Confirm the first onboarding screen says `Nudi` and shows the `Get started` button.
3. Step through onboarding and grant microphone, overlay, notification, and accessibility permissions.
4. Add or test a Groq API key if online transcription is being verified; the Sarvam and Gemini key steps can be skipped or filled in.
5. Confirm the main screen shows `Nudi is ready.` after setup is complete.
6. Start the floating bubble, switch to another app with a text field, dictate, and confirm text insertion.

## Project Structure

- `app/src/main/java/com/apps/nudi/MainActivity.kt`: Compose entry point, onboarding, and setup UI.
- `app/src/main/java/com/apps/nudi/setup/`: onboarding state and setup view model.
- `app/src/main/java/com/apps/nudi/overlay/`: floating bubble service, notification, and bubble UI state.
- `app/src/main/java/com/apps/nudi/dictation/`: recording, transcription routing, and insertion coordination.
- `app/src/main/java/com/apps/nudi/accessibility/`: Accessibility Service and focused-field insertion bridge.
- `app/src/main/java/com/apps/nudi/settings/`: encrypted API key storage, onboarding state, and transcription settings.
- `app/src/main/java/com/apps/nudi/groq/`: Groq API client and online transcription provider.
- `app/src/main/java/com/apps/nudi/sarvam/`: Sarvam API client and Indic-language transcription provider.
- `app/src/main/java/com/apps/nudi/transcription/`: provider interfaces, engine/language models, and the router.
- `app/src/main/java/com/apps/nudi/whisper/`: offline Whisper models and native transcription wrapper.
- `app/src/main/cpp/`: JNI/CMake bridge for `whisper.cpp`, building `libnudi_whisper.so`.
- `third_party/whisper.cpp/`: native Whisper dependency.
- `NUDI_ONBOARDING_SPEC.md`: product and design notes for onboarding.

## Notes

- The debug app is currently signed with the default Android debug key.
- The native library is loaded as `nudi_whisper` from Kotlin.
- Accessibility copy should stay narrow and explicit: Nudi uses Accessibility to insert dictated text only when the user asks it to.
- For release hardening, verify package naming, launcher icon, privacy copy, and permissions copy.
