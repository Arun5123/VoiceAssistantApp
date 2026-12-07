# Jarvis — product and engineering specification

Personal-use Android voice assistant (never published). Free and keyless: no paid APIs, and no
user data leaves the phone except plain web searches. Phone: Samsung SM-E066B, Android 16, 3.5 GB RAM.

## 1. Product principles (project manager)

1. **Talk like a person.** Ask, wait, react to the answer. No "sir" on every line, no fixed
   "anything else?". Use the owner's name from Settings now and then.
2. **Confirm before acting on the outside world.** Sending, calling, paying, deleting and changing
   settings always need a clear yes. Reading and suggesting don't.
3. **Understand answers by context.** "send it", "add it" and "play it" mean yes to "Shall I send/add/play…?".
   An unclear short answer gets the question again, never a web search.
4. **Never talk over the user.** Proactive conversations (reminders, check-ins) start only when Jarvis is idle.
5. **Private by default.** SMS, photos, screen text, diary and health data are processed on the phone.
6. **Tamil and English.** Everything understood in both; replies in English unless the user asks for Tamil.

### Acceptance criteria for every feature
- A voice command and at least one natural follow-up (yes/no/later) work end to end.
- Unit tests for parsing/logic; a conversation test (FakeConversation) for each multi-turn flow.
- Works offline where possible; says clearly when it needs network or a permission, and which button to tap.
- No crash without permissions; nothing is sent, called, paid or deleted without a yes.

## 2. Features in this release (batch 5)

| # | Feature | Voice examples | Package |
|---|---|---|---|
| 1 | What did I miss | "what did I miss", "catch me up" | `features/missed` |
| 2 | Place reminders | "remind me to buy milk when I reach home", "…when I leave the office" | `features/geo` |
| 3 | Talking morning | first unlock 5–11 AM: "Good morning! Slept well?" then weather, today's events, kural | `features/morning` |
| 4 | Medicine tracker | "add my BP tablet at 8 am every day", "did I take my medicines today", weekly adherence | `features/meds` |
| 5 | Bill due alerts | evening before a bill from SMS is due: "Your electricity bill of ₹1,240 is due tomorrow" | `features/billdue` |
| 6 | Read a chat | "read my WhatsApp chat with Ravi", "read this chat" (last messages, aloud) | `features/chatread` |
| 7 | Word quiz | next day: "Yesterday's word was serendipity — what does it mean?" | `features/wordquiz` |
| 8 | Personal vocabulary | contact names, nicknames and app names given to the speech recogniser as hints | `features/vocabulary` |
| 9 | Home-screen widget | Talk button, next reminder, water count | `features/widget` |

## 3. Developer APIs (for parallel development)

Feature packages depend only on these, never on each other:

- `features/Feature` — `matches(command)`, `handle(Conversation, command)`, `overridesBuiltIns()`.
- `utils/Conversation` — `reply`, `say`, `ask(question, handler)`, `progress`, `t(ta, en)`, `isYes/isNo` (context-aware), `original()`.
- `features/api/Jarvis` — `converse` (Jarvis-initiated conversation, idle only), `announce`, `notify`,
  `scheduleAt/scheduleDaily/cancel`, `ownerName`, `tamil`, `unreadNotifications`, `screenText`, `ai` (on-device model).
- `features/api/JsonStore` — a feature's own JSON key-value store (included in backups).
- `features/MainThread` — main-thread posting that also works in JVM tests.

Each package also ships an integration spec (manifest entries, registry position, hooks, permissions,
strings) that one integrator applies to the shared files, so packages never collide.

## 4. Senior software engineer: what to add next

1. **Single source of truth for intents.** Command patterns are spread over `SpeechProcessor` and 40+ features; a
   generated routing table plus the existing `RoutingTest` would stop features stealing each other's phrases.
2. **Split `SpeechProcessor` (1,600+ lines)** into Router, Speaker (TTS) and ConversationState. It's the riskiest file to change.
3. **WorkManager instead of hand-rolled alarms** for periodic jobs (leave alerts, bill scans): survives reboots and Doze with retries.
4. **Room database instead of JSON-in-SharedPreferences** for diary, expenses and health history once they pass a few
   thousand records (queries, migrations, no whole-file rewrites).
5. **Instrumented smoke test on the phone** (`connectedAndroidTest`) driving the debug command hook for the top 30 commands.
6. **CI on every change:** unit tests, Robolectric tests, lint, and an APK-size budget (currently 75 MB).
7. **Structured logging with a ring buffer** next to the crash log, so "what went wrong at 9:40?" can be answered.
8. **Permission onboarding screen** with one card per capability (why, toggle, status) instead of scattered buttons.

## 5. AI engineer: what to add next

1. **Intent classification with a small on-device model** (TFLite text classifier trained on the RoutingTest phrases),
   used only when the rules disagree or nothing matches, to reduce "searched Google instead".
2. **Slot filling with the on-device LLM** for free-form requests ("remind me the day before mom's birthday to buy a gift").
3. **Conversation memory:** a short rolling summary of the session, so follow-ups like "and the next day?" resolve.
4. **Retrieval over personal data** (notes, diary, memories) with on-device sentence embeddings: "what did I say about the car loan?".
5. **Better speech for Tamil–English mix:** n-best rescoring with the personal vocabulary, and the language-switch extras on Android 14+.
6. **Answer grounding check:** before speaking a web answer, verify the sentence mentions the question's entity; otherwise offer Google.
7. **Wake-word personalisation:** a few recordings of the owner saying "Hey Jarvis" to tune the threshold and cut false wakes.
8. **Evaluation set:** 300 recorded real requests with expected outcomes, run after every change (accuracy, latency, false actions).

## 6. More feature ideas (backlog)

- Smart replies that learn the owner's style per contact.
- "Plan my day": calendar + reminders + weather into a spoken plan, with "move it to 5" edits.
- Expense insights: "you spent 30% more on food this month", budget alerts by category.
- Family mode: shared shopping list over SMS ("add milk" texted by a family member).
- Travel helper: PNR/flight status from SMS, "when is my train".
- Offline Tamil speech recognition model for no-network use.
- Wear OS tile and Bluetooth headset button to talk.
- Accessibility mode: slower speech, larger text, read every notification automatically.
