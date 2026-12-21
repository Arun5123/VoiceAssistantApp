Jarvis is a personal-use Android voice assistant, private by default (no data leaves the phone, keyless, free). No paid APIs are used, and no user data leaves the phone except for plain web searches. It supports both English and Tamil.

Tech stack: Android (Java/Kotlin), Gradle, Android SDK.
Folder structure:
- `features/`: Contains feature modules (e.g., `missed`, `geo`, `meds`, `billdue`, `chatread`, `wordquiz`, `vocabulary`, `widget`).
- `utils/`: Helper utilities.
- `features/api/`: Core Jarvis interfaces (Jarvis, JsonStore, MainThread).
- `scripts/`: Build and utility scripts.
- `docs/`: Documentation and specs.

Key modules: `features/` (feature implementations), `features/api/` (APIs).
How to run/test: Use `./gradlew` for builds and tests.
Conventions:
- Confirmation required for critical actions (send, call, pay, delete).
- Privacy-first: SMS, photos, etc., processed on-device. No paid APIs are used, and no user data leaves the phone except for plain web searches.
- Conversations are multi-turn and context-aware.

Known issues: Many bugs tracked in `docs/JARVIS_SPEC.md`.

TASKS:
- [x] [tester] Finalize project documentation and remove temporary test artifacts.
- [ ] [architect] Single source of truth for intents (routing table).
- [ ] [developer] Split `SpeechProcessor` (1,600+ lines).
- [ ] [developer] Migrate to WorkManager for periodic jobs.
- [ ] [developer] Migrate to Room database for large data.
- [ ] [tester] Add instrumented smoke tests (`connectedAndroidTest`).
- [ ] [devops] Enable CI for unit/Robolectric tests, lint, and APK budget.
- [ ] [security] Structured logging with ring buffer.
- [ ] [docs] Permission onboarding screen implementation.
