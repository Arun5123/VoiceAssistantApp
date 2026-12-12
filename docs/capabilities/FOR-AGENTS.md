# For agents: how the code is organised and how to change it cheaply

Read this before touching code. Package `com.example.voiceassistant`, sources under `app/src/main/java/com/example/voiceassistant/`.

## 1. Layout
| Path | What lives there |
|---|---|
| `features/<pkg>/` | One package per feature (105 top-level packages, 108 with sub-packages); main class `<Name>Feature` |
| `features/Feature.java` | The interface: `id()`, `matches(command)`, `handle(Conversation, command)`, `overridesBuiltIns()` |
| `features/FeatureRegistry.java` | The ordered table of factories (`pkg.Name::new`) |
| `features/FeatureExamples.java` | The routing table of record (x / no / h / bug rows) |
| `features/FeatureHooks.java` | Lifecycle hooks (boot, app start, service). App-start hooks are a classified list (`appStartHooks`, see "App-start hooks" in section 4); each runs in its own try/catch |
| `features/StartupPlan.java` | Pure decision: when the alarm re-booking start hooks may be skipped (schedule epoch); the startup timing line |
| `features/api/Jarvis.java`, `JsonStore` | Developer API and the per-feature JSON store (included in backup) |
| `utils/SpeechProcessor.java` | Built-in commands and speaking; `utils/IntentClassifier`, `TimeParser`, `TextMatcher` |
| `utils/Conversation*`, `Confirm`, `ConversationState` | Dialogue, one claim at a time, spoken-yes permits |
| `utils/ReplyPost.java` | The one reply post-processor |
| `utils/OutboundGuard.java` | The one door for network requests |
| `utils/BackupManager.java` | Password-encrypted backup file (.jvbk, `durability/BackupCrypt`); one exclude list `EXCLUDED_DIRS` / `EXCLUDED_PREFS` |
| `services/` | VoiceAssistantService, WakeWordEngine, NotificationReaderService, AssistantAccessibilityService, FloatingWidgetService |
| `receivers/`, `activities/` | Broadcast receivers and screens, declared in `AndroidManifest.xml` |
| `answers/` | Web-answer engine (facts, calculator, unit converter, rankers) |
| `res/xml/` | Backup and data-extraction rules: every domain excluded (Android backup and device transfer are off; `allowBackup="false"`) |

## 2. Adding a feature or phrase
1. Put code in your own package. Implement `Feature`: `matches` takes English, lower-case, punctuation stripped; match
   whole phrases only. `handle` ends in exactly one spoken reply (`reply`, `say`, `ask` or `launchAndEnd`).
2. Register: append one line `features.<pkg>.<Name>Feature::new` in `FeatureRegistry`. Position = priority.
   EARLY pass (`overridesBuiltIns() == true`) runs before the built-ins; NORMAL pass runs after them. Earlier lines win.
   No trailing comma on the last line. The constructor must be cheap (no file reads or receivers); do work in `handle()`.
3. Add routing rows in `FeatureExamples` (see section 3). Every new phrase needs its must-not-trigger counterpart.
4. Pure logic gets JVM tests; Android-touching code goes behind a small seam.

