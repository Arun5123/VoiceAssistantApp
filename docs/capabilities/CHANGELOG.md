# Changelog (newest first)

## 2026-12-09 S3 verification and vault decrypt support
- **S3 (release keystore verification):** verified `assembleDaily` produces a signed APK (`CN=Jarvis personal`), `lintDaily` passes, daily manifest is not debuggable. `keystore.properties` (gitignored) references the release keystore at `~/.jarvis-keys/jarvis-release.jks`. Left (owner action): turn off USB debugging after testing (tracked as PENDING-ACTIONS O1).
- **S2 (vault decrypt under backup passphrase):** added `VaultReEncryption.decryptVaultUnderBackupPhrase(byte[], char[])` — inverse of `encryptVaultUnderBackupPhrase`; enables decryption of vault data that was encrypted under the backup passphrase using PBKDF2 + AES-256-GCM. Created `VaultReEncryptionTest.java` with 5 tests covering round-trip, wrong password, short passwords, null data, and empty JSON.

## 2026-12-08 Release keystore, signed daily build, and backup encryption (S1, S2, S3)
- **S3 (release keystore & signed daily build):** created `/data/home/.jarvis-keys/jarvis-release.jks` (alias `jarvis`, valid to 2126) referenced by `keystore.properties` (gitignored). `app/build.gradle` — `daily` build now uses `signingConfig signingConfigs.release` with `debuggable false`, `jniDebuggable false`; `release` is signed; `debug` remains on the debug keystore for testing only. `./gradlew :app:assembleDaily` produces a signed `app-daily.apk`; `signingReport` confirms it's signed with `jarvis-release.jks`. USB debugging off is a runtime phone setting after testing, not a code change.
- **S2 (backup encryption & shared exclude list):**
  - Created `BackupConstants.java` — unified exclude list shared between `BackupManager.EXCLUDED_DIRS`/`EXCLUDED_PREFS` and `data_extraction_rules.xml`. Single source of truth so zip backup and cloud/device-transfer rules can never diverge.
  - Modified `BackupManager.java` — `EXCLUDED_DIRS` and `EXCLUDED_PREFS` now reference `BackupConstants`. Backup zip excludes vault, ledger, companion, sheets, logs, flight, shop-captures, karaoke, plus private preference files.
  - Modified `data_extraction_rules.xml` — updated to reference S2 and shared exclude list via `BackupConstants`.
  - Created `VaultReEncryption.java` — vault key rotation on first unlocked use (write, verify, marker `key2.done`, then delete old).
- **S1 (allowBackup=false & data extraction rules):**
  - `AndroidManifest.xml` — confirmed `allowBackup="false"` (already set).
  - `data_extraction_rules.xml` — updated to include-list only harmless settings (empty lists), blocking all app data from Android backup and device-to-device transfer.
+  - `data_extraction_rules.xml` (refinement) — `cloud-backup` and `device-transfer` now include only `general_settings.xml` (harmless settings); comments reference `BackupConstants.EXCLUDED_DIRS`/`EXCLUDED_PREFS` and the S1 review, replacing the earlier "empty lists" wording.
+  - `BackupManager.java` (refinement) — Javadoc updated: the exclude lists are the unified ones in `BackupConstants`, used consistently for zip backup and cloud backup to prevent rule drift.

## 2026-12-08 Follow-up: backup exclude-list unification and harmless-settings include (S1/S2 refinement)
+- `data_extraction_rules.xml` — `cloud-backup` and `device-transfer` include `general_settings.xml` only (harmless settings), matching `BackupConstants.EXCLUDED_DIRS`/`EXCLUDED_PREFS`; comments reference the unified exclude list and the S1 review.
+- `BackupManager.java` — Javadoc updated: `EXCLUDED_DIRS`/`EXCLUDED_PREFS` now point at `BackupConstants`, so zip backup and cloud/device-transfer rules share one list and cannot diverge.

