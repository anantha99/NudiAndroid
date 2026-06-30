# AGENTS.md

This file is the starting point for agents working in the Nudi Android repository. Read it before changing code, release configuration, onboarding, privacy, or Play Store preparation.

## Product Context

Nudi is an Android dictation app for speaking anywhere the user can type. The core loop is:

```text
floating bubble -> record after explicit user action -> transcribe -> insert dictated text through Accessibility
```

The app is intentionally permission-heavy because it works across other apps. Keep permission copy narrow, explicit, and honest:

- microphone is used only after the user starts dictation
- overlay permission is used for the floating bubble
- Accessibility is used to insert dictated text into the active editable field
- notifications are used for the foreground bubble service
- Groq online transcription requires the user's saved API key

Do not describe Nudi as passively recording, monitoring all text, or collecting transcripts by default.

## Current Repository State

Repository root:

```text
C:\Users\Ananthapadmanabha\Desktop\Unmute-dictation\NudiAndroid
```

Remote:

```text
origin  https://github.com/anantha99/NudiAndroid.git
```

Current active branch after the latest push:

```text
fix/ready-screen-permissions
```

Latest pushed commit:

```text
11e2006 fix(android): polish ready screen permissions
```

That branch tracks:

```text
origin/fix/ready-screen-permissions
```

The latest pushed work includes:

- release signing configuration through ignored `keystore.properties`, Gradle properties, or `NUDI_*` environment variables
- `.gitignore` coverage for `keystore.properties`, `*.jks`, and `keystore/`
- README release-signing and privacy-policy notes
- a privacy-policy URL resource at `app/src/main/res/values/strings.xml`
- onboarding privacy screen link-out behavior for the full privacy policy URL
- ready-screen permission status cleanup using `missingRequiredSetupSteps`
- accessibility semantics on the bubble start/stop slider
- unit tests for missing setup step ordering and notification-required behavior

The latest verified command was:

```bat
gradlew.bat testDebugUnitTest
```

Result:

```text
BUILD SUCCESSFUL
```

## Intentionally Untracked Files

The following files were intentionally left untracked at the user's request:

```text
docs/privacy-policy.html
play/privacy-policy-url.txt
```

Do not stage or commit them unless the user explicitly asks for the privacy policy files to be added.

## Project Map

Important root files:

```text
README.md                build, install, release signing, privacy policy notes
NUDI_ONBOARDING_SPEC.md  product and design notes for onboarding
settings.gradle.kts      Gradle root project config
build.gradle.kts         root Gradle build config
app/build.gradle.kts     Android app, signing, dependencies, native build config
```

Main app areas:

```text
app/src/main/java/com/apps/nudi/MainActivity.kt
    Compose entry point, onboarding, permission flow, ready screen, and bubble controls.

app/src/main/java/com/apps/nudi/setup/
    onboarding state, setup view model, and required-step ordering.

app/src/main/java/com/apps/nudi/overlay/
    foreground service, floating bubble UI, notification, and shared bubble state.

app/src/main/java/com/apps/nudi/dictation/
    dictation coordinator, text insertion abstraction, and transcription routing.

app/src/main/java/com/apps/nudi/accessibility/
    Accessibility Service bridge and focused-field insertion.

app/src/main/java/com/apps/nudi/settings/
    encrypted API key storage, onboarding persistence, and transcription settings.

app/src/main/java/com/apps/nudi/groq/
    Groq API client and online transcription provider.

app/src/main/java/com/apps/nudi/whisper/
    offline Whisper model management and native transcription wrapper.

app/src/main/cpp/
    JNI/CMake bridge for whisper.cpp, building libnudi_whisper.so.

third_party/whisper.cpp/
    vendored native Whisper dependency. Treat as third-party code.
```

Tests live under:

```text
app/src/test/java/com/apps/nudi/
```

Use focused unit tests when touching setup flow, bubble state, dictation coordination, Groq, Whisper, or audio encoding.

## Build And Verification Commands

From the repository root:

```bat
gradlew.bat assembleDebug
gradlew.bat testDebugUnitTest
gradlew.bat bundleRelease
```

On Unix-like shells:

```bash
./gradlew assembleDebug
./gradlew testDebugUnitTest
./gradlew bundleRelease
```

Useful device commands:

```bat
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell am start -n com.apps.nudi/.MainActivity
adb shell pm clear com.apps.nudi
```

For onboarding or permission work, manually verify:

1. clean launch after `adb shell pm clear com.apps.nudi`
2. microphone, overlay, notification, Accessibility, and Groq-key setup paths
3. ready screen only reports missing required setup steps
4. bubble start/stop behavior
5. dictation into another app's editable field

## Release And Secret Handling

Never commit release keystores or signing secrets.

Ignored local signing files include:

```text
keystore.properties
*.jks
keystore/
```

Release signing can come from `keystore.properties`, Gradle properties, or these environment variables:

```text
NUDI_STORE_FILE
NUDI_STORE_PASSWORD
NUDI_KEY_ALIAS
NUDI_KEY_PASSWORD
```

If signing values are missing, release builds remain unsigned by the release config. Verify signing behavior before Play Store upload work.

## Change Rules

Before changing code:

1. Run `git status --short --branch --untracked-files=all`.
2. Confirm whether `docs/privacy-policy.html` and `play/privacy-policy-url.txt` should remain untracked.
3. Read this file and the specific files for the area being changed.
4. Keep changes scoped to the requested Android slice.
5. Preserve package identity unless the user explicitly asks to change it:

```text
applicationId = "com.apps.nudi"
namespace = "com.apps.nudi"
```

Implementation rules:

- Do not log transcripts, clipboard text, or API keys by default.
- Do not broaden Accessibility behavior beyond user-requested text insertion.
- Do not start recording without explicit user interaction.
- Keep onboarding copy aligned with actual app behavior.
- Keep release and Play Store prep separate from secret material.
- Do not edit `third_party/whisper.cpp` unless the task is specifically about native Whisper integration.

Verification rules:

- For documentation-only changes, read the Markdown back before finishing.
- For setup/onboarding changes, run `gradlew.bat testDebugUnitTest`.
- For UI or permission changes, also verify on a device or emulator when available.
- For release-signing changes, run a release bundle build with either test signing credentials or a clearly unsigned expected result.
