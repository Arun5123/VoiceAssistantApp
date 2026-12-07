# Changelog (newest first)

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
- Full unit suite green: the run raced a concurrent build over `app/build/test-results`, so the 11 classes whose XML could not be
  written (including `FeatureExamplesTest`, `ExistingRoutingUnchangedTest`, `TemplatesRoutingTest`, `GeneralKnowledgeTest`,
  `SpeechDialogueTest`) were re-run alone and passed.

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

## 2026-12-03 Companion expiry, delete-older-than, call texts say an assistant wrote them (P13, P14)
- **Companion expiry (P13, D4 / R9):** saved messages now expire after **30 days** (`MsgLog.KEEP_DAYS`, pruned on load and on every
  save; the 5,000-record cap stays). `MsgStore` reads the number of days through an `IntSupplier`, `Companion.keepDays` /
  `setKeepDays` hold it (store `feature_companion`, key `keep_days`), and the companion status line says "from the last 30 days"
  instead of 60. `MsgLogTest` (keeps thirty days, an owner-chosen number, forget-before) and `MsgStoreTest` (retention on load,
  custom days, forget-before persisted) updated/added.
- **"Delete everything older than a week" (P13, E7):** `CompanionCommand` gains `FORGET_OLDER` (`ageDays` read from "a week",
  "a fortnight", "10 days", "two months", "a year"), `MsgStore.forgetBefore` deletes those for good after the live spoken yes and
  says how many went; "delete all my saved messages" still wipes the whole store. `CompanionCommandTest` +1 (ages, and a note or a
  file older than a week must not match). Routing row for the phrase added.
- **Call texts (P14, R7):** new pure `callguard/CallTexts.withNote` — every auto-decline window text and the "Who is this, please?"
  text now ends with "(Sent by Jarvis, my automated assistant.)", never twice, added at send time in `CallGuard.textCaller` and
  `CallGuard.sendWhoIsThis`; the auto-decline read-back and the missed-call offer quote the text with the note. `CallTextsTest` (3).

## 2026-12-03 Bills follow-ups: recharge amount, simple-mode language, reminders (P20, P21, P22)
- **Recharge amount (P20):** `billcards/BillFields.amount` skips a per-unit tariff after the figure ("Rs 0.01/sec", "1p/sms",
  "Rs 2 per minute") and never takes a figure under one rupee, so a Jio-style notice says the plan price (Rs 239), not the
  out-of-plan rate the phone read as "0.01 rupees". `BillFieldsTest` +1 (made-up Jio text, tariff-only text, "Rs 199 per month").
- **Simple mode off reply (P21):** `SpeechProcessor.reply` re-reads the saved reply language before the follow-up, so "turn off
  simple mode" ends in English instead of "Okay, I will speak the normal way again. தேவைப்பட்டால் சொல்லுங்கள்."
- **Bills reminders (P22):** "remind me to pay the pending bills" is billcards' now (the one answer, then billdue's "Shall I remind
  you on the morning it's due?"); a bills question with a time offers that morning reminder again; a timed reminder ("remind me to
  pay my bills tomorrow") stays the reminder built-in's. "Save my bills" stays a bills answer by decision (bill SMS are already
  kept). Routing rows `bug(P22-bills-remind)` / `no(billcards, ... tomorrow)`, `BillCardsIntentTest` +1.

## 2026-12-03 COMEX gold on "Know your world"
- **COMEX gold block (`markets/GoldOutlook`, World screen Markets section):** COMEX gold in USD per ounce and in INR per 10 g (24K),
  each with its change since yesterday (the INR change combines the COMEX move and the rupee move); an estimated landed price with
  6% import duty and 3% GST (24K and 22K); and the next-opening direction from the quick reference (COMEX up + rupee weaker = strong
  upward pressure, COMEX down + rupee stronger = strong downward pressure, mixed = the move may be smaller). The plain "Gold India
  24K / 22K" (INR per 10 g) and "Gold USA" (USD per oz) lines stay above it (owner asked to keep both).
- **Gold selling price in India (`markets/CityGold`):** the Coimbatore jewellers' rate (24K and 22K per 10 g, change since yesterday)
  read from Groww's public city page (robots.txt allows it; Jarvis's own User-Agent, no browser pretence; matches goodreturns.in),
  at most every 2 hours with the rates refresh, kept in MarketsStore `city_gold`. Shown below the COMEX block with "Above COMEX +
  duty" (the dealer premium gap) and a note on why it differs: COMEX in dollars, USD/INR, import duty, MCX, dealer premium and local
  demand, the jewellers' association morning rate; GST and making charges come on top. goodreturns.in refuses non-browser clients,
  so it is not used. `CityGoldTest` (3, on a saved slice of the real page). The world cache now keeps yesterday's COMEX settle. `GoldOutlookTest` (3).

