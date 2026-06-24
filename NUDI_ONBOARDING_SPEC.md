# Nudi Android Onboarding Screen Spec

Last updated: 2026-06-19

App name: Nudi

Name meaning: "Nudi" means "speak" in Kannada.

Purpose: Design a graceful first-run onboarding flow for the Android public release, with one focused screen per permission or setup task. This document is written as a product/design handoff for Stitch or another Android screen design tool.

## Release Positioning

Nudi is a floating dictation button for Android. The user taps the bubble, speaks, Nudi sends the recorded audio to Groq for transcription, then inserts the returned text into the active text field.

The first public Play Store release must be Groq-only.

Do not show or imply offline transcription in the release UI, screenshots, onboarding, or store listing.

## Current App Reality

The current Android app is working, but the setup experience is a single scroll page and still exposes offline mode.

Current Android permissions in `AndroidManifest.xml`:

| Permission or service | Why Nudi needs it | Onboarding design implication |
| --- | --- | --- |
| `INTERNET` | Sends recorded audio to Groq and validates the Groq API key. | Explain cloud transcription and Groq clearly before asking for the API key. |
| `RECORD_AUDIO` | Records the user's dictated speech after they tap the bubble. | Ask after privacy explanation. Make clear recording is user initiated. |
| `POST_NOTIFICATIONS` | Shows the foreground dictation service notification on Android 13+. | Explain visible recording/service control, not marketing notifications. |
| `SYSTEM_ALERT_WINDOW` | Displays the floating dictation bubble over other apps. | Requires a guided system-settings screen. This is sensitive. |
| `FOREGROUND_SERVICE` | Keeps the bubble service alive while dictation is available. | Explain persistent notification and user control. |
| `FOREGROUND_SERVICE_MICROPHONE` | Allows microphone use from the foreground service. | Pair with microphone and notification explanation. |
| Accessibility Service | Finds active editable fields and inserts dictated text. | Highest review risk. Needs precise, honest, reviewer-safe copy. |

Current app surfaces to remove or hide for public release:

| Current surface | Current behavior | Release requirement |
| --- | --- | --- |
| Setup intro copy | Says "online Groq or offline Whisper transcription." | Replace with Groq-only copy. |
| `Transcription mode` card | Lets user pick Online or Offline. | Remove from release UI. |
| `SetupUiState` default | Defaults to `TranscriptionMode.Offline`. | Release should default to Groq online. |
| `Offline Whisper` card | Shows model selection, path, and download. | Remove from release UI. |
| CMake native build | Builds `whisper.cpp` native code. | Ideally exclude from release build so unused native code is not bundled. |

## Product Promise

Primary promise:

"Speak anywhere you can type."

Supporting promise:

"Nudi gives you a small floating mic button. Tap it, speak, and your words appear in the text field you were using."

Privacy promise:

"You control when recording starts. Audio you record is sent to Groq for transcription using your own Groq API key. Nudi does not require an account, does not run an Unmute/Nudi server, and should not include ads or telemetry if that remains true for release."

## Design Goals

The onboarding should feel calm, trustworthy, and transparent. The user should understand each permission before Android shows a scary system dialog.

Success criteria:

| Goal | Requirement |
| --- | --- |
| Clarity | Each screen has one job and one permission or setup step. |
| Trust | Every sensitive permission gets plain-language justification. |
| Play review safety | Accessibility, overlay, and foreground mic copy must be explicit and narrow. |
| Groq-only release | No offline, Whisper, model, or local transcription references. |
| Recovery | If a permission is denied, the user sees how to continue and fix it later. |
| Reviewer path | A reviewer can understand how to test without signup. |

## Visual Direction For Stitch

The visual language can follow the design language selected later. The screens should not lock the designer into the current basic Material style.

Mandatory visual qualities:

| Area | Requirement |
| --- | --- |
| Tone | Calm, careful, privacy-forward, not alarmist. |
| Layout | Native Android, thumb-friendly, one primary CTA per screen. |
| Progress | Show clear progress such as `Step 2 of 7` or a quiet progress rail. |
| Permission cards | Use consistent status states: `Needed`, `Allowed`, `Open Settings`, `Denied`, `Try Again`. |
| System steps | Treat Android Settings screens as part of the flow with illustrated instructions before launching settings. |
| Brand | Use `Nudi` as the app name everywhere. Avoid `Unmute` in user-facing release designs. |
| Language | Simple English. Avoid technical terms unless paired with plain explanation. |
| Accessibility | Large touch targets, high contrast, screen-reader-friendly labels. |