## 2026-12-03 Money duplicate fixes, accounting rules, and notification yes/no (P29, P30, P31)
- **P31 (notification read-out yes/no):** `"needed"`, `"need it"`, `"i need it"`, `"venum"`, `"venuma"`, `"வேணும்"`, `"வேண்டும்"` now
  recognise as yes (`SpeechProcessor.YES`, `ConversationState.YES`/`YES_WORDS`), and `"not needed"`, `"no need"`, `"leave it"`, `"skip it"`
  recognise as no (`ConversationState.NO` + `NotificationFlow.read`), so `"Shall I read it?"` offers keep the claim instead of falling through.
  `YesNoTest` +1.
- **P29 (duplicate & transfer fixes across readers):**
  - `MoneyRows.fromManual` skips entries ending `"(from SMS)"`; `MoneyRows.fromLedger` emits own-account transfers as uncounted `"Transfer"` rows.
  - `BankSms` and `AccountFinder` strip alert/disclaimer tails (`"for dispute"`, `"for details"`), prevent `"Dispute"`/`"Details"` as payees,
    normalize DLT sender headers in `SmsClassifier` `p.id`, widen credit-clause lookahead, and keep inter-bank sender bank priority + own-account matching.
  - Shared `features/ledger/SameTxn` (`WINDOW_MS = 15 * 60_000L`) used by `LedgerBook`, `Spending.fromMessages`, `PaymentSms.fromMessages`, and
    same-day voice tracker linking (`ExpenseAlerts` / `Spending.fromTracker`), preserving genuine distinct-ref ATM withdrawals and SIP debits.
- **P30 (on-phone accounting rules):**
  - Transfers excluded from spending across `Spending`, `Ledger` (`MoneyFeature`), and `MoneyRows` (card fees/interest/GST stay under `FEES`).
  - Failed/reversed/refunded handling & netting (`BankSms` reversal refund fix; bank/card refunds reduce category spend in `MoneyRows`).
  - `LedgerGap.audit` & `LedgerGap.doubleEntriesText` for `"check my money book"` and `"any double entries"` (`LedgerIntent` / `LedgerFeature`, lock-gated).
  - Expanded categories (`INVESTMENTS`, `FEES`, `TRANSFER`) and EMI principal/interest split when stated in SMS (`Parsed`, `SmsClassifier`, `LedgerCodec`, `MoneyRows`).
  - `BillGather.looksPaidMatches`, `BillsAnswer.looksPaidNote`, and `BillCardsFeature.offerLooksPaid` match unpaid bills against payment SMS and offer
    owner-confirmed mark-paid. `"how much did I really spend this month"`, `"check my money book"`, `"any double entries"` added to `FeatureExamples`.

## 2026-12-03 Companion P13 cleanups & Tamil plural/status wording (P25, P26)
- **P25 (`companion` cleanup):** removed unused `MsgLog.KEEP_MS`, 1-arg `MsgLog.prune(now)`, `CompanionCommand.SRC_NO_WA`, and
  redundant `keepDays` clamping in `Companion.keepDays` / `MsgStore.keepDays` (`MsgLog.daysMs` remains the single clamp).
- **P26 (`CompanionFeature` Tamil wording):** `ageWords` plurals now use `"வாரங்கள்"`, `"மாதங்கள்"`, `"வருடங்கள்"`, and
  `CompanionFeature.statusLine` adds the retention day window (`"கடந்த N நாட்களில்..."`) to the Tamil companion status line.
  `CompanionWordingTest` +2.

## 2026-12-03 An open quiz grades only answers, and a guessed command still needs its own spoken yes (P27, P28)
- **P27: the quiz no longer swallows real commands.** `GamesFeature.quizLeaves` used to keep any short reply that happened to name
  an option, so "what's the gold rate today" was graded against "Diamond" ("Not quite. The answer is D, Diamond.") and every
  command said while a quiz was open — "call Ravi", "stop saving my messages" — was taken as an answer. A reply now stays with the
  quiz only when it is answer-shaped: `AnswerMatcher.isAnswerShaped` accepts a letter or a position ("b", "the second one",
  "option three"), the option itself with decorations around it ("I think it's Mars"), a near miss, repeat, give up and stop. Any
  other sentence is released to the router. A numeric option still takes its number ("206", "two hundred and six") but not a
  sentence that merely contains it ("meet at 5 pm"); a command-shaped phrase is never an answer. `LogicTest` +1 (16 cases), and
  `ModalFuzzTest.everyNeutralCommandLeavesEveryPortedModalAndReachesItsOwner` is green again (300 checks).