## 2026-12-02 Batch 18: Jarvis's own music player (four agents)
- **Player engine (`features/music`, `MusicApi`):** play queue with shuffle, repeat (off/all/one; repeat off now stops after the last
  song, it used to loop), seek, saved sound settings re-applied to every song: equalizer presets (flat, bass, vocal, treble, tamil
  melody, kuthu, night, custom; `FxPresets`), bass, surround, loudness, vocal boost, pitch (-6..+6 semitones) and speed (0.5..2x).
  Lock-screen, headset and Bluetooth buttons (`MusicSession`). Voice: "bass boost on", "set equalizer to tamil melody", "increase the
  pitch", "play faster", "rewind 10 seconds", "repeat this song", "karaoke mode on", "what effects are on". `FxEngineTest` (15).
- **Play groups (`features/playlists`):** "create a group called Workout", "add this song to Workout", "play Workout", "shuffle Workout",
  "play Kadhal from Workout", "what's in Workout", "list my play groups", rename, delete (spoken yes). Loose names, no guessing between
  two close names; a group name beats a song of the same words; "add X to my shopping list" stays with shopping; "list my groups" stays
  with group messages. In backups. 35 tests.
- **Player screen (`features/musicui`):** HUD player with Now / Songs / Artists / Albums / Groups tabs, live spectrum ring (calm ring
  without the microphone permission), seek bar, queue, Sound panel (presets, EQ bands, bass, surround, loudness, vocal boost, pitch,
  speed, Normal / Quick / AI karaoke), group editor with drag to reorder, mini bar on the main screen. Voice: "open music player",
  "open my songs", "open play groups", "open equalizer". 11 tests.
- **Karaoke (`features/karaoke`):** quick karaoke makes a voice-free copy once (centre cancel, bass kept, mono songs refused); the
  original plays until the copy is ready, then the player switches at the same spot. Cache 1.5 GB, oldest first, not in backups.
  "karaoke status", "clear karaoke cache", "make karaoke version of this song". AI karaoke is built behind a seam but off: no engine
  library and no model checksum yet (P19). 11 tests.
- **Where to open it:** a "🎵 Music" chip on the main screen (second, after Phone), the mini bar while a song is queued, and in
  simple mode a "🎵 பாட்டு / Music" tile with a big "⏹ Stop music" tile beside it.

## 2026-12-02 Batch 17: HUD battery modes, talk level, Tamil in simple mode, owner guide, faster builds (six agents)
- **HUD battery modes (P12):** the main HUD, both floating bubbles and the hudkit rings/wave share one power listener
  (`features/hudkit/HudPower`). Still (no frame loop, no blink timer) with the screen off, in battery saver, below 20% on battery or
  with animations off; at most 15 fps on battery; 30 to 60 fps while charging (`HudKit.paceMs`). Follows charger, battery-saver and
  screen changes live. Tests: `HudKitTest` (+5), `HudTest` (+1).
- **Talk level (P16c):** one setting, quiet / normal / chatty (`features/talklevel`, `TalkLevel` is the one policy). Quiet:
  one-sentence inbox/stocks/news and web answers (caveats kept; "tell me more" and the card have the rest), no "Anything else?" or
  "want more?" offers, no friend nudges, softer voice. Chatty: three sentences, a warm follow-up after every answer, "want to hear
  more?" after every web answer. Normal is unchanged (pinned by `ReplyPostTalkLevelTest`, `TalkLevelTest`). Phrases: "talk less",
  "be more chatty", "normal talk level", "what's your talk level", "open talk level settings"; "talk normally" also resets it;
  "be quiet"/"shut up" stay stop words. The voice settings screen is now "Talk level and voice"; the old tone presets still work.