Nice-to-have brand cues:

| Cue | Direction |
| --- | --- |
| Voice | Subtle waveform, speech bubble, or mic motif. |
| Kannada reference | Respectful and minimal. Do not overuse script motifs unless the chosen design language supports it. |
| Privacy | Lock, shield, device, or local-key visuals can reinforce trust. |
| Floating bubble | Show a small persistent button that travels between apps. |

## Screen Flow Overview

Recommended first-run flow:

| Step | Screen | Purpose | Primary CTA |
| --- | --- | --- | --- |
| 1 | Welcome | Introduce Nudi and the floating dictation promise. | `Set up Nudi` |
| 2 | Privacy Basics | Explain Groq-only transcription and user control. | `Continue` |
| 3 | Groq API Key | Save and test the user's Groq key. | `Save and test key` |
| 4 | Microphone | Request mic permission. | `Allow microphone` |
| 5 | Notifications | Request Android 13+ notification permission. | `Allow notifications` |
| 6 | Floating Bubble | Guide overlay permission. | `Open display over apps settings` |
| 7 | Text Insertion | Guide Accessibility Service enablement. | `Open accessibility settings` |
| 8 | Practice | Let user test recording and insertion in a safe field. | `Try Nudi` |
| 9 | Ready | Confirm setup and start the bubble. | `Start Nudi` |

Adaptive rules:

| Condition | Behavior |
| --- | --- |
| Android version below 13 | Skip notification permission screen, but still explain the foreground notification on the Ready screen. |
| Groq key already saved | Show the key screen in `Saved` state with masked key and `Test again`. |
| Permission already granted | Show the screen as completed and let user continue quickly. |
| Permission denied | Keep the user in the flow, explain the consequence, and provide `Try again` or `Open settings`. |
| User exits to settings | On resume, refresh permission status and move forward if enabled. |

## Screen 1: Welcome

Purpose: Introduce Nudi in a friendly way and set the expectation that onboarding has a few setup steps.

Content:

| Element | Copy or requirement |
| --- | --- |
| App title | `Nudi` |
| Meaning line | `Nudi means speak in Kannada.` |
| Headline | `Speak anywhere you can type` |
| Body | `Nudi adds a small floating button to your phone. Tap it, speak, and your words appear in the text field you were using.` |
| Trust line | `You stay in control. Nudi records only when you tap the button.` |
| Primary CTA | `Set up Nudi` |
| Secondary CTA | `How it works` or `Privacy details` |

Visual direction:

| Area | Requirement |
| --- | --- |
| Hero | Show a phone mock with a tiny Nudi bubble beside WhatsApp, Gmail, Notes, or a generic text field. |
| Motion idea | Bubble gently appears near a text field, not constantly pulsing. |
| Avoid | Do not show offline or local model language. |

## Screen 2: Privacy Basics

Purpose: Explain the data flow before asking for the Groq key or permissions.

Content:

| Element | Copy or requirement |
| --- | --- |
| Headline | `What Nudi needs to work` |
| Intro | `Nudi turns your speech into text using Groq online transcription.` |
| Card 1 title | `Your voice goes to Groq` |
| Card 1 body | `When you tap the Nudi bubble and finish speaking, that recording is sent to Groq for transcription.` |
| Card 2 title | `Your key stays on this device` |
| Card 2 body | `You provide your own Groq API key. Nudi stores it encrypted on your phone and uses it only to call Groq.` |
| Card 3 title | `No Nudi account` |
| Card 3 body | `For this release, Nudi does not require signup, ads, or an Unmute/Nudi server.` |
| Card 4 title | `Text insertion is local` |
| Card 4 body | `Nudi uses Android Accessibility only to place the transcript into the active text field when you ask it to.` |
| Primary CTA | `Continue` |
| Secondary CTA | `Read privacy policy` |

Required design behavior:

