# DroidDive for Android

[日本語](README.ja.md) · [العربية](README.ar.md)

**DroidDive is an Android AI agent.** Talk to Muse or any OpenAI API compatible model and let it use your Android phone. In Muse mode DroidDive registers
the phone with your own Muse as a gadget ("DroidDive Android"); in OpenAI mode the phone runs the tool loop itself.
Both modes carry out the same `phone.*` commands through an Android accessibility service: it reads the on-screen
text, taps, swipes, types (Japanese and emoji included) and opens apps.

**[Get DroidDive for Android on GitHub Releases](https://github.com/MostafaAshry513/DroidDive/releases)** · [Design](docs/DESIGN.md) · [Tools](docs/API-REFERENCE.md)

Muse mode requires your own Muse; OpenAI API compatible mode needs only a provider. No ESP32 board is needed. Our
tested same-phone setup uses a Mac and USB once. See below for a community report about pairing without a Mac. See
[Pair with Muse](#pair-with-muse). The app is under development. Check the active screen before asking the selected
model to perform sensitive actions.

**Privacy.** When requested, screen content, screenshots and voice input can be sent to your Muse on Meta's servers
or to the OpenAI API compatible provider you configure. The latest uploaded screen image stays in your Muse until
replaced. Exclude sensitive apps in Details. Pause in the notification or disable DroidDive in Android accessibility
settings to stop control. Keep pairing files, SDK tokens and provider API keys private.

## Features

- **Two AI modes:** pair with your own Muse, or use any OpenAI API compatible provider.
- **Local agent loop:** in OpenAI mode the phone sends Chat Completions tool calls and executes them itself.
- **Android control:** read the screen, tap, swipe, type Japanese and emoji, press keys, open apps and run plans.
- **Voice and text:** talk with streaming replies, or type a request from Home or Details.
- **Model picker:** load `/models`, search and filter the list, or type a model ID directly.
- **Streaming:** Chat Completions responses stream into the UI; voice replies stream sentence-by-sentence to TTS.
- **Secure key storage:** the provider API key is encrypted with Android Keystore AES-256-GCM.
- **No extra hardware:** no ESP32 board, keyboard extension or OCR service is needed.
- **Localization:** English, Japanese and Arabic app and README files.

## How it works

DroidDive exposes the phone as a set of `phone.*` tools through Android's accessibility service. In Muse mode the
Muse VM calls those tools over the gadget link. In OpenAI mode the phone sends the same tool definitions to the
provider's `/chat/completions` endpoint, runs the returned tool calls through `PhoneDispatcher`, and sends the
results back until the model answers. The model never gets direct access to Android APIs; every action goes through
the same guarded command queue.

## Build from source

For the animated avatar, install Android NDK 27.2.12479018 and see [avatar](avatar/README.md). The debug APK and the published APK have different signing keys. Switching between them requires a fresh install and pairing.

Requirements: JDK 17 or newer for the app; JDK 21 for the Robolectric unit tests on Android 36 (`JAVA_HOME` set, or `java` on `PATH`), Android SDK with platform android-36
(`local.properties` with `sdk.dir=…`, or `ANDROID_HOME`).

```sh
./gradlew test assembleDebug
```

The APK is `app/build/outputs/apk/debug/app-debug.apk`. The wrapper downloads its pinned Gradle version; dependency
versions are pinned in `gradle/libs.versions.toml`.

## Install

For the signed build, download the APK from Releases, compare its SHA-256 against the release checksum, then open the APK on your phone. The following debug instructions are for developers.

Android 8.0 (API 26) or later. Screenshots need Android 11, the keyboard-independent typing method Android 13.

- With a USB cable and developer options on: `adb install -r app/build/outputs/apk/debug/app-debug.apk`.
- Or copy the APK to the phone and open it (allow "Install unknown apps" for the file manager when asked).

On Android 13 and later, an app installed outside Google Play cannot turn on its accessibility service until you
allow it: Settings › Apps › DroidDive › ⋮ › **Allow restricted settings**. The setup screen says so at that step.

## Set up (in the app)

1. **Welcome**.
2. **What DroidDive reads, and why**: read it and tap **Agree** (nothing is turned on before this).
3. **Accessibility**: turn on DroidDive in Settings › Accessibility.
4. **Microphone** and 5. **Notifications**: allow both.
6. **Keep running in the background**: choose "Don't optimise" / "Unrestricted" for DroidDive.
7. **Connect your AI**: pair with Muse, or choose **OpenAI API compatible** and configure a provider.
8. **Your avatar**. Tap it to talk or hold to hide without disconnecting. Drag to either side to
   leave just the face visible. Tap the face to restore it. The **DROID** Quick Settings tile and the home
   screen switch show or hide it without starting the microphone. You can also talk using the notification,
   the optional accessibility shortcut or the digital assistant.
9. **Start**: the link starts and stays on, with a notification showing its state, **Talk**, **Pause** and
   **Quit** (and **Stop** while the AI is working).

Press the talk button, speak, and the selected AI acts on the phone; the screen you are on stays as it is. When it
finishes you get its last answer, or "Done ✓". **Details** shows each setup item, the AI connection, the last
commands (name, result and how long each took; never screen text) and the list of apps DroidDive must never read or touch.

In Muse mode, new voice requests share one dedicated Muse side chat on this installation. Restarting the app or
reconnecting keeps the same chat. Clearing app data or reinstalling starts a new one. Existing main chat messages
stay where they are.

**PayPay** — When DroidDive detects a PayPay window, it turns off its own accessibility service and stops the link. If PayPay still shows a restriction, reopen it. After payment, tap the notification or go to Settings → Accessibility → DroidDive to turn it back on.

## Use any OpenAI API compatible model

Muse mode stays the default. To use another model, open **Details → AI provider**, choose
**OpenAI API compatible**, and enter a base URL and API key. Tap **Load models** to read the provider's
`/models` list, then search or filter it and choose a model. The model field stays editable for providers
that do not implement `/models`. The phone runs the tool loop locally: the model calls the same `phone.*`
tools through Android's accessibility service. No provider is baked in as a default.

Examples: OpenAI, OpenRouter, Groq, DeepSeek, Together, Ollama, LM Studio, vLLM and Gemini's
OpenAI API compatible endpoint. The provider needs **Chat Completions tool calling**; a plain text-only
endpoint gives chat but no phone control.

- **Text:** tap **Type** on Home, or **Details → Type a request**. Replies stream into the screen as they arrive.
- **Voice:** set a speech-to-text model (for example `whisper-1`) and use the normal Talk button. Replies stream
  sentence-by-sentence to Android's text-to-speech, then the remainder is spoken at the end.
- **Vision:** optional. Leave it off to send screen text only; turn it on for models that accept images.
- **Model loading:** **Load models** requires both the base URL and API key. For a local server with no key,
  type the model ID directly.
- **Key storage:** the API key is encrypted with an Android Keystore AES-256-GCM key. A plaintext key from an
  older build is migrated once and removed from the settings file.
- **Errors:** 401, 429, 5xx, timeouts, empty model lists, malformed JSON and malformed tool arguments surface as
  readable errors instead of silent failures.
- **Provider-neutral labels:** notifications, Home, Details and voice status say **AI** in OpenAI mode and
  **Muse** in Muse mode.

Muse pairing is not required in this mode. Switching back to **Muse** restores the existing link.

## Changes in this fork

See [CHANGELOG.md](CHANGELOG.md) for the versioned list.

- Added an **OpenAI API compatible** mode that runs the tool loop on the phone.
- Added a provider screen with **Muse** and **OpenAI API compatible** as equal buttons.
- Added **Load models** from `GET /models`, with search/filter and manual model entry.
- Added **Chat Completions streaming** and **sentence-level streaming TTS**.
- Added provider-neutral **AI/Muse** labels across notifications, Home, Details and voice status.
- Moved the API key to **Android Keystore** AES-256-GCM storage.
- Added readable provider errors and tests for 401/429/5xx, network failures and malformed responses.
- Renamed the project to **DroidDive** while preserving the existing Muse mode.
- Added tests for streaming content, streamed tool-call arguments, model listing and provider settings.
- Added Arabic app localization (`values-ar`) and [README.ar.md](README.ar.md); updated the Japanese README.
- Made generic onboarding and Home copy AI-first; Muse is now one provider mode inside DroidDive.
- Renamed app-level classes and avatar internals from MuseDive/Muse to DroidDive/Droid; the package and application ID remain for update compatibility.

## Pair with Muse

### Muse Pair QR (0.1.2+)

1. Choose **Mac** or **Windows** in DroidDive. On your computer, download Muse Pair for [Mac](https://museearth.ai/download/muse-pair) (`Muse-Pair-macOS.dmg`) or [Windows](https://museearth.ai/download/muse-pair-windows) (`Muse-Pair-Windows.zip`), turn Bluetooth on, open Muse Pair, and choose **DroidDive**.
2. Enter your [SDK token](https://gadgets.muse.ai/settings/sdk-tokens) (`mgst_…`) in Muse Pair (a token link is also shown in Muse Pair). In Muse → Settings → Devices, add the device shown by Muse Pair to display the mobile QR code.
3. Scan the private QR code in DroidDive with Google Play services. Never share or capture it. Android hardware verification is pending.

For the following methods choose **USB, Bluetooth or pairing file**.

**Muse on this phone.** Connect the phone to a trusted Mac by USB for the first setup. Follow the [Mac relay instructions](mac-relay/README.md) to register through Muse on this phone without transferring a pairing file.

### No Mac? Ask Muse about your setup (advanced)

One user reported pairing without a Mac after giving Muse SSH and Android Debug Bridge (ADB) access. We have not reproduced this. The host, connection method and commands are unknown. This is not a built-in pairing mode or a confirmed phone-only setup.

Start by asking Muse **without granting access**:

> Can you help me pair DroidDive on Android without a Mac? First explain what devices and permissions you need, what each command does, and how to revoke access. Wait for my approval before making changes.

SSH and ADB can give broad control over a computer and phone. Only use devices you control. Review each step, keep debugging off the public internet and never paste private keys, SDK tokens or pairing files into chat. Verify the linked Muse in DroidDive. Even if setup fails, revoke temporary SSH access, remove ADB authorizations and turn off any debugging you enabled.

### Pairing file

The pairing script lives in MuseDive for iPhone's repository,
[github.com/notef-neighbor/musedive-iphone](https://github.com/notef-neighbor/musedive-iphone). It needs a Mac
with Bluetooth and `swiftc` (Xcode or the Xcode Command Line Tools: `xcode-select --install`). In a clone of that
repository:

```sh
git clone https://github.com/notef-neighbor/musedive-iphone.git && cd musedive-iphone
bash Scripts/muse-pair.sh --token-file /path/to/sdk-token --out ~/muse-pairing-android.json
```

Add the gadget in the Muse app when the script asks, then copy the file to the phone (for example
`adb push ~/muse-pairing-android.json /sdcard/Download/`) and choose it in **Pair with Muse › Choose pairing file**.
DroidDive checks it with Muse, keeps it encrypted with the Android Keystore and offers to delete the copy. Use a
new file for this phone: reusing the iPhone's file makes the two phones keep pushing each other off Muse. Never
commit or share the file; it holds Muse tokens.

**Bluetooth (built, untested).** When the Muse app runs on another phone or tablet: paste your Muse SDK token,
tap **Start Bluetooth pairing**, then add a gadget in the Muse app on the other device.

## Tests

```sh
./gradlew test                       # protocol, commands, plans, cues and OpenAI client/agent tests on the JVM
ANDROID_SERIAL=emulator-5554 ./gradlew :app:connectedDebugAndroidTest   # on an emulator (android-35 image)
```

The JVM tests also cover OpenAI Chat Completions streaming, streamed tool-call arguments, `/models` parsing,
provider HTTP errors, the local agent loop, and Keystore-backed provider settings. The instrumented tests turn on
the accessibility service themselves and drive a debug-only test screen: reading texts and bounds, password fields,
taps, typing Japanese and emoji, Enter, swipes, keys, screenshots, plans, opening apps and Home. Run them on an
emulator, not on your own phone (they change accessibility settings).

## Layout

See [docs/STRUCTURE.md](docs/STRUCTURE.md).

## License

Apache License 2.0 ([LICENSE](LICENSE)). Parts are translated from Meta's Muse Gadget SDK; see [NOTICE](NOTICE)
and [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).