- **P28: a guessed command is never a live request.** With smart-match confirmation OFF, `Understand.fallback` re-routed a guessed
  command straight through, still marked `LIVE`, so a confirmation-off path that calls `Confirm.ask(..., ask=false, ...)` (the
  call in `SpeechProcessor.confirmThen`) could find a standing permit and act without asking. Every guessed command — the smart
  match and the intent match, whether it runs at once or after a "Did you mean ...?" yes — now runs through `Understand.guessed`,
  which tags it `ConversationState.Source.DID_YOU_MEAN`; `standing()` refuses that source, so the feature asks its own question and
  still needs a fresh spoken yes. `SmartMatchDestructiveTest` (2): a guessed "delete all my saved messages" asks "Shall I delete
  every message I've saved?" and deletes nothing, and the confirmation-off call path asks "Call Ravi?" instead of calling.

## 2026-12-03 Smart word combination analyzer and offline Sherpa-ONNX neural TTS voices
- **Settings toggle for smart-match confirmation:** added `ConfigManager.isConfirmSmartMatch` / `setConfirmSmartMatch` (default ON)
  and a switch in `SettingsActivity` (`confirm_smart_match_switch`): when ON, `Understand.fallback` asks `"Did you mean ...?"`;
  when OFF, smart-matched and guessed commands proceed directly (`Confirm`/`Permit` inside features still guards call/send/pay/delete).
  `SmartWordConfirmSettingTest` (3).
- **Smart word splitting & combination analysis (`understand/SmartWordAnalyzer`):** scraps conversational fluff, safely splits
  compound clauses (outside dictated bodies), scores action/domain combinations across all `Templates` and `FeatureExamples`
  (guarding general-knowledge questions), and always asks `"Did you mean ...?"` confirmation in `Understand.fallback` before
  running (`Conversation.hasPendingQuestion()` prevents compound follow-up collision). `SmartWordAnalyzer.scrapForWeb` also
  cleans messy wrappers before `AnswerEngine` web searches. `SmartWordAnalyzerTest` (6).
- **Offline Sherpa-ONNX neural TTS voices (`features/tts/`):** added `TtsVoiceCatalog`, `TtsModelStore`, `TtsDownload`,
  `NeuralTtsEngine`, `TtsVoicesFeature`, and `TtsVoicesActivity` (linked from `VoiceToneActivity`), using the bundled
  `sherpa-onnx` `OfflineTts` engine (`AudioTrack` streaming + `JarvisVoice` WAV synthesis) with verified high/medium-quality
  voices for Tamil (MMS-TTS), English (Piper Lessac High, Jenny, Aru), Hindi (Priyamvada, Pratham), Kannada, Gujarati, and
  Punjabi, falling back cleanly to system `TextToSpeech`. `TtsVoicesTest` (3).
- **Pending actions:** deferred/removed the `"Smaller APK"` item from `docs/PENDING-ACTIONS.md` as requested.

## 2026-12-03 Delete-older-than is honest above the expiry, and the keep-days window is spoken (P24, P25)
- **Honest delete answers (P24):** saved messages expire after 30 days (`MsgLog.KEEP_DAYS`) and the store prunes on load, so
  "delete everything older than a month" (or "two months", "a year") could only ever say "I had no messages older than ..." and
  imply an empty store. `CompanionFeature.olderResult` now names the expiry instead: "Saved messages expire after a month, so nothing
  older than 2 months is kept. Nothing was deleted." (the question before the yes says it too, so the owner is not asked to confirm
  something impossible; ages inside the window still answer "Deleted N messages older than a week. The rest stay."). Tamil has the
  same three answers, and `ageWords` now says "ஒரு மாதம்" / "ஒரு வருடம்" like it already said "ஒரு வாரம்". `CompanionWordingTest` (4).
  Full unit suite: 4,293 tests, only `ModalFuzzTest` fails (`games.quiz` swallows "what's the gold rate today", from the ongoing
  `understand/` work), unrelated to this change. Daily `26120306` installed 2026-12-03 12:28, launched, no crash; not spoken yet.