| Requirement | Detail |
| --- | --- |
| Privacy policy link | Include a clearly visible link. It can open the hosted policy once available. |
| No legal wall | This should be readable and warm, not a dense terms screen. |
| No false claims | Do not say audio never leaves the device. It does leave the device for Groq transcription. |

## Screen 3: Groq API Key

Purpose: Let the user enter, save, test, and reset their Groq API key.

Content:

| Element | Copy or requirement |
| --- | --- |
| Headline | `Connect Groq transcription` |
| Body | `Nudi uses your Groq API key to transcribe your recordings. You can create a key from Groq and paste it here.` |
| Input label | `Groq API key` |
| Input placeholder | `gsk_...` |
| Security helper | `Stored encrypted on this device.` |
| Network helper | `Used only to authorize requests to Groq.` |
| Primary CTA | `Save and test key` |
| Secondary CTA | `Get a Groq key` |
| Tertiary action | `Remove saved key` when a key exists. |

States:

| State | Copy or UI |
| --- | --- |
| Empty | Disable primary CTA or show inline helper `Paste your Groq key to continue.` |
| Testing | `Testing key...` with spinner. |
| Valid | `Key works. Nudi can transcribe with Groq.` |
| Invalid | `Groq rejected this key. Check that it starts with gsk_ and is active.` |
| Rate limited or no credits | `Groq says this key is rate limited or has no credits.` |
| No internet | `No internet connection. Connect and test again.` |
| Saved key | Show masked key such as `gsk_....1234`. |
| Removed | `Key removed from this device.` |

Design details:

| Area | Requirement |
| --- | --- |
| Input | Password visibility toggle is useful but not required. |
| Link | `Get a Groq key` should explain exact steps if opening browser is not implemented yet. |
| Privacy link | Include `How Nudi uses this key`. |
| Continuation | User should not finish onboarding until a valid saved key exists, unless a separate reviewer/demo mode is built. |

Suggested helper panel:

| Step | Copy |
| --- | --- |
| 1 | `Create or sign in to your Groq account.` |
| 2 | `Open API Keys in the Groq console.` |
| 3 | `Create a key and paste it into Nudi.` |
| 4 | `You can remove it later from Nudi settings.` |

## Screen 4: Microphone Permission

Purpose: Request audio recording permission with a narrow explanation.

Content:

| Element | Copy or requirement |
| --- | --- |
| Headline | `Allow microphone access` |
| Body | `Nudi needs the microphone to record the words you choose to dictate.` |
| Reassurance 1 | `Recording starts only after you tap the Nudi bubble.` |
| Reassurance 2 | `A visible Android notification appears while the dictation service is running.` |
| Reassurance 3 | `Your recording is sent to Groq only after you finish speaking.` |
| Primary CTA | `Allow microphone` |
| Secondary CTA | `Not now` or `Skip for now` only if the final Ready screen clearly says dictation cannot start without it. |

States:

| State | Copy or UI |
| --- | --- |
| Allowed | `Microphone allowed.` |
| Denied once | `Nudi cannot record without microphone access. You can try again.` |
| Denied permanently | `Open Android Settings to allow microphone access for Nudi.` |

Android dialog timing:

| Rule | Detail |
| --- | --- |
| Ask on CTA | Trigger the Android permission dialog only after the user taps `Allow microphone`. |
| Do not surprise | Do not request microphone on the welcome screen. |

## Screen 5: Notifications And Foreground Service

Purpose: Explain the persistent notification that keeps the dictation bubble visible and controllable.

Content:

| Element | Copy or requirement |
| --- | --- |
| Headline | `Keep Nudi visible while it runs` |
| Body | `Android shows a notification when Nudi's floating dictation bubble is running.` |
| Reassurance 1 | `This is for dictation status and control, not marketing.` |
| Reassurance 2 | `You can stop the bubble from the notification or inside Nudi.` |
| Android 13+ primary CTA | `Allow notifications` |
| Below Android 13 CTA | `Continue` |

States:

| State | Copy or UI |
| --- | --- |
| Allowed | `Notifications allowed.` |
| Denied | `Nudi can still guide setup, but Android may hide the ongoing status notification.` |
| Running later | Notification copy should say `Nudi dictation bubble is running`. |

Design details:

| Area | Requirement |
| --- | --- |
| Visual | Show a sample notification with app icon, title, and stop action. |
| Copy | Avoid `Enable notifications to stay updated`. This is not a content-notification feature. |