- **One bills answer (P16a):** every general bills phrase ("any pending bills", "any bills due", "my bills", "pay my bills",
  "upcoming bills", "bill due dates", "what bills are due this week/next week/this month", "what do I need to pay this week",
  "any bills due tomorrow") now gets one answer from billcards (`BillsAnswer`): how many, the total, the next three with dates
  (overdue first), which look paid already, and the pop-up cards; the time in the question filters the list. Narrow phrases keep
  their specialists: one named bill's date and bill alerts (billdue), "did I pay ..." (billcheck), plan/afford/pay order/salary
  (billplan), validity (plan), card bill and spending (expenses). The SMS feature's old bill list is gone. No money or bill names
  on a locked phone.
- **Tamil in simple mode (P16b):** turning simple mode on switches replies to Tamil and slows the voice (0.8, "இந்த வேகம் சரியா?");
  an owner's own language choice is never overridden; "reply in English" inside simple mode is remembered; turning it off puts back
  only what it changed. `features/easy/ReplyLanguage` (pure), `ConfigManager.replyLanguage/setReplyLanguage/chooseTamilReplies`.
  Tests: `ReplyLanguageTest` (9), `SimpleModeDefaultsTest` (7).
- **Owner guide (P15):** `docs/JARVIS_GUIDE.md` is a one-page "How to use Jarvis" (20 checked phrases); the batch-11 guide is in
  `docs/archive/`. The generated status block at its end is kept (`scripts/gen_status.py`).
- **Build:** Gradle build cache, parallel and configuration cache; versionCode = UTC `yyMMddHH` of the build (override
  `-PversionCodeOverride=N`). The app-start schedule epoch resets once on the first install of such a build.

## 2026-12-02 Batch 16: review S6, S8, S9, S10 and the wake-word gate (P7 to P11, five agents)
- **Never read (P7, S8):** one list (`features/neverread/NeverRead`) obeyed by every screen reader: banks, UPI and wallet apps,
  password managers, authenticators, publisher prefixes, payguard's heuristic and owner-added apps, plus every app on the phone
  that opens a UPI pay link (chat, mail and shop apps Jarvis drives are exempt from that source only). Password fields are skipped
  by every reader. "Read the screen" / "explain this screen" over such an app says "That's a banking, payment or password app. I
  never read those screens." Payguard's step-aside covers the same apps (never narrower). `NeverReadTest` (12).
- **Vault (P8, S6):** new key `jarvis_document_vault_v2` with `setUnlockedDeviceRequired(true)`; one-time crash-safe move on the
  first unlocked use (write, verify, marker `key2.done`, then delete old); locked reads say the vault opens only when unlocked; a
  vault that did not open is never overwritten by a save. `VaultBoxTest` (22). Phone: move ran on the debug build (vault was empty).
- **Backup restore:** an old backup never overwrites data that stays on the phone (vault, companion, find-my-phone...):
  `BackupManager.restores`, `BackupArchiveTest.anOldBackupNeverOverwritesStayOnPhoneData`.
- **Secure settings (P9, S9):** `SecureSettingsArchitectureTest`: only `perms/SecureGrant` writes `Settings.Secure`/`Global`, and
  only its three keys; `Settings.System` only in PhoneActions/DeviceControls for rotation, screen timeout and brightness.
- **Find my phone (P10, S10):** every locate/ring and every block notifies the owner (lock screen shows no number or location) and
  goes into a last-20 list in Safety settings; 3 wrong codes from one number within an hour block it for an hour, silently. The
  code, counters and history moved to `feature_findphone.xml`, excluded from the .jvbk. A command-shaped SMS now reaches
  find-my-phone only (`SmsInbox.handlersFor`), so companion mode and the money book never keep the code. Tests:
  `FindPhoneGuardTest` (12), `FindPhoneHistoryTest` (8), `SmsInboxRoutingTest` (2).
- **Wake-word energy gate (P11):** `features/wakegate/` (EnergyGate, GateFeeder with 2.56 s catch-up) wired into
  `services/WakeWordEngine` behind `ENERGY_GATE_DEFAULT = false`; the listening loop reuses all buffers. Clip check
  `WAKECLIPS_DIR=<folder> .jarvis-work/kit/fk.sh wakegate test`; recording guide `.jarvis-work/batch16/WAKEGATE-CLIPS.md`.
  Phone: with the gate off, "Hey Jarvis" was heard (score 0.72) on the rewritten loop.

## 2026-12-02 Plain http only for radio streams (P6, review S7)
- `usesCleartextTraffic="true"` removed; `res/xml/network_security_config.xml` refuses plain http except for a list of radio stream
  hosts (from a Radio Browser survey of Tamil, Hindi and India stations, plus surfernetwork.com, where zeno.fm redirects).