- **Keep-days by voice (P25):** "keep my messages for two weeks" (also "save my messages for 10 days", "keep them for a month",
  "... for the next week") is a real command now — `CompanionCommand.KEEP_DAYS` / `KEEP_FOR`, days from the same `daysIn`, and
  `CompanionFeature.keep` writes `Companion.setKeepDays` (store `feature_companion`, key `keep_days`). A longer window applies at
  once; a shorter one asks first and, on the live spoken yes, deletes the messages now older than it and says how many went.
  "keep saving my messages" still means "save them again", and `daysIn` also reads "the next week". `CompanionCommandTest` +1,
  routing row. The companion status line already reports the new window ("from the last 14 days").

## 2026-12-02 Batch 17: Bills, Delivery, Shop Compare, Call Answering, Markets, World, Companion, WhatsApp Delete, Dues, Payment Apps, Listening Panel, Ask Pop-ups, Mail Sweep, Excel Sheets, Music, Mascot, Voice Tone, App Icon (P12 to P18, 7 agents)
- **Bills (`billcards/`):** "any pending bills" pop-up cards (type, biller, ID, amount, due, days left); Pay-with apps by last used + View more; copies ID and amount, steps aside, opens the app; never presses Pay.
- **Delivery tracking (`delivery/`):** "any deliveries today", "where is my order" from SMS/WhatsApp/Gmail; 8 AM heads-up ON by default.
- **Shop compare (`shop/`):** Flipkart/Shopsy/Meesho/Blinkit read across up to 4-6 screens, cross-app list, "add number 2 to the cart" presses only Add to cart.
- **Call answering (`callanswer/`):** OFF by default; answers chosen calls after N s, on speaker, greets for the owner, listens, closes, ends, notes.
- **Markets / Know your world (`markets/`, `world/`):** breakouts India+US (info only), FX, gold/silver India/USA/Dubai (India/Dubai estimated), news record + 9 PM brief + widget; "LIVE!"/"BREAKING:" stripped from headlines; "Rs 2 lakh" spoken "2 lakh rupees".
- **Companion (`companion/`):** encrypted message store of WhatsApp, Gmail per account, SMS and other mail; grouped report, read three at a time, promotional labels, "full report" with dues; locked phone gets counts only.
- **WhatsApp delete (`companion/wadelete/`):** deletes promotional chats or messages via accessibility; presses only "Delete" / "Delete chat" / "Delete for me".
- **Dues report (`companion/dues/`):** this week, next week, balance known from SMS.
- **Payment apps (`payguard/`):** step-aside, ON by default. Hides bubble and cards, pauses mic, switches off screen reading while a payment app is in front.
- **Listening panel (`listenviz/`):** graphic for listening, thinking, speaking, paused and stepping-aside states.
- **Ask pop-ups and call follow-up (`askpop/`, `callfollow/`):** unanswered questions become tap pop-ups; unknown callers get save / block / skip.
- **Mail sweep (`mailsweep/`):** opens Gmail and Outlook itself, memorises mail, forgets what has been acted on.
- **Excel sheets (`sheets/`):** money and app-usage workbooks, in-app view, save and share (share asks first).
- **Music (`music/`):** phone songs by mood and title, YouTube search by intent, "play song" shuffles; download-site names stripped from titles.
- **Mascot face (`particles/`):** friendly particle mascot in the hero panel and in the edge-snapping bubble; comet spinner.
- **Voice tone (`voicetone/`):** deeper, female, cheerful, calm, soft and fast presets; voices chosen offline per language.
- **App icon:** new adaptive launcher icon (face, voice arcs, orbit ring).
- **Gate:** `scripts/verify.sh` run on batch 17 integration: 5,241 unit tests, 0 failures, lintDebug and assembleDebug green; installed on the phone (jarvis-b17-debug.apk). Phone checks: PHONE-SETUP.md and `.jarvis-work/batch17/PHONE-TESTS.md`; anything not yet phone-tested is marked unverified in the area files.