## Screen 6: Floating Bubble Permission

Purpose: Guide the user through Android's "Display over other apps" setting.

Content:

| Element | Copy or requirement |
| --- | --- |
| Headline | `Show the Nudi bubble over other apps` |
| Body | `Nudi needs permission to place a small dictation button next to the apps where you type.` |
| Reassurance 1 | `The bubble does not read your screen.` |
| Reassurance 2 | `You can move it, stop it, or turn it off anytime.` |
| Primary CTA | `Open display over apps settings` |
| Return instruction | `Turn on "Allow display over other apps" for Nudi, then come back.` |

System settings guidance:

| Step | User instruction |
| --- | --- |
| 1 | `Tap Open display over apps settings.` |
| 2 | `Find Nudi if Android shows an app list.` |
| 3 | `Turn on Allow display over other apps.` |
| 4 | `Return to Nudi to continue.` |

States:

| State | Copy or UI |
| --- | --- |
| Not allowed | `Floating bubble permission needed.` |
| Allowed | `Floating bubble allowed.` |
| Returned unchanged | `Nudi still cannot show the bubble. Open settings and turn on display over other apps.` |

Design details:

| Area | Requirement |
| --- | --- |
| Visual | Use a small bubble beside a text field in another app. |
| Warning | Android may show a scary overlay warning. Nudi should explain before sending the user there. |
| No deception | Do not say this permission is optional if the floating dictation UX depends on it. |

## Screen 7: Accessibility Service For Text Insertion

Purpose: Explain the most sensitive permission and guide the user to enable the service.

This is the biggest Play Store review risk. The copy must be narrow, explicit, and consistent everywhere: onboarding, accessibility service description, privacy policy, Play listing, reviewer notes, and in-app settings.

Content:

| Element | Copy or requirement |
| --- | --- |
| Headline | `Let Nudi insert your dictated text` |
| Body | `Nudi uses Android Accessibility to find the active text field and insert the transcript after you finish dictating.` |
| Reassurance 1 | `Nudi does not type unless you tap the bubble and finish a dictation.` |
| Reassurance 2 | `Nudi does not send screen content to Groq.` |
| Reassurance 3 | `Only the audio you record is sent to Groq for transcription.` |
| Reassurance 4 | `Password and secure fields are not supported.` |
| Primary CTA | `Open accessibility settings` |
| Return instruction | `Choose Nudi Dictation, turn it on, then return to Nudi.` |

Accessibility service label and description for release:

| Item | Recommended copy |
| --- | --- |
| Service label | `Nudi Dictation` |
| Service description | `Lets Nudi insert dictated text into the active text field when you use the floating bubble.` |

System settings guidance:

| Step | User instruction |
| --- | --- |
| 1 | `Tap Open accessibility settings.` |
| 2 | `Open Installed apps or Downloaded apps if Android shows categories.` |
| 3 | `Choose Nudi Dictation.` |
| 4 | `Turn on Use Nudi Dictation.` |
| 5 | `Read Android's warning, then confirm if you agree.` |
| 6 | `Return to Nudi.` |

States:

| State | Copy or UI |
| --- | --- |
| Not enabled | `Text insertion permission needed.` |
| Enabled | `Text insertion enabled.` |
| Returned unchanged | `Nudi Dictation is still off. Turn it on in Accessibility settings to insert text automatically.` |
| Disabled later | Home screen shows `Text insertion is off` and a CTA to re-enable. |

Reviewer-safe explanation:

| Question | Answer to surface in onboarding or supporting copy |
| --- | --- |
| Why Accessibility? | `Nudi needs Accessibility to insert the transcript into the text field the user is already editing.` |
| What triggers insertion? | `The user taps the floating bubble to record, then taps again to stop. Nudi inserts the transcript after transcription finishes.` |
| Does Nudi read screen content? | `Nudi should only use Accessibility events/window access to identify the active editable field and insert text. It must not log, analyze, or upload screen content.` |
| Does Nudi collect passwords? | `No. Secure/password fields are not supported.` |
| What leaves the device? | `Only user-recorded audio is sent to Groq for transcription. Screen content is not sent to Groq.` |

Implementation note for privacy copy:

