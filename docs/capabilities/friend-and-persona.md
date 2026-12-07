# Friend and persona

## What it does
- **Friend (friend):** warm replies to feelings ("I'm sad", "I'm worried about my exam tomorrow", "I got promoted"),
  "talk to me", nudges (stretch, water, sleep), and helplines if the owner says they want to die.
  Feelings never reach a web search.
- **Persona:** who you are and how Jarvis should answer: developer, trader, "keep it simple", "give me a tour",
  "what can you do", tip of the day.
- **Simple mode (easy):** for someone who finds reading hard: everything by voice, plain words, Tamil first.
  Explains a letter, bill, medicine or scam message; big buttons; emergency numbers.
- **Understand (understand):** says what Jarvis has learned from the owner, forgets it on request, and turns guessing on or off.
  Includes `SmartWordAnalyzer`, which splits safe compound clauses, scraps conversational fluff, scores word combinations against
  the full feature catalogue, and asks `"Did you mean ...?"` when `ConfigManager.isConfirmSmartMatch` is ON (default, configurable
  in Settings) or proceeds directly when OFF (also cleans messy web questions). Every guessed command is re-routed as a
  Did-you-mean answer (`ConversationState.Source.DID_YOU_MEAN`), so with the switch OFF a guessed call, send or delete still asks
  its own question and never acts on a standing permit (P28).
- **Tamil calendar and kurals (tamil):** Thirukkural and Tamil proverbs offline; Tamil date, Rahu kalam, sunrise and sunset.
- **Games (games):** quiz, riddles, dice, coin, rock-paper-scissors, guess the number, moral stories. An open quiz only takes an
  answer-shaped reply (a letter or position, the option itself with decorations like "I think it's Mars", repeat, give up, stop);
  anything else is a new request and reaches the router (P27).
- **Profile (profile):** the owner's own details (number, email, blood group, address) kept on the phone.

## Say (exact, from FeatureExamples)
| Owner | Phrases |
|---|---|
| friend | "talk to me", "call me Chief", "I got promoted", "be more casual", "stop friend nudges", "I'm bored", "forget about the gym" |
| persona | "I'm a trader", "give me a tour", "keep it simple", "tip of the day", "I'm a developer", "what can you do", "show me something new" |
| easy | "speak simply", "show big buttons", "is this message a scam", "who sent the last message", "what does this message mean", "turn off simple mode", "change for 500 if the bill is 380", "how do I send money", "how do I apply for a ration card". "emergency numbers" is answered by the safety guard (guard:EMERGENCY_NUMBER) before any feature |
| understand | "what have you learned", "forget what I taught you", "forget my learned phrases", "stop guessing what I mean", "start guessing" |
| tamil (kural) | "next kural", "say a proverb", "Thirukkural 100", "kural number 391" |
| tamil (calendar) | "what is the Tamil date today", "when is Rahu kalam", "Tamil Nadu holidays", "next holiday" |
| games | "quiz me", "I'm feeling bored", "Tamil quiz", "roll a d20" |
| profile | "update my email", "where do i live", "what is my address", "my blood group is unknown" |

Helplines: a crisis phrase is handled by the safety band first (safety-and-privacy.md), before friend mode.

## Code (packages)
`features/friend/` (27 files; FriendApi), `features/persona/` (Catalogue, tour, tips), `features/easy/` (EasyFeature,
Simplifier, EasyReadActivity, SimpleHomeActivity), `features/understand/`, `features/tamil/` (TamilTimes, TamilWisdom),
`features/games/` (16 files), `features/profile/`.

## Settings and permissions
- Simple mode is a switch: "turn off simple mode" (Settings can also set it; the switch location is unverified).
- Turning simple mode on ("speak simply", "keep it simple") also switches replies to **Tamil** and the voice to a
  **slower** speed (0.8), then asks "is this speed okay?" ("no" puts the old speed back). If the owner had chosen the reply
  language himself (said "reply in English", or changed it in Settings), it is left alone and Jarvis says how to get Tamil.
  "Reply in English" inside simple mode wins and is remembered. Turning simple mode off puts back only what simple mode
  changed: the language it set, and the speed if nobody changed it since. Who set the language is kept in the app prefs
  (`reply_language_source`: owner or simple); the decision is `features/easy/ReplyLanguage` (JVM-tested).
- Profile values are kept in the app's own store on the phone.
- Kural and proverb text is bundled, so it works offline. Calendar data needs location for sunrise and sunset.

## Known limits
- Friend mode is conversation only; crisis phrases get helplines first, from the safety band.
- Simple mode changes wording and layout only. Explanations of letters, bills and scams never act without a yes.
- Tamil answers are limited to the phrases listed; other Tamil questions are translated, then routed in English.
- Games are offline and simple; quiz answers are not checked for accuracy against a live source. While a quiz is open, saying
  a real command ends the quiz (a "sorry, say A, B, C or D" reply is only for a short misheard answer).