- `RadioQuery.pick` checks each station's host (`RadioPlayer.cleartextAllowed(host)`), so an http station on another host is skipped
  instead of failing. `OutboundGuard.verdict` refuses `http://` (https only). Tests: `CleartextPolicyTest` (3), `RadioQueryTest` (+1).
- Phone: an https station and an http station (via zeno.fm) both played on the debug build.

## 2026-12-02 Routing rows and Say tables completed (P5, review E5)
- FeatureExamples rows added (each checked with RouteProbe first): dayplan price note and tip, easy "ration card", fundamentals
  compare and market cap, trader position size / SIP / IPO / log trade, ledger last transactions, companion "companion full report"
  (carries the dues report) with a must-not row for billplan's "what do I need to pay this week", built-in voice "reset your voice" /
  "change your voice" (these are built-in, not voicetone).
- Shop follow-ups ("sort by price", "search another one", "add it to my cart", "add number N to the cart") are pinned by
  `CompareVoiceTest`: they route only right after a search, never out of the blue. askpop has no phrases by design (support code).
- Say tables updated in markets-and-world, day-and-time, bills, messages-and-companion, friend-and-persona, safety-and-privacy,
  money, ui and shopping-and-orders.

## 2026-12-02 "Command or reply?" in every dictation flow (P2)
- The BUG-B14-1 check (`Confirm.commandOrDraft`) now also runs when dictating an email body (first time and "change what it says"),
  a group message, a voice note's words and a scheduled message: a feature's own command said there ("is call answering on") gets
  "Did you mean the command ..., or is that your reply?" instead of becoming the text. Tests: `EmailDraftFlowTest` (+2),
  `VoiceNoteFlowTest` (+1); group and scheduled messages are checked by build only (no flow harness reaches their dictation step).

## 2026-12-02 Reply sends use the spoken-yes permit (N4)
- **WhatsApp digest replies and notification replies** now ask their read-back as a confirm claim and send only with the single-use
  permit of a fresh, live, spoken yes (owners `whatsapp.reply`, `notify.reply`). Before, a plain yes check sent, so a replayed,
  queued or unlock-resumed "yes" would have sent too. An expired question (20 s) also sends nothing. `NotificationFlow.sender` seam.
  Tests: `WhatsAppPermitTest` (4), `SpokenYesContractTest` (notification reply added to every path).

## 2026-12-02 HUD look, round 3 (small)
- **Settings > Calls:** the last answered call is one plain line ("Last answered call: Ravi, 5 minutes ago. They left a message.",
  or "They spoke, but no words were caught." when only sound was heard); the developer line `answered=ok speakerOn=ok ...` is behind
  a "Show details" tap (`callanswer/LastCallText`, `LastCallTextTest` 6).
- **Bill pop-up:** says "Looking at your bills..." while the bills load (was an empty box for a few seconds).
- **Photo grid:** with no photos it says "No photos to show." instead of a blank screen.
- Checked on the phone by screenshot: camera, photo grid, document scan, Settings > Calls, bill pop-up with real bills.

## 2026-12-02 HUD look, round 2: every screen
- **HudSkin (`features/hudkit/HudSkin`, `HudSkinRules`):** installed once in `ApplicationClass`; every Jarvis screen without its own
  hand-made look gets the HUD look as it opens: backdrop window, glowing pill buttons (green/red keep meaning as solid fills), bracketed
  glass cards, HUD text colours (greys to bright/dim, red/green/amber/blue kept in HUD hues), light-mode pages turned dark, cyan
  switches, ticks, sliders and progress bars, framed text fields. Bright tiles become tinted glass so their text stays readable.
  Views added later are skinned on the next layout. Left alone: main, dialer, call screen, see-through screens. `HudSkinRulesTest` (7).
- **Pop-ups:** `HudDialog` theme for every AlertDialog (also on the phone screens): navy glass, cyan edge and corner brackets.
- **Widgets and bubble:** home-screen widget card with brackets, glass info panel, glowing Talk pill; bubble discs in HUD navy.
- **Design review tool (debug only):** `scripts/jv.sh open features.shop.ShopActivity` opens any Jarvis screen (DebugQa `open`).

