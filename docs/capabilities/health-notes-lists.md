# Health, notes, lists and memory

## What it does
- **Health (health):** step count, water log, BMI, guided breathing, "I'm stressed" (calm reply, no search).
- **Health reminders (health):** water, eye-break and bedtime reminders; screen time for one app.
- **Medicine tracker (meds):** daily medicines with times; "I had my tablet" logs a dose; asks before removing one.
- **Habits (habits):** streaks for things you do daily ("I did my walking today").
- **Diary (diary):** voice diary and evening check-in ("note my day: ..."); "read my diary" and "how was my week".
- **Lists (lists):** named lists (shopping, to-do, packing): add, remove, check off, clear.
- **Memory (lists, memory):** "remember that my car is parked on level 2", "where did I park", "forget my locker number".
- **Recall and search (lists, search):** "what did I say earlier", "search my notes for passport", "what did I say about the car loan".
- **Voice recorder (recorder):** voice notes kept on the phone, and long dictation into text notes.
- **Owner profile (profile, nicknames):** your own details; kin names ("who is amma").

## Say (exact, from FeatureExamples)
| Owner | Phrases |
|---|---|
| health | "I'm stressed", "help me relax", "step count" |
| health reminders | "remind me to drink water", "cancel the reminder to drink water", "how did i sleep", "my bedtime is 11", "set a step goal" |
| meds | "add my BP tablet at 8 am every day", "did I take my medicines today", "list my medicines", "add a medicine", "i had my tablet" |
| habits | "my habits", "habit tracker", "how are my habits going", "track a new habit walking" |
| diary | "read my diary", "how was my week", "start the journal", "dear diary today was good" |
| lists | "show me my lists", "what's on my list", "mark milk as done", "clear grocery list", "check off milk" |
| memory | "where did I park", "forget my notes", "forget my locker number" |
| search | "search my notes for passport", "what did i say about the car loan", "did i write anything about ravi's wedding" |
| recall | "what did i say", "what was my last question", "what did I ask you earlier" |
| recorder | "stop recording", "record my voice", "start recording", "play my voice note" |
| profile | "my blood group is unknown", "where do i live", "who is amma", "who is my wife" |

## Code (packages)
`features/health/` (23 files), `features/meds/`, `features/habits/`, `features/diary/`, `features/lists/` (Lists, Memory, Recall,
Nickname), `features/search/`, `features/recorder/`, `features/profile/`.

## Settings and permissions
- ACTIVITY_RECOGNITION for steps; PACKAGE_USAGE_STATS for screen time per app; notifications for reminders and medicine alarms.
- Diary and notes are stored on the phone and included in Jarvis's own password-encrypted backup (not in Google backup).
- Medicine and health data never leave the phone (no outside service).

## Known limits
- Step count depends on the phone's sensor and Android's activity permission.
- Medicine reminders are alarms, not medical advice; the app does not check doses.
- Recall and search look only at notes, things Jarvis was asked to remember, the diary and past requests.
- Recorder clips are stored on the phone; the sharing step is unverified.
