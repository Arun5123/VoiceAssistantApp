# Calls

## What it does
- **Call guard:** screens numbers not in contacts (says what the number itself tells: city, country, telemarketer);
  silences spam-looking calls only when asked. Starts an auto-decline window (texts the caller the owner's words once).
- **Call notes:** after a call Jarvis asks on its own whether to keep a note; notes are searchable by person.
- **After-call questions (callfollow):** for an unknown caller, asks save / block / skip by voice or pop-up.
- **Call answering (callanswer, batch 14):** answers calls with a spoken assistant (acoustic approach; no
  Samsung Text-call feature on the test phone). Has step-by-step diagnostics.
- **Phone app (dialer, batch 14h):** Jarvis can be the default phone app: keypad, recents, contacts, favourites; incoming-call screen over the lock screen
  (Answer, Decline, Decline with message, Let Jarvis answer); in-call screen (mute, speaker / Bluetooth / earpiece, keypad tones, hold, swap, call
  waiting, SIM choice for dual SIM, proximity screen-off on the earpiece). Emergency numbers are placed straight through Telecom and never blocked.
- **Call log and contacts:** "who called me", "when did I last call Ravi", "what's Amma's number", save a contact.
- **Driving / busy modes:** "I'm driving" holds calls and texts; ends on "I'm back".
- **Family check-ins:** nudges when a relative has not been called for a while.

## Say (exact, from FeatureExamples)
| Owner | Phrases |
|---|---|
| callguard (autodecline) | "if anyone calls in the next hour text them I'm in a meeting", "decline calls till 5 except Amma", "stop declining", "take calls again" |
| callguard (callscreen) | "turn on call screening", "silence spam calls", "that was spam" |
| callnotes | "what did Ravi say on the call", "add a note from my last call", "read my call notes", "stop asking after calls" |
| callfollow | "turn off unknown caller questions", "turn on unknown caller questions", "stop asking me about unknown numbers" |
| dialer | "make Jarvis my phone app", "switch back to Samsung phone", "is Jarvis my phone app", "open the dialer" |
| callanswer | "always text instead of answering", "answer by voice when it's quiet", "turn on voice call answering", "stop answering by voice", "turn off voice call answering", "turn on call answering", "stop answering calls", "is call answering on", "answer unknown calls for me after 20 seconds", "can you answer calls for me", "how did the last answered call go", "what did the last caller say" |
| comms.calllog | "when did I last call Ravi", "missed calls", "who called me", "did anyone call me" |
| comms.contacts | "what's Amma's number", "what is Ravi's number" |
| comms.modes | "I'm busy", "I'm driving", "busy mode on", "driving mode on" |
| family | "who haven't I called lately", "check in with Appa every week", "remind me if I haven't called Amma in 3 days" |

## Code (packages)
`features/callguard/` (AutoDecline, CallScreen), `features/callnotes/`, `features/callfollow/`,
`features/callanswer/`, `features/dialer/` (JarvisInCallService, CallHub, InCallActivity, DialerActivity, CallNotifier, DialerRole), `features/comms/` (CallLog, ContactInfo, Driving modes), `features/family/`,
`receivers/CallStateReceiver`, `assist/CallAssistant`, `assist/CallAnnouncer`.

## Settings and permissions
- Phone (ANSWER_PHONE_CALLS, READ_PHONE_STATE, READ_CALL_LOG, CALL_PHONE), contacts (READ_CONTACTS, WRITE_CONTACTS).
- Call screening role: Settings > Apps > Default apps > Caller ID and spam app (or Call screening app) > Jarvis.
  Without it, the "block" option says honestly that it cannot block. The screening service permission is declared
  in the manifest, but the code that uses it is unverified.
- Call answering needs the phone's answer permission and the call audio to work; the live result is unverified on
  every phone model.

## Phone app: how to switch (owner)
1. Say "make Jarvis my phone app" (or Settings, Jarvis, "Phone app"). The phone shows "Set Jarvis as default Phone app?"; tap Set as default.
2. To go back: say "switch back to Samsung phone", or Settings > Apps > Default apps > Phone app > Samsung Phone. Calls return to it at once.
3. Eligibility: an ACTION_DIAL activity (with and without tel:), and an InCallService (BIND_INCALL_SERVICE, IN_CALL_SERVICE_UI=true). Jarvis declares both.
   IN_CALL_SERVICE_RINGING stays false on purpose: the phone's own ringtone, vibration, ringer mode and Do Not Disturb keep working, and a silent
   ring is impossible by a Jarvis mistake. Jarvis posts only a silent notification (full-screen intent + Answer/Decline buttons). Android 14+ lets the
   owner revoke "full-screen notifications"; the app then opens the call screen directly (and the heads-up still has the buttons).
4. No foreground-service type is needed: Telecom keeps the bound in-call service alive while a call exists.

## What callers hear (batch 15: S4 / D2, rules R7 and R8)
- Every line to a caller (spoken greeting and closings, the SMS text-back from callanswer and from the older text-back assistant
  `assist/CallAssistant`) says an **automated assistant** is speaking and that it is **taking a message**:
  "Hi, this is Arun's automated assistant. Arun can't take your call right now, so I'm taking a short message. How may I help you?"
- The owner's name is used **only when the caller is a saved contact**. Anyone else hears or reads "the person you called":
  "Hi, this is an automated assistant. The person you called can't take your call right now, so I'm taking a short message. ..."
  Tamil follows the same rule ("தானியங்கி உதவியாளர்", "நீங்கள் அழைத்தவர்"). Rule in `AnswerText.nameForCaller`.
- The auto-decline window text is the owner's own words ("I'm in a meeting"), read back and sent after a yes; the "Who is this,
  please?" text after a missed unknown call is also sent only after a yes. Neither carries the owner's name.
- **P14 / R7 (2026-12-03):** both of those texts now end with "(Sent by Jarvis, my automated assistant.)" — `CallTexts.withNote`,
  applied at send time in `CallGuard.textCaller` and `CallGuard.sendWhoIsThis`, never added twice. The read-back says it too, so the
  owner hears what the other person will read. A caller who wrote their own words gets them unchanged, followed by the note.

## Voice answering held until phone-tested (batch 15: D1)
- **Default:** numbers **not in contacts** get the SMS route (decline and text once); Jarvis does not speak to them. Diagnostics:
  `route=text reason=voiceHeldUntilTested`; "how did the last answered call go" says "unknown numbers get a text until voice answering is phone-tested".
- **Switch voice back on:** "answer by voice when it's quiet" (or "turn on voice call answering", or Settings > Calls > How to answer > Smart for everyone).
- **Back to the default:** "stop answering by voice" / "turn off voice call answering" (or Settings > Calls > "SMS for numbers not in contacts...").
  "always text instead of answering" still means never speak to anyone.
- Saved contacts (only answered when the owner chose "everyone" or "everyone except favourites") keep the smart route; the call screen's
  "Let Jarvis answer" button is a live owner choice and still answers by voice.
- **Saved settings:** a new key `voice_ok` (store `callanswer`), false when missing. An older saved mode "smart" is **not** taken as a choice of voice,
  because the old code wrote "smart" on every settings change; so after this update unknown numbers get the SMS route until the owner says
  "answer by voice when it's quiet" once. "always text" and every other setting (on/off, who, delay) are kept as they were.

## Call answering: how it chooses (14h)
Route is decided just before answering (`AnswerRoute`): always-text setting, voice held for unknown numbers (batch 15), silent/vibrate, Do Not Disturb, owner silenced the ring (volume key / side key),
owner near (screen on when it rang, or unlocked/used within 60 s), loud room (1 s mic sample; threshold -35 dBFS, logged), headset connected (voice only
when Jarvis is the phone app and the speaker route is confirmed). Any of these declines the call and texts the caller once (callguard rules). Otherwise
Jarvis answers by voice, muted to the caller except while it speaks (`MuteTimeline`), and the owner's own mute state is restored on every exit.
Diagnostics: "how did the last answered call go"; log line `route=voice|text reason=... noise=-NNdB micHeardWhileMuted=... rms=...`
(reasons: smart, alwaysText, voiceHeldUntilTested, silentMode, dnd, ownerSilenced, ownerNear, noise, headset, headsetSpeaker, speakerUnconfirmed).

## Known limits
- Call answering is verified on fixtures and JVM tests only; the live result on the owner's phone is unverified. The diagnostics say what failed.
- Spam detection is heuristic (number shape and known patterns); it never claims certainty.
- Auto-decline texts go out only after a yes read-back.
- Phone app (14h) is verified on JVM tests and the build only; the live result on the owner's Samsung is unverified. Samsung may ask to confirm, may
  keep showing its own call-assist button on its screens (not on Jarvis's), and a missed-call notification is posted by Telecom, not by Jarvis.
- Call merge (conference), video calls, voicemail, call recording, number blocking and per-SIM choice from the keypad are not built. With two SIMs and no
  default calling SIM, Jarvis asks which SIM to use.
- Muting the call from the first second means a caller hears silence except Jarvis; on a phone where muting also silences Jarvis's own capture, the
  closing asks the caller for an SMS (and texts them) instead of losing the message. Owner-silenced detection uses the volume key broadcast and screen-off while
  ringing; a side-key press on a phone that sends neither is not seen.

## Settings > Calls (batch 14h)
Jarvis Settings has a **"Calls: call answering and dialer"** button (`features/callanswer/CallSettingsActivity`): call answering on/off,
who (only numbers not in contacts / everyone except favourites / everyone), delay 8-40 s, how (default since batch 15: SMS for numbers not in
contacts until voice is phone-tested; smart for everyone: voice when quiet, SMS when silent/noisy/DND/near; or always SMS), the last answered call in plain words (who, how long ago, whether they left a message; since 2026-12-02 the developer diagnostics line is behind a "Show details" tap, `LastCallText`), and the phone app: open the Jarvis dialer, make Jarvis the
phone app (Android asks to confirm), switch back to Samsung Phone. Same settings as the voice commands.