## 2026-12-02 HUD look for the whole app (owner's reference mockups)
- **Phone screens (dialer, in-call):** grid backdrop with screen-corner braces; Jarvis's turning ring beside the number panel; glowing
  outlined keys with their letters; solid glowing Call / End call; bracketed list cards with direction icons (green in, cyan out,
  red missed card); "No favourites yet" card with a star in the ring and "Browse contacts". In-call: avatar inside turning rings (green
  while ringing, red for emergency numbers), a call wave (decoration: moves while connected and not muted, flat otherwise), round icon
  controls with labels (Mute lights and shows a crossed mic, Speaker, Keypad, Hold/Resume, Swap), amber call-waiting card.
- **Whole app:** cyan accent `#2FE6FF`, navy surfaces, status/nav bars navy; main-screen cards and chips get corner brackets and a glow
  edge; main screen gets the grid backdrop.
- **New `features/hudkit/`** (HudKit pure palette and maths, HudFrame, HudGlyph, HudBackdrop, ReactorRing, SignalWave, HudTicker):
  the rings and wave stop when hidden, are still in battery saver / below 20% / with animations off, run at 15 fps on battery and
  30 fps while charging. `HudKitTest` (7). No behaviour change: same buttons, same actions, no new permissions.

## 2026-12-02 batch 15: hardening from the meeting (docs/MEETING-2026-12-02.md, actions 3-8)
- **BUG-B14-1 fixed (core):** while a reply was being dictated (WhatsApp suggested replies, notification replies, "What's the message
  for X?"), a feature's command ("answer everyone after 20 seconds", "is call answering on") became the reply. Now Jarvis asks "Did you
  mean the command '...', or is that your reply?"; plain replies go straight to the read-back as before. `Confirm.commandOrDraft`.
- **Main-thread contract (core):** a spoken-yes permit asked for or used off the main thread is refused and logged ("OFF MAIN THREAD").
  `ThreadRatchetTest`: raw `new Thread(` may not exceed 97.
- **S4 / D2 callers (calls):** every line to a caller says an automated assistant is taking a message; the owner's name only for saved
  contacts, otherwise "the person you called" (English and Tamil).
- **D1 voice answering held (calls):** numbers not in contacts get the SMS route until voice answering is phone-tested
  (`reason=voiceHeldUntilTested`). "answer by voice when it's quiet" / "turn on voice call answering" turns voice back on (say it once
  after updating: the old saved "smart" mode is not taken as a voice choice); "stop answering by voice" returns to the default.
- **D6 off until phone-tested (calls):** WhatsApp delete ("turn on whatsapp delete") and shop add to cart ("turn on add to cart"). While
  off each says so in one sentence and presses nothing. Turning on keeps every confirm-before-press rule.
- **One SMS receiver (infra):** `receivers/SmsInbox` parses each SMS once and fans out to find-my-phone, call-assistant replies, ledger and
  expenses (each isolated). Manifest has one SMS_RECEIVED receiver.
- **Payment watcher back-off (infra):** every 3 s for the first minute, 10 s to 5 minutes, then 30 s; re-enable needs two calm readings.
- **MemoryGuard (infra):** the on-device LLM is not loaded while OCR/labelling is in use or memory is low; voice-ID and translators let go
  of their models on a memory-trim signal.
- **verify.sh 6d (infra):** a daily APK fails the gate if debuggable or carrying debug hooks.
- **Cheaper app start (startup):** 46 app-start hooks classified (19 main, 21 alarm re-booking, 6 background). Alarm re-booking runs only
  when a schedule epoch says alarms may be gone (boot, update, force-stop, clock/zone change, or 6 h). Log line
  "startup ms main=X bg=Y hooks=N skipped=M". Test: `FeatureHooksStartupTest`.

## 2026-12-02 security fixes S1-S3 (from docs/REVIEW-2026-12-02.md)
- **S1 cloud backup off:** `allowBackup="false"`; `backup_rules.xml` and `data_extraction_rules.xml` exclude every domain (cloud and device transfer).
- **S2 encrypted backup:** "back up my data" and Settings > Back up ask for a typed password (8+ characters, twice) and write
  `Jarvis-backup-<date>.jvbk` (PBKDF2-SHA256 310k, AES-256-GCM, header authenticated). Verified by decrypting before success is shown.
  One exclude list in `BackupManager` (vault, ledger, companion, sheets, flight, logs, shop captures; shop, call answering, flight and
  data-review prefs). Restore asks for the password; old .zip backups still restore. Tests: `BackupCryptTest`, `BackupManagerTest`.
- **S3 daily build:** new `daily` build type (not debuggable, no debug hooks, debug-signed so it installs over the debug build). Installed on the owner's phone 2026-12-02: data and permissions kept, `run-as` refused, all four services running, no crash on start.

## 2026-12-02 phone checks
- Verified on the owner's phone: GPay step-aside then automatic return of screen reading ~6 s after leaving GPay ("AutoReenable: re-enabled: true");
  At-a-glance "Screen reading" row switched it on with one tap (WRITE_SECURE_SETTINGS granted by adb; re-grant after an uninstall).
- Installed builds: HUD (3,945 tests), perms (gate green). Still to check on the phone: call answering voice route end to end, Permissions centre walk.

## Batch 14 (2026-12-01)
- **Permissions centre + automatic screen-reading return (14k, `perms/`, `payguard/`)**: after step-aside turns screen reading off for a payment app, a watcher
  (foreground app every 3 s from Usage access) turns Jarvis's own accessibility service back on 5 s after the last payment app left (merge into
  ENABLED_ACCESSIBILITY_SERVICES, others untouched; gives up after 30 min; falls back to the tap notification without WRITE_SECURE_SETTINGS or Usage access) and posts
  "Screen reading back on". Voice: "turn screen reading back on automatically" / "dont ...". New Permissions centre (dialog-style checklist with why, live status, ticks;
  "Allow selected" = one batched permission request, direct switch-on of Jarvis's accessibility service and notification listener, then a guided Next walk through the
  Settings-only items); opens on first run and at most once a day while a chosen item is off; from Settings, the At-a-glance "N things need you" badge, and "fix my
  permissions". Manifest declares WRITE_SECURE_SETTINGS (granted once by adb). Docs: safety-and-privacy.md, ui.md, PHONE-SETUP.md.