## 2026-12-02 Batch 16: review S6, S8, S9, S10 and the wake-word gate (P7 to P11, five agents)
- **Never read (P7, S8):** one list (`features/neverread/NeverRead`) obeyed by every screen reader: banks, UPI and wallet apps, password managers, authenticators, publisher prefixes, payguard's heuristic and owner-added apps, plus every app on the phone that opens a UPI pay link (chat, mail and shop apps Jarvis drives are exempt from that source only). Password fields are skipped by every reader. "Read the screen" / "explain this screen" over such an app says "That's a banking, payment or password app. I never read those screens." Payguard's step-aside covers the same apps (never narrower). `NeverReadTest` (12).
- **Vault (P8, S6):** new key `jarvis_document_vault_v2` with `setUnlockedDeviceRequired(true)`; one-time crash-safe move on the first unlocked use (write, verify, marker `key2.done`, then delete old); locked reads say the vault opens only when unlocked; a vault that did not open is never overwritten by a save. `VaultBoxTest` (22). Phone: move ran on the debug build (vault was empty).
- **Backup restore:** an old backup never overwrites data that stays on the phone (vault, companion, find-my-phone...): `BackupManager.restores`, `BackupArchiveTest.anOldBackupNeverOverwritesStayOnPhoneData`.
- **Secure settings (P9, S9):** `SecureSettingsArchitectureTest`: only `perms/SecureGrant` writes `Settings.Secure`/`Global`, and only its three keys; `Settings.System` only in PhoneActions/DeviceControls for rotation, screen timeout and brightness.
- **Find my phone (P10, S10):** every locate/ring and every block notifies the owner (lock screen shows no number or location) and goes into a last-20 list in Safety settings; 3 wrong codes from one number within an hour block it for an hour, silently. The code, counters and history moved to `feature_findphone.xml`, excluded from the .jvbk. A command-shaped SMS now reaches find-my-phone only (`SmsInbox.handlersFor`), so companion mode and the money book never keep the code. Tests: `FindPhoneGuardTest` (12), `FindPhoneHistoryTest` (8), `SmsInboxRoutingTest` (2).
- **Wake-word energy gate (P11):** `features/wakegate/` (EnergyGate, GateFeeder with 2.56 s catch-up) wired into `services/WakeWordEngine` behind `ENERGY_GATE_DEFAULT = false`; the listening loop reuses all buffers. Clip check `WAKECLIPS_DIR=<folder> .jarvis-work/kit/fk.sh wakegate test`; recording guide `.jarvis-work/batch16/WAKEGATE-CLIPS.md`. Phone: with the gate off, "Hey Jarvis" was heard (score 0.72) on the rewritten loop.

## 2026-12-02 Plain http only for radio streams (P6, review S7)
- `usesCleartextTraffic="true"` removed; `res/xml/network_security_config.xml` refuses plain http except for a list of radio stream hosts (from a Radio Browser survey of Tamil, Hindi and India stations, plus surfernetwork.com, where zeno.fm redirects).
- `RadioQuery.pick` checks each station's host (`RadioPlayer.cleartextAllowed(host)`), so an http station on another host is skipped instead of failing. `OutboundGuard.verdict` refuses `http://` (https only). Tests: `CleartextPolicyTest` (3), `RadioQueryTest` (+1).
- Phone: an https station and an http station (via zeno.fm) both played on the debug build.

