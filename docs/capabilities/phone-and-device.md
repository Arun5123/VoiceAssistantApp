# Phone and device

## What it does
- **Device controls (device, device_status):** ringer, Do Not Disturb, brightness, screenshot, lock, home, back, recents,
  power menu, storage, RAM, battery health, Wi-Fi and network status.
- **Phone switches and apps (phone):** hotspot, NFC, airplane mode, battery saver, dark mode, location, settings pages,
  rotate, screen timeout, camera, split screen, opening apps, data usage, clipboard. Android won't let apps flip most of
  these; Jarvis opens the right switch.
- **Phone health (phonehealth):** storage, battery, app caches, heavy and unused apps, big files; "fix it" with a yes.
- **Screen reading (screen):** reads the app in front, in parts, or gives a short summary. Never a bank, UPI, password-manager or
  authenticator app, and never a password field (safety-and-privacy.md, "Never read").
- **Camera and vision (vision, docscan):** reads text, scans a QR code, translates a sign, scans a document to PDF.
- **Photos (photos):** finds photos by date and by on-phone labels; "on this day" shows photos and notes from past years.
- **IR remote (irremote):** TV and AC through the phone's IR blaster (anchored phrases only).
- **Home-screen widget (widget):** add, refresh, remove the Jarvis widget.
- **Wake word (wakeword):** trains "Hey Jarvis" to your voice and trigger level; "reset my wake word".
- **Neural TTS voices (ttsvoices):** downloads high-quality offline Sherpa-ONNX VITS voices for Tamil, English, Hindi,
  Kannada, Gujarati, and Punjabi on Wi-Fi, plays them offline via `AudioTrack`, and falls back to Android system TTS.
- **Wake-word energy gate (wakegate, batch 16, OFF by default):** a battery saver inside `services/WakeWordEngine`:
  the wake-word models are skipped on silence and steady noise (fan, AC); when sound comes back the skipped audio
  (up to 2.56 s) is caught up first, so the start of "Jarvis" is never cut and scores match the ungated engine. Turned
  on only after the owner's recorded clips pass the false-reject check (`.jarvis-work/batch16/WAKEGATE-CLIPS.md`).
- **Bluetooth and car triggers (triggers):** reminders and driving mode when a device connects.
- **Plan balance:** in bills.md.

## Say (exact, from FeatureExamples)
| Owner | Phrases |
|---|---|
| device_status | "battery health", "network status", "is my phone hot", "stop dnd" |
| device | "go back", "go home", "power menu", "screen off" |
| phone | "turn on hotspot", "nfc off", "book a cab", "order biryani on Swiggy" (the phone feature owns "order <dish>") |
| phonehealth | "how's my phone", "free up space", "what's draining my battery", "unused apps", "clear cache", "phone health check" |
| screen | "read the screen", "read this page", "summarise this", "read it to me" |
| vision | "translate this sign", "read this text", "scan a QR code", "scan and pay" |
| docscan | "create a pdf", "scan this to pdf", "make a pdf of this page" |
| photos | "photos of the beach", "find pictures of my dog", "show photos from last Sunday" |
| on this day | "on this day", "my memories from this day", "stop the on this day mentions" |
| irremote | "turn off the TV", "TV volume up", "turn off the AC", "does my phone have an IR blaster" |
| widget | "add the Jarvis widget to my home screen", "refresh my widget", "remove the widget" |
| wakeword | "reset my wake word", "train my wake word", "tune hey jarvis to my voice" |
| ttsvoices | "open neural voices", "download tamil neural voice", "neural voice status", "use neural voice", "use system voice" |
| triggers | "which Bluetooth devices do I have", "this is my car Bluetooth", "when I connect to my car start driving mode" |

## Code (packages)
`features/device/` (DeviceEarly, Device), `features/phone/`, `features/phonehealth/` (18 files), `features/screen/`,
`features/vision/` (VisionActivity), `features/docscan/`, `features/photos/`, `features/irremote/`, `features/widget/`,
`features/wakeword/`, `features/wakegate/` (EnergyGate, GateFeeder; ClipCheck and WavClip are the JVM-only clip check),
`services/WakeWordEngine` (models plus reused buffers; switch `ENERGY_GATE_DEFAULT`, pref `wake_word/energy_gate`),
`features/tts/` (`NeuralTtsEngine`, `TtsVoiceCatalog`, `TtsModelStore`, `TtsDownload`, `TtsVoicesFeature`, `TtsVoicesActivity`),
`features/triggers/`, `services/FloatingWidgetService` (bubble, see ui.md).

## Settings and permissions
- **Accessibility** (Jarvis, ON): screen reading, phone health checks, switch taps where allowed.
- **Usage access** (Settings > Apps > Special access > Usage data access > Jarvis): app hours and phone health.
- CAMERA (vision, docscan, flashlight), READ_MEDIA_IMAGES (photos), READ_MEDIA_VIDEO and READ_MEDIA_AUDIO (phone health),
  TRANSMIT_IR (IR remote; the phone must have an IR blaster), BLUETOOTH_CONNECT (triggers), WRITE_SETTINGS (brightness
  and similar), REQUEST_DELETE_PACKAGES (uninstall prompts, always confirmed on screen).
- Wake word uses RECORD_AUDIO and a foreground service with microphone type.

## Known limits
- IR remote works only on phones with an IR blaster; codes for each TV or AC model are unverified.
- Android blocks apps from changing hotspot, NFC, airplane and similar switches; Jarvis opens the page instead.
- Screen reading and photo labels depend on the app's accessibility tree and on-phone models.
- Energy gate: off until the clip check passes on the owner's recordings; with it off the engine runs every chunk as
  before. Its per-session figures are in logcat (tag WakeWord, "gate on: ...") and `WakeWordEngine.lastGateSummary()`.
- Wake word can be stopped by battery optimisation or Doze; "are you listening" and the survival checks are in safety-and-privacy.md.
- Phone health "fix it" and uninstalls ask first (per source comments); the final uninstall confirmation is on screen.