- **Technical HUD main screen (14j, `hud/`)**: the main screen's hero is now a HUD (default): glowing particle core, five rotating dashed/segmented cyan-purple rings with ticks and glyph labels, a live waveform through the centre, a monospace header (`JARVIS v<version> // ONLINE|OFFLINE`, `LATENCY` = end of your speech to Jarvis's first reply of the last spoken turn, `--` before the first; `VAD: ACTIVE|IDLE`), a real stage line ("LISTENING... | go ahead", "PROCESSING INTENT... | routing", "FETCHING WEB...", "SPEAKING", "MIC PAUSED") and a circular mic button with a progress ring flanked by waveforms. Cards, chips and chat restyled to match. Setting "Look" (Settings button, or say "use the HUD look" / "use the friendly look"): Technical HUD or Friendly buddy (the old mascot); the floating bubble follows (mini core + rotating ring in HUD mode).
- **Money sheet double count fixed** (22:30): a card spend and the bank/UPI message for the same purchase (same amount within 15 min) now count once, as the card spend (`sheets/MoneyRows.duplicatesOfCardSpends`). Two real card spends of the same amount both stay.
- **Call answering fix** (22:10): never declines silently when the SMS can't go (voice instead when the owner is near, else leave ringing); Jarvis's own decline no longer counts as auto-decline; a screen kept on by "Stay awake while charging" is not "owner near".
- **Dashboard** (22:25): "At a glance" status card, Phone/Calls/World/Bills/Deliveries/What-I-can-do tiles, runtime "What I can do" screen (`features/help`).
- **Dashboard (14i, `help/`)**: the main screen has an "At a glance" card under the mascot (collapsible, remembered): Call answering, Phone app, Screen
  reading, Notification access, Payment step-aside, Companion and message saving, Wake word listening, each with an ON/OFF chip (green / red / grey and the
  words), a one-line detail and a tap to the place that changes it (the payment and message-saving rows toggle with a toast). The header shows "N things need
  you" with a red dot (needed: screen reading, notification access, payment step-aside, listening). The quick row gains Phone, Calls, Know your world, Bills,
  Deliveries and "What I can do" tiles. New "What I can do" screen (`CapabilitiesActivity`): areas as in these docs, 3 to 6 phrases each built from the
  FeatureExamples rows at runtime; tap a phrase to run it as if spoken. "What can you do" also opens it when the phone is unlocked. Tamil labels when Tamil replies are on.