| Current behavior | Design requirement |
| --- | --- |
| Current code can fall back to copying transcript to clipboard if direct insertion fails. | If this remains in release, disclose it in privacy details and use copy like `If direct insertion fails, Nudi may copy the transcript to your clipboard so you can paste it manually, then clears that temporary clip shortly after.` |

Avoid these phrases:

| Avoid | Why |
| --- | --- |
| `Nudi reads your screen` | Too broad and alarming. |
| `Nudi watches other apps` | Sounds like surveillance. |
| `Nudi needs full control` | Inaccurate and high-risk. |
| `Accessibility improves the experience` | Too vague for Play review. |
| `Accessibility is optional` | Not true if automatic insertion is required. |

## Screen 8: Practice Nudi

Purpose: Let the user safely experience the full loop before leaving the app.

Content:

| Element | Copy or requirement |
| --- | --- |
| Headline | `Try your first dictation` |
| Body | `Tap the text field below, then tap the Nudi bubble. Speak a short sentence. Tap again to stop.` |
| Sample field placeholder | `Your dictated text will appear here` |
| Bubble hint | `Tap bubble to record` |
| Primary CTA before test | `Start practice` or `Show bubble` |
| Primary CTA after success | `Finish setup` |
| Secondary CTA | `Skip practice` |

Practice states:

| State | Bubble label | Screen status |
| --- | --- | --- |
| Ready | `N` or mic icon | `Tap the bubble when you are ready.` |
| Recording | Red dot | `Recording... tap again to stop.` |
| Transcribing | Loading dots | `Transcribing with Groq...` |
| Inserted | Checkmark | `Inserted.` |
| No focused field | Exclamation | `Tap the practice text field first.` |
| No internet | Exclamation | `No internet connection. Connect and try again.` |
| Invalid key | Exclamation | `Groq rejected the saved key. Update your key.` |
| Empty recording | Exclamation | `Nudi did not catch that. Try speaking again.` |

Design details:

| Area | Requirement |
| --- | --- |
| Demo | Use an in-app text field first. Do not require users to jump to WhatsApp during onboarding. |
| Confidence | Show all granted permission chips before the demo. |
| Privacy | If the demo sends audio to Groq, say so in a small helper line. |
| No fake success | Do not animate insertion unless the app actually received and inserted text. |

## Screen 9: Ready Screen

Purpose: Confirm setup and teach the everyday use pattern.

Content:

| Element | Copy or requirement |
| --- | --- |
| Headline | `Nudi is ready` |
| Body | `Open any app, tap a text field, then tap the Nudi bubble to speak. Tap again to stop and insert.` |
| Checklist item 1 | `Groq key connected` |
| Checklist item 2 | `Microphone allowed` |
| Checklist item 3 | `Floating bubble allowed` |
| Checklist item 4 | `Text insertion enabled` |
| Checklist item 5 | `Notifications allowed` when applicable |
| Primary CTA | `Start Nudi` |
| Secondary CTA | `Open settings` |

Usage instructions to show:

| Step | Copy |
| --- | --- |
| 1 | `Open the app where you want to type.` |
| 2 | `Tap a text field.` |
| 3 | `Tap the Nudi bubble and speak.` |
| 4 | `Tap again to stop.` |
| 5 | `Nudi inserts the transcript.` |

If setup is incomplete:

| Missing item | CTA |
| --- | --- |
| Groq key | `Add Groq key` |
| Microphone | `Allow microphone` |
| Overlay | `Allow floating bubble` |
| Accessibility | `Enable text insertion` |
| Notifications | `Allow notifications` or `Continue without notifications` if product accepts that risk. |

## Returning Home Screen After Onboarding

After first-run onboarding, the app should not show the long setup wizard every launch. It should show a compact status dashboard.

Recommended home sections:

| Section | Contents |
| --- | --- |
| Top status | `Nudi is running` or `Nudi is stopped`. |
| Primary action | `Start bubble` or `Stop bubble`. |
| Setup status | Small checklist for Groq key, mic, notifications, overlay, accessibility. |
| Latest result | Optional. If shown, make clear it is not saved as history. |
| Troubleshooting | `Text not inserting?`, `Bubble not visible?`, `Update Groq key`. |
| Privacy | Link to privacy policy and data controls. |