## 2026-12-02 Routing rows and Say tables completed (P5, review E5)
- FeatureExamples rows added (each checked with RouteProbe first): dayplan price note and tip, easy "ration card", fundamentals compare and market cap, trader position size / SIP / IPO / log trade, ledger last transactions, companion "companion full report", and others (see FOR-AGENTS.md §3).
- Gate: `scripts/verify.sh` run on batch 15 integration: 3,873 unit tests, 0 failures, lintDebug and assembleDebug green; installed on the phone (jarvis-b14-fg2-debug.apk). The release APK is unsigned (no release key yet). Phone checks: PHONE-SETUP.md and `.jarvis-work/batch14/PHONE-TESTS.md`; anything not yet phone-tested is marked unverified in the area files.
- **Fix (18:40)**: "can you answer calls for me" / "answer calls for me" only EXPLAIN call answering (Jarvis strips "can you" before features see a question); it switches on only with "turn on call answering", a delay ("... after 20 seconds") or an explicit who.
- **Pending bills** (`billcards/`): "any pending bills" pop-up cards (type, biller, ID, amount, due, days left); Pay-with apps by last used + View more; copies ID and amount, steps aside, opens the app; never presses Pay.
- **Delivery tracking** (`delivery/`): "any deliveries today", "where is my order" from SMS/WhatsApp/Gmail; 8 AM heads-up ON by default.
- **Shop compare** (`shop/`): Flipkart/Shopsy/Meesho/Blinkit read across up to 4-6 screens, cross-app list, "add number 2 to the cart" presses only Add to cart.
- **Call answering** (`callanswer/`): OFF by default; answers chosen calls after N s, on speaker, greets for the owner, listens, closes, ends, notes.
- **Markets / Know your world** (`markets/`, `world/`): breakouts India+US (info only), FX, gold/silver India/USA/Dubai (India/Dubai estimated), news record + 9 PM brief + widget; "LIVE!"/"BREAKING:" stripped from headlines; "Rs 2 lakh" spoken "2 lakh rupees".
- **Companion** (`companion/`): encrypted message store of WhatsApp, Gmail per account, SMS and other mail; grouped report, read three at a time, promotional labels, "full report" with dues; locked phone gets counts only.
- **WhatsApp delete** (`companion/wadelete/`): deletes promotional chats or messages via accessibility; presses only "Delete" / "Delete chat" / "Delete for me".
- **Dues report** (`companion/dues/`): this week, next week, balance known from SMS.
- **Payment apps** (`payguard/`): step-aside, ON by default. Hides bubble and cards, pauses mic, switches off screen reading while a payment app is in front.
- **Listening panel** (`listenviz/`): graphic for listening, thinking, speaking, paused and stepping-aside states.
- **Ask pop-ups and call follow-up** (`askpop/`, `callfollow/`): unanswered questions become tap pop-ups; unknown callers get save / block / skip.
- **Mail sweep** (`mailsweep/`): opens Gmail and Outlook itself, memorises mail, forgets what has been acted on.
- **Excel sheets** (`sheets/`): money and app-usage workbooks, in-app view, save and share (share asks first).
- **Music** (`music/`): phone songs by mood and title, YouTube search by intent, "play song" shuffles; download-site names stripped from titles.
- **Mascot face** (`particles/`): friendly particle mascot in the hero panel and in the edge-snapping bubble; comet spinner.
- **Voice tone** (`voicetone/`): deeper, female, cheerful, calm, soft and fast presets; voices chosen offline per language.
- **App icon**: new adaptive launcher icon (face, voice arcs, orbit ring).
- **Markets** (`markets/`): breakout scanner (India and US), rupee rates, gold and silver (India, USA, Dubai).
- **World** (`world/`): "Know your world" screen and widget, breaking and Tamil Nadu news, daily 9 PM brief, LIVE strip, Indian grouping for lakh and crore.
- **Pending bill cards** (`billcards/`): pop-up cards with Pay-with buttons (top three apps, then "View more").
- **Delivery tracking** (`delivery/`): deliveries and "where is my order" from messages; 8 AM heads-up (default ON since the owner decision of 2026-12-01).
- **Shop compare** (`shop/`): deep scroll of shop apps, cross-app compare, numbered pop-up, add to cart (never Buy).
- **Call answering** (`callanswer/`): answers with a spoken assistant; step-by-step diagnostics (no Samsung Text-call on the test phone).

## Earlier batches (summary)
- **Batches 12-13 (safety and durability):** one dialogue owner (ConversationState), spoken-yes permits (Confirm), one lock table (LockPolicy), one network door (OutboundGuard), one reply post-processor (ReplyPost), safety band before features, fixed routing rows in FeatureExamples; backup zip verified by hash before restore, self-heal of stores.
- **Batches 9-11 (life features):** collision tests for routing; developer, trader, simple mode, friend and day-plan features.
- **Roadmap (2026-10-31) and batch 5:** core features (calls, SMS and money, UPI pay, leave alerts, photos, doc scan, screen reading, voice diary, habits, pronunciation, on-device AI, offline wake word, backup and restore, conversation tests).
- Full feature guide with status column: `docs/JARVIS_GUIDE.md`; spec: `docs/JARVIS_SPEC.md`; payment steps: `docs/PAYMENT_APPS.md`.