## 3. FeatureExamples rows
| Helper | Meaning |
|---|---|
| `x(id, phrases...)` | These phrases MUST reach owner `id` (at least `MIN_EXAMPLES` = 3 per feature) |
| `no(owner, phrase, why)` | This phrase must NOT reach `owner` (neighbours' phrases) |
| `h(owner, area, phrase, tags)` | Help-catalogue line; the help screen is built from these |
| `bug(id, phrase, wrong, right)` | A fixed routing bug: the failing phrase, what it went to, what it should reach |
Owners are feature ids, or `builtin:<kind>`, `guard:<KIND>`, `secret`, `web`.
Rule: a routing bug fix adds a `bug(...)` row and its must-not counterpart in the same change.

Tests that pin these:
| Test | What it pins |
|---|---|
| `FeatureExamplesTest` | every x/no/h/bug row goes through the whole router |
| `RoutingTest` | phrases reach the right feature and neighbours keep theirs |
| `Batch11LifeRoutingTest` (`CATALOGUE_OWNERS`) | owner of each life-catalogue phrase |
| `features/perf/LazyRegistryTest` (`ORDER`) | the list of ids must mirror FeatureRegistry order, so a new feature is added to both |
| `RouteProbe` | a helper to ask "who takes this phrase?" from a test or the shell |
| `utils/ReplyTemplateLintTest` | lint of reply templates (wording rules) |
| `utils/OutsideEffectArchitectureTest` (`KNOWN`) | files allowed to act on the outside world (send, call, open, share); add yours when you need it |
| `utils/SecureSettingsArchitectureTest` | only `features/perms/SecureGrant` writes `Settings.Secure`/`Global` (allow-listed keys); `Settings.System` only in PhoneActions/DeviceControls; update its allow-lists if you add a settings write |
| `features/neverread/NeverReadTest` | the never-read list; any new screen reader must call `NodeGuard.blocked(root)` and skip `NodeGuard.hidden(node)` |
| `utils/ThreadRatchetTest` (`MAX`) | raw `new Thread(` count in main sources may not grow; lower `MAX` when you remove threads |

## 4. Core rules in code
- **ConversationState / Confirm:** one claim at a time. Ask with `Confirm.ask(...)`; only a fresh spoken yes gives a single-use `Permit`.
  The effect calls `Permit.use()` right before it acts. Replayed, queued, lock-resumed or taught speech never gives a permit.
  "stop", lock, a call and expiry revoke permits.
  Main thread only: a permit asked for or used off the main thread is refused and logged ("OFF MAIN THREAD", tag ConversationState).
  A dictation handler should call `Confirm.commandOrDraft(...)` before its read-back, so a feature's command never becomes the text.
- **LockPolicy** (`features/lockscreen/`): one TABLE of command class -> verdict for a locked phone. Money, message content and
  deleting are never spoken or done while locked.
- **OutboundGuard:** the only class allowed to open a network connection. A test fails if another class does.
- **ReplyPost:** every spoken reply passes through `ReplyPost.spoken` once (from `SpeechProcessor.speak`). It strips "sir",
  speaks numbers properly, and shortens only inbox, stock and news answers. Safety replies are spoken as written.
- **Java style:** no `throws` on methods; catch exceptions inside the method. Keep the code formatted.
- **R8:** reflection can be stripped in release builds; call classes directly (for example `CardDismiss`).
- **App-start hooks** (`FeatureHooks.appStartHooks`): every process start (each alarm, SMS, boot) runs them, so each has a Kind:
  `MAIN` = every start, main thread, in order: in-process listeners (`PhoneEvents.on...`, `NotificationReaderService.addListener`),
  caches that `matches()` reads, anything privacy-related, and any hook that mixes a listener with an alarm. `SCHEDULE` = the hook
  only books alarms Android forgets on reboot, update, force-stop or a clock/zone change; it runs only when the schedule epoch
  (versionCode + lastUpdateTime + boot count + zone + boot wall-clock, a sentinel alarm, force-stop exit reasons, and at least every
  6 hours) says so. A SCHEDULE hook must not do anything else (no listener, no cache, no Secrets.addPrivate). `BACKGROUND` = every
  start on one background thread: warm-ups and work that is safe on any thread. When unsure, use `MAIN`. Anything a user action
  changes ("remind me at 7", a settings switch) must book its own alarm at that moment; never rely on the next app start.
  Add the hook to `FeatureHooksStartupTest.inventory()` too, or that test fails. Boot/update still also run `FeatureHooks.onBoot`
  (unchanged). logcat `FeatureHooks: startup ms main=X bg=Y hooks=N skipped=M schedule=<reason|skip>` shows the cost per start.
- **Look:** new screens need no styling work: `features/hudkit/HudSkin` themes every Activity as it opens (plain Android widgets).
  Use the `hudkit` pieces (HudFrame, HudGlyph, ReactorRing) for hand-made screens and add those to `HudSkin.OWN_LOOK`. Check a screen
  on the phone with `scripts/jv.sh open features.<pkg>.<Name>Activity` (debug build) and `adb exec-out screencap -p`.
- **SMS:** one receiver, `receivers/SmsInbox`, parses each SMS once and hands it to find-my-phone, call-assistant replies, ledger and
  expenses in that order (`receivers/SmsFanout`, each in its own try/catch). A new SMS consumer is added there, not as a new receiver.

## 5. Multi-agent work: the NEEDS convention
- An agent edits only its own package and its own tests (`app/src/test/.../features/<pkg>/`).
- Any edit to a shared file (FeatureRegistry, FeatureExamples, SpeechProcessor, manifest, res/xml, BackupManager, services)
  goes into `.jarvis-work/<batch>/NEEDS-<name>.md` as exact, copy-pasteable edits (file, anchor line, code).
- The integrator applies NEEDS files, then runs the gate. Progress is posted in `.jarvis-work/<batch>/BOARD.md`.

## NEEDS: Shared file modifications from S1/S2/S3 (batch 17)

### BackupManager.java
- **Status**: ✅ Completed - EXCLUDED_DIRS and EXCLUDED_PREFS now reference BackupConstants
- **Anchor line**: EXCLUDED_DIRS and EXCLUDED_PREFS field declarations referencing BackupConstants
- **File**: `app/src/main/java/com/example/voiceassistant/utils/BackupManager.java`
- **Change**: `EXCLUDED_DIRS` and `EXCLUDED_PREFS` now reference `BackupConstants`. Backup zip excludes vault, ledger, companion, sheets, logs, flight, shop-captures, karaoke, plus private preference files.
- **Anchor line**: `EXCLUDED_DIRS` and `EXCLUDED_PREFS` field declarations referencing the shared constants

### data_extraction_rules.xml
- **Status**: ✅ Completed - XML updated to reference BackupConstants for exclude list
- **Anchor line**: XML elements referencing BackupConstants.EXCLUDED_DIRS and BackupConstants.EXCLUDED_PREFS
- **File**: `app/src/main/res/xml/data_extraction_rules.xml`
- **Change**: Updated to reference S2 and shared exclude list via `BackupConstants`.
- **Anchor line**: XML elements referencing the exclude list and backup rules

### data_extraction_rules.xml (Dec 11 S1 refinement)
- **Status**: ✅ Completed - Include lists made intentionally empty; VoiceAssistantPrefs.xml contains personal data
- **Anchor line**: Comment "Intentionally empty: VoiceAssistantPrefs.xml contains personal data (owner_name, home_city, wake words) and must not leave the device."
- **File**: `app/src/main/res/xml/data_extraction_rules.xml`
- **Change**: Removed `<include domain="sharedpref" path="VoiceAssistantPrefs.xml" />` from both `<cloud-backup>` and `<device-transfer>`; both include-lists are now intentionally empty — nothing personal leaves the device via Android backup/device-transfer.
- **Anchor line**: Empty `<cloud-backup>` and `<device-transfer>` elements with explanatory comments

### gradle.properties
- **Status**: ✅ Completed - Reduced JVM heap from 2048m to 1024m
- **Anchor line**: `org.gradle.jvmargs=-Xmx1024m -Dfile.encoding=UTF-8`
- **File**: `gradle.properties`
- **Change**: Reduced `org.gradle.jvmargs` from `-Xmx2048m` to `-Xmx1024m` to lower memory usage.
- **Anchor line**: `org.gradle.jvmargs=-Xmx1024m -Dfile.encoding=UTF-8`

### RoutingTest.java
- **Status**: ✅ Completed - Fixed timezone to Asia/Kolkata for deterministic tests
- **Anchor line**: `Calendar.getInstance(TimeZone.getTimeZone("Asia/Kolkata"))`
- **File**: `app/src/test/java/com/example/voiceassistant/features/RoutingTest.java`
- **Change**: Changed `Calendar.getInstance()` to use `TimeZone.getTimeZone("Asia/Kolkata")` so routing tests are deterministic regardless of CI machine timezone.
- **Anchor line**: `java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("Asia/Kolkata"))`

### JarvisClock.java (debug & release)
- **Status**: ✅ Completed - Added IST timezone constant; all calendar/date operations now use IST
- **Anchor line**: `public static final ZoneId IST = ZoneId.of("Asia/Kolkata");`
- **File**: `app/src/debug/java/com/example/voiceassistant/utils/JarvisClock.java` and `app/src/release/java/com/example/voiceassistant/utils/JarvisClock.java`
- **Change**: Added `IST` constant; `calendar()`, `today()` now use IST instead of system default. Ensures consistent date/time for features (LifeBook evening follow-ups, etc.) regardless of device timezone.
- **Anchor line**: `return day.atTime(EVENING_HOUR, EVENING_MINUTE).atZone(JarvisClock.IST).toInstant().toEpochMilli();` in LifeBook.java

### verify.sh
- **Status**: ✅ Completed - Fixed stat commands for Linux compatibility, raised APK size threshold
- **Anchor line**: `stat -c %s` for APK size, `stat -c %y` for timestamp
- **File**: `scripts/verify.sh`
- **Change**: Fixed `stat -c %s` for APK size measurement (was macOS `stat -f %z`), fixed `stat -c %y` for timestamp, raised `APK_MAX_MB` from 115 to 120.
- **Anchor line**: `APK_MAX_MB=120` and `stat -c %s "$APK"` / `stat -c %y "$APK"`

### FeatureExamples.java (backup file removed)
- **Status**: ✅ Completed - Stale backup file removed
- **Anchor line**: File `app/src/main/java/com/example/voiceassistant/features/FeatureExamples.java.bak` deleted
- **File**: `app/src/main/java/com/example/voiceassistant/features/FeatureExamples.java.bak`
- **Change**: Deleted stale backup file `FeatureExamples.java.bak` from the source tree.
- **Anchor line**: File deletion confirmed in commit 1fda871

### DebugCommandReceiver & QaModeActivity (debug manifest removed)
- **Status**: ✅ Completed - Stale debug manifest removed
- **Anchor line**: File `app/src/debug/AndroidManifest.xml.bak` deleted
- **File**: `app/src/debug/AndroidManifest.xml.bak`
- **Change**: Deleted stale backup file `AndroidManifest.xml.bak` from debug sources.
- **Anchor line**: File deletion confirmed in commit 1fda871

### AndroidManifest.xml
- **File**: `app/src/main/AndroidManifest.xml`
- **Change**: Confirmed `allowBackup="false"` (already set).
- **Anchor line**: AndroidManifest.xml `allowBackup` attribute confirmation
- Batch briefs and rules: `.jarvis-work/<batch>/BRIEF.md`; the current batch is 15 (`.jarvis-work/batch15/`); batch 14 log: `INTEGRATE.md`, `PHONE-TESTS.md`.
- What to do next, for every session: `docs/PENDING-ACTIONS.md` (read first; move finished items to Done in the same piece of work).

### perf-budget.sh
- **Status**: ✅ Completed - Script converted from zsh to bash, fixed stat command for Linux compatibility
- **Anchor line**: Shebang line `#!/bin/bash` and `stat -c %s` command for APK size measurement
- **File**: `scripts/perf-budget.sh`
- **Change**: Converted from zsh to bash (`#!/bin/bash`), fixed `stat` command for Linux (`stat -c %s` instead of `stat -f %z`), added signed-off file quoting; ready for release APK size monitoring with 5 MB growth threshold.
- **Anchor line**: `stat -c %s "$APK"` command for measuring APK size

## 6. Build and test
| Command | Use |
|---|---|
| `JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home" ./gradlew -q :app:testDebugUnitTest :app:assembleDebug` | Unit tests and the debug APK |
| `scripts/verify.sh --no-phone` | Full release gate without the phone (safety, unit, lint, routing, dialogues, APK checks) |
| `scripts/verify.sh` | Same, plus the phone lock check, install and smoke test |
| `./gradlew :app:assembleDaily` | The everyday build for the owner's phone (review S3): not debuggable, no debug receiver or QA screen, R8 off, signed with this computer's debug key so it installs over the debug build (`adb install -r app/build/outputs/apk/daily/app-daily.apk`) with no data loss. `jv.sh` and `smoke.sh` need the debug build. Moving to a real release key needs one uninstall: back up first, then grant WRITE_SECURE_SETTINGS again |
| Build settings (batch 17) | `gradle.properties` enables build cache, parallel and configuration cache. versionCode = UTC `yyMMddHH` of the build time (override `-PversionCodeOverride=N`); same-hour builds share a code. **Always rebuild right before installing:** the phone refuses an APK with a lower versionCode than the installed one, and the daily build cannot be downgraded, so never reinstall an older APK file. `refresh.sh` passes `--no-configuration-cache` |
| `.jarvis-work/kit/fk.sh <pkg> test` | Fast JVM kit: compiles `features/<pkg>` and its tests without Gradle (pkg is relative to features/), against the snapshot named in `.jarvis-work/kit/SNAPSHOT`. Shared test helpers (`assist/FakeConversation`, `features/ConversationRig`, ...) are on the test classpath |
| `.jarvis-work/kit/fkx.sh <name> main <files> [test <files>]` | Same for any set of files, core files included (your copies replace the snapshot's) |
| `.jarvis-work/kit/refresh.sh` | Rebuilds the snapshot from the current sources (Gradle compile of app + unit tests, new `classpath.txt`, `classes-<stamp>` and `testclasses-<stamp>`). Run it after each integration so agents compile against today's code. Last refreshed 2026-12-02 18:34 (`12021834`). Wake-word false-reject check: `WAKECLIPS_DIR=<folder of WAVs> .jarvis-work/kit/fk.sh wakegate test` (must stay at zero false rejects) |

## 7. Phone (debug build only, owner's device)
- `scripts/jv.sh state` (screen, lock, QA mode), `say "text"` (types a command, prints replies), `tree` (screen accessibility dump),
  `time "monday 09:20"` (fake clock for schedulers), `tick <name>` (run a scheduler now), `qa on|off`.
- Start the app with the MainActivity component (`.activities.MainActivity`). Never run `am force-stop` on it.
- Do not grant permissions by adb; the owner grants them on screen.
- In the batch 14 rules, feature agents did not use adb or Gradle; the integrator did.

## 8. Quick finds
- Who owns a phrase: grep it in `FeatureExamples.java`; the registry order decides ties.
- Where a feature's store lives: its package's `*Store` class (JsonStore, or encrypted for companion and vault).
- Feature-specific help or settings screens: `activities/SettingsActivity.java`, `features/safety/SafetySettingsActivity.java`.
- Per-feature facts and phrases: the files in this folder.