Recommended settings actions:

| Action | Behavior |
| --- | --- |
| `Update Groq key` | Opens the Groq key screen. |
| `Remove Groq key` | Clears encrypted key storage. |
| `Stop Nudi bubble` | Stops foreground service and removes overlay bubble. |
| `Open Android app settings` | Used for denied permissions. |
| `Privacy policy` | Opens hosted policy. |

## Error And Recovery Screens

These can be full screens, bottom sheets, or inline cards. They should use the same copy style as onboarding.

| Error | User-facing copy | CTA |
| --- | --- | --- |
| Invalid Groq key | `Groq rejected your API key.` | `Update key` |
| Groq rate limit or no credits | `Groq says this key is rate limited or has no credits.` | `Open Groq` |
| No internet | `Nudi needs internet to transcribe with Groq.` | `Try again` |
| Mic denied | `Nudi cannot record without microphone access.` | `Open app settings` |
| Overlay denied | `Nudi cannot show the floating bubble yet.` | `Open display over apps settings` |
| Accessibility off | `Nudi cannot insert text until Nudi Dictation is enabled.` | `Open accessibility settings` |
| No focused text field | `Tap a text field, then use the Nudi bubble.` | `Got it` |
| Secure field | `Nudi does not insert into secure fields.` | `Got it` |
| Empty recording | `Nudi did not catch that.` | `Try again` |
| Groq timeout | `Groq took too long to respond.` | `Try again` |

## Copy Bank

Use these exact lines where possible to keep Play Store, privacy policy, and onboarding consistent.

Core copy:

| Context | Copy |
| --- | --- |
| One-line description | `Nudi is a floating dictation button for Android.` |
| App promise | `Speak anywhere you can type.` |
| Cloud transcription | `Nudi sends the audio you choose to record to Groq for transcription.` |
| API key | `You provide your own Groq API key. Nudi stores it encrypted on this device.` |
| No account | `Nudi does not require a Nudi account.` |
| No server | `Nudi does not use an Unmute/Nudi server for transcription.` |
| No ads | `Nudi does not sell or share your data for ads.` |
| No telemetry | `Nudi does not include telemetry if the release build keeps telemetry out.` |
| Delete key | `Remove your saved Groq key from Nudi settings at any time.` |
| Accessibility | `Nudi uses Accessibility only to insert dictated text into the active text field at your request.` |
| Overlay | `Nudi uses display-over-apps permission to show the floating dictation bubble.` |
| Foreground service | `Nudi shows an Android notification while the dictation bubble is running.` |

Do not use in release:

| Banned wording | Reason |
| --- | --- |
| `offline Whisper` | Not in first public release. |
| `local model` | Implies offline support. |
| `transcription mode` | Implies multiple providers. |
| `online or offline` | Contradicts Groq-only launch scope. |
| `download model` | Offline model UI should be removed. |
| `works without internet` | False for Groq-only release. |

## Privacy Policy Requirements

This is not legal advice, but the release privacy policy must clearly cover these points.

Required statements:

| Topic | Requirement |
| --- | --- |
| Audio transmission | State that audio recorded through Nudi is sent to Groq for transcription. |
| API key ownership | State that the user provides their own Groq API key. |
| API key storage | State that the key is stored encrypted on the device. |
| API key use | State that the key is sent to Groq as authorization for transcription and validation requests. |
| No signup | State that Nudi does not require an account if true. |
| No Nudi server | State that audio does not pass through an Unmute/Nudi server if true. |
| No ads | State that data is not sold or shared for advertising. |
| No telemetry | State no telemetry only if the release build truly has none. |
| Accessibility | Explain that Accessibility is used to identify editable fields and insert dictated text at the user's request. |
| Overlay | Explain that display-over-apps is used for the floating bubble. |
| Foreground mic | Explain that a foreground service and notification are used while the bubble is running. |
| Transcripts | State whether transcripts are stored. Recommended release target: no transcript history; only transient display if needed. |
| Clipboard fallback | If retained, disclose temporary clipboard use and clearing behavior. |
| Delete/reset | Explain how to remove the saved Groq key and reset permissions. |

Suggested privacy-policy plain-language paragraph:

