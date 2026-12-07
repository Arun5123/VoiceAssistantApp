# Other packages

Packages with no voice feature of their own, or support code that other features use. Nothing here is
spoken directly except where a row says so.

| Package | What it is | Key classes | Voice |
|---|---|---|---|
| `api/` | The developer API for feature packages: the one place a feature gets core services (Jarvis, JsonStore, PhoneEvents) | `Jarvis`, `JsonStore`, `PhoneEvents` | none |
| `durability/` | Keeps stores intact: checksums, atomic writes, self-heal from the old copy, a password-encrypted backup file (PBKDF2-SHA256 310k rounds, AES-256-GCM) that is hashed before restore, a data health report | `AtomicFile`, `StoreChecksum`, `StoreSelfHeal`, `BackupArchive`, `BackupCrypt`, `DataHealth` | "survival" phrases in safety-and-privacy.md |
| `honesty/` | Freshness and source health: old prices are said to be old; alerts never fire on stale data; encyclopedia sanity gate; back-off when a source keeps failing | `Freshness`, `AlertWatch`, `SourceHealth`, `WikiGate`, `Sources`, `SelfTest` | answers from markets, trader, knowledge |
| `perf/` | Memory-pressure guard for the 3.5 GB phone: heavy work (shopping scans, inbox sweeps, OCR, model loads) asks first. On a trim signal it frees the language model, the voice-ID model and open translation packs (they reload on next use). OCR (camera, easy read, document scan) and photo labelling mark themselves in use, and the language model does not load meanwhile. The wake word is never checked | `MemoryGuard` | says "low memory, try again in a moment" |
| `ai/` | On-device language model (MediaPipe tasks-genai, Qwen2.5-0.5B quantised, per the roadmap). Used for open-ended "ask the AI" and message rephrasing. Downloaded from Settings on Wi-Fi | `AskAiFeature` | "download the ai", "set up on device ai", "install the offline ai model", "ask the ai write a birthday wish for my sister" |

## Notes
- `honesty/` and `durability/` are the rules behind "could not confirm", "as of <date>" and backup safety.
- `api/` is what a new feature should import. Core classes (utils, services, activities) are listed in FOR-AGENTS.md.

## Settings and permissions
- Model download: Settings > on-device AI, on Wi-Fi.
- Storage: durability writes only inside the app's files; encrypted backups (.jvbk) go to Downloads (see phone-setup). Android cloud backup is off.

## Known limits
- The on-device model can refuse when memory is low, or while OCR or photo labelling is loaded (perf/MemoryGuard); "ask the AI" then falls back to rules.
- Voice-ID loading is never refused for memory (a check that cannot run lets the speech through, which would weaken voice lock); it is only freed on a trim signal. The always-used Tamil/English translators in `assist/LanguageTools` are not released.
- Incoming SMS: one receiver (`receivers/SmsInbox`) parses each SMS once and hands it to find-my-phone, call-assistant replies, the money book (ledger, companion) and expenses, in that order; one failing handler does not stop the others.
- Backup restore replaces live files only after every entry is hashed; a bad file or a wrong password is refused (nothing restored). Old plain .zip backups still restore. GCM decryption holds the whole file in memory while it checks it.
- `honesty/` cannot make a source fresher; it only says how old it is.