- **Settings > Calls** (21:45): one screen for call answering (on/off, who, delay, smart/SMS-only, last call) and the Jarvis dialer (open, make default, switch back).
- **Phone app (14h, `dialer/`)**: Jarvis can be the default phone app (ROLE_DIALER): keypad, recents, contacts, favourites, an incoming-call screen over
  the lock screen (Answer, Decline, Decline with message, Let Jarvis answer), an in-call screen (mute, speaker/Bluetooth/earpiece, keypad tones, hold,
  swap, call waiting, SIM choice, proximity), notification buttons that work even if the screen fails; emergency numbers are never blocked. "Make Jarvis
  my phone app", "switch back to Samsung phone", "is Jarvis my phone app", "open the dialer". Telecom still rings (IN_CALL_SERVICE_RINGING=false).
- **Call answering v2 (14h)**: when Jarvis is the phone app it answers, speaks on the speaker route and hangs up through the in-call service (Call.answer,
  CallAudioState speaker route confirmed, Call.disconnect); the old TelecomManager path stays as fallback. Speaker is now verified with
  getCommunicationDevice (the old isSpeakerphoneOn check gave false failures). Wording fix ("When someone who isn't in your contacts calls ...").
  The route is chosen just before answering: silent/vibrate, Do Not Disturb, owner silenced the ring, owner near (screen on or phone used in the last 60 s),
  loud room (mic sample above -35 dBFS) or a headset without a confirmable speaker all decline and text "Hi, I'm Arun's personal assistant ...
  Please reply with your message" (callguard rules: no short codes, hidden numbers or landlines; once per number per 6 hours). "Always text instead of
  answering" / "answer by voice when it's quiet". Calls are private: the call is muted from answering, open only while Jarvis speaks; if the muted mic hears
  nothing on this phone the closing asks for an SMS and texts. Diagnostics line states route=voice|text reason=... noise=NNdB.
Last full gate: 2026-12-01 18:45, after 14f + 14g integration: 3,873 unit tests, 0 failures, lintDebug and assembleDebug green;
installed on the phone (jarvis-b14-fg2-debug.apk). The release APK is unsigned (no release key yet). Phone checks: PHONE-SETUP.md and
`.jarvis-work/batch14/PHONE-TESTS.md`; anything not yet phone-tested is marked unverified in the area files.
- **Fix (18:40)**: "can you answer calls for me" / "answer calls for me" only EXPLAIN call answering (Jarvis strips "can you" before features
  see a question); it switches on only with "turn on call answering", a delay ("... after 20 seconds") or an explicit who.
- **Pending bills** (`billcards/`): "any pending bills" pop-up cards (type, biller, ID, amount, due, days left); Pay-with apps by last used + View more;
  copies ID and amount, steps aside, opens the app; never presses Pay.
- **Delivery tracking** (`delivery/`): "any deliveries today", "where is my order" from SMS/WhatsApp/Gmail; 8 AM heads-up ON by default.
- **Shop compare** (`shop/`): Flipkart/Shopsy/Meesho/Blinkit read across up to 4-6 screens, cross-app list, "add number 2 to the cart" presses only Add to cart.
- **Call answering** (`callanswer/`): OFF by default; answers chosen calls after N s, on speaker, greets for the owner, listens, closes, ends, notes.
- **Markets / Know your world** (`markets/`, `world/`): breakouts India+US (info only), FX, gold/silver India/USA/Dubai (India/Dubai estimated),
  news record + 9 PM brief + widget; "LIVE!"/"BREAKING:" stripped from headlines; "Rs 2 lakh" spoken "2 lakh rupees".
- **Companion** (`companion/`): encrypted message store of WhatsApp, Gmail per account, SMS and other mail; grouped report,
  read three at a time, promotional labels, "full report" with dues; locked phone gets counts only.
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
- **Batches 12-13 (safety and durability):** one dialogue owner (ConversationState), spoken-yes permits (Confirm), one lock table
  (LockPolicy), one network door (OutboundGuard), one reply post-processor (ReplyPost), safety band before features, fixed
  routing rows in FeatureExamples; backup zip verified by hash before restore, self-heal of stores.
- **Batches 9-11 (life features):** collision tests for routing; developer, trader, simple mode, friend and day-plan features.
- **Roadmap (2026-10-31) and batch 5:** core features (calls, SMS and money, UPI pay, leave alerts, photos, doc scan, screen reading,
  voice diary, habits, pronunciation, on-device AI, offline wake word, backup and restore, conversation tests).
- Full feature guide with status column: `docs/JARVIS_GUIDE.md`; spec: `docs/JARVIS_SPEC.md`; payment steps: `docs/PAYMENT_APPS.md`.
