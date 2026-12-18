# اقرأ لي – IQRA LI (Android)

Native Android starter for an Arabic read-aloud assistant.

## Included in this build
- Arabic-first app screen with text input and Android TextToSpeech playback.
- Android share target: send selected text to اقرأ لي from apps that support text sharing.
- `PROCESS_TEXT` target where the source app exposes Android's text-processing action.
- Accessibility service that listens for text-selection events and reads the exposed selected range.
- Optional floating shortcut bubble (requires the user to grant display-over-other-apps permission).
- Open a plain-text file from device storage.
- Adjustable speech rate, using the Arabic voices installed on the device.
- GitHub Actions workflow to build a debug APK and publish it as a workflow artifact.

## Important limitations (not hidden)
- Android does not let an ordinary app reliably select arbitrary text inside every other app. Accessibility can read only content exposed by the source app; some apps, secure screens, and custom views do not expose selected text.
- The floating bubble currently opens the reader app; it is not yet a drag-to-select overlay and does not capture screen pixels.
- OCR for photos/screen regions, PDF/EPUB/DOCX parsing, a persistent media notification, and cloud neural voices are not implemented in this version.
- Android TextToSpeech uses the voices installed on the device. Human-like neural voices require a separately licensed speech provider and may need internet access.

## Build APK
Open this folder in Android Studio (JDK 17, Android SDK 35), sync Gradle, then run `assembleDebug`.

Alternatively, push the project to a GitHub repository. The included workflow builds `app-debug.apk`; download it from the Actions run's Artifacts section.

## First-run setup
1. Install the APK.
2. Open اقرأ لي and enable its Accessibility service in Android Settings.
3. Grant display-over-other-apps permission, then return and enable the floating shortcut.
4. In a supported app, select text and choose the system's اقرأ لي / process-text action, or share text to اقرأ لي. Automatic reading from selection depends on the source app exposing the selected text event.
