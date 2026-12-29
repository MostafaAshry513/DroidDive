# Changelog

## 0.2.0 — DroidDive

- Added OpenAI API compatible mode with local tool-calling loop.
- Added provider settings: base URL, API key, model, speech-to-text model, vision and extra instructions.
- Added `/models` loading with search/filter and manual model entry.
- Added Chat Completions streaming and sentence-level streaming TTS.
- Added provider-neutral AI/Muse labels in notifications, Home, Details and voice status.
- Moved the provider API key to Android Keystore AES-256-GCM storage.
- Added readable provider errors for 401/429/5xx, network failures and malformed responses.
- Added tests for streaming content, streamed tool-call arguments, model listing, provider errors and Keystore-backed settings.
- Renamed the project and fork to DroidDive while preserving Muse mode.
- Added Arabic app localization and README files; expanded the Japanese README.
- Made generic UI copy AI-first and renamed app/avatar classes from MuseDive/Muse to DroidDive/Droid.