`When you use Nudi, recording starts only after you tap the floating dictation bubble. Nudi sends that recorded audio to Groq for speech-to-text transcription using the Groq API key you provide. Your Groq API key is stored encrypted on your device and is used only to authorize requests to Groq. Nudi uses Android Accessibility to insert the returned transcript into the active text field at your request. Nudi does not send screen content to Groq.`

## Play Data Safety Notes

These notes should be translated into the Play Console Data Safety form before release.

| Data type | Likely disclosure | Notes |
| --- | --- | --- |
| Audio recordings | Collected/transmitted to third party for app functionality | Audio is sent to Groq when user dictates. |
| API key | Stored on device and transmitted to Groq as authorization | Treat as sensitive credential. |
| Transcripts | Depends on release behavior | If not persisted, disclose only if Play requires transient processing disclosure. If stored locally, disclose storage. |
| App interactions | No telemetry if true | Verify release build has no analytics SDK/log upload. |
| Screen content | Should not be collected | Accessibility must not log or upload screen content. |
| Advertising data | Not collected | Must remain true in dependencies and release build. |

Data sharing/selling posture:

| Statement | Requirement |
| --- | --- |
| Selling | `No data is sold.` |
| Ads | `No data is shared for advertising.` |
| Third-party processing | `Audio and API authorization are sent to Groq to provide transcription.` |
| User control | `User can stop recording, stop the bubble, and remove the saved key.` |

## Play Reviewer Testing Path

Because there is no Nudi signup but a Groq key is required, Play reviewers need an obvious way to test.

Choose one reviewer path before submission:

| Option | Pros | Cons |
| --- | --- | --- |
| Temporary Groq key in reviewer notes | Fastest and least app work. | Key may leak, expire, hit rate limits, or violate Groq policy if not managed carefully. |
| Limited demo/test mode | Better reviewer experience. | Requires app work and careful labeling so it is not misleading. |
| Exact steps to create free Groq key | No shared credential. | Adds reviewer friction and may fail if reviewer does not create an external account. |

Recommended reviewer notes if using a temporary key:

`Nudi does not require a Nudi account. To test transcription, paste this temporary Groq API key on the onboarding key screen: [TEMP_KEY]. The key is used only to call Groq speech-to-text. Then grant microphone, display-over-apps, notification, and Accessibility permissions. Accessibility is used only to insert dictated text into the active text field after the reviewer taps the floating bubble to record and taps again to stop.`

Recommended reviewer steps:

| Step | Instruction |
| --- | --- |
| 1 | Install and open Nudi. |
| 2 | Read the privacy basics screen. |
| 3 | Paste the reviewer Groq key or create a Groq key. |
| 4 | Grant microphone permission. |
| 5 | Grant notification permission if prompted. |
| 6 | Enable display-over-apps permission for the floating bubble. |
| 7 | Enable `Nudi Dictation` in Android Accessibility settings. |
| 8 | Return to Nudi and run the practice dictation. |
| 9 | Open another app with a text field and verify the bubble inserts dictated text. |

## Store Listing Alignment

The screenshots should match the onboarding and Groq-only release scope.

Screenshots to request from design:

| Screenshot | Must show |
| --- | --- |
| 1 | Nudi welcome screen with floating bubble promise. |
| 2 | Groq key setup with encrypted storage reassurance. |
| 3 | Microphone permission explanation. |
| 4 | Floating bubble permission explanation. |
| 5 | Accessibility text insertion explanation. |
| 6 | Practice dictation success screen. |
| 7 | Ready/home screen with start bubble action. |

Store listing copy constraints:

| Area | Requirement |
| --- | --- |
| App name | `Nudi` |
| Short description | `Floating voice dictation for any Android text field.` |
| Category | `Productivity` |
| Do mention | Groq online transcription, BYO key, floating bubble, text insertion at user request. |
| Do not mention | Offline mode, Whisper, local models, model download, works without internet. |
| Privacy policy URL | Required before public release. |
| Support email | Required before public release. |

Possible full-description starter:

`Nudi is a floating dictation button for Android. Open any app, tap a text field, tap the Nudi bubble, and speak. Nudi sends your recording to Groq for transcription using your own Groq API key, then inserts the returned text into the active field. Nudi uses Accessibility only for text insertion at your request and uses display-over-apps only to show the floating bubble.`

## Release Cleanup Checklist

