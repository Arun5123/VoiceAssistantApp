# Jarvis - Product and Engineering Specification

Jarvis is a personal-use Android voice assistant designed to be private, free, and keyless. No paid APIs are used, and no user data leaves the phone except for plain web searches. It supports both English and Tamil.

## Tech Stack & Architecture
- **Language:** Kotlin (implied by Android project structure)
- **Environment:** Android 16, 3.5 GB RAM.
- **Key Modules:
    - features/: Contains modularized features (e.g., missed, geo, morning, meds, billdue).
    - utils/Conversation: Manages conversation flow (reply, say, ask).
    - features/api/Jarvis: Core API for features to interact with the system.
    - features/api/JsonStore: Key-value storage per feature.
    - features/MainThread: Main-thread utilities.
    - SpeechProcessor: Central command router and conversation state manager.
- **Conventions:** Features must depend only on API packages, not on each other. Every feature must have a conversation test (FakeConversation).

## How to Run & Test
- Build and run using ./gradlew.
- Run unit and JVM tests via Gradle.
- Integration tests use FakeConversation for multi-turn flow verification.

## Known Issues
- SpeechProcessor is large (1,600+ lines) and needs splitting.
- Intent matching is currently fragmented across features; needs centralized routing.

TASKS:
- [ ] [developer] Split SpeechProcessor into Router, Speaker, and ConversationState.
- [ ] [architect] Implement a centralized routing table for intents.
- [ ] [developer] Transition JsonStore to Room database for high-volume data (diary, expenses, health).
- [ ] [devops] Setup CI with unit tests, lint, and APK-size budget.
- [ ] [tester] Implement instrumented smoke tests for top 30 voice commands.
- [ ] [security] Audit permission usage and implement onboarding UI.