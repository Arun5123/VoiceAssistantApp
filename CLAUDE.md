# Jarvis (VoiceAssistantApp): read this first

Personal, free, private Android voice assistant for the owner's Samsung phone (English/Tamil).

**Pending actions first:** at the start of every session, read `docs/PENDING-ACTIONS.md`. When the owner says "continue", "next",
"start the pending actions" or similar, work from the top of its "Next (Claude)" list (ask about any Owner item that blocks you).
Whenever an item is finished or a new one is found, update that file in the same piece of work: move it to Done with the date and
result, add new items in priority order, and change "Last updated".

Before reading source code, read the short capability docs; they say what exists and where, so you rarely need to scan the codebase:

- `docs/capabilities/README.md`: index, golden rules, one file per area (messages, calls, money, bills, shopping, markets/world, media, UI...).
- `docs/capabilities/FOR-AGENTS.md`: how the code is organised, routing tests to update, build/test/phone-debug commands, NEEDS convention.
- `docs/capabilities/CHANGELOG.md`: what changed, newest first. `docs/capabilities/PHONE-SETUP.md`: one-time phone settings.
- Work state of the current batch: `.jarvis-work/batch15/BOARD.md` (newest at the bottom) and `BRIEF.md`.
- Latest review, meeting and full feature list: `docs/REVIEW-2026-12-02.md`, `docs/MEETING-2026-12-02.md`, `docs/FEATURE-LIST.md`.
- Phone builds: the **daily** build (`./gradlew :app:assembleDaily`, not debuggable) is the normal install; the debug build only for
  `scripts/smoke.sh` / `jv.sh` sessions (both install over each other with `adb install -r` and keep data).

Golden rules: no paid or keyed APIs; nothing personal leaves the phone; send/call/pay/delete need a live spoken yes; money and messages
are never spoken on a locked phone; never press Pay/Buy/Place order; never spoof or hide from bank-app security checks.
Java style: no methods declared with `throws`; handle exceptions with try/catch inside.

**Keep the docs current:** every change that adds or changes what Jarvis can do must update the matching area file in
`docs/capabilities/` and add a line to `CHANGELOG.md` in the same piece of work (agents: include it in your task).