Use this checklist before designing final screens and before Play Store upload.

Product scope:

| Item | Required release state |
| --- | --- |
| App name | User-facing name is `Nudi`. |
| Offline mode | Hidden or removed from release. |
| Whisper references | Removed from onboarding, settings, strings, screenshots, listing, reviewer notes. |
| Transcription mode selector | Removed from release UI. |
| Model download UI | Removed from release UI. |
| Default transcription | Groq online only. |
| Native Whisper build | Ideally excluded from release `.aab`. |

Privacy and trust:

| Item | Required release state |
| --- | --- |
| Privacy policy | Hosted and linked from app/listing. |
| Groq disclosure | Audio sent to Groq is stated plainly. |
| Key storage | Encrypted device storage is stated plainly. |
| Delete/reset key | Available in settings and documented. |
| Logs | No API keys, audio, transcripts, or screen content in logs. |
| Telemetry | None unless disclosed. |

Play Store operations:

| Item | Required release state |
| --- | --- |
| Upload keystore | Created and stored safely. |
| Play App Signing | Enabled. |
| Signed build | `.aab` built and tested. |
| Version code | Incremented for every upload. |
| Store listing | Name, short description, full description, screenshots, feature graphic, icon, category, support email, privacy policy URL. |
| Reviewer notes | Include Groq key path or exact key creation steps. |

## Pre-Public Testing Checklist

Test on a fresh install and after clearing app data.

Functional tests:

| Case | Expected result |
| --- | --- |
| Fresh install flow | User can complete onboarding in order. |
| Valid Groq key | Key saves, validates, and transcribes. |
| Invalid Groq key | Clear error and update path. |
| No internet | Clear Groq/network error and retry path. |
| Mic permission denied | User sees recovery instructions. |
| Accessibility disabled | Bubble can guide user, but insertion is blocked with clear CTA. |
| Overlay denied | Bubble does not start and user sees recovery CTA. |
| Notification denied | Behavior is understood and not confusing. |
| Recording notification | Foreground notification appears while bubble is running. |
| WhatsApp insertion | Dictated text inserts into active field. |
| Gmail insertion | Dictated text inserts into active field. |
| Chrome insertion | Dictated text inserts into active field. |
| Notes insertion | Dictated text inserts into active field. |
| Secure field | Nudi refuses or avoids insertion. |
| Clipboard fallback | If retained, fallback works and clears temporary clip as designed. |

Privacy tests:

| Case | Expected result |
| --- | --- |
| API key logs | No key appears in Logcat or crash output. |
| Audio logs | No audio bytes or file paths with sensitive content are logged. |
| Transcript logs | No transcript text is logged. |
| Screen content logs | No screen text from Accessibility is logged. |
| Transcript storage | No transcript history is persisted unless intentionally designed and disclosed. |

## Stitch Prompt Starter

Use this as a starting prompt when sending the spec to Stitch:

`Design a polished Android onboarding flow for an app called Nudi. Nudi means speak in Kannada. The app is a Groq-only floating dictation button: users tap a floating bubble, speak, Nudi sends the recorded audio to Groq using the user's own Groq API key, then inserts the transcript into the active text field using Android Accessibility. Create native Android screens for welcome, privacy basics, Groq key setup, microphone permission, notification permission, display-over-apps permission, Accessibility text insertion permission, practice dictation, and ready/home. Use the design language I choose, but keep the flow calm, privacy-forward, and Play Store reviewer-safe. Do not mention offline transcription, Whisper, model downloads, or transcription modes anywhere.`

## Open Product Decisions

These should be decided before final design implementation.

| Decision | Options | Recommendation |
| --- | --- | --- |
| Reviewer testing | Temp Groq key, demo mode, or exact Groq setup steps. | Temporary key for first submission unless demo mode is quick to build. |
| Transcript display | Show latest transcript in app or not. | Avoid persistent transcript history for first release. |
| Clipboard fallback | Keep or remove. | Keep only if disclosed and tested; otherwise remove for simpler privacy story. |
| Notification denial | Block setup or allow degraded state. | Prefer allowing setup but require visible status before starting bubble if Android behavior demands it. |
| Offline code | Release flavor or branch. | Exclude Whisper from release `.aab` if feasible before Play submission. |
