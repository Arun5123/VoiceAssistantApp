# Project Memory: VoiceAssistantApp

## Purpose
A private, keyless Android voice assistant for personal use, prioritizing user privacy, offline processing, and human-like conversation. No paid APIs are used, and no user data leaves the phone except for plain web searches. It supports both English and Tamil.

## Tech Stack
- **Language**: Kotlin
- **Architecture**: Modular feature-based architecture.
- **Environment**: Android 16, 3.5 GB RAM.
- **Persistence**: JSON-based storage (migrating to Room).
- **Background Tasks**: WorkManager.
- **AI/ML**: On-device TFLite models for intent classification and speech processing.

## Structure
- `features/`: Modularized features (e.g., `features/missed`, `features/geo`, `features/meds`).
- `features/api/`: Shared interfaces for features (e.g., `Jarvis`, `JsonStore`, `Conversation`).
- `utils/`: Core shared utilities.
- `docs/`: Comprehensive product and engineering specifications.
- `scripts/`: Build, verification, and smoke testing scripts.

## Conventions
- Features must be modular and depend only on `features/api/` (not each other).
- All actions on the "outside world" (calling, paying, etc.) require explicit confirmation.
- Keep the user's name from Settings, prioritize Tamil and English support.

## Known issues
- `SpeechProcessor` (1,600+ lines) needs refactoring into Router, Speaker (TTS), and ConversationState.
- Intent classification needs migration to an on-device model to reduce reliance on web search.
- Periodic jobs need migration to `WorkManager` for reliability.
- JSON-based storage for large datasets (diary/expenses) needs migration to Room.

TASKS:
- [ ] [developer] Split SpeechProcessor into Router, Speaker, and ConversationState
- [ ] [architect] Implement a centralized routing table for intents
- [ ] [developer] Transition JsonStore to Room database for high-volume data (diary, expenses, health)
- [ ] [devops] Setup CI pipeline with unit/Robolectric tests and APK size monitoring
- [ ] [tester] Implement instrumented smoke tests for top 30 voice commands using FakeConversation for multi-turn flow verification
- [ ] [security] Audit permission usage and implement onboarding screens
